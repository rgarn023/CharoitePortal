"""Static symbol/forwarder audit of exact DirectDraw candidates; never load code."""
import json
from pathlib import Path
import re
import subprocess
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


def resolve(images, module, symbol):
    """Return the full static forwarder chain or a bounded failure reason."""
    chain = []
    while len(chain) < 64:
        key = (module, symbol)
        if key in chain:
            return chain + [key], "forwarder cycle"
        chain.append(key)
        if module not in images:
            return chain, "missing module"
        exports = images[module]["exports"]
        if symbol not in exports:
            return chain, "missing export"
        target = exports[symbol]
        if target is None:
            return chain, None
        if "." not in target:
            return chain, "malformed forwarder"
        module, symbol = target.rsplit(".", 1)
        module = module.lower()
        if not module.endswith((".dll", ".drv", ".exe")):
            module += ".dll"
    return chain, "forwarder depth limit"


def audit_graph(images, roots):
    """Walk ordinary imports of roots and their reached providers including forwarders."""
    pending = list(roots)
    seen = set()
    missing, delayed = [], []
    count, forwarders = 0, 0
    if any(root not in images for root in roots):
        raise ValueError("Missing root PE")
    while pending:
        owner = pending.pop()
        if owner in seen:
            continue
        seen.add(owner)
        for field, failures in (("ordinary", missing), ("delayed", delayed)):
            for module, symbol in images[owner][field]:
                path, reason = resolve(images, module, symbol)
                if field == "ordinary":
                    count += 1
                    forwarders += int(len(path) > 1)
                    pending.extend(m for m, _ in path if m in images and m not in seen)
                if reason:
                    failures.append({"owner": owner, "module": module, "symbol": symbol,
                                     "chain": path, "reason": reason})
    return {"reached_modules": sorted(seen), "ordinary_symbol_references": count,
            "ordinary_forwarded_references": forwarders,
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
        report = audit_graph(parsed, ROOTS)
        report["dynamic_fixture_entry"] = {"chain": chain, "reason": reason}
        report["root_machine_metadata"] = {
            n: {k: parsed[n][k] for k in ("machine", "chpe_metadata_pointer_nonzero")}
            for n in ROOTS}
        report["native_api35_symbols"] = native_audit(binary, host, ndk_lib)
    report.update({"scope": "sealed 34 plus two host overlays and three candidates plus fixture; static ordinary PE tables only",
                   "api_set_resolution_attempted": False, "arm64ec_redirection_verified": False,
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
    print(json.dumps(summary, indent=2, sort_keys=True))
