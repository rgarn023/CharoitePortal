"""Stage the exact v63 keys probe only beside verified v54 assets."""
import json
from pathlib import Path
import sys
from zipfile import ZipFile

import stage_wine29_v49_apk as v49
import stage_wine29_v54_apk as v54

ARCHIVE_SHA = "b2e6b4ffaed4c5f27b108de61469a43ca6116a4501be26e1f27d4efa4780a5d9"
FIXTURE = "x64-ddraw-keys-v63.exe"
FIXTURE_SHA = "118638e92da98c4355fc4d5ce7b2b6e448a371633a8f0b87f915c05509374ab3"
REPORT_SHA = "a961eee9c7392d544ca8667820f6c52bad48e28d0d39c5a5f502994189c38a68"


def prepare(archive, assets):
    dest = assets / "wine29-v63-directdraw"
    if assets.is_symlink() or not assets.is_dir() or dest.exists() or dest.is_symlink():
        raise ValueError("Unsafe assets or existing v63 destination")
    if (archive.is_symlink() or not archive.is_file() or archive.stat().st_size != 29264
            or v49.sha(archive.read_bytes()) != ARCHIVE_SHA):
        raise ValueError("Wrong v63 artifact")
    with ZipFile(archive) as z:
        payload = {name: z.read(name) for name in z.namelist()}
    if {n: v49.sha(data) for n, data in payload.items()} != {FIXTURE: FIXTURE_SHA, "symbols.json": REPORT_SHA}:
        raise ValueError("Unexpected v63 artifact contents")
    report = json.loads(payload["symbols.json"])
    if (report["ordinary_unresolved"] or report["gdi_drawing_imports"]
            or report["dynamic_fixture_entry"]["reason"] or len(report["delay_unresolved"]) != 21
            or report["patched_zip_sha256"] != v54.ARCHIVE_SHA
            or report["fixture"] != {"name": FIXTURE, "bytes": 73728, "sha256": FIXTURE_SHA}):
        raise ValueError("Unexpected keys audit")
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
    print("WINE29_V63_PRESENTATION_STAGE=PASS")


if __name__ == "__main__":
    prepare(*(Path(arg) for arg in sys.argv[1:]))
