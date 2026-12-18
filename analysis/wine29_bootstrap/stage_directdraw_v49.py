#!/usr/bin/env python3
"""Prepare inert v49 assets in new CI scratch only; never load or execute Wine."""
import hashlib
import json
import os
from pathlib import Path
import stat
import sys
from zipfile import ZipFile

AUDIT_ZIP = "fbb1f1640fab8695cf15cff0431f13964e40c6400d14432c7eb165eb5a11acaf"
PROVIDER_ZIP = "815ddb87ea23058b4a90d05b75e703ac7d7e759c80c1f24f6a4c1e9ea777dc75"
FIXTURE_ZIP = "e7672a872134407ada70cdba5368bf79d1912428b232dd34173ee2432891e4b0"
PROVIDERS = {
    "ddraw.dll": "9ca2036a900a210b8306b26ab6164010e370440da435f1a591d93e3542d08c02",
    "wined3d.dll": "0ed81d579c63a25f9b12d5e707106325e53a8eb3989f5f0323eb4cd9c5ee3648",
    "opengl32.dll": "32061d8c60af333cb0933954862ed3022ecb513708ff4ffef7b427faddea9bee",
    "opengl32.so": "76d7ebec116b91d179ea208f8da92a7cb252d328d5e592b728fc7e4a5666ccf3",
}
FIXTURE = "x64-ddraw-offscreen.exe"
FIXTURE_MAX_BYTES = 512 * 1024
ARTIFACTS = {"providers": 17272884961, "fixture": 17273392741, "symbol_audit": 17275099134}


def sha(raw):
    return hashlib.sha256(raw).hexdigest()


def checked_zip(path, expected):
    if path.is_symlink() or not path.is_file() or not 0 < path.stat().st_size < 128*1024*1024:
        raise ValueError("Input archive invalid")
    if sha(path.read_bytes()) != expected:
        raise ValueError("Immutable input SHA mismatch")
    return ZipFile(path)


def member(archive, name, limit):
    rows = [x for x in archive.infolist() if x.filename == name]
    if len(rows) != 1 or not 0 < rows[0].file_size <= limit:
        raise ValueError("Missing, duplicate or oversized member: " + name)
    mode = rows[0].external_attr >> 16
    if stat.S_ISLNK(mode) or rows[0].is_dir():
        raise ValueError("Nonregular candidate member")
    return archive.read(rows[0])


def verify_report(report):
    native = report["native_api35_symbols"]
    if not (report["ordinary_symbol_references"] == 3323
            and report["ordinary_api_set_references"] == 29
            and report["ordinary_forwarded_references"] == 90
            and report["api_set_contract_count"] == 511
            and report["api_set_host_source"] == "8c89e69e9725f13a8956ae52b05e993063a5aaf3369d954ca21e5d8670f37b9b"
            and report["ordinary_unresolved"] == []
            and report["dynamic_fixture_entry"]["reason"] is None
            and report["dynamic_fixture_entry"]["chain"] == [["ddraw.dll", "DirectDrawCreateEx"]]
            and len(report["delay_unresolved"]) == 21
            and {x["owner"] for x in report["delay_unresolved"]} == {"gdi32.dll", "opengl32.dll"}
            and {x["module"] for x in report["delay_unresolved"]} == {"winspool.drv", "glu32.dll"}
            and native["ndk_api"] == 35
            and native["unresolved_strong_symbols"] == []
            and native["unlisted_needed"] == []
            and native["soname_missing_or_mismatch"] == []
            and native["candidate_soname"] == ["opengl32.so"]
            and set(native["needed"]) == {"ntdll.so", "win32u.so", "libc.so", "libdl.so"}
            and len(native["strong_references"]) == 38
            and all(native["strong_references"].values())
            and report["runtime_verified"] is False
            and report["gpu_verified"] is False and report["apk_built"] is False):
        raise ValueError("Static audit gate changed or incomplete")
    for name in ("ddraw.dll", "wined3d.dll", "opengl32.dll"):
        row = report["root_machine_metadata"][name]
        if row != {"machine": "0xAA64", "chpe_metadata_pointer_nonzero": True}:
            raise ValueError("Provider machine metadata changed")
    if report["root_machine_metadata"][FIXTURE]["machine"] != "0x8664":
        raise ValueError("Fixture is not AMD64")


def validate_destination(out, runner):
    if not runner.is_absolute() or not runner.is_dir() or runner.is_symlink():
        raise ValueError("CI runner scratch required")
    if not out.is_absolute() or out.name != "wine29-v49-directdraw-assets":
        raise ValueError("Expected new v49-only output directory")
    if out.parent.resolve() != runner.resolve() or out.parent.is_symlink() or out.exists() or out.is_symlink():
        raise ValueError("Refuse existing or non-runner destination")


def stage(provider_path, fixture_path, audit_path, out, runner):
    validate_destination(out, runner)
    with checked_zip(audit_path, AUDIT_ZIP) as audit:
        report_raw = member(audit, "symbols.json", 256*1024)
        verify_report(json.loads(report_raw))
    with checked_zip(provider_path, PROVIDER_ZIP) as provider:
        payload = {name: member(provider, name, 32*1024*1024) for name in PROVIDERS}
    if any(sha(raw) != PROVIDERS[name] for name, raw in payload.items()):
        raise ValueError("Provider binary hash changed")
    with checked_zip(fixture_path, FIXTURE_ZIP) as fixture:
        payload[FIXTURE] = member(fixture, FIXTURE, FIXTURE_MAX_BYTES)
    # All immutable inputs and report checked BEFORE writing any output.
    manifest = {"schema_version": 1, "test_version": 49, "package": "com.charoitx",
                "source_artifacts": ARTIFACTS,
                "source_archive_sha256": {"providers": PROVIDER_ZIP, "fixture": FIXTURE_ZIP, "symbol_audit": AUDIT_ZIP},
                "static_audit_report_sha256": sha(report_raw),
                "files": {n: {"bytes": len(raw), "sha256": sha(raw)} for n, raw in sorted(payload.items())},
                "required_renderer": "no3d", "expected_exit_status": 88,
                "required_exit_marker": "CHAROITE_WINE29_V46_ISOLATED_JNI_EXIT",
                "ordinary_symbol_references": 3323, "ordinary_unresolved": 0,
                "unresolved_delay_references": 21, "native_strong_symbols": 38,
                "owner_consent_required": True, "fresh_prefix_required": True,
                "device_tested": False, "runtime_verified": False, "gpu_verified": False,
                "apk_built": False}
    out.mkdir(exist_ok=False)
    for name, raw in sorted(payload.items()):
        with (out / name).open("xb") as stream:
            stream.write(raw)
    with (out / "manifest.json").open("x") as stream:
        json.dump(manifest, stream, sort_keys=True, indent=2)
        stream.write("\n")
    print(json.dumps(manifest, sort_keys=True, indent=2))
    return manifest


if __name__ == "__main__":
    if len(sys.argv) != 5 or os.environ.get("CI") != "true" or not os.environ.get("RUNNER_TEMP"):
        raise SystemExit("CI-only: stage_directdraw_v49.py PROVIDER_ZIP FIXTURE_ZIP AUDIT_ZIP NEW_OUTPUT")
    stage(*(Path(x) for x in sys.argv[1:]), Path(os.environ["RUNNER_TEMP"]))
