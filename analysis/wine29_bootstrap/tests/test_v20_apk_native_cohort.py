"""Fail-closed signed experimental APK v28 native artifact provenance contract.

Static only: never runs Wine, changes phone storage, or installs an APK.
"""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[3]
WORKFLOW = ROOT / ".github/workflows/charoite-next.yml"


class V28NativeCohortContract(unittest.TestCase):
    def setUp(self):
        source = WORKFLOW.read_text(encoding="utf-8")
        start = source.index("      - name: Stage verified Wine29 Java host assets")
        end = source.index("      - name: Apply the allocated Android version", start)
        self.stage = source[start:end]

    def test_immutable_artifacts_share_exact_provider_source(self):
        for expected in (
            "actions/runs/50310244653/artifacts?per_page=100",
            "3be01173bd57ad4e0901342d8230776701a9e89b",
            'origin["id"] == 50310244653',
            'origin["head_sha"]',
            'assert not artifact["expired"]',
            "WINE29_SCREEN_PIXEL_PROVIDER_COHORT=SOURCE_MATCH",
            "17233426991",
            "17233247634",
            "17233750396",
            "5d0061aaf02564627bf388f683bf5233c22b073d4a5a61da8bb620f6551230ec",
            "11be9f4ab5c281c748b73e150b19419319eab89696bdfdb1f16ac13a737af46c",
            "61830b4e84b9893c7fccd766c1b3809fc2cf320daf5b24cc2129a67e66055a8a",
        ):
            with self.subTest(expected=expected):
                self.assertIn(expected, self.stage)

    def test_archive_and_native_binary_gates_remain_strict(self):
        # Keep all four provider hashes mandatory independently of V93.
        native, gui = self.stage.split("      - name: Build pinned Transmission Zero Win32App twice for V93")
        self.assertEqual(native.count("sha256sum -c -"), 4)
        gui = gui.split("      - name: Stage verified upstream SQLite shell for V92")[0]
        self.assertEqual(gui.count("sha256sum -c -"), 2)
        self.assertIn('actions/artifacts/17441051411/zip', gui)
        self.assertIn('a7946de545e83756b996542ff4008ffddc4e9ca6c6286e1cd08e1219e918a04e  $RUNNER_TEMP/ft93.zip" | sha256sum -c -', gui)
        self.assertIn('ac73c961f31c49756649e09895d60d5ef7cde5ba6e72097cf21d9fb2d96ad855  upstream/app/src/main/assets/wine29-v93/Win32App.exe', gui)
        self.assertIn('(cd "$dest" && sha256sum -c SHA256SUMS)', gui)
        self.assertIn("(cd \"$assets\" && sha256sum -c SHA256SUMS)", self.stage)
        self.assertIn("(cd \"$assets\" && sha256sum -c explorer.sha256)", self.stage)
        self.assertIn('unzip -p \"$display\" \"$file\" | cmp - \"$assets/$file\"', self.stage)
        self.assertIn("WINE29_SCREEN_PIXEL_NATIVE_HOST_DISPLAY_COHORT=MATCH", self.stage)
        self.assertLess(self.stage.index("WINE29_SCREEN_PIXEL_PROVIDER_COHORT=SOURCE_MATCH"),
                        self.stage.index('gh api \"repos/$GITHUB_REPOSITORY/actions/artifacts/17233426991/zip\"'))
        self.assertIn("Wine29 v44 retire native HWND", self.stage)
        self.assertIn("Wine29 v44 replace scaled surface", self.stage)
        self.assertIn('grep -aFq \'CHAROITE_WINE29_V46_ISOLATED_JNI_EXIT\' "$assets/ntdll.so"', self.stage)
        for old in ("14786954701", "14787417115", "14786854846",
                    "WINE29_V19_NATIVE_HOST_DISPLAY_COHORT",
                    "14965418391", "14965018928", "14965827499"):
            self.assertNotIn(old, self.stage)

    def test_only_explicit_experimental_builds_stage_new_assets(self):
        self.assertIn("contains(github.event.head_commit.message, '[wine29-display]')",
                      self.stage)
        source = WORKFLOW.read_text(encoding="utf-8")
        self.assertIn("contains(github.event.head_commit.message, '[next-apk]')",
                      source)
        self.assertNotIn("adb install", self.stage)
        self.assertNotIn("rm -rf", self.stage)


if __name__ == "__main__":
    unittest.main()
