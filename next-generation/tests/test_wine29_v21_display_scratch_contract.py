"""Isolated v36 x64 graphics one-shot: consumed v1-v35 remain immutable."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
PROBE = (ROOT / "next-generation/CharoiteWine29V28FocusedInfProbe.java").read_text(encoding="utf-8")
HOST = (ROOT / "next-generation/WineActivity.java").read_text(encoding="utf-8")
FIXTURE = (ROOT / "next-generation/charoite-wine/fixtures/x64-window.c").read_text(encoding="utf-8")
WORKFLOW = (ROOT / ".github/workflows/charoite-next.yml").read_text(encoding="utf-8")


class V29DisplayScratch(unittest.TestCase):
    def test_no_consumed_directory_reused(self):
        selection = PROBE.split("String scratchName = prepareWindow ?", 1)[1].split(";", 1)[0]
        self.assertIn('"charoite-next-wine29-x64-window-v36"', selection)
        for version in range(1, 36):
            self.assertNotIn(f'"charoite-next-wine29-x64-window-v{version}"', selection)
        self.assertIn("if (!newScratch.mkdir())", PROBE)
        self.assertIn("One-shot scratch exists or cannot be created", PROBE)
        self.assertNotIn("clearApplicationUserData", PROBE)
        self.assertNotIn(".delete(", PROBE)

    def test_last_log_fallback_is_read_only_and_covers_history(self):
        self.assertIn("for (int version = 36; version >= 1; version--)", HOST)
        self.assertIn('"charoite-next-wine29-x64-window-v" + version + "/x64-window-native.log"', HOST)
        self.assertNotIn("for (int version = 26; version >= 1; version--)", HOST)

    def test_no_success_shortcuts_or_fake_android_pixels(self):
        self.assertIn("if (pixel != paint_color || client_pixel != paint_color || !IsWindowVisible(window))", FIXTURE)
        self.assertIn("ExitProcess(42)", FIXTURE)
        self.assertIn("ExitProcess(code)", FIXTURE)
        for pattern in ("ANativeWindow_lock", "androidSurfaceFill", "0x2003e", "GetPixel ="):
            self.assertNotIn(pattern, FIXTURE)
        self.assertIn("wine29-x64-window.zip", WORKFLOW)
        self.assertIn("x64-window.sha256", WORKFLOW)


    def test_v36_interactive_variant_only(self):
        self.assertIn("-DCHAROITE_INPUT", WORKFLOW)
        self.assertIn('root + "x64-input.sha256"', PROBE)
        self.assertIn('String executable = "x64-input.exe"', PROBE)
        self.assertIn('verifyX64Asset(executableManifest, executable, bytes)', PROBE)
        self.assertIn("hwnd != inputWindow", HOST)
        self.assertIn("target.getLeft() + (int) event.getX()", HOST)
        self.assertIn("target.getTop() + (int) event.getY()", HOST)
        self.assertIn("inputHeld = wine_motion_event", HOST)
        self.assertIn("inputReleased |= sent && up", HOST)
        self.assertIn("Android input response VERIFIED", HOST)

    def test_real_click_and_repaint_required(self):
        self.assertIn("WM_LBUTTONDOWN", FIXTURE)
        self.assertIn("WM_LBUTTONUP", FIXTURE)
        self.assertIn("if (pressed && inside) clicked = TRUE", FIXTURE)
        self.assertLess(FIXTURE.index("ExitProcess(code)"), FIXTURE.index("if (clicked)"))
        self.assertIn("result == response_color && visible == response_color", FIXTURE)
        self.assertIn("ExitProcess(clicked ? 45 : 44)", FIXTURE)
        self.assertIn("ExitProcess(43)", FIXTURE)
        for api in ("PostMessage", "SendInput", "mouse_event"):
            self.assertNotIn(api, FIXTURE)


    def test_empty_cursor_guard_and_report_version(self):
        self.assertIn("Wine29 v35 system pointer retained without bitmap", WORKFLOW)
        self.assertIn("recordedWindowVersion(displayResult)", HOST)
        self.assertIn("readWindowLog(portal, recordedVersion)", HOST)
        self.assertIn("version != requestedVersion", HOST)
        self.assertNotIn('displayResult.contains("Window test v', HOST)


    def test_bounded_capture_keeps_real_click_and_no_stale_press(self):
        self.assertLess(FIXTURE.index("ExitProcess(code)"), FIXTURE.index("SetCapture(window)"))
        self.assertIn("GetCapture() == window", FIXTURE)
        self.assertEqual(2, FIXTURE.count("ReleaseCapture()"))
        self.assertIn("WM_CAPTURECHANGED", FIXTURE)
        self.assertIn("WM_CANCELMODE", FIXTURE)
        self.assertIn("pressed = FALSE;", FIXTURE)
        for code in range(46, 53):
            self.assertIn(f"ExitProcess({code})", FIXTURE)
            self.assertIn(f"case {code}:", HOST)


if __name__ == "__main__":
    unittest.main()
