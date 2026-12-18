import json
import pathlib
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

import sys
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1]))
import stage_directdraw_v49 as stage


def report():
    return {"ordinary_symbol_references": 3323, "ordinary_api_set_references": 29,
            "ordinary_forwarded_references": 90, "api_set_contract_count": 511,
            "api_set_host_source": "8c89e69e9725f13a8956ae52b05e993063a5aaf3369d954ca21e5d8670f37b9b",
            "ordinary_unresolved": [],
            "dynamic_fixture_entry": {"chain": [["ddraw.dll", "DirectDrawCreateEx"]], "reason": None},
            "delay_unresolved": [{"owner": "gdi32.dll", "module": "winspool.drv"}]*12
                                + [{"owner": "opengl32.dll", "module": "glu32.dll"}]*9,
            "native_api35_symbols": {"ndk_api": 35, "unresolved_strong_symbols": [],
                 "unlisted_needed": [], "soname_missing_or_mismatch": [], "candidate_soname": ["opengl32.so"],
                 "needed": ["ntdll.so", "win32u.so", "libc.so", "libdl.so"],
                 "strong_references": {str(x): ["libc.so"] for x in range(38)}},
            "runtime_verified": False, "gpu_verified": False, "apk_built": False,
            "root_machine_metadata": {**{n: {"machine": "0xAA64", "chpe_metadata_pointer_nonzero": True}
                                 for n in ("ddraw.dll", "wined3d.dll", "opengl32.dll")},
                                 stage.FIXTURE: {"machine": "0x8664"}}}


class StageTests(unittest.TestCase):
    def test_report_fail_closed(self):
        stage.verify_report(report())
        for field, bad in [("ordinary_unresolved", [{"reason": "gap"}]), ("runtime_verified", True),
                           ("api_set_contract_count", 0)]:
            altered = report()
            altered[field] = bad
            with self.assertRaises(ValueError):
                stage.verify_report(altered)

    def test_archive_stage_and_never_overwrite(self):
        with tempfile.TemporaryDirectory() as temp:
            root = pathlib.Path(temp)
            inputs = [root / (n + ".zip") for n in ("provider", "fixture", "audit")]
            payload = {n: n.encode() for n in stage.PROVIDERS}
            for p, values in zip(inputs, [payload, {stage.FIXTURE: b"fixture" * 10000}, {"symbols.json": json.dumps(report()).encode()}]):
                with ZipFile(p, "w") as z:
                    for name, raw in values.items(): z.writestr(name, raw)
            out = root / "wine29-v49-directdraw-assets"
            with patch.multiple(stage, PROVIDER_ZIP=stage.sha(inputs[0].read_bytes()),
                FIXTURE_ZIP=stage.sha(inputs[1].read_bytes()), AUDIT_ZIP=stage.sha(inputs[2].read_bytes()),
                PROVIDERS={n: stage.sha(raw) for n, raw in payload.items()}):
                m = stage.stage(*inputs, out, root)
                self.assertEqual(m["expected_exit_status"], 88)
                self.assertFalse(m["runtime_verified"])
                self.assertEqual(set(m["files"]), set(payload) | {stage.FIXTURE})
                with self.assertRaises(ValueError):
                    stage.stage(*inputs, out, root)
            self.assertEqual((out / stage.FIXTURE).read_bytes(), b"fixture" * 10000)

    def test_destination_rejects_wrong_name_and_symlink(self):
        with tempfile.TemporaryDirectory() as temp:
            root = pathlib.Path(temp)
            with self.assertRaises(ValueError):
                stage.validate_destination(root / "v48", root)
            bad = root / "wine29-v49-directdraw-assets"
            bad.symlink_to(root / "not-created")
            with self.assertRaises(ValueError):
                stage.validate_destination(bad, root)


if __name__ == "__main__":
    unittest.main()
