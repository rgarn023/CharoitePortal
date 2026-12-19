from pathlib import Path
import unittest

HOST = (Path(__file__).resolve().parents[1] / "WineActivity.java").read_text()


class AudioReportIsolation(unittest.TestCase):
    def test_wave_activity_does_not_write_window_history(self):
        record = HOST.split("void recordWindowStage(String stage) {", 1)[1]
        self.assertLess(record.index("if (waveOutV68) return;"), record.index("windowStageHistory."))
        create = HOST.split("void onCreate(Bundle state)", 1)[1]
        self.assertLess(create.index('waveOutV68 = getIntent().getBooleanExtra("waveOutV68",false);'),
                        create.index("if (waveOutV68) {"))
        self.assertIn("runWaveOutV68(", create.split("if (waveOutV68) {", 1)[1].split("if (directDrawV67) {", 1)[0])
        self.assertIn('reports.put("Windows audio v68 · waveOut", () -> showWaveOutV68(portal))', HOST)
        self.assertIn('String log=waveOutV68Log(portal);', HOST)
