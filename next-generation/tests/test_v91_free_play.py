import subprocess, tempfile, unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
UI=(ROOT/'WineActivity.java').read_text()
GAME=(ROOT/'charoite-wine/fixtures/x64-ddraw-drift-v89.c').read_text()

class FreePlay(unittest.TestCase):
    def test_manual_exit_and_counters(self):
        src='class FreePlay {\n'+UI[UI.index('    static int unwrap91'):UI.index('    private void requestExit91')]+UI[UI.index('    static boolean verified91'):UI.index('    private boolean pad87')]+'''
    public static void main(String[] args){
        for(int m:new int[]{128,1024,4096}){
            for(int i=0;i<3*m;i++)if(unwrap91(i,(i+1)%m,m)!=i+1)throw new AssertionError();
            if(unwrap91(5,4,m)!=-1 || unwrap91(1,-1,m)!=-1)throw new AssertionError();
        }
        for(int mask=0;mask<32;mask++){
            boolean ok=verified91((mask&1)>0,(mask&2)>0,(mask&4)>0,(mask&8)>0,(mask&16)>0,8,3,1,253);
            if(ok!=(mask==15))throw new AssertionError();
        }
        if(!verified91(true,true,true,true,false,10,0,0,227)
          ||verified91(true,true,true,true,false,10,0,0,253)
          ||verified91(true,true,true,true,false,10,4,2,159)
          ||verified91(true,true,true,true,false,10,257,256,253))throw new AssertionError();
    }
}'''
        with tempfile.TemporaryDirectory() as tmp:
            path=Path(tmp)/'FreePlay.java'
            path.write_text(src)
            subprocess.run(['java',str(path)],check=True)

    def test_game_past_forty_seconds(self):
        src='''#include <stdlib.h>
#include <assert.h>
typedef int BOOL;
enum { WIDTH=640, HEIGHT=410 };
typedef unsigned char BYTE;
typedef unsigned DWORD;
''' + GAME[GAME.index('enum { LEFT_BIT'):GAME.index('static void box')]+'''
int main(void){
    held=FIRE_BIT;
    for(int i=0;i<12000;i++)advance();
    assert(tick==12000 && play_steps==12000 && shots==2000 && hits>0 && hits<=255 && !ready && !finished);
}
'''
        with tempfile.TemporaryDirectory() as tmp:
            path=Path(tmp)/'game.c'
            path.write_text(src)
            subprocess.run(['cc','-std=c11','game.c','-o','game'],cwd=tmp,check=True)
            subprocess.run(['./game'],cwd=tmp,check=True)

    def test_request_rotated(self):
        probe=(ROOT/'CharoiteWine29V28FocusedInfProbe.java').read_text()
        self.assertIn('child(prefix,"drive_c/exit91.req")',probe)
        self.assertIn('new File(retryDrive87(this,9),"exit91.req")',UI)
        self.assertIn('exit91.req',GAME)
        self.assertIn('if (!ready || held) released=0;',GAME)
