"""Install only the audited replacement DLL and report. Preserve v49–53."""
import json
from pathlib import Path
import sys
from zipfile import ZipFile

import stage_wine29_v49_apk as v49
import stage_wine29_v53_apk as v53

ARCHIVE_SHA = "351c7ac073dc2993cc1287b526fef90f0ab2ec163b5b7f5cf2b8c528989d7cdf"
DLL_SHA = "22dd05b0807a3abd22b86db7bf455002e1917a075fb6f874a15da71efa1acfa6"
PATCH_SHA = "5a7475201174adb2513664f0db2b62fc716d4bc3320d771710e8afbbb905b56b"
REPORT_SHA = "217768954f7b44f04358d2e726553bcc82b35d288fad509814fbd3a8ed584f4a"


def prepare(archive, assets, patch):
    dest = assets / "wine29-v54-directdraw"
    if assets.is_symlink() or not assets.is_dir() or any(p.exists() or p.is_symlink() for p in (dest, patch)):
        raise ValueError("Refuse unsafe assets or existing v54 output")
    if (archive.is_symlink() or not archive.is_file() or archive.stat().st_size != 420672
            or v49.sha(archive.read_bytes()) != ARCHIVE_SHA):
        raise ValueError("Wrong v54 archive")
    with ZipFile(archive) as z:
        data = {name: z.read(name) for name in z.namelist()}
    pins = {"ddraw.dll": DLL_SHA, "symbols.json": REPORT_SHA,
            "v54-indexed-rgb.patch": PATCH_SHA, v53.FIXTURE: v53.FIXTURE_SHA}
    if {n: v49.sha(raw) for n, raw in data.items()} != pins:
        raise ValueError("Wrong v54 members")
    report = json.loads(data["symbols.json"])
    providers = {n: digest for n, (_, digest) in v49.FILES.items() if not n.endswith(".exe")}
    if report["providers"] != {**providers, "ddraw.dll": DLL_SHA} or report["ordinary_unresolved"]:
        raise ValueError("Wrong provider cohort")
    for version, files in [(49, v49.FILES), (53, {v53.FIXTURE: (v53.FIXTURE_SIZE, v53.FIXTURE_SHA)})]:
        for name, (size, digest) in files.items():
            path = assets / f"wine29-v{version}-directdraw" / name
            if (path.parent.is_symlink() or path.is_symlink() or not path.is_file()
                    or path.stat().st_size != size or v49.sha(path.read_bytes()) != digest):
                raise ValueError("Prior APK asset mismatch: " + name)
    dest.mkdir()
    for name in ("ddraw.dll", "symbols.json"):
        with (dest / name).open("xb") as out:
            out.write(data[name])
    with patch.open("xb") as out:
        out.write(data["v54-indexed-rgb.patch"])
    print("WINE29_V54_PROVIDER_STAGE=PASS")


if __name__ == "__main__":
    prepare(*(Path(arg) for arg in sys.argv[1:]))
