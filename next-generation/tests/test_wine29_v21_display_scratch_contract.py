"""Isolated v45 x64 graphics one-shot: consumed v1-v47 remain immutable."""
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
        self.assertIn('"charoite-next-wine29-x64-window-v48"', selection)
        for version in range(1, 48):
            self.assertNotIn(f'"charoite-next-wine29-x64-window-v{version}"', selection)
        self.assertIn("if (!newScratch.mkdir())", PROBE)
        self.assertIn("One-shot scratch exists or cannot be created", PROBE)
        self.assertNotIn("clearApplicationUserData", PROBE)
        self.assertNotIn(".delete(", PROBE)

    def test_last_log_fallback_is_read_only_and_covers_history(self):
        self.assertIn("for (int version = 48; version >= 1; version--)", HOST)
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


    def test_real_windows_controls_and_keyboard(self):
        self.assertIn("-DCHAROITE_INPUT -DCHAROITE_FORM", WORKFLOW)
        for marker in ('L"EDIT"', 'L"BUTTON"', 'GetWindowTextW(field', 'BN_CLICKED',
                       'saw_digit && saw_release && button_up && correct_text()', 'ExitProcess(animation_ok ? 79 : 78)'):
            self.assertIn(marker, FIXTURE)
        for shortcut in ('PostMessage', 'SendInput', 'SetWindowText', 'BM_CLICK'):
            self.assertNotIn(shortcut, FIXTURE)
        for marker in ('wine_keyboard_event(hwnd, android.view.KeyEvent.ACTION_DOWN',
                       'wine_keyboard_event(hwnd, android.view.KeyEvent.ACTION_UP',
                       'KEYCODE_DEL', 'LengthFilter(2)', 'KEYCODE_0'):
            self.assertIn(marker, HOST)
        for code in range(53, 62):
            self.assertIn(f"case {code}:", HOST)

    def test_preserve_first_run_and_trace_real_character_delivery(self):
        launch = HOST.split("private static void launch(Activity portal, boolean window)", 1)[1]
        self.assertLess(launch.index("window-v48"), launch.index("record(portal,"))
        self.assertIn("window && state != null", HOST)
        self.assertIn("file.length() <= 96", HOST)
        self.assertIn("case WM_CHAR:", FIXTURE)
        self.assertIn("digits[length++] = (WCHAR)key", FIXTURE)
        self.assertIn("TranslateMessage(&msg)", FIXTURE)
        self.assertIn("mark('B')", FIXTURE)
        self.assertIn("WS_CHILD", HOST)

    def test_windows_selects_two_button_targets(self):
        self.assertEqual(1, FIXTURE.count("SetCapture("))
        self.assertIn("create_form(window, instance);\n#else\n    SetCapture(window);", FIXTURE)
        for marker in ("GetCapture() != NULL", "pressed_target == target",
                       "released_target == (HWND)lparam", "else if (first_ok && returned && !popup",
                       "LOWORD(wparam) == 103", "LOWORD(wparam) == 102"):
            self.assertIn(marker, FIXTURE)
        for status in range(62, 67):
            self.assertIn(f"case {status}:", HOST)

    def test_no_provisional_child_surface_or_late_native_detach(self):
        add = HOST.split("private void addWindow(", 1)[1].split("private void showFormKeyboard", 1)[0]
        self.assertIn("if (hwnd == desktopHwnd)\n            desktop.addView(view,", add)
        pos = HOST.split("public void windowPosChanged(", 1)[1].split("public void setParent", 1)[0]
        self.assertLess(pos.index("style & 0x40000000"), pos.index("desktop.addView(view, layout)"))
        destroy = HOST.split("public void destroyWindow(", 1)[1].split("public void windowPosChanged", 1)[0]
        self.assertLess(destroy.index("windows.remove(hwnd)"), destroy.index("desktop.removeView(view)"))
        detach = add.split("boolean onSurfaceTextureDestroyed", 1)[1]
        self.assertLess(detach.index("windows.get(hwnd) == view"), detach.index("wine_surface_changed(hwnd, null"))
        self.assertIn("surface.release();", detach)

    def test_clean_exit_after_child_and_parent_destruction(self):
        close = FIXTURE.split("static BOOL close_form(", 1)[1].split("void fixture_entry", 1)[0]
        for name in ("field", "first", "verify"):
            self.assertLess(close.index(f"DestroyWindow({name})"), close.index("DestroyWindow(parent)"))
        self.assertLess(close.index("DestroyWindow(parent)"), close.index("mark('W')"))
        self.assertIn("if (!close_form(window)) ExitProcess(67);", FIXTURE)
        self.assertIn("case 67:", HOST)
        self.assertIn("ApplicationExitInfo.REASON_EXIT_SELF", HOST)

    def test_popup_must_own_focus_and_receive_a_real_click(self):
        for check in ("GetWindow(popup, GW_OWNER) != parent", "GetFocus() == confirm",
                      "LOWORD(wparam) == 104", "target != confirm", "DestroyWindow(popup)",
                      "GetFocus() != next_button", "first_ok && returned && !popup"):
            self.assertIn(check, FIXTURE)
        for check in ("owner == inputWindow", "popupShown && popupReleased && popupClosed && ownerReleased",
                      "Popup blue frame VERIFIED", "hwnd == popupWindow"):
            self.assertIn(check, HOST)
        for code in range(68, 75):
            self.assertIn(f"case {code}:", HOST)

    def test_v45_interactive_variant_only(self):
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

    def test_v44_requires_new_provider_not_old_native_assets(self):
        self.assertIn("Wine29 v44 retire native HWND", WORKFLOW)
        self.assertIn("Wine29 v44 replace scaled surface", WORKFLOW)
        self.assertIn("Popup closed — tap 2 on original window", HOST)
        self.assertIn("popupShown && popupReleased && popupClosed && ownerReleased", HOST)

    def test_v45_two_complete_popup_cycles_and_final_owner_gate(self):
        for marker in ("#define REQUIRED_POPUP_CYCLES 2u", "popup_cycles < REQUIRED_POPUP_CYCLES",
                       "popup_cycles == REQUIRED_POPUP_CYCLES", "++popup_cycles;", "SetFocus(next_button)",
                       "GetFocus() != next_button", "ExitProcess(animation_ok ? 79 : 78)", "const DWORD timeout = 60000"):
            self.assertIn(marker, FIXTURE)
        self.assertIn("private static final int REQUIRED_POPUP_CYCLES = 2", HOST)
        self.assertIn("if (popupShown && popupReleased) {", HOST)
        self.assertIn("++completedPopupCycles;", HOST)
        self.assertIn("completedPopupCycles == REQUIRED_POPUP_CYCLES", HOST)
        self.assertIn("popupShown = popupReleased = popupClosed = ownerReleased = false", HOST)
        self.assertIn("windows.get(hwnd) != view || (popupWindow != 0", HOST)
        self.assertIn("timeout.postDelayed(stop, 95000)", HOST)
        self.assertIn("Popup closed — tap 1 again", HOST)
        self.assertIn("case 74:", HOST)

    def test_v46_isolated_exit_is_opt_in_and_signal_stays_failure(self):
        self.assertEqual(PROBE.count('env.put("CHAROITE_WINE29_ISOLATED_JNI_EXIT", "1")'), 1)
        self.assertIn('CHAROITE_WINE29_V46_ISOLATED_JNI_EXIT', WORKFLOW)
        self.assertIn('Isolated JNI exit boundary not recorded.', HOST)
        self.assertIn('ApplicationExitInfo.REASON_SIGNALED', HOST)
        self.assertIn('case 74:', HOST)
 
    def test_v47_same_hwnd_move_resize_new_region_requires_both_dc_and_android_frame(self):
        for marker in ("SetWindowPos(window, NULL, 64, 70, 720, 480",
                       "GetWindowRect(window, &moved)", "grown.right != 720",
                       "GetPixel(local, 700, 450) == resize_color",
                       "GetPixel(screen, patch.x, patch.y) == resize_color",
                       "GetPixel(local, 16, 16) == response_color",
                       "GetPixel(screen, teal.x, teal.y) == response_color",
                       "ExitProcess(animation_ok ? 79 : 78)"):
            self.assertIn(marker, FIXTURE)
        for marker in ("presentedTeal && hwnd == inputWindow && !presentedResize",
                       "view.getWidth() == 720 && view.getHeight() == 480",
                       "view.getLeft() == 64 && view.getTop() == 70",
                       "resizedFrame.getPixel(62, 60)", "resizedFrame.getPixel(2, 2)",
                       "Android resized frame VERIFIED", "case 77:"):
            self.assertIn(marker, HOST)

    def test_v48_animation_requires_live_ordered_pixels_and_cleared_slots(self):
        for marker in ("#define ANIMATION_FRAMES 6u", "animation_step = frame + 1",
                       "slot == frame ? sprite_color : response_color",
                       "GetPixel(local, sample.x, sample.y) == expected",
                       "GetPixel(screen, screen_sample.x, screen_sample.y) == expected",
                       "if (!match) stable = FALSE",
                       "GetTickCount() - stable_since >= 900",
                       "animation_ok = phase_ok", "ExitProcess(animation_ok ? 79 : 78)"):
            self.assertIn(marker, FIXTURE)
        for marker in ("presentedResize && hwnd == inputWindow && animationFrames < ANIMATION_FRAMES",
                       "slot == animationFrames ? frameColor(pixel, 224, 48, 112)",
                       "frameColor(pixel, 16, 192, 160)", "++animationFrames",
                       "Android continuous frame sequence VERIFIED: 6/6 in order.", "case 79:"):
            self.assertIn(marker, HOST)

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
        self.assertEqual(2, FIXTURE.count("if (GetCapture() == window) ReleaseCapture()"))
        self.assertNotIn("SetCapture(verify)", FIXTURE)
        self.assertIn("WM_CAPTURECHANGED", FIXTURE)
        self.assertIn("WM_CANCELMODE", FIXTURE)
        self.assertIn("pressed = FALSE;", FIXTURE)
        for code in range(46, 53):
            self.assertIn(f"ExitProcess({code})", FIXTURE)
            self.assertIn(f"case {code}:", HOST)


    def test_refresh_after_graphics_and_preserve_client_hit_test(self):
        self.assertLess(FIXTURE.index("ExitProcess(code)"), FIXTURE.index("ClipCursor(NULL)"))
        self.assertLess(FIXTURE.index("ClipCursor(NULL)"), FIXTURE.index("SetCapture(window)"))
        self.assertIn("have_bounds && PtInRect(&bounds, p)", FIXTURE)
        self.assertIn("DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2", FIXTURE)
        self.assertIn("file.length() != 80", HOST)
        self.assertIn("file.getCanonicalFile().equals(file.getAbsoluteFile())", HOST)
        self.assertIn("if (logVersion == 37 || logVersion == 38 || logVersion == 39 || logVersion == 40 || logVersion == 41 || logVersion == 42 || logVersion == 43 || logVersion == 44 || logVersion == 45 || logVersion == 46 || logVersion == 47 || logVersion == 48)", HOST)


    def test_teal_presentation_needs_live_window_and_real_texture(self):
        pump = FIXTURE.split("if (result == response_color && visible == response_color", 1)[1].split("ExitProcess(43)", 1)[0]
        self.assertIn("GetTickCount() - started < 2200", pump)
        self.assertIn("DispatchMessageW(&msg)", pump)
        self.assertIn("MsgWaitForMultipleObjectsEx", pump)
        self.assertNotIn("Sleep(1200)", pump)
        self.assertIn("releaseCount >= 5", HOST)
        self.assertIn("view.postDelayed(() -> samplePostedFrame(view, hwnd), delay)", HOST)
        self.assertIn("windows.get(hwnd) != view || !view.isShown()", HOST)
        self.assertIn("inputReleased && hwnd == inputWindow", HOST)
        self.assertIn("prefix/drive_c/charoite-input.coords", HOST)


if __name__ == "__main__":
    unittest.main()
