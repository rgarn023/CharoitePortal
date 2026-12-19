"""Stage exact audited v52 fixture only, preserving v49 provider APK assets."""
import json
from pathlib import Path
import stat
import sys
from zipfile import ZipFile
import stage_wine29_v49_apk as v49

ARCHIVE_SHA = "dccc202aeb90d0a29398349c88e2dbe37de1cdda0ac9c5acc842d3195aa7032b"
FIXTURE = "x64-ddraw-palette-v52.exe"
FIXTURE_SHA = "085d10ed00508a78e5730b35045a862c52e7b527426cd218da2c3dd5d9813acf"
FIXTURE_SIZE = 68608
EXPECTED = {
    "fixture_zip_sha256": "c032a7101db7a3caa238bcb100f4fd59d462fc510495c8f9744bc5a863503952",
    "provider_zip_sha256": "815ddb87ea23058b4a90d05b75e703ac7d7e759c80c1f24f6a4c1e9ea777dc75",
    "host_zip_sha256": "5d0061aaf02564627bf388f683bf5233c22b073d4a5a61da8bb620f6551230ec",
    "api_set_schema_sha256": "8c89e69e9725f13a8956ae52b05e993063a5aaf3369d954ca21e5d8670f37b9b",
    "api_set_contract_count": 511, "ordinary_symbol_references": 3323,
    "ordinary_forwarded_references": 90, "ordinary_unresolved": [],
    "gdi_drawing_imports": [], "native_provider_changed": False, "runtime_verified": False,
    "android_presentation_verified": False, "gpu_verified": False,
}

def prepare(archive, assets):
    if archive.is_symlink() or not archive.is_file() or not 0 < archive.stat().st_size < 1024*1024:
        raise ValueError("Invalid v52 audit archive")
    if v49.sha(archive.read_bytes()) != ARCHIVE_SHA:
        raise ValueError("V52 archive checksum mismatch")
    old = assets / "wine29-v49-directdraw"
    dest = assets / "wine29-v52-directdraw"
    if assets.is_symlink() or old.is_symlink() or not old.is_dir() or dest.exists() or dest.is_symlink():
        raise ValueError("Refuse missing v49 or existing v52 asset slot")
    for name, (size, digest) in v49.FILES.items():
        p = old / name
        if p.is_symlink() or not p.is_file() or p.stat().st_size != size or v49.sha(p.read_bytes()) != digest:
            raise ValueError("Existing v49 APK provider/fixture mismatch: " + name)
    with ZipFile(archive) as z:
        infos = z.infolist()
        limits = {FIXTURE: FIXTURE_SIZE, "symbols.json": 128*1024}
        if len(infos) != 2 or set(i.filename for i in infos) != limits.keys():
            raise ValueError("Unexpected v52 audit layout")
        for i in infos:
            if i.is_dir() or stat.S_ISLNK(i.external_attr >> 16) or not 0 < i.file_size <= limits[i.filename]:
                raise ValueError("Invalid v52 audit member")
        report_raw = z.read("symbols.json")
        report = json.loads(report_raw)
        raw = z.read(FIXTURE)
        if any(report.get(k) != v for k,v in EXPECTED.items()) or report.get("fixture") != {
                "name": FIXTURE, "sha256": FIXTURE_SHA, "bytes": FIXTURE_SIZE}:
            raise ValueError("V52 audit mismatch")
        if len(report.get("delay_unresolved", [])) != 21 or report.get("dynamic_fixture_entry", {}).get("reason", True):
            raise ValueError("V52 dynamic/delay evidence mismatch")
        if len(raw) != FIXTURE_SIZE or v49.sha(raw) != FIXTURE_SHA:
            raise ValueError("V52 fixture digest mismatch")
    dest.mkdir(exist_ok=False)
    for name, data in {FIXTURE: raw, "symbols.json": report_raw}.items():
        with (dest / name).open("xb") as out:
            out.write(data)
    print("WINE29_V52_AUDITED_FIXTURE_STAGE=PASS")

if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("Usage: stage_wine29_v52_apk.py AUDITED_ZIP APK_ASSETS")
    prepare(Path(sys.argv[1]), Path(sys.argv[2]))
