"""Stage the exact v67 Crystal Drift Audio probe only beside verified v54 assets."""
import json
from pathlib import Path
import sys
from zipfile import ZipFile

import stage_wine29_v49_apk as v49
import stage_wine29_v54_apk as v54

ARCHIVE_SHA = "77c9fe62e3052968f5d2cbab7738004ae7c2d1ad109f6ed5e4ce8f9570b6c6dc"
FIXTURE = "x64-ddraw-drift-v67.exe"
FIXTURE_SHA = "af66376affcffb36df4aed2ff6eda59e3239468e7c01865f80539a4efea05c74"
REPORT_SHA = "4488146c808378caaa7869302b844e523ba0cbe26e9f6509f7b0f70d1efa325e"


def prepare(archive, assets):
    dest = assets / "wine29-v67-directdraw"
    if assets.is_symlink() or not assets.is_dir() or dest.exists() or dest.is_symlink():
        raise ValueError("Unsafe assets or existing v67 destination")
    if (archive.is_symlink() or not archive.is_file() or archive.stat().st_size != 33018
            or v49.sha(archive.read_bytes()) != ARCHIVE_SHA):
        raise ValueError("Wrong v67 artifact")
    with ZipFile(archive) as z:
        payload = {name: z.read(name) for name in z.namelist()}
    if {n: v49.sha(data) for n, data in payload.items()} != {FIXTURE: FIXTURE_SHA, "symbols.json": REPORT_SHA}:
        raise ValueError("Unexpected v67 artifact contents")
    report = json.loads(payload["symbols.json"])
    if (report["ordinary_unresolved"] or report["gdi_drawing_imports"]
            or report["dynamic_fixture_entry"]["reason"] or len(report["delay_unresolved"]) != 21
            or report["patched_zip_sha256"] != v54.ARCHIVE_SHA
            or report["fixture"] != {"name": FIXTURE, "bytes": 78848, "sha256": FIXTURE_SHA}):
        raise ValueError("Unexpected Crystal Drift Audio audit")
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
    print("WINE29_V67_PRESENTATION_STAGE=PASS")


if __name__ == "__main__":
    prepare(*(Path(arg) for arg in sys.argv[1:]))
