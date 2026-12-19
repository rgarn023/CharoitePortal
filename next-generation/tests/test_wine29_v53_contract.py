"""V53 independent primary/Android evidence and pinned package contracts."""
import json
import os
import subprocess
import textwrap
import pathlib
import sys
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

ROOT = pathlib.Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "next-generation"))
import stage_wine29_v53_apk as stage
import stage_wine29_v49_apk as v49

PROBE = (ROOT / "next-generation/CharoiteWine29V28FocusedInfProbe.java").read_text()
HOST = (ROOT / "next-generation/WineActivity.java").read_text()
FIXTURE = (ROOT / "next-generation/charoite-wine/fixtures/x64-ddraw-conversion-v53.c").read_text()
PREPARE = (ROOT / "next-generation/prepare_next.py").read_text()
WORKFLOW = (ROOT / ".github/workflows/charoite-next.yml").read_text()

class V53Contract(unittest.TestCase):
    def test_scratch_and_consent(self):
        self.assertIn("charoite-next-wine29-directdraw-v53", PROBE)
        self.assertIn("if (conversion) scratchName = V53_SCRATCH;", PROBE)
        self.assertIn("if (!newScratch.mkdir())", PROBE)
        section = PROBE.split("private static void stageDirectDrawV53",1)[1].split("private static void stageX64Emulator",1)[0]
        self.assertIn("V53_SCRATCH", section)
        self.assertIn("readDirectDrawV49(context, i)", section)
        self.assertNotIn("V49_SCRATCH", section)
        self.assertIn(stage.FIXTURE_SHA, PROBE)
        self.assertIn("wine29-directdraw-v53-report.json", HOST)
        consent = HOST.split("public static void launchDirectDrawV53",1)[1].split("private static String directDrawV53Log",1)[0]
        self.assertLess(consent.index('setPositiveButton("Run once"'), consent.index("startActivity"))
        self.assertIn('if (directDrawV53Consumed(portal))', consent)
        self.assertIn("Run / copy DirectDraw v53 test", PREPARE)

    def test_offscreen_report_and_isolated_exit(self):
        report = HOST.split("public static void showDirectDrawV53",1)[1].split("private static final String V50_SCRATCH",1)[0]
        for gate in ['exit.getStatus() == 150','exit.getPid() != row.getInt("pid")',
                     'exit.getTimestamp() < row.getLong("timestamp")',
                     '"fixture".equals(phase) && normal150 && marker',
                     'No GPU, Android presentation or gameplay claim.']:
            self.assertIn(gate,report)
        self.assertNotIn('getBitmap',report)
        self.assertIn("if (directDrawV53) {",HOST)
        self.assertIn('directDrawV49 || directDrawV50 || directDrawV51 || directDrawV52 || !"com.charoitx"',HOST)
        self.assertIn('else if (directDrawV53) { /* Offscreen fixture: no presentation claim. */ }',HOST)
        self.assertIn('if (conversion && (!directDraw || primary || sprite || palette))',PROBE)
        self.assertIn('directdraw-v53-native.log',PROBE)
        self.assertIn('Verify packaged v53 DirectDraw asset bytes',WORKFLOW)
        self.assertIn('DDSCAPS_SYSTEMMEMORY',FIXTURE)
        self.assertNotIn('DDSCAPS_PRIMARYSURFACE',FIXTURE)

    def test_v53_stage_shell_preserves_prior_assets(self):
        step = WORKFLOW.split("      - name: Stage immutable audited v53 conversion fixture", 1)[1]
        script = textwrap.dedent(step.split("        run: |\n", 1)[1].split("\n      - name:", 1)[0])
        self.assertNotIn(r"\n", script)
        # Execute the exact CI shell with stubbed external fetch/stage commands;
        # neither the network nor Wine is used. Missing prior assets fail closed.
        stubs = """
gh() {
    test "$1" = api
    test "$2" = repos/test/repo/actions/artifacts/17287052236/zip
    printf audited
}
python3() {
    test "$1" = next-generation/stage_wine29_v53_apk.py
    test "$2" = "$RUNNER_TEMP/wine29-v53-audited.zip"
    test "$(cat "$2")" = audited
    test "$3" = upstream/app/src/main/assets
    mkdir -p "$3/wine29-v53-directdraw"
    printf staged > "$3/wine29-v53-directdraw/symbols.json"
}
"""
        with tempfile.TemporaryDirectory() as tmp:
            root = pathlib.Path(tmp)
            env = {**os.environ, "RUNNER_TEMP": str(root), "GITHUB_REPOSITORY": "test/repo"}
            assets = root / "upstream/app/src/main/assets"
            prior = [assets / p for p in ("wine29-v49-directdraw/manifest.json",
                     "wine29-v50-directdraw/symbols.json", "wine29-v51-directdraw/symbols.json", "wine29-v52-directdraw/symbols.json")]
            for path in prior:
                path.parent.mkdir(parents=True)
                path.write_text("preserved")
            def run():
                return subprocess.run(["bash", "-c", stubs + script], cwd=root, env=env,
                                      capture_output=True, text=True, timeout=10)
            for path in prior:
                path.unlink()
                self.assertNotEqual(run().returncode, 0)
                self.assertFalse((root / "wine29-v53-audited.zip").exists())
                path.write_text("preserved")
            result = run()
            self.assertEqual(result.returncode, 0, result.stderr)
            self.assertTrue((assets / "wine29-v53-directdraw/symbols.json").is_file())
            for path in prior:
                self.assertEqual(path.read_text(), "preserved")

    def test_packaging_tamper_and_no_overwrite(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = pathlib.Path(tmp)
            old = root / "wine29-v49-directdraw"
            old.mkdir()
            for n in v49.FILES:
                (old/n).write_bytes(n.encode())
            files = {n:(len(n.encode()),v49.sha(n.encode())) for n in v49.FILES}
            raw = b"v53 fixture"
            digest = v49.sha(raw)
            report = {**stage.EXPECTED, "fixture": {"name":stage.FIXTURE,"bytes":len(raw),"sha256":digest},
                      "delay_unresolved":[{}]*21,"dynamic_fixture_entry":{"reason":None}}
            archive = root/"input.zip"
            with ZipFile(archive,"w") as z:
                z.writestr(stage.FIXTURE,raw)
                z.writestr("symbols.json",json.dumps(report))
            with patch.object(v49,"FILES",files), patch.multiple(stage,ARCHIVE_SHA=v49.sha(archive.read_bytes()),FIXTURE_SHA=digest,FIXTURE_SIZE=len(raw)):
                provider = old/"ddraw.dll"
                provider.write_bytes(b"tampered")
                with self.assertRaises(ValueError): stage.prepare(archive,root)
                self.assertFalse((root/"wine29-v53-directdraw").exists())
                provider.write_bytes(b"ddraw.dll")
                stage.prepare(archive,root)
                self.assertEqual((root/"wine29-v53-directdraw"/stage.FIXTURE).read_bytes(),raw)
                with self.assertRaises(ValueError): stage.prepare(archive,root)
                for n in files:
                    self.assertEqual((old/n).read_bytes(),n.encode())

if __name__ == "__main__":
    unittest.main()
