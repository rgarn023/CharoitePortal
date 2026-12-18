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
            "actions/runs/50299019112/artifacts?per_page=100",
            "f7046b3260f0a6c91b3155198b5e0426fee51a34",
            'origin["id"] == 50299019112',
            'origin["head_sha"]',
            'assert not artifact["expired"]',
            "WINE29_SCREEN_PIXEL_PROVIDER_COHORT=SOURCE_MATCH",
            "17226474738",
            "17226769151",
            "17228775513",
            "f0874153d8f4c4f97875e7f67e3e5ae82bdc015492ef02fdaa17090431ca492a",
            "dc7169143b8f8e8664a36d7db90f52098ed95af3ae946038cee33f53a85d5056",
            "32bda379a3af9b2098c8f5591393b217d06728b01a191b129b3cc5d0ef548d72",
        ):
            with self.subTest(expected=expected):
                self.assertIn(expected, self.stage)

    def test_archive_and_native_binary_gates_remain_strict(self):
        self.assertEqual(self.stage.count("sha256sum -c -"), 4)
        self.assertIn("(cd \"$assets\" && sha256sum -c SHA256SUMS)", self.stage)
        self.assertIn("(cd \"$assets\" && sha256sum -c explorer.sha256)", self.stage)
        self.assertIn('unzip -p \"$display\" \"$file\" | cmp - \"$assets/$file\"', self.stage)
        self.assertIn("WINE29_SCREEN_PIXEL_NATIVE_HOST_DISPLAY_COHORT=MATCH", self.stage)
        self.assertLess(self.stage.index("WINE29_SCREEN_PIXEL_PROVIDER_COHORT=SOURCE_MATCH"),
                        self.stage.index('gh api \"repos/$GITHUB_REPOSITORY/actions/artifacts/17226474738/zip\"'))
        self.assertIn("Wine29 v44 retire native HWND", self.stage)
        self.assertIn("Wine29 v44 replace scaled surface", self.stage)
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
