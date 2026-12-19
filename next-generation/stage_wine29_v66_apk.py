"""Stage the exact v66 Crystal Drift Endurance probe only beside verified v54 assets."""
import json
from pathlib import Path
import sys
from zipfile import ZipFile

import stage_wine29_v49_apk as v49
import stage_wine29_v54_apk as v54

ARCHIVE_SHA = "5ba1321fd3fc175c9e789850dd8ef9a970a26a321d4d801579cccea16727dbf2"
FIXTURE = "x64-ddraw-drift-v66.exe"
FIXTURE_SHA = "1fdd52bdc3b25f9658035b3ec7ae5c7a0e83295d538d6fe1e2fbca889a4a41a8"
REPORT_SHA = "3cbe7fe8d59a9e3b4164063af8b3782de625e702ee35c7aa933c4c28eda765cc"


def prepare(archive, assets):
    dest = assets / "wine29-v66-directdraw"
    if assets.is_symlink() or not assets.is_dir() or dest.exists() or dest.is_symlink():
        raise ValueError("Unsafe assets or existing v66 destination")
    if (archive.is_symlink() or not archive.is_file() or archive.stat().st_size != 31821
            or v49.sha(archive.read_bytes()) != ARCHIVE_SHA):
        raise ValueError("Wrong v66 artifact")
    with ZipFile(archive) as z:
        payload = {name: z.read(name) for name in z.namelist()}
    if {n: v49.sha(data) for n, data in payload.items()} != {FIXTURE: FIXTURE_SHA, "symbols.json": REPORT_SHA}:
        raise ValueError("Unexpected v66 artifact contents")
    report = json.loads(payload["symbols.json"])
    if (report["ordinary_unresolved"] or report["gdi_drawing_imports"]
            or report["dynamic_fixture_entry"]["reason"] or len(report["delay_unresolved"]) != 21
            or report["patched_zip_sha256"] != v54.ARCHIVE_SHA
            or report["fixture"] != {"name": FIXTURE, "bytes": 77312, "sha256": FIXTURE_SHA}):
        raise ValueError("Unexpected Crystal Drift Endurance audit")
    for name, digest in report["providers"].items():
        slot = 54 if name == "ddraw.dll" else 49
        path = assets / f"wine29-v{slot}-directdraw" / name
        if (path.parent.is_symlink() or path.is_symlink() or not path.is_file()
                or path.stat().st_size > 32 * 1024 * 1024 or v49.sha(path.read_bytes()) != digest):
            raise ValueError("Provider mismatch: " + name)
    dest.mkdir()
    for name, data in payload.items():
        with (dest / name).open("xb") as out:
            out.write(data)
    print("WINE29_V66_PRESENTATION_STAGE=PASS")


if __name__ == "__main__":
    prepare(*(Path(arg) for arg in sys.argv[1:]))
