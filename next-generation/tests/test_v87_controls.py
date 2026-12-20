import subprocess, tempfile, unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
UI=(ROOT/'WineActivity.java').read_text()

class Controls(unittest.TestCase):
    def test_windows_frames_against_android_decoder(self):
        # Use actual game draw_scene code and both actual Android strip readers.
        with tempfile.TemporaryDirectory() as folder:
            tmp=Path(folder)
            for version in ['86','87s']:
                code=(ROOT/f'charoite-wine/fixtures/x64-ddraw-drift-v{version}.c').read_text()
                src='''#include <stdio.h>
#include <string.h>
typedef int BOOL;
typedef unsigned char BYTE;
typedef unsigned int DWORD;
enum { WIDTH=640, HEIGHT=410 };
''' +code[code.index('enum { LEFT_BIT'):code.index('enum { SAMPLES=')]+'''
int main(void) {
    previous=114; star=4;
    for(int i=0;i<=40;i++) {
        play_steps=i*40; tick=play_steps;
        ready=finished=(i==40); held=(i==0 || i==40) ? 0 : 17;
        phase=i==12 ? PAUSED : i>12 ? RESUMED : RUNNING;
        draw_scene(i+1);
        for(int y=0;y<410;y+=2) for(int x=0;x<640;x+=2) {
            DWORD rgb=colors[pixels[y][x]];
            putchar((rgb>>16)&255); putchar((rgb>>8)&255); putchar(rgb&255);
        }
    }
}
'''
                (tmp/'scene.c').write_text(src)
                subprocess.run(['cc','-std=c11','scene.c','-o','scene'],cwd=tmp,check=True)
                with (tmp/version).open('wb') as out:
                    subprocess.run(['./scene'],cwd=tmp,stdout=out,check=True)
            def extract(start,end):
                return UI[UI.index(start):UI.index(end,UI.index(start))]
            src='''import java.io.*;
class Decode {
    int session86;
    boolean directDrawV69=true,directDrawV76,directDrawV67;
    boolean timedDrift(){return true;}
    static class Color {
        static int red(int c){return c>>16&255;}
        static int green(int c){return c>>8&255;}
        static int blue(int c){return c&255;}
    }
    static class Bitmap {
        int[] p=new int[320*205];
        int getPixel(int x,int y){return p[y*320+x];}
    }
''' + extract('    private static boolean frameColor','    // V50 evidence').replace('android.graphics.Color','Color') + extract('    private boolean driftZero','    private boolean releaseDriftKeys') + extract('    private long driftData','    private int sampled87') + '''
    void check(String path,int slot) throws Exception {
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(path)))) {
            Bitmap image=new Bitmap();
            for(int second=0;second<=40;second++) {
                for(int i=0;i<image.p.length;i++) image.p[i]=in.readUnsignedShort()<<8|in.readUnsignedByte();
                session86=slot;
                long data=driftData(image);
                if((data>>>6&4095)!=second+1 || enduranceSeconds(image)!=second ||
                    (data>>>18&31)!=((second==0||second==40)?0:17)) throw new AssertionError(path+" "+second);
                session86=slot==6?1:6;
                if(driftData(image)!=0 || enduranceSeconds(image)!=-1) throw new AssertionError("wrong palette accepted");
            }
        }
    }
    public static void main(String[] args)throws Exception {
        Decode d=new Decode(); d.check("86",1); d.check("87s",6);
    }
}'''
            (tmp/'Decode.java').write_text(src)
            subprocess.run(['java','Decode.java'],cwd=tmp,check=True)

    def test_reopen_without_install(self):
        probe=(ROOT/'CharoiteWine29V28FocusedInfProbe.java').read_text()
        section=probe[probe.index('    public static File controlsGame87'):probe.index('    public static final String ALIGN87')]
        self.assertIn('selectedAlign87(c)',section)
        self.assertIn('upgrade.sav',section)
        self.assertNotIn('stageV28SetupModule',section)
        self.assertNotIn('runBoundedPe',section)
        self.assertIn('desktop.post(this::installDriftPad)',UI)
        self.assertIn('WineActivity.openControls87(this)',(ROOT/'prepare_next.py').read_text())
