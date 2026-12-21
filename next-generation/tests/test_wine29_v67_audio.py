"""Replay the actual Windows synth and check event timing and the Android sink contract."""
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
import stage_wine29_v67_apk as stage

HOST = (ROOT / "WineActivity.java").read_text()
SINK = (ROOT / "CrystalDriftAudio.java").read_text()
SOURCE = (ROOT / "charoite-wine/fixtures/x64-ddraw-drift-v67.c").read_text()


class DriftAudio(unittest.TestCase):
    @unittest.skipUnless(shutil.which("cc"), "host compiler required")
    def test_pcm_game_pause_and_effects(self):
        code = """
#include <assert.h>
#include <string.h>
typedef int BOOL;
typedef unsigned DWORD;
typedef unsigned char BYTE;
enum { WIDTH=640, HEIGHT=410 };
""" + SOURCE[SOURCE.index("enum { LEFT_BIT"):SOURCE.index("static unsigned keyboard")] + """
static unsigned fire_events, hit_events, peak;
static void step(void) {
    unsigned prior=tick, fired=shots, scored=hits;
    advance();
    if (prior==tick) return;
    mix_block(shots!=fired,hits!=scored);
    assert(sizeof(packet)==1216 && packet[0]==0x4367 && packet[1]==(int)blocks-1);
    assert(packet[2]==(int)shots && packet[3]==(int)hits);
    assert(packet[5]==600 && packet[6]==24000 && packet[7]==1);
    if (packet[4]&1) { ++fire_events; assert(laser==1200); }
    if (packet[4]&2) { ++hit_events; assert(bell==4200); }
    int nonzero=0;
    for(int i=HEADER;i<HEADER+SAMPLES;i++) {
        unsigned level=magnitude(packet[i]);
        assert(level<16384);
        if(level>peak) peak=level;
        if(level) ++nonzero;
    }
    assert(nonzero>500);
}
int main(void) {
    assert(!active && !fault);
    for(int i=0;i<80;i++) step();
    assert(peak>1000 && !fire_events && !hit_events);
    for(int i=0;i<480;i++) {
        held=FIRE_BIT | (i<10 ? RIGHT_BIT : i<20 ? LEFT_BIT : 0);
        step();
    }
    assert(phase==PAUSED && hit_events && shots==fire_events);
    unsigned count=blocks, prev=hit_events;
    held=0;
    for(int i=0;i<120;i++) step();
    assert(phase==RESUMED && blocks==count);
    for(int i=0;i<1120;i++) {
        held=FIRE_BIT | (i<10 ? LEFT_BIT : i<20 ? RIGHT_BIT : 0);
        assert(!ready);
        step();
    }
    assert(ready && hit_events>prev && peak>4000 && blocks==1680);
    assert(blocks<LIMIT && shots==fire_events && blocks*SAMPLES==42*24000);
    draw_scene(900);
    assert(colors[pixels[404][616]]==0x23cc96);
}
"""
        with tempfile.TemporaryDirectory() as tmp:
            exe=Path(tmp)/"audio"
            subprocess.run(["cc","-std=c11","-Wall","-Werror","-x","c","-","-o",str(exe)],
                           input=code,text=True,check=True,timeout=20)
            subprocess.run([str(exe)],check=True,timeout=15)

    def test_private_sink_and_evidence(self):
        probe=(ROOT/"CharoiteWine29V28FocusedInfProbe.java").read_text()
        for source in (HOST, probe):
            self.assertIn('V67_SCRATCH = "charoite-next-wine29-directdraw-v67r"',source)
        self.assertIn('V67_ORIGINAL = "charoite-next-wine29-directdraw-v67"',HOST)
        self.assertIn('wine29-directdraw-v67-recheck-report.json',HOST)
        self.assertIn('original ? V67_ORIGINAL : V67_SCRATCH',HOST)
        self.assertIn('original ? originalV67(portal) : v67Checkpoint(portal)',HOST)
        for token in (stage.FIXTURE_SHA,"audio ? V67_FIXTURE","if (audio) scratchName = V67_SCRATCH"):
            self.assertIn(token,probe)
        for token in ("CREATE_NEW","FILE_SHARE_READ","blocks>=LIMIT","WriteFile(audio,packet","CloseHandle(audio)"):
            self.assertIn(token,SOURCE)
        for token in ("prefix/drive_c/drift67.pcm","file.getCanonicalFile()","new RandomAccessFile(file,\"r\")",
                      "bytes>LIMIT*RECORD","data.getShort()!=blocks","track.getPlaybackHeadPosition()",
                      "track.pause()","track.play()","now-stillSince>=500","head>heldHead+RATE/2",
                      "track.release()","head>=RATE*39","getUnderrunCount()"):
            self.assertIn(token,SINK)
        self.assertNotIn("AudioRecord",SINK)
        for token in ("if (audio) expected=250","windowsVerified && pcmVerified","driftAudio.pause(",
                      "driftAudio.close()","wine29-directdraw-v67-report.json"):
            self.assertIn(token,HOST)
        active=(ROOT/"prepare_next.py").read_text().split("// END RETIRED WINE CONTROLS",1)[1]
        self.assertNotIn("openAudioTest(this)",active)
        self.assertIn("showDirectDrawV67(portal)",HOST)
        self.assertNotIn("openEnduranceTest(this)",active)
        with tempfile.TemporaryDirectory() as tmp:
            path=Path(tmp)/"bad.zip"
            path.write_bytes(bytes(33018))
            with self.assertRaisesRegex(ValueError,"artifact"):
                stage.prepare(path,Path(tmp))
