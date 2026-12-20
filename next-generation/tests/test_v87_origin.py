import subprocess, tempfile, unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
C=(ROOT/'charoite-wine/fixtures/x64-ddraw-drift-v87s.c').read_text()

class ScreenCoordinates(unittest.TestCase):
    def test_convert_twice(self):
        helper=C[C.index('static int client_origin'):C.index('/* Require client and screen')]
        test='''#include <assert.h>
typedef int HWND;
typedef struct { int x,y; } POINT;
typedef struct { int left,top,right,bottom; } RECT;
enum { WIDTH=640,HEIGHT=410 };
static int x=40,y=40,mode;
static int ClientToScreen(HWND w,POINT *p) {
    p->x+=x; p->y+=y; return w && mode!=1;
}
static int GetClientRect(HWND w,RECT *r) {
    r->right=mode==3?320:640; r->bottom=410; return w && mode!=2;
}
'''+helper+'''
int main(void) {
    POINT old={0,0};
    assert(ClientToScreen(1,&old) && ClientToScreen(1,&old));
    assert(old.x==80 && old.y==80);
    POINT origin={0,0};
    assert(!client_origin(1,&origin) && !client_origin(1,&origin));
    assert(origin.x==40 && origin.y==40);
    x=-11; y=23;
    assert(!client_origin(1,&origin) && origin.x==x && origin.y==y);
    for (mode=1;mode<=3;mode++) {
        assert(client_origin(1,&origin)==115+mode);
        assert(origin.x==-11 && origin.y==23);
    }
}
'''
        with tempfile.TemporaryDirectory() as d:
            path=Path(d)/'test.c'
            path.write_text(test)
            subprocess.run(['cc','-std=c11','-Wall','-Werror',str(path),'-o',d+'/test'],check=True)
            subprocess.run([d+'/test'],check=True)

    def test_preserve_readback(self):
        self.assertEqual(C.count('ClientToScreen('),1)
        self.assertEqual(C.count('result=client_origin(window,&origin)'),2)
        self.assertIn('if (now.x!=origin.x || now.y!=origin.y) return 119;',C)
        self.assertIn('both = client_ok && screen_ok;',C)
        self.assertIn('L"upgrade.sav",GENERIC_WRITE,0,NULL,CREATE_NEW',C)
        self.assertIn('WineActivity.openAlign87(this)',(ROOT/'prepare_next.py').read_text())
