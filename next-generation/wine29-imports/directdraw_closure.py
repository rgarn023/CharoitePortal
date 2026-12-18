"""Compare exact CI artifacts with the preserved Wine29 baseline, without execution."""
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys
import tempfile
from zipfile import ZipFile

import directdraw_inventory as inv
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import stage_wine29_sealed012 as sealed

PROVIDER_ZIP = "815ddb87ea23058b4a90d05b75e703ac7d7e759c80c1f24f6a4c1e9ea777dc75"
HOST_ZIP = "5d0061aaf02564627bf388f683bf5233c22b073d4a5a61da8bb620f6551230ec"
CANDIDATES = {
    "ddraw.dll": "9ca2036a900a210b8306b26ab6164010e370440da435f1a591d93e3542d08c02",
    "wined3d.dll": "0ed81d579c63a25f9b12d5e707106325e53a8eb3989f5f0323eb4cd9c5ee3648",
    "opengl32.dll": "32061d8c60af333cb0933954862ed3022ecb513708ff4ffef7b427faddea9bee",
    "opengl32.so": "76d7ebec116b91d179ea208f8da92a7cb252d328d5e592b728fc7e4a5666ccf3",
}


def digest(raw):
    return hashlib.sha256(raw).hexdigest()


def checked_zip(path, expected):
    if path.is_symlink() or not path.is_file() or not 0 < path.stat().st_size < 128*1024*1024:
        raise ValueError("Invalid input archive")
    if digest(path.read_bytes()) != expected:
        raise ValueError("Pinned artifact hash mismatch")
    return ZipFile(path)


def member(archive, name):
    entries = [x for x in archive.infolist() if x.filename == name]
    if len(entries) != 1 or not 0 < entries[0].file_size < 128*1024*1024:
        raise ValueError("Invalid artifact member: " + name)
    return archive.read(entries[0])


def import_gaps(images):
    ordinary, delayed = {}, {}
    for name, raw in sorted(images.items()):
        for deps, out in zip(inv.pe_imports(raw), (ordinary, delayed)):
            for dep in sorted(set(deps) - images.keys()):
                out.setdefault(dep, []).append(name)
    return ordinary, delayed


def elf_symbols(lines):
    """Collect strong undefined names and externally visible definitions."""
    undefined, defined = set(), set()
    for line in lines.splitlines():
        fields = line.split()
        if len(fields) < 8 or not re.fullmatch(r"\d+:", fields[0]):
            continue
        bind, visibility, section, name = fields[4:8]
        if not name:
            continue
        # Preserve ELF symbol-version identity; default definitions satisfy
        # unversioned consumers as well as that exact version.
        if section == "UND" and bind == "GLOBAL":
            undefined.add(name)
        elif section != "UND" and bind in {"GLOBAL", "WEAK"} and visibility in {"DEFAULT", "PROTECTED"}:
            defined.add(name.replace("@@", "@"))
            if "@@" in name:
                defined.add(name.split("@@", 1)[0])
    return undefined, defined


def inspect(provider_path, host_path, sealed_path):
    _, payload = sealed.validate_archive(sealed_path)
    images = {p.rsplit("/", 1)[-1]: raw for p, raw in payload.items()
              if p.startswith("data/pe/arm64ec/")}
    if len(images) != 34 or set(images) & CANDIDATES.keys():
        raise ValueError("Unexpected sealed baseline")
    before, old_delay = import_gaps(images)
    if before:
        raise ValueError("Previously sealed ordinary PE closure changed")
    with checked_zip(provider_path, PROVIDER_ZIP) as provider, checked_zip(host_path, HOST_ZIP) as host:
        binary = {name: member(provider, name) for name in CANDIDATES}
        if any(digest(raw) != CANDIDATES[name] for name, raw in binary.items()):
            raise ValueError("Candidate SHA mismatch")
        for name in inv.MODULES:
            inv.pe_machine(binary[name])
            images[name] = binary[name]
        # Overlay the actual Java-host PE versions; inspect the changed import graph.
        for name in ("ntdll.dll", "win32u.dll"):
            raw = member(host, name)
            inv.pe_machine(raw)
            images[name] = raw
        ordinary, delayed = import_gaps(images)
        if ordinary:
            raise ValueError("Ordinary PE imports missing: " + json.dumps(ordinary))
        with tempfile.TemporaryDirectory(prefix="charoite-ddraw-audit-") as tmp:
            folder = Path(tmp)
            natives = {"opengl32.so": binary["opengl32.so"],
                       **{name: member(host, name) for name in ("ntdll.so", "win32u.so")}}
            symbols = {}
            for name, raw in natives.items():
                if raw[:6] != b"\x7fELF\x02\x01" or raw[16:20] != b"\x03\x00\xb7\x00":
                    raise ValueError("Unexpected native ELF header: " + name)
                path = folder / name
                path.write_bytes(raw)
                symbols[name] = elf_symbols(subprocess.check_output(
                    ["readelf", "--dyn-syms", "--wide", str(path)], text=True))
            undefined = symbols["opengl32.so"][0]
            exports = symbols["ntdll.so"][1] | symbols["win32u.so"][1]
            supplied = sorted(undefined & exports)
            remaining = sorted(undefined - exports)
            if not supplied:
                raise ValueError("No Wine-host native symbol matches")
    return {"source_only": True, "baseline_provider_count": 34,
            "candidate_provider_count": 37, "ordinary_missing": ordinary,
            "delay_missing": delayed, "baseline_delay_missing": old_delay,
            "native_symbols_matched_to_wine_host": supplied,
            "native_symbols_remaining_for_android_or_other_providers": remaining,
            "full_pe_symbol_closure_verified": False, "native_loader_verified": False,
            "runtime_verified": False, "gpu_verified": False, "apk_built": False}


if __name__ == "__main__":
    if len(sys.argv) != 5:
        raise SystemExit("Usage: directdraw_closure.py PROVIDER_ZIP HOST_ZIP SEALED_TAR FRESH_JSON")
    output = Path(sys.argv[4])
    result = inspect(*(Path(p) for p in sys.argv[1:4]))
    with output.open("x") as out:
        json.dump(result, out, indent=2, sort_keys=True)
        out.write("\n")
    print(json.dumps(result, indent=2, sort_keys=True))
