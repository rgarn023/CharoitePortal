"""Stage the exact v57 touch probe only beside verified v54 assets."""
import json
from pathlib import Path
import sys
from zipfile import ZipFile

import stage_wine29_v49_apk as v49
import stage_wine29_v54_apk as v54

ARCHIVE_SHA = "13db07deb417111f8a7f2d02b9b362edeb9d1da9ab5a9d808d05ca967ca15891"
FIXTURE = "x64-ddraw-touch-v57.exe"
FIXTURE_SHA = "c6a99d6b361009230ce760a60f68ce769510e984d9ea8ec1a14726a494c574c4"
REPORT_SHA = "5687a68a826039530ce06f9a0e5dfd41de0a9b99ae874601147cd239e4c861f1"


def prepare(archive, assets):
    dest = assets / "wine29-v57-directdraw"
    if assets.is_symlink() or not assets.is_dir() or dest.exists() or dest.is_symlink():
        raise ValueError("Unsafe assets or existing v57 destination")
    if (archive.is_symlink() or not archive.is_file() or archive.stat().st_size != 28914
            or v49.sha(archive.read_bytes()) != ARCHIVE_SHA):
        raise ValueError("Wrong v57 artifact")
    with ZipFile(archive) as z:
        payload = {name: z.read(name) for name in z.namelist()}
    if {n: v49.sha(data) for n, data in payload.items()} != {FIXTURE: FIXTURE_SHA, "symbols.json": REPORT_SHA}:
        raise ValueError("Unexpected v57 artifact contents")
    report = json.loads(payload["symbols.json"])
    if (report["ordinary_unresolved"] or report["gdi_drawing_imports"]
            or report["dynamic_fixture_entry"]["reason"] or len(report["delay_unresolved"]) != 21
            or report["patched_zip_sha256"] != v54.ARCHIVE_SHA
            or report["fixture"] != {"name": FIXTURE, "bytes": 72704, "sha256": FIXTURE_SHA}):
        raise ValueError("Unexpected touch audit")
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
    print("WINE29_V57_PRESENTATION_STAGE=PASS")


if __name__ == "__main__":
    prepare(*(Path(arg) for arg in sys.argv[1:]))
