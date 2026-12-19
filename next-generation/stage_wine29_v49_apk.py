"""Install the verified inert v49 cohort into a fresh experimental APK assets slot."""
import hashlib
import json
from pathlib import Path
import stat
import sys
from zipfile import ZipFile

ARCHIVE_SHA = "8309b10176dfa51b39ecd44a02b5e0d676d6e976c43c62445ac6d1fe82f69cec"
FILES = {
    "ddraw.dll": (1098752, "9ca2036a900a210b8306b26ab6164010e370440da435f1a591d93e3542d08c02"),
    "wined3d.dll": (5715456, "0ed81d579c63a25f9b12d5e707106325e53a8eb3989f5f0323eb4cd9c5ee3648"),
    "opengl32.dll": (2042880, "32061d8c60af333cb0933954862ed3022ecb513708ff4ffef7b427faddea9bee"),
    "opengl32.so": (1752848, "76d7ebec116b91d179ea208f8da92a7cb252d328d5e592b728fc7e4a5666ccf3"),
    "x64-ddraw-offscreen.exe": (67584, "88ca23074b194cdc46bd9c30afb924b7190e13260fed6bd7f90eee6231f02e2c"),
}
EXPECTED = {"schema_version": 1, "test_version": 49, "package": "com.charoitx",
            "required_renderer": "no3d", "expected_exit_status": 88,
            "required_exit_marker": "CHAROITE_WINE29_V46_ISOLATED_JNI_EXIT",
            "owner_consent_required": True, "fresh_prefix_required": True,
            "device_tested": False, "runtime_verified": False, "gpu_verified": False,
            "apk_built": False, "ordinary_symbol_references": 3323, "ordinary_unresolved": 0,
            "unresolved_delay_references": 21, "native_strong_symbols": 38,
            "static_audit_report_sha256": "15c27a74a7bf5158ef68e9c81cdadec0677cf7f22993919b566394cc95d8f18f"}


def sha(raw):
    return hashlib.sha256(raw).hexdigest()


def prepare(archive, assets):
    if not archive.is_file() or archive.is_symlink() or not 0 < archive.stat().st_size < 32*1024*1024:
        raise ValueError("Invalid v49 archive")
    if sha(archive.read_bytes()) != ARCHIVE_SHA:
        raise ValueError("V49 archive digest changed")
    if assets.is_symlink() or not assets.is_dir() or not (assets / "wine29-java-host/SHA256SUMS").is_file():
        raise ValueError("Existing verified display host prerequisite absent")
    dest = assets / "wine29-v49-directdraw"
    if dest.exists() or dest.is_symlink():
        raise ValueError("Refuse existing v49 asset slot")
    with ZipFile(archive) as src:
        names = src.namelist()
        if len(names) != len(FILES)+1 or set(names) != set(FILES) | {"manifest.json"}:
            raise ValueError("Unexpected v49 artifact layout")
        for info in src.infolist():
            if info.is_dir() or stat.S_ISLNK(info.external_attr >> 16):
                raise ValueError("Unexpected linked file")
            if info.file_size > (8192 if info.filename == "manifest.json" else FILES[info.filename][0]):
                raise ValueError("Unexpected member length")
        manifest_raw = src.read("manifest.json")
        manifest = json.loads(manifest_raw)
        if any(manifest.get(k) != v for k,v in EXPECTED.items()) or manifest.get("files") != {
                name: {"bytes": size, "sha256": digest} for name, (size, digest) in FILES.items()}:
            raise ValueError("V49 manifest gate mismatch")
        data = {n: src.read(n) for n in FILES}
        for n, (size, digest) in FILES.items():
            if len(data[n]) != size or sha(data[n]) != digest:
                raise ValueError("V49 binary hash/size mismatch: " + n)
    dest.mkdir(exist_ok=False)
    for n, raw in {**data, "manifest.json": manifest_raw}.items():
        with (dest / n).open("xb") as out:
            out.write(raw)
    print("WINE29_V49_INERT_ASSET_STAGE=PASS")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("Usage: stage_wine29_v49_apk.py ZIP APK_ASSETS")
    prepare(Path(sys.argv[1]), Path(sys.argv[2]))
