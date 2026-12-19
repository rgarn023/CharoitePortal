"""Host-only checks of the actual injected C helper. Never runs Wine."""
import importlib.util
import pathlib
import subprocess
import tempfile
import unittest

PATCH = pathlib.Path(__file__).resolve().parents[1] / "patch_directdraw_indexed_rgb.py"
spec = importlib.util.spec_from_file_location("patch", PATCH)
patch = importlib.util.module_from_spec(spec)
spec.loader.exec_module(patch)

SHIM = r'''
#include <stdint.h>
#include <stddef.h>
#include <string.h>
#include <assert.h>
typedef unsigned char BYTE;
typedef uint32_t DWORD;
typedef int BOOL;
typedef int HRESULT;
typedef struct { int left, top, right, bottom; } RECT;
typedef struct { BYTE peRed, peGreen, peBlue, peFlags; } PALETTEENTRY;
typedef struct { DWORD dwFlags,dwRGBBitCount,dwRBitMask,dwGBitMask,dwBBitMask; } DDPIXELFORMAT;
#define TRUE 1
#define FALSE 0
#define DDRAW_NO3D 8
#define DDSCAPS_OFFSCREENPLAIN 1
#define DDSCAPS_SYSTEMMEMORY 2
#define DDPF_RGB 1
#define DDPF_PALETTEINDEXED8 2
#define DDRAW_SURFACE_READ 1
#define DDRAW_SURFACE_RW 3
#define DDBLT_WAIT 4
#define WINED3D_MAP_READ 1
#define WINED3D_MAP_WRITE 2
#define DDERR_INVALIDRECT -1
#define WINED3DERR_NOTAVAILABLE -2
#define DDERR_NOPALETTEATTACHED -3
#define DDERR_INVALIDPARAMS -4
#define WINED3DERR_INVALIDCALL -5
#define DDERR_SURFACEBUSY -6
#define FAILED(x) ((x)<0)
#define SUCCEEDED(x) ((x)>=0)
#define ARRAY_SIZE(x) (sizeof(x)/sizeof((x)[0]))
#define TRACE(...) ((void)0)
struct ddraw { DWORD flags; };
struct ddraw_palette { PALETTEENTRY IDirectDrawPalette_iface[256]; };
struct wined3d_resource { BYTE *data; unsigned int pitch; int locked, fail_map, fail_unmap; };
struct wined3d_map_desc { void *data; unsigned int row_pitch; };
struct ddraw_surface {
    struct ddraw *ddraw; void *clipper; struct ddraw_palette *palette;
    struct { struct { DWORD dwCaps; } ddsCaps; DDPIXELFORMAT ddpfPixelFormat;
        DWORD dwWidth,dwHeight; } surface_desc;
    unsigned int sub_resource_idx; struct wined3d_resource res;
};
static int IsRectEmpty(const RECT *r) {return r->right<=r->left || r->bottom<=r->top;}
static HRESULT IDirectDrawPalette_GetEntries(PALETTEENTRY (*p)[256], int f,int s,int n,PALETTEENTRY *out)
{ assert(!f && !s && n==256); memcpy(out,*p,sizeof(*p)); return 0; }
static struct wined3d_resource *ddraw_surface_get_default_texture(struct ddraw_surface *s, int f)
{assert(f==DDRAW_SURFACE_READ || f==DDRAW_SURFACE_RW);return &s->res;}
#define wined3d_texture_get_resource(x) (x)
static HRESULT wined3d_resource_map(struct wined3d_resource *r, unsigned int idx,
    struct wined3d_map_desc *m, void *box, int flags)
{assert(!idx && !box && (flags==1 || flags==2)); if(r->fail_map || r->locked) return -5;
 r->locked=1; m->data=r->data; m->row_pitch=r->pitch; return 0;}
static HRESULT wined3d_resource_unmap(struct wined3d_resource *r,unsigned int idx)
{assert(!idx && r->locked);r->locked=0;return r->fail_unmap?-7:0;}
'''
HARNESS = r'''
int main(void)
{
    struct ddraw owner={DDRAW_NO3D};
    struct ddraw_palette palette;
    BYTE source[16*18], original[sizeof(source)], dest[80*20];
    struct ddraw_surface s={.ddraw=&owner,.palette=&palette,
        .surface_desc={{3},{3,8,0,0,0},16,16},.res={source,18,0,0,0}};
    struct ddraw_surface d={.ddraw=&owner,
        .surface_desc={{3},{1,32,0xff0000,0xff00,0xff},20,20},.res={dest,80,0,0,0}};
    RECT sr={0,0,16,16},dr={2,3,18,19};
    memset(source,0xc1,sizeof(source));
    for(unsigned y=0;y<16;y++) for(unsigned x=0;x<16;x++) source[y*18+x]=y*16+x;
    memcpy(original,source,sizeof(source));
    for(unsigned phase=0;phase<2;phase++) {
        for(unsigned i=0;i<256;i++) palette.IDirectDrawPalette_iface[i]=(PALETTEENTRY){i^phase,255-i,i*3,0};
        memset(dest,0xab,sizeof(dest));
        assert(charoite_indexed_rgb_supported(&d,&dr,&s,&sr,DDBLT_WAIT));
        assert(charoite_indexed_rgb_blt(&d,&dr,&s,&sr)==0);
        assert(!memcmp(source,original,sizeof(source)));
        for(unsigned y=0;y<20;y++) for(unsigned x=0;x<20;x++) {
            BYTE *p=dest+y*80+x*4;
            if(x>=2 && x<18 && y>=3 && y<19) {
                unsigned i=(y-3)*16+x-2;
                assert(p[0]==(BYTE)(i*3) && p[1]==255-i && p[2]==(i^phase) && p[3]==0);
            } else assert(p[0]==0xab && p[1]==0xab && p[2]==0xab && p[3]==0xab);
        }
    }
    owner.flags=0; assert(!charoite_indexed_rgb_supported(&d,&dr,&s,&sr,DDBLT_WAIT)); owner.flags=8;
    assert(!charoite_indexed_rgb_supported(&d,&dr,&s,&sr,16));
    d.clipper=&owner; assert(!charoite_indexed_rgb_supported(&d,&dr,&s,&sr,0)); d.clipper=0;
    dr.right++; assert(!charoite_indexed_rgb_supported(&d,&dr,&s,&sr,0)); dr.right--;
    d.res.fail_map=1; assert(charoite_indexed_rgb_blt(&d,&dr,&s,&sr)==DDERR_SURFACEBUSY);
    assert(!s.res.locked && !d.res.locked); d.res.fail_map=0;
    s.res.fail_map=1; assert(charoite_indexed_rgb_blt(&d,&dr,&s,&sr)==DDERR_SURFACEBUSY); s.res.fail_map=0;
    d.res.fail_unmap=1; assert(charoite_indexed_rgb_blt(&d,&dr,&s,&sr)==-7); d.res.fail_unmap=0;
    assert(!s.res.locked && !d.res.locked);
    d.res.pitch=4; assert(charoite_indexed_rgb_blt(&d,&dr,&s,&sr)==DDERR_INVALIDPARAMS); d.res.pitch=80;
    assert(!s.res.locked && !d.res.locked);
    sr.left=-1; assert(charoite_indexed_rgb_blt(&d,&dr,&s,&sr)==DDERR_INVALIDRECT); sr.left=0;
    s.palette=0; assert(charoite_indexed_rgb_blt(&d,&dr,&s,&sr)==DDERR_NOPALETTEATTACHED);
    return 0;
}
'''

class Tests(unittest.TestCase):
    def test_exact_one_shot_patch(self):
        original = patch.ANCHOR + "\n{\n" + patch.CALL_ANCHOR + "}\n"
        changed = patch.repair(original)
        self.assertIn(patch.CALL, changed)
        self.assertIn(patch.HELPER, changed)
        for invalid in (changed, "", original+original):
            with self.assertRaises(ValueError):
                patch.repair(invalid)

    def test_actual_helper_all_indices_guards_mutation_failures(self):
        with tempfile.TemporaryDirectory() as td:
            src = pathlib.Path(td)/"helper.c"
            exe = pathlib.Path(td)/"helper"
            src.write_text(SHIM+patch.HELPER+HARNESS)
            subprocess.run(["cc","-std=c99","-Wall","-Wextra","-Werror",str(src),"-o",str(exe)],check=True)
            subprocess.run([str(exe)],check=True)

if __name__ == "__main__":
    unittest.main()
