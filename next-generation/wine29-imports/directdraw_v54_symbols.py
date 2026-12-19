"""Audit the single v54 DLL replacement against the v53 conversion oracle."""
import json
from pathlib import Path
import sys

import directdraw_closure as base
import directdraw_symbols as symbols
import directdraw_inventory as inv
from directdraw_v53_symbols import FIXTURE_ZIP, FIXTURE, ROOTS, GDI_DRAW, read_fixture

PATCHED_ZIP = "e5b561dbf4e15e0d9dccfe30204489797c244ac7c72c0f93f921e064824979f4"
DLL_SHA = "22dd05b0807a3abd22b86db7bf455002e1917a075fb6f874a15da71efa1acfa6"
PATCH_SHA = "5a7475201174adb2513664f0db2b62fc716d4bc3320d771710e8afbbb905b56b"

def inspect(patched_path, provider_path, host_path, sealed_path, fixture_path, out):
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
    with base.checked_zip(patched_path, PATCHED_ZIP) as archive:
        dll = archive.read("ddraw.dll")
        patch = archive.read("v54-indexed-rgb.patch")
    if base.digest(dll) != DLL_SHA or b"CHAROITE_WINE29_V54_INDEXED_RGB_BLT" not in dll:
        raise ValueError("Unexpected DirectDraw replacement")
    if base.digest(patch) != PATCH_SHA:
        raise ValueError("Unexpected Wine patch")
    inv.pe_machine(dll)
    images["ddraw.dll"] = dll
    raw = read_fixture(fixture_path)
    if base.digest(raw) != "6b687508cf5cb4c6ab9f92f58377f87347a5a59616c588ae01111b3c10157e5e":
        raise ValueError("Conversion oracle changed")
    images[FIXTURE] = raw
    parsed = {name: symbols.parse_pe(raw) for name,raw in images.items()}
    fixture = parsed[FIXTURE]
    imports = {symbol for _,symbol in fixture["ordinary"] + fixture["delayed"]}
    if fixture["machine"] != "0x8664" or imports & GDI_DRAW:
        raise ValueError("Unexpected fixture machine or forbidden GDI imports")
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
                   "patched_zip_sha256": PATCHED_ZIP, "patch_sha256": PATCH_SHA,
                   "providers": {**base.CANDIDATES, "ddraw.dll": DLL_SHA},
                   "native_provider_changed": True, "runtime_verified": False,
                   "android_presentation_verified": False, "gpu_verified": False})
    out.mkdir(exist_ok=False)
    with (out / "symbols.json").open("x") as f:
        json.dump(report, f, indent=2, sort_keys=True)
        f.write("\n")
    print(json.dumps({**report,
                      "ordinary_unresolved": len(report["ordinary_unresolved"]),
                      "delay_unresolved": len(report["delay_unresolved"])}, indent=2))
    if reason or report["ordinary_unresolved"] or len(report["delay_unresolved"]) != 21:
        raise ValueError("Static v54 dependency gate failed; inspect report")
    with (out / FIXTURE).open("xb") as f:
        f.write(raw)
    (out / "ddraw.dll").write_bytes(dll)
    (out / "v54-indexed-rgb.patch").write_bytes(patch)
    print("WINE29_V54_ORDINARY_SYMBOL_CLOSURE=PASS")

if __name__ == "__main__":
    if len(sys.argv) != 7:
        raise SystemExit("Usage: directdraw_v54_symbols.py PATCHED PROVIDER HOST SEALED FIXTURE OUT")
    inspect(*(Path(x) for x in sys.argv[1:]))
