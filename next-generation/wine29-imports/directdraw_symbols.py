"""Static symbol/forwarder audit of exact DirectDraw candidates; never load code."""
import json
from pathlib import Path
import re
import subprocess
import struct
import sys
import tempfile

import directdraw_closure as base
import directdraw_inventory as inv

FIXTURE_ZIP = "e7672a872134407ada70cdba5368bf79d1912428b232dd34173ee2432891e4b0"
ROOTS = ("ddraw.dll", "wined3d.dll", "opengl32.dll", "x64-ddraw-offscreen.exe")


def ascii_text(raw):
    if not isinstance(raw, bytes) or not 0 < len(raw) <= 512:
        raise ValueError("Absent or oversized PE name")
    return raw.decode("ascii")


def parse_pe(raw):
    import pefile
    pe = pefile.PE(data=raw, fast_load=True)
    dirs = ["IMAGE_DIRECTORY_ENTRY_IMPORT", "IMAGE_DIRECTORY_ENTRY_DELAY_IMPORT",
            "IMAGE_DIRECTORY_ENTRY_EXPORT", "IMAGE_DIRECTORY_ENTRY_LOAD_CONFIG"]
    pe.parse_data_directories(directories=[pefile.DIRECTORY_ENTRY[x] for x in dirs])
    ordinary, delayed = [], []
    for attr, out in (("DIRECTORY_ENTRY_IMPORT", ordinary),
                      ("DIRECTORY_ENTRY_DELAY_IMPORT", delayed)):
        for descriptor in getattr(pe, attr, []):
            mod = ascii_text(descriptor.dll).lower()
            if not descriptor.imports:
                raise ValueError("PE descriptor has no parsed thunks: " + mod)
            for item in descriptor.imports:
                symbol = ascii_text(item.name) if item.name is not None else "#" + str(item.ordinal)
                out.append((mod, symbol))
    exports = {}
    for item in getattr(getattr(pe, "DIRECTORY_ENTRY_EXPORT", None), "symbols", []):
        if not item.address:
            continue
        target = ascii_text(item.forwarder) if item.forwarder else None
        # A named export and its ordinal are two valid lookup identities.
        for key in (["#" + str(item.ordinal)] + ([ascii_text(item.name)] if item.name else [])):
            if key in exports and exports[key] != target:
                raise ValueError("Conflicting PE export " + key)
            exports[key] = target
    config = getattr(getattr(pe, "DIRECTORY_ENTRY_LOAD_CONFIG", None), "struct", None)
    return {"ordinary": ordinary, "delayed": delayed, "exports": exports,
            "machine": f"0x{pe.FILE_HEADER.Machine:04X}",
            "chpe_metadata_pointer_nonzero": bool(getattr(config, "CHPEMetadataPointer", 0))}


def parse_apiset_blob(raw):
    """Parse the pinned v6 schema; no generic API-set guessing."""
    def words(offset, count):
        if offset < 0 or count < 0 or offset + 4 * count > len(raw):
            raise ValueError("API-set integer range outside schema")
        return struct.unpack_from("<" + "I" * count, raw, offset)

    version, size, _, count, entries, _, _ = words(0, 7)
    if version != 6 or not 28 <= size <= len(raw) or count > 10000:
        raise ValueError("Unsupported API-set schema")
    raw = raw[:size]

    def string(offset, length):
        if length % 2 or length > 1024 or offset + length > len(raw):
            raise ValueError("API-set string range outside schema")
        return raw[offset:offset+length].decode("utf-16-le").lower()

    schema = {}
    for n in range(count):
        _, no, nl, _, vo, vc = words(entries + n * 24, 6)
        contract = string(no, nl)
        if not contract or contract in schema or vc > 128:
            raise ValueError("Malformed or repeated API-set contract")
        values = {}
        for j in range(vc):
            _, ao, al, ho, hl = words(vo + j * 20, 5)
            alias, host = string(ao, al), string(ho, hl)
            if alias in values:
                raise ValueError("Repeated API-set alias")
            values[alias] = host
        schema[contract.removesuffix(".dll")] = values
    return schema


def parse_apiset(raw):
    import pefile
    pe = pefile.PE(data=raw, fast_load=True)
    sections = [x for x in pe.sections if x.Name.rstrip(b"\0") == b".apiset"]
    if len(sections) != 1:
        raise ValueError("Expected one pinned .apiset section")
    return parse_apiset_blob(sections[0].get_data())


def apiset_host(schema, contract, importer):
    values = schema.get(contract.removesuffix(".dll"))
    if not values:
        return None
    # Prefer the exact parent alias, then default. Do not choose arbitrary hosts.
    parent = importer.lower()
    host = values.get(parent, values.get(parent.removesuffix(".dll"), values.get("")))
    if not host:
        return None
    return host if host.endswith(".dll") else host + ".dll"


def resolve(images, module, symbol, schema=None, importer=''):
    """Return the full static forwarder chain or a bounded failure reason."""
    chain = []
    while len(chain) < 64:
        key = (module, symbol)
        if key in chain:
            return chain + [key], "forwarder cycle"
        chain.append(key)
        if module not in images:
            if schema is not None and module.startswith(("api-ms-", "ext-ms-")):
                host = apiset_host(schema, module, importer)
                if host is None:
                    return chain, "API-set mapping missing"
                module = host
                continue
            return chain, "missing module"
        exports = images[module]["exports"]
        if symbol not in exports:
            return chain, "missing export"
        target = exports[symbol]
        if target is None:
            return chain, None
        if "." not in target:
            return chain, "malformed forwarder"
        importer = module
        module, symbol = target.rsplit(".", 1)
        module = module.lower()
        if not module.endswith((".dll", ".drv", ".exe")):
            module += ".dll"
    return chain, "forwarder depth limit"


def audit_graph(images, roots, schema=None):
    """Walk ordinary imports of roots and their reached providers including forwarders."""
    pending = list(roots)
    seen = set()
    missing, delayed = [], []
    count, forwarders, api_routes = 0, 0, 0
    if any(root not in images for root in roots):
        raise ValueError("Missing root PE")
    while pending:
        owner = pending.pop()
        if owner in seen:
            continue
        seen.add(owner)
        for field, failures in (("ordinary", missing), ("delayed", delayed)):
            for module, symbol in images[owner][field]:
                path, reason = resolve(images, module, symbol, schema, owner)
                if field == "ordinary":
                    count += 1
                    forwarders += int(any(images[m]['exports'].get(f) is not None
                                          for m, f in path if m in images))
                    api_routes += int(any(m.startswith(('api-ms-', 'ext-ms-'))
                                          for m, _ in path))
                    pending.extend(m for m, _ in path if m in images and m not in seen)
                if reason:
                    failures.append({"owner": owner, "module": module, "symbol": symbol,
                                     "chain": path, "reason": reason})
    return {"reached_modules": sorted(seen), "ordinary_symbol_references": count,
            "ordinary_forwarded_references": forwarders,
            "ordinary_api_set_references": api_routes,
            "ordinary_unresolved": missing, "delay_unresolved": delayed}


def dynamic(path):
    raw = path.read_bytes()
    if raw[:6] != b"\x7fELF\x02\x01" or raw[16:20] != b"\x03\x00\xb7\x00":
        raise ValueError("Expected AArch64 shared object: " + str(path))
    out = subprocess.check_output(["readelf", "-dW", str(path)], text=True)
    sonames = re.findall(r"\(SONAME\).*?\[([^\]]+)\]", out)
    needed = re.findall(r"\(NEEDED\).*?\[([^\]]+)\]", out)
    undef, exports = base.elf_symbols(subprocess.check_output(
        ["readelf", "--dyn-syms", "--wide", str(path)], text=True))
    return sonames, needed, undef, exports


def native_audit(binary, host, ndk_lib):
    with tempfile.TemporaryDirectory(prefix="charoite-symbols-") as tmp:
        folder = Path(tmp)
        paths = {}
        for name, raw in {"opengl32.so": binary["opengl32.so"],
                          **{n: base.member(host, n) for n in ("ntdll.so", "win32u.so")}}.items():
            paths[name] = folder / name
            paths[name].write_bytes(raw)
        for name in ("libc.so", "libdl.so"):
            paths[name] = ndk_lib / name
        tables = {name: dynamic(p) for name, p in paths.items()}
        sonames, needed, undef, _ = tables["opengl32.so"]
        providers = {n: tables[n] for n in needed if n in tables}
        matches = {sym: sorted(n for n, row in providers.items() if sym in row[3])
                   for sym in sorted(undef)}
        return {"candidate_soname": sonames, "needed": needed,
                "provider_sonames": {n: row[0] for n, row in providers.items()},
                "unlisted_needed": sorted(set(needed) - providers.keys()),
                "soname_missing_or_mismatch": sorted(n for n, row in providers.items() if row[0] != [n]),
                "strong_references": matches,
                "unresolved_strong_symbols": [s for s, names in matches.items() if not names],
                "ndk_api": 35, "native_loader_on_android_verified": False}


def inspect(provider_path, host_path, sealed_path, fixture_path, ndk_lib):
    _, payload = base.sealed.validate_archive(sealed_path)
    images = {p.rsplit("/", 1)[-1]: raw for p, raw in payload.items()
              if p.startswith("data/pe/arm64ec/")}
    if len(images) != 34 or set(images) & base.CANDIDATES.keys():
        raise ValueError("Unexpected sealed cohort")
    with base.checked_zip(provider_path, base.PROVIDER_ZIP) as provider, \
            base.checked_zip(host_path, base.HOST_ZIP) as host, \
            base.checked_zip(fixture_path, FIXTURE_ZIP) as fixture:
        binary = {n: base.member(provider, n) for n in base.CANDIDATES}
        if any(base.digest(raw) != base.CANDIDATES[n] for n, raw in binary.items()):
            raise ValueError("Candidate hash mismatch")
        for name in inv.MODULES:
            inv.pe_machine(binary[name])
            images[name] = binary[name]
        for name in ("ntdll.dll", "win32u.dll"):
            images[name] = base.member(host, name)
            inv.pe_machine(images[name])
        images[ROOTS[-1]] = base.member(fixture, ROOTS[-1])
        parsed = {n: parse_pe(raw) for n, raw in images.items()}
        if parsed[ROOTS[-1]]["machine"] != "0x8664":
            raise ValueError("Unexpected AMD64 fixture machine")
        for module in inv.MODULES:
            if not parsed[module]["ordinary"] or not parsed[module]["exports"]:
                raise ValueError("Candidate PE import/export parsing empty: " + module)
        # GetProcAddress is dynamic in the fixture; explicitly verify its intended export.
        chain, reason = resolve(parsed, "ddraw.dll", "DirectDrawCreateEx")
        schema = parse_apiset(images['apisetschema.dll'])
        report = audit_graph(parsed, ROOTS, schema)
        report['api_set_contract_count'] = len(schema)
        report['api_set_host_source'] = base.digest(images['apisetschema.dll'])
        report["dynamic_fixture_entry"] = {"chain": chain, "reason": reason}
        report["root_machine_metadata"] = {
            n: {k: parsed[n][k] for k in ("machine", "chpe_metadata_pointer_nonzero")}
            for n in ROOTS}
        report["native_api35_symbols"] = native_audit(binary, host, ndk_lib)
    report.update({"scope": "sealed 34 plus two host overlays and three candidates plus fixture; static ordinary PE tables only",
                   "api_set_resolution_attempted": True, "arm64ec_redirection_verified": False,
                   "runtime_verified": False, "gpu_verified": False, "apk_built": False})
    return report


if __name__ == "__main__":
    if len(sys.argv) != 7:
        raise SystemExit("Usage: directdraw_symbols.py PROVIDER HOST SEALED FIXTURE NDK_API35_DIR REPORT")
    result = inspect(*(Path(x) for x in sys.argv[1:6]))
    with Path(sys.argv[6]).open("x") as out:
        json.dump(result, out, indent=2, sort_keys=True)
        out.write("\n")
    # A successful audit is not a successful compatibility gate. Preserve all gaps.
    summary = dict(result)
    for field in ("ordinary_unresolved", "delay_unresolved"):
        rows = result[field]
        summary[field] = {"count": len(rows), "first_twenty": rows[:20]}
    summary["ordinary_reference_owners_unresolved"] = sorted({x["owner"] for x in result["ordinary_unresolved"]})
    summary["delay_reference_owners_unresolved"] = sorted({x["owner"] for x in result["delay_unresolved"]})
    print(json.dumps(summary, indent=2, sort_keys=True))
