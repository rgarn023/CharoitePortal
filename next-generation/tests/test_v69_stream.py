import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


class StreamingAudio(unittest.TestCase):
    def test_stream_path(self):
        c = (ROOT/'charoite-wine/fixtures/x64-ddraw-drift-v69.c').read_text()
        host = (ROOT/'WineActivity.java').read_text()
        probe = (ROOT/'CharoiteWine29V28FocusedInfProbe.java').read_text()
        self.assertNotIn('WriteFile(',c)
        for token in ('waveOutPause(output)', 'waveOutRestart(output)', 'submitted<1600',
                      'WHDR_DONE', 'waveOutUnprepareHeader', 'result==250 ? 253', 'data=49ull'):
            self.assertIn(token,c)
        for token in ('directDrawV69 ? 49','if (stream) expected=253','writeV69(this,row)',
                      'wine29-directdraw-v69-report.json','stream ? directDrawV69Log(portal)'):
            self.assertIn(token,host)
        self.assertIn('stream ? V69_FIXTURE',probe)
        self.assertIn('if (wave || stream)',probe)
        self.assertIn('if (stream) scratchName = V69_SCRATCH',probe)
        self.assertIn('showDirectDrawV69(portal)',host)
        self.assertNotIn('openStreamTest(this)',(ROOT/'prepare_next.py').read_text())
