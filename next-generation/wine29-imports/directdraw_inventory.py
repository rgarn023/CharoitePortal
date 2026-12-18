"""Inventory compiled candidates only; no claim of sealed/runtime closure."""
import hashlib
import json
import pathlib
import re
import struct
import sys
from classify import pe_imports

PIN = "c74acb09d51b447f5d5ac56c87608d3ec565a767"
MODULES = ("ddraw.dll", "wined3d.dll", "opengl32.dll")


def bounded(path):
    if path.is_symlink() or not path.is_file() or not 1024 < path.stat().st_size < 128 * 1024 * 1024:
        raise ValueError(f"Invalid binary: {path}")
    return path.read_bytes()


def pe_machine(raw):
    if raw[:2] != b"MZ":
        raise ValueError("Missing MZ")
    offset = struct.unpack_from("<I", raw, 0x3c)[0]
    if not 64 <= offset <= len(raw) - 26 or raw[offset:offset+4] != b"PE\0\0":
        raise ValueError("Missing PE header")
    machine = struct.unpack_from("<H", raw, offset+4)[0]
    if machine not in (0xAA64, 0xA641, 0xA64E):
        raise ValueError(f"Unexpected provider machine: {machine:#x}")
    if struct.unpack_from("<H", raw, offset+24)[0] != 0x20b:
        raise ValueError("Provider is not PE32+")
    return f"0x{machine:04X}"


def fingerprint(raw):
    return {"bytes": len(raw), "sha256": hashlib.sha256(raw).hexdigest()}


def manifest(out):
    providers = {}
    for name in MODULES:
        raw = bounded(out / name)
        machine = pe_machine(raw)
        ordinary, delayed = pe_imports(raw)
        if not ordinary:
            raise ValueError(f"{name} has no ordinary imports")
        imports = {i.lower() for i in ordinary + delayed}
        providers[name] = dict(fingerprint(raw), machine=machine,
            ordinary_imports=ordinary, delay_imports=delayed,
            candidate_batch_names=sorted(imports.intersection(MODULES)),
            external_unverified=sorted(imports.difference(MODULES)))
    if "wined3d.dll" not in {x.lower() for x in providers["ddraw.dll"]["ordinary_imports"]}:
        raise ValueError("DirectDraw ordinary WineD3D edge not demonstrated")
    native = bounded(out / "opengl32.so")
    if native[:6] != b"\x7fELF\x02\x01" or struct.unpack_from("<HH", native, 16) != (3, 183):
        raise ValueError("Expected little-endian AArch64 ELF shared object")
    needed = re.findall(r"\(NEEDED\).*?\[([^\]]+)\]", (out / "opengl32-elf.txt").read_text())
    return {"source_commit": PIN, "scope": "compile/import inventory only",
            "providers": providers,
            "native_companion": dict(fingerprint(native), name="opengl32.so",
                machine="AArch64", needed=sorted(set(needed))),
            "full_pe_closure_verified": False, "native_closure_verified": False,
            "runtime_verified": False, "gpu_verified": False, "apk_built": False}


if __name__ == "__main__":
    output = pathlib.Path(sys.argv[1])
    result = manifest(output)
    (output / "directdraw-inventory.json").write_text(json.dumps(result, indent=2) + "\n")
    print(json.dumps(result, indent=2))
