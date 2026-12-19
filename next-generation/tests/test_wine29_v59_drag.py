"""Exercise captured Windows input and Android drag frame recognition together."""
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
import stage_wine29_v59_apk as stage

HOST = (ROOT / "WineActivity.java").read_text()
SOURCE = (ROOT / "charoite-wine/fixtures/x64-ddraw-drag-v59.c").read_text()


class Drag(unittest.TestCase):
    @unittest.skipUnless(shutil.which("cc"), "host compiler required")
    def test_pointer_and_rendered_checkpoints(self):
        scene = HOST.split("private static boolean dragScene(Bitmap image, int step) {",1)[1].split("\n    }",1)[0]
        scene = scene.replace("image.getPixel(", "pixel(image,").replace("boolean match", "bool match")
        code = """
#include <assert.h>
#include <stdbool.h>
typedef unsigned char BYTE;
typedef unsigned DWORD, UINT, WPARAM;
typedef unsigned long long ULONGLONG;
typedef int BOOL;
enum { FALSE=0, TRUE=1, MK_LBUTTON=1, WM_CAPTURECHANGED, WM_CANCELMODE,
       WM_KILLFOCUS, WM_LBUTTONDOWN, WM_LBUTTONUP, WM_MOUSEMOVE };
""" + SOURCE[SOURCE.index("enum { WIDTH"):SOURCE.index("typedef HRESULT")] + SOURCE[
            SOURCE.index("enum { START"):SOURCE.index("static LRESULT")] + """
static int offset;
static DWORD pixel(int image,int x,int y) {return color_at(image,x*2+offset,y*2+offset);}
static int frameColor(DWORD c,int r,int g,int b) {return c==(DWORD)((r<<16)|(g<<8)|b);}
static int v51Sample(int image,int x,int y,int c) {
    return pixel(image,x,y)==(c==1?LEFT_RGB:c==2?RIGHT_RGB:BASE_RGB);
}
static int matches(int image,int step) {
""" + scene + """
}
int main(void) {
    for (offset=0;offset<=1;offset++) {
        assert(matches(START,0) && !matches(START,1));
        assert(matches(HELD+START,1) && !matches(HELD+START,0));
        assert(matches(DROPPED+GOAL,4) && !matches(HELD+GOAL,4));
        for (int x=100;x<=540;x++) {
            assert(!matches(HELD+x,4));
            if (x>=175 && x<=310) assert(matches(HELD+x,2) && !matches(HELD+x,3));
            if (x>=330 && x<=465) assert(matches(HELD+x,3) && !matches(HELD+x,2));
        }
    }
    active=TRUE;
    pointer(WM_LBUTTONDOWN,1,540,204,0);
    assert(!pressed);
    pointer(WM_LBUTTONDOWN,1,100,204,0);
    pointer(WM_MOUSEMOVE,0,250,204,500);
    assert(pressed && requested==1100);
    pointer(WM_MOUSEMOVE,1,250,204,600);
    assert(requested==1250);
    pointer(WM_MOUSEMOVE,1,380,204,800);
    assert(requested==1380);
    pointer(WM_LBUTTONUP,0,540,204,1000);
    assert(!pressed && finished && requested==2540 && !fault);
    finished=FALSE;
    pointer(WM_LBUTTONDOWN,1,100,204,1100);
    pointer(WM_LBUTTONUP,0,540,204,1150);
    assert(fault==192 && !finished);
    fault=0;
    pointer(WM_LBUTTONDOWN,1,100,204,1200);
    pointer(WM_LBUTTONUP,0,300,204,2000);
    assert(fault==193 && !finished);
    fault=0;
    pointer(WM_LBUTTONDOWN,1,100,204,2200);
    pointer(WM_CANCELMODE,0,0,0,2400);
    assert(fault==191 && !finished);
}
"""
        with tempfile.TemporaryDirectory() as tmp:
            exe = Path(tmp) / "drag"
            subprocess.run(["cc","-Wall","-Werror","-std=c11","-x","c","-","-o",str(exe)],
                           input=code, text=True,check=True,timeout=20)
            subprocess.run([str(exe)],check=True,timeout=10)

    def test_isolation_and_release(self):
        probe = (ROOT / "CharoiteWine29V28FocusedInfProbe.java").read_text()
        for token in (stage.FIXTURE_SHA, "drag ? V59_FIXTURE", "if (drag) scratchName = V62_SCRATCH"):
            self.assertIn(token, probe)
        for token in ("normal200 && marker", "moves >= 2 && up && !cancelled && frames == 5",
                      "view != dragView || hwnd != dragHwnd", "wine29-directdraw-v59-report.json"):
            self.assertIn(token, HOST)
        for token in ("SendInput", "PostMessage"):
            self.assertNotIn(token, SOURCE)
        self.assertIn("gates == 3 ? 200", SOURCE)
        self.assertNotIn("openDragTest(this)", (ROOT / "prepare_next.py").read_text().split("// END RETIRED WINE CONTROLS",1)[1])

    def test_tamper_and_overwrite(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            archive = root / "archive.zip"
            archive.write_bytes(bytes(29720))
            with self.assertRaisesRegex(ValueError, "artifact"):
                stage.prepare(archive, root)
            (root / "wine29-v59-directdraw").mkdir()
            with self.assertRaisesRegex(ValueError, "existing"):
                stage.prepare(archive, root)

    @unittest.skipUnless(shutil.which("cc"), "host compiler required")
    def test_v60_guidance_requires_observed_bands(self):
        cue = HOST.split("private static String dragCue(",1)[1].split("\n    }",1)[0]
        code = """
#include <assert.h>
#include <stdbool.h>
#include <string.h>
#include <stdlib.h>
#define SAFE_RADIUS 45
static const char *cue(""" + cue.replace("boolean ", "bool ").replace("Math.abs","abs") + """
}
int main(void) {
    assert(strstr(cue(1,true,false,true,100,204),"HOLD"));
    assert(strstr(cue(2,true,false,false,100,204),"HOLD"));
    assert(strstr(cue(2,true,false,true,240,204),"to 1"));
    assert(strstr(cue(3,true,false,true,400,204),"to 2"));
    assert(strstr(cue(3,true,false,true,540,204),"back to 2"));
    assert(strstr(cue(4,true,false,true,560,293),"UP"));
    assert(!strstr(cue(4,true,false,true,560,293),"LIFT"));
    assert(strstr(cue(4,true,false,true,585,204),"LIFT"));
    assert(!strstr(cue(4,true,false,true,586,204),"LIFT"));
    assert(strstr(cue(4,true,false,true,512,409),"UP"));
    assert(strstr(cue(4,true,false,true,512,10),"DOWN"));
    assert(strstr(cue(4,true,false,true,630,204),"LEFT"));
    assert(strstr(cue(4,true,false,true,540,204),"LIFT"));
    assert(!strstr(cue(4,true,true,true,540,204),"LIFT"));
}
"""
        with tempfile.TemporaryDirectory() as tmp:
            exe = Path(tmp) / "guide"
            subprocess.run(["cc","-Wall","-Werror","-std=c11","-x","c","-","-o",str(exe)],
                           input=code, text=True,check=True,timeout=20)
            subprocess.run([str(exe)],check=True,timeout=10)
        for token in ("guided ? readV60(portal) : readV59(portal)", "event.getEventTime() - pressTime",
                      "uptimeMillis() - pressDispatch", "wine29-directdraw-v60-report.json"):
            self.assertIn(token, HOST)

    @unittest.skipUnless(shutil.which("cc"), "host compiler required")
    def test_v61_edge_reentry_and_real_release(self):
        bounds = HOST.split("boolean insideDragView(float x, float y) {",1)[1].split("}",1)[0]
        route = HOST.split("private boolean forwardDrag(",1)[1]
        route = route[route.index("if (single && action"):route.index("    // Locate the phase")]
        for token in ("android.view.MotionEvent.", "view.getLeft()+", "view.getTop()+"):
            route = route.replace(token, "")
        route = route.replace("event.getEventTime()", "4000").replace("android.os.SystemClock.uptimeMillis()", "4001")
        code = """
#include <assert.h>
#include <stdbool.h>
#include <string.h>
enum { ACTION_MOVE, ACTION_UP, ACTION_CANCEL };
static int edgeTrips,dragMoves,dragX,dragY,dragZones,firstMoveMs,pressTime,pressDispatch,gestureMs,dispatchMs;
static bool outsideRail,dragCancelled,dragUp;
static const char *dragEnd;
static int sent,last;
#define updateDragGuide() ((void)0)
#define saveDrag(a,b) ((void)0)
static bool wine_motion_event(int hwnd,int action,int x,int y,int buttons,int wheel) {
    sent++;
    last=action;
    return true;
}
static bool inView(float x,float y) {
""" + bounds + """
}
static bool sendEvent(int action,int x,int y,bool single) {
    int hwnd=1;
    bool inside=inView(x,y),valid=single && inside;
""" + route + """
int main(void) {
    assert(!inView(-0.1,200) && !inView(640,0) && !inView(0,410));
    sendEvent(ACTION_MOVE,512,409,true);
    sendEvent(ACTION_MOVE,512,410,true);
    sendEvent(ACTION_MOVE,520,430,true);
    assert(sent==1 && edgeTrips==1 && outsideRail && !dragCancelled);
    sendEvent(ACTION_MOVE,540,204,true);
    assert(sent==2 && !outsideRail && dragMoves==2);
    sendEvent(ACTION_UP,540,204,true);
    assert(sent==3 && last==ACTION_UP && dragUp && !dragCancelled);
    dragUp=false;
    sendEvent(ACTION_UP,540,410,true);
    assert(dragCancelled && last==ACTION_CANCEL && !dragUp && !strcmp(dragEnd,"lift outside window"));
    dragCancelled=false;
    sendEvent(ACTION_CANCEL,540,204,true);
    assert(dragCancelled && last==ACTION_CANCEL && !dragUp);
    dragCancelled=false;
    sendEvent(ACTION_MOVE,540,204,false);
    assert(dragCancelled && last==ACTION_CANCEL && !dragUp);
}
"""
        with tempfile.TemporaryDirectory() as tmp:
            exe = Path(tmp) / "edge"
            subprocess.run(["cc","-Wall","-Werror","-std=c11","-x","c","-","-o",str(exe)],
                           input=code, text=True,check=True,timeout=20)
            subprocess.run([str(exe)],check=True,timeout=10)
