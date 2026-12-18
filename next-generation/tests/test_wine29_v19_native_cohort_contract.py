"""Source-only current v44 native WineAndroid provider provenance and isolation tests."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
WORKFLOW = (ROOT / ".github/workflows/charoite-next.yml").read_text(encoding="utf-8")
PROBE = (ROOT / "next-generation/CharoiteWine29V28FocusedInfProbe.java").read_text(
    encoding="utf-8"
)
HOST = (ROOT / "next-generation/WineActivity.java").read_text(encoding="utf-8")

class NativeCohortV28(unittest.TestCase):
    def test_new_java_host_and_explorer_from_one_successful_provider(self):
        self.assertIn("actions/artifacts/17226474738/zip", WORKFLOW)
        self.assertIn("f0874153d8f4c4f97875e7f67e3e5ae82bdc015492ef02fdaa17090431ca492a", WORKFLOW)
        self.assertIn("actions/artifacts/17228775513/zip", WORKFLOW)
        self.assertIn("32bda379a3af9b2098c8f5591393b217d06728b01a191b129b3cc5d0ef548d72", WORKFLOW)
        self.assertIn('(cd "$assets" && sha256sum -c SHA256SUMS)', WORKFLOW)
        self.assertIn('(cd "$assets" && sha256sum -c explorer.sha256)', WORKFLOW)

    def test_native_driver_is_byte_identical_to_host_cohort(self):
        self.assertIn("actions/artifacts/17226769151/zip", WORKFLOW)
        self.assertIn("dc7169143b8f8e8664a36d7db90f52098ed95af3ae946038cee33f53a85d5056", WORKFLOW)
        self.assertIn("for file in win32u.dll win32u.so wineandroid.drv wineandroid.so; do", WORKFLOW)
        self.assertIn('unzip -p "$display" "$file" | cmp - "$assets/$file"', WORKFLOW)
        self.assertIn("WINE29_SCREEN_PIXEL_NATIVE_HOST_DISPLAY_COHORT=MATCH", WORKFLOW)
        self.assertIn('origin["id"] == 50299019112', WORKFLOW)
        self.assertIn('origin["head_sha"] == "f7046b3260f0a6c91b3155198b5e0426fee51a34"', WORKFLOW)
        self.assertIn("Wine29 v44 retire native HWND", WORKFLOW)
        self.assertIn("Wine29 v44 replace scaled surface", WORKFLOW)
        for stale in (
            "actions/artifacts/14778917103/zip",
            "actions/artifacts/14779061741/zip",
        ):
            self.assertNotIn(stale, WORKFLOW)

    def test_one_shot_only_new_private_v45_and_strict_wine_gate(self):
        self.assertIn('prepareWindow ? "charoite-next-wine29-x64-window-v45"', PROBE)
        self.assertIn("if (!newScratch.mkdir())", PROBE)
        self.assertIn("for (int version = 45; version >= 1; version--)", HOST)
        self.assertIn("actions/artifacts/16054477578/zip", WORKFLOW)
        self.assertIn('(cd "$assets" && sha256sum -c x64-window.sha256)', WORKFLOW)
        self.assertNotIn('adb install', WORKFLOW)

if __name__ == "__main__":
    unittest.main()
