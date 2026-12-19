"""Stage the exact v55 presentation probe only beside verified v54 assets."""
import json
from pathlib import Path
import sys
from zipfile import ZipFile

import stage_wine29_v49_apk as v49
import stage_wine29_v54_apk as v54

ARCHIVE_SHA = "6cc2c726675fc604ef9390052e95638fdb7f61c9defb5fcef650149f59fc5338"
FIXTURE = "x64-ddraw-presentation-v55.exe"
FIXTURE_SHA = "2bb67d98bbba459b67836f840d4a047ea26a292f7b345541753df89089a01269"
REPORT_SHA = "8e6beb0f7733539e5633a2bfd448655d97cfafd3699d798c74731f35db5322ff"


def prepare(archive, assets):
    dest = assets / "wine29-v55-directdraw"
    if assets.is_symlink() or not assets.is_dir() or dest.exists() or dest.is_symlink():
        raise ValueError("Unsafe assets or existing v55 destination")
    if (archive.is_symlink() or not archive.is_file() or archive.stat().st_size != 28372
            or v49.sha(archive.read_bytes()) != ARCHIVE_SHA):
        raise ValueError("Wrong v55 artifact")
    with ZipFile(archive) as z:
        payload = {name: z.read(name) for name in z.namelist()}
    if {n: v49.sha(data) for n, data in payload.items()} != {FIXTURE: FIXTURE_SHA, "symbols.json": REPORT_SHA}:
        raise ValueError("Unexpected v55 artifact contents")
    report = json.loads(payload["symbols.json"])
    if (report["ordinary_unresolved"] or report["gdi_drawing_imports"]
            or report["dynamic_fixture_entry"]["reason"] or len(report["delay_unresolved"]) != 21
            or report["patched_zip_sha256"] != v54.ARCHIVE_SHA
            or report["fixture"] != {"name": FIXTURE, "bytes": 72192, "sha256": FIXTURE_SHA}):
        raise ValueError("Unexpected presentation audit")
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
    print("WINE29_V55_PRESENTATION_STAGE=PASS")


if __name__ == "__main__":
    prepare(*(Path(arg) for arg in sys.argv[1:]))
