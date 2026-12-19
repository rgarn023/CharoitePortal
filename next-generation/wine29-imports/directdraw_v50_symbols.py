"""Audit only the new v50 fixture against the exact v49 provider/host cohort."""
import json
from pathlib import Path
import re
import stat
import sys

import directdraw_closure as base
import directdraw_symbols as symbols
import directdraw_inventory as inv

FIXTURE_ZIP = "7487b58bd51364711f67fcefba72b997ec0520a92e95591805b95f69f00c6d90"
FIXTURE = "x64-ddraw-primary-v50.exe"
ROOTS = ("ddraw.dll", "wined3d.dll", "opengl32.dll", FIXTURE)
GDI_DRAW = {"BitBlt", "StretchBlt", "SetPixel", "SetPixelV", "SetDIBitsToDevice",
            "StretchDIBits", "FillRect", "PatBlt"}

def read_fixture(path):
    with base.checked_zip(path, FIXTURE_ZIP) as archive:
        infos = archive.infolist()
        limits = {FIXTURE: 512*1024, "fixture.sha256": 256, "fixture-pe.txt": 128*1024}
        if len(infos) != len(limits) or set(i.filename for i in infos) != limits.keys():
            raise ValueError("Unexpected v50 fixture layout")
        for info in infos:
            if info.is_dir() or stat.S_ISLNK(info.external_attr >> 16) or not 0 < info.file_size <= limits[info.filename]:
                raise ValueError("Unexpected v50 fixture member")
        raw = archive.read(FIXTURE)
        digest = base.digest(raw)
        manifest = archive.read("fixture.sha256").decode("ascii")
        if manifest.strip() != digest + "  " + FIXTURE:
            raise ValueError("Fixture manifest mismatch")
        return raw

def inspect(provider_path, host_path, sealed_path, fixture_path, out):
    _, payload = base.sealed.validate_archive(sealed_path)
    images = {p.rsplit("/",1)[-1]: raw for p,raw in payload.items()
              if p.startswith("data/pe/arm64ec/")}
    if len(images) != 34 or set(images) & base.CANDIDATES.keys():
        raise ValueError("Unexpected sealed baseline")
    with base.checked_zip(provider_path, base.PROVIDER_ZIP) as provider, base.checked_zip(host_path, base.HOST_ZIP) as host:
        for name, digest in base.CANDIDATES.items():
            raw = base.member(provider, name)
            if base.digest(raw) != digest:
                raise ValueError("Provider digest mismatch: " + name)
            if name.endswith(".dll"):
                inv.pe_machine(raw)
                images[name] = raw
        for name in ("ntdll.dll", "win32u.dll"):
            images[name] = base.member(host, name)
            inv.pe_machine(images[name])
    raw = read_fixture(fixture_path)
    images[FIXTURE] = raw
    parsed = {name: symbols.parse_pe(raw) for name,raw in images.items()}
    fixture = parsed[FIXTURE]
    imports = {symbol for _,symbol in fixture["ordinary"] + fixture["delayed"]}
    if fixture["machine"] != "0x8664" or "GetPixel" not in imports or imports & GDI_DRAW:
        raise ValueError("Unexpected fixture machine/readback/drawing imports")
    schema = symbols.parse_apiset(images["apisetschema.dll"])
    report = symbols.audit_graph(parsed, ROOTS, schema)
    chain, reason = symbols.resolve(parsed, "ddraw.dll", "DirectDrawCreateEx")
    report.update({"dynamic_fixture_entry": {"chain": chain, "reason": reason},
                   "fixture": {"name": FIXTURE, "sha256": base.digest(raw), "bytes": len(raw)},
                   "fixture_zip_sha256": FIXTURE_ZIP, "provider_zip_sha256": base.PROVIDER_ZIP,
                   "host_zip_sha256": base.HOST_ZIP,
                   "api_set_schema_sha256": base.digest(images["apisetschema.dll"]),
                   "api_set_contract_count": len(schema),
                   "gdi_drawing_imports": sorted(imports & GDI_DRAW),
                   "native_provider_changed": False, "runtime_verified": False,
                   "android_presentation_verified": False, "gpu_verified": False})
    out.mkdir(exist_ok=False)
    with (out / "symbols.json").open("x") as f:
        json.dump(report, f, indent=2, sort_keys=True)
        f.write("\n")
    print(json.dumps({**report,
                      "ordinary_unresolved": len(report["ordinary_unresolved"]),
                      "delay_unresolved": len(report["delay_unresolved"])}, indent=2))
    if reason or report["ordinary_unresolved"] or len(report["delay_unresolved"]) != 21:
        raise ValueError("Static v50 dependency gate failed; inspect report")
    with (out / FIXTURE).open("xb") as f:
        f.write(raw)
    print("WINE29_V50_ORDINARY_SYMBOL_CLOSURE=PASS")

if __name__ == "__main__":
    if len(sys.argv) != 6:
        raise SystemExit("Usage: directdraw_v50_symbols.py PROVIDER HOST SEALED FIXTURE OUT")
    inspect(*(Path(x) for x in sys.argv[1:]))
