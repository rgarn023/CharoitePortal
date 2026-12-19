"""Stage exact audited v50 fixture only, preserving v49 provider APK assets."""
import json
from pathlib import Path
import stat
import sys
from zipfile import ZipFile
import stage_wine29_v49_apk as v49

ARCHIVE_SHA = "61f151e29240bb53df787a32bb5e13b04e72ec5b097f1ef026a1e015590770d3"
FIXTURE = "x64-ddraw-primary-v50.exe"
FIXTURE_SHA = "1fe4dff0c5ebf6e2ede282dad2c78b59e9aaa70a71e9354f7dc3f91afebc68cd"
FIXTURE_SIZE = 71680
EXPECTED = {
    "fixture_zip_sha256": "7487b58bd51364711f67fcefba72b997ec0520a92e95591805b95f69f00c6d90",
    "provider_zip_sha256": "815ddb87ea23058b4a90d05b75e703ac7d7e759c80c1f24f6a4c1e9ea777dc75",
    "host_zip_sha256": "5d0061aaf02564627bf388f683bf5233c22b073d4a5a61da8bb620f6551230ec",
    "api_set_schema_sha256": "8c89e69e9725f13a8956ae52b05e993063a5aaf3369d954ca21e5d8670f37b9b",
    "api_set_contract_count": 511, "ordinary_symbol_references": 3342,
    "ordinary_forwarded_references": 91, "ordinary_unresolved": [],
    "gdi_drawing_imports": [], "native_provider_changed": False, "runtime_verified": False,
    "android_presentation_verified": False, "gpu_verified": False,
}

def prepare(archive, assets):
    if archive.is_symlink() or not archive.is_file() or not 0 < archive.stat().st_size < 1024*1024:
        raise ValueError("Invalid v50 audit archive")
    if v49.sha(archive.read_bytes()) != ARCHIVE_SHA:
        raise ValueError("V50 archive checksum mismatch")
    old = assets / "wine29-v49-directdraw"
    dest = assets / "wine29-v50-directdraw"
    if assets.is_symlink() or old.is_symlink() or not old.is_dir() or dest.exists() or dest.is_symlink():
        raise ValueError("Refuse missing v49 or existing v50 asset slot")
    for name, (size, digest) in v49.FILES.items():
        p = old / name
        if p.is_symlink() or not p.is_file() or p.stat().st_size != size or v49.sha(p.read_bytes()) != digest:
            raise ValueError("Existing v49 APK provider/fixture mismatch: " + name)
    with ZipFile(archive) as z:
        infos = z.infolist()
        limits = {FIXTURE: FIXTURE_SIZE, "symbols.json": 128*1024}
        if len(infos) != 2 or set(i.filename for i in infos) != limits.keys():
            raise ValueError("Unexpected v50 audit layout")
        for i in infos:
            if i.is_dir() or stat.S_ISLNK(i.external_attr >> 16) or not 0 < i.file_size <= limits[i.filename]:
                raise ValueError("Invalid v50 audit member")
        report_raw = z.read("symbols.json")
        report = json.loads(report_raw)
        raw = z.read(FIXTURE)
        if any(report.get(k) != v for k,v in EXPECTED.items()) or report.get("fixture") != {
                "name": FIXTURE, "sha256": FIXTURE_SHA, "bytes": FIXTURE_SIZE}:
            raise ValueError("V50 audit mismatch")
        if len(report.get("delay_unresolved", [])) != 21 or report.get("dynamic_fixture_entry", {}).get("reason", True):
            raise ValueError("V50 dynamic/delay evidence mismatch")
        if len(raw) != FIXTURE_SIZE or v49.sha(raw) != FIXTURE_SHA:
            raise ValueError("V50 fixture digest mismatch")
    dest.mkdir(exist_ok=False)
    for name, data in {FIXTURE: raw, "symbols.json": report_raw}.items():
        with (dest / name).open("xb") as out:
            out.write(data)
    print("WINE29_V50_AUDITED_FIXTURE_STAGE=PASS")

if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("Usage: stage_wine29_v50_apk.py AUDITED_ZIP APK_ASSETS")
    prepare(Path(sys.argv[1]), Path(sys.argv[2]))
