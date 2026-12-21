import struct, subprocess, tempfile, unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
PROBE=(ROOT/'CharoiteWine29V28FocusedInfProbe.java').read_text()
GAME=(ROOT/'charoite-wine/fixtures/x64-ddraw-drift-v89.c').read_text()

class Library89(unittest.TestCase):
    def test_resume_chain(self):
        # Run the production entry point against local files and simulated play.
        src=r'''#include <stdlib.h>
#include <stdio.h>
#include <stdint.h>
#include <wchar.h>
#include <unistd.h>
typedef uint32_t DWORD;
typedef wchar_t WCHAR;
typedef unsigned char BYTE;
typedef int BOOL;
typedef FILE* HANDLE;
static DWORD previous, hits;
static BYTE star;
#define INVALID_FILE_ATTRIBUTES -1
#define ERROR_FILE_NOT_FOUND 2
#define INVALID_HANDLE_VALUE NULL
#define GetLastError() 2
#define ExitProcess(n) exit(n)
#define SetCurrentDirectoryW(p) 1
#define WinMain(a,b,c,d) play()
#define CreateFileW(p,a,b,c,d,e,f) fopen(name(p),"wbx")
#define FlushFileBuffers(h) (fflush(h)==0)
#define CloseHandle(h) (fclose(h)==0)
#define WriteFile(h,p,l,n,o) ((*(n)=fwrite(p,1,l,h))==l)
static char *name(const wchar_t *path) {
    static char buf[100]; wcstombs(buf,path,sizeof(buf)); return buf;
}
static int GetFileAttributesW(const wchar_t *p) {return access(name(p),F_OK);}
static BOOL read_exact(const wchar_t *path,void *buf,DWORD n) {
    FILE *f=fopen(name(path),"rb");
    if(!f)return 0;
    int ok=fread(buf,1,n,f)==n && fgetc(f)==EOF; fclose(f); return ok;
}
static int play(void) {
    if(previous!=atoi(getenv("PRIOR"))) return 10;
    hits=atoi(getenv("HITS")); return hits==256?231:253;
}
''' + GAME[GAME.index('void entry(void)'):]+'''
int main(void) { entry(); }
'''
        with tempfile.TemporaryDirectory() as folder:
            tmp=Path(folder)
            (tmp/'test.c').write_text(src)
            subprocess.run(['cc','-std=c11','test.c','-o','game'],cwd=tmp,check=True)
            def save(name,*fields): (tmp/name).write_bytes(struct.pack('<4I',*fields))
            def run(prior,hits):
                return subprocess.run(['./game'],cwd=tmp,env={'PRIOR':str(prior),'HITS':str(hits)}).returncode
            (tmp/'align.dat').write_bytes(b'Align87.exe:4')
            save('first.sav',86,0,57,57)
            save('second.sav',86,57,57,114)
            save('upgrade.sav',87,114,53,166)
            self.assertEqual(run(167,20),123)
            save('upgrade.sav',87,114,53,167)
            save('resume.sav',88,167,53,220)
            save('return.sav',88,220,58,278)
            original={p:p.read_bytes() for p in tmp.glob('*.sav')}
            self.assertEqual(run(278,256),231)
            self.assertEqual(run(278,0),227)
            self.assertFalse((tmp/'lib000001.sav').exists())
            prior=278
            for i in range(1,13):
                self.assertEqual(run(prior,17),253)
                self.assertEqual((tmp/f'lib{i:06d}.sav').read_bytes(),struct.pack('<4I',89,prior,17,prior+17))
                prior+=17
            save('lib000012.sav',89,0,17,17)
            self.assertEqual(run(prior,5),128)
            self.assertFalse((tmp/'lib000013.sav').exists())
            for p,data in original.items(): self.assertEqual(p.read_bytes(),data)

    def test_shortcut(self):
        ui=(ROOT/'WineActivity.java').read_text()
        prep=(ROOT/'prepare_next.py').read_text()
        self.assertIn('driftLibrary89();',prep)
        self.assertIn('WineActivity.play89(this)',prep)
        self.assertIn('WineActivity.remove89(this)',prep)
        self.assertIn('if (n==9) return new AtomicFile',ui)
        remove=ui[ui.index('public static boolean remove89'):ui.index('private static void failed89')]
        self.assertIn('putBoolean("pinned",false)',remove)
        self.assertNotIn('File',remove)
        reopen=PROBE[PROBE.index('private static String reopenLibrary89'):PROBE.index('public static final String ROOT88')]
        self.assertIn('identity89(root)',reopen)
        self.assertIn('launchFile89(c,root,prefix)',reopen)
        self.assertNotIn('stageV28SetupModule',reopen)
        self.assertNotIn('wineboot.exe',reopen)

    def test_android_score_reader(self):
        fn=PROBE[PROBE.index('    static int advance89'):PROBE.index('    // Return the number of Library saves')]
        src='''import java.nio.*;
class Score {
''' +fn+'''
    public static void main(String[] args)throws Exception {
        byte[] row=ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(89).putInt(167).putInt(20).putInt(187).array();
        if(advance89(row,167)!=187)throw new AssertionError();
        for(int i=0;i<16;i++){
            row[i]^=1;
            try {advance89(row,167);throw new AssertionError();}
            catch(java.io.IOException expected){}
            row[i]^=1;
        }
    }
}'''
        with tempfile.TemporaryDirectory() as folder:
            path=Path(folder)/'Score.java'
            path.write_text(src)
            subprocess.run(['java',str(path)],check=True)


    def test_endpoint_retry(self):
        body=GAME[GAME.index("static int open_audio(void)"):GAME.index("    for (;prepared<SLOTS;prepared++)")]
        src="""#include <assert.h>
#include <stddef.h>
typedef unsigned MMRESULT;
typedef void *HWAVEOUT;
#define WAVE_MAPPER 0
#define CALLBACK_NULL 0
#define MMSYSERR_INVALPARAM 11
#define WAVERR_BADFORMAT 32
static HWAVEOUT output;
static int fmt,count,opens,waited,absent,error,failures;
static void Sleep(unsigned ms){waited+=ms;}
static int waveOutGetNumDevs(void){return ++count>absent;}
static unsigned waveOutOpen(HWAVEOUT *p,int a,int*b,int c,int d,int e){
    if(++opens<=failures)return error;
    *p=&fmt;return 0;
}
""" + body + """
    return output ? 0 : 1;
}
static void check(int missing,int failed,int code,int result,int calls,int delay){
    output=NULL;count=opens=waited=0;absent=missing;failures=failed;error=code;
    assert(open_audio()==result && opens==calls && waited==delay);
    assert((output!=NULL)==(result==0));
}
int main(void){
    check(0,0,0,0,1,0);
    check(5,0,0,240,0,1500);
    check(2,2,4,0,3,1500);
    check(0,5,6,206,5,1500);
    check(0,5,32,219,1,0);
    check(0,5,11,211,1,0);
    check(0,5,99,220,5,1500);
}
"""
        with tempfile.TemporaryDirectory() as folder:
            (Path(folder)/'audio.c').write_text(src)
            subprocess.run(['cc','-std=c11','audio.c','-o','audio'],cwd=folder,check=True)
            subprocess.run(['./audio'],cwd=folder,check=True)

    def test_display_recovery(self):
        code=GAME[GAME.index("static DWORD presentation"):GAME.index("static void save_presentation")]
        src="""#include <assert.h>
#include <stdint.h>
typedef uint32_t DWORD;
typedef int HWND, HRESULT, IDirectDrawSurface7;
typedef struct {int x,y;} POINT;
typedef struct {int l,t,r,b;} RECT;
enum {WIDTH=640,HEIGHT=410,DDERR_SURFACELOST=-1,DDERR_GENERIC=-2,
      DDERR_SURFACEBUSY=-3,DDERR_WASSTILLDRAWING=-4};
#define SUCCEEDED(hr) ((hr)>=0)
#define FAILED(hr) ((hr)<0)
static int calls,waited,hidden,window_error,failures,mock_hr,restore;
static int window_status(HWND w){return hidden-->0?164:window_error;}
static int client_origin(HWND w,POINT *p){p->x=42;p->y=43;return 0;}
static void Sleep(unsigned n){waited+=n;}
#define IDirectDrawSurface7_Restore(p) restore
#define IDirectDrawSurface7_Blt(p,t,c,f,d,e) (assert((t)->l==42),++calls<=failures?mock_hr:0)
""" +code+"""
static int go(unsigned frame){
    POINT origin={42,43}; calls=waited=0;
    for(int i=0;i<9;i++)presentation[i]=0;
    return present89(0,0,0,0,&origin,frame);
}
int main(void){
    assert(!go(1) && calls==1 && waited==0);
    for(window_error=162;window_error<=164;window_error++)
        assert(go(2)==window_error && !calls && !waited);
    window_error=0; hidden=2;
    assert(!go(1) && calls==1 && waited==60 && presentation[7]==2);
    hidden=4;assert(go(1)==164 && calls==0 && waited==140);
    mock_hr=DDERR_SURFACELOST; failures=1;
    assert(!go(1) && calls==2 && presentation[5]==1 && (int)presentation[3]==mock_hr);
    restore=-7;assert(go(5)==166 && calls==1 && (int)presentation[6]==-7);
    mock_hr=DDERR_SURFACEBUSY; failures=5;
    assert(go(3)==165 && calls==4 && waited==140 && presentation[0]==3);
    mock_hr=DDERR_WASSTILLDRAWING; failures=1;
    assert(!go(3) && calls==2);
    mock_hr=DDERR_GENERIC;assert(!go(1) && calls==2);
    assert(go(2)==165 && calls==1);
    mock_hr=-99;assert(go(1)==165 && calls==1 && presentation[8]==165);
}
"""
        with tempfile.TemporaryDirectory() as folder:
            (Path(folder)/'display.c').write_text(src)
            subprocess.run(['cc','-std=c11','display.c','-o','display'],cwd=folder,check=True)
            subprocess.run(['./display'],cwd=folder,check=True)

    def test_presentation_report(self):
        ui=(ROOT/'WineActivity.java').read_text()
        method=ui[ui.index('    static void describePresent89'):ui.index('    private static boolean primary87')]
        src='import java.io.*; import java.nio.*; class Report {\n'+method+'''
    public static void main(String[] args) throws Exception {
        ByteBuffer b=ByteBuffer.allocate(36).order(ByteOrder.LITTLE_ENDIAN);
        for(int n:new int[]{3,2,2,0x887601C2,0,1,0,0,0})b.putInt(n);
        StringBuilder t=new StringBuilder();
        describePresent89(b.array(),t);
        if(!t.toString().contains("0x887601C2 / 0x00000000") || !t.toString().contains("Restore calls"))throw new AssertionError();
        b.putInt(4,5);
        try {describePresent89(b.array(),t);throw new AssertionError();}
        catch(IOException expected){}
    }
}'''
        with tempfile.TemporaryDirectory() as folder:
            path=Path(folder)/'Report.java'
            path.write_text(src)
            subprocess.run(['java',str(path)],check=True)
