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
    hits=atoi(getenv("HITS")); return hits?253:231;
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
            self.assertEqual(run(278,0),231)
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

