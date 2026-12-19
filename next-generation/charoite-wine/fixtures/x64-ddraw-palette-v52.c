/* v52: CPU-only indexed DirectDraw surface/palette fixture.
 * Compile only until a distinct owner-authorized scratch is available.
 * No display mode changes, GDI drawing, RGB conversion or GPU claim.
 * 130 = all indexed surface and palette metadata gates passed. */
#define COBJMACROS
#include <windows.h>
#include <ddraw.h>

enum { WIDTH = 64, HEIGHT = 64, ENTRIES = 256 };
typedef HRESULT (WINAPI *create_ex_fn)(GUID *, void **, REFIID, IUnknown *);
static const GUID iid_ddraw7 = {0x15e65ec0,0x3b9c,0x11d2,{0xb9,0x2f,0x00,0x60,0x97,0x97,0xea,0x5b}};

static BYTE index_at(unsigned x, unsigned y)
{
    return (BYTE)(x + 64u*y);
}

static PALETTEENTRY entry_at(unsigned i, unsigned phase)
{
    PALETTEENTRY e;
    e.peRed = (BYTE)i;
    e.peGreen = (BYTE)(3u*i+17u);
    e.peBlue = (BYTE)(255u-i);
    e.peFlags = 0;
    /* Mutate a strict interior subrange, leaving all other entries intact. */
    if (phase && i >= 32 && i < 96) {
        e.peRed ^= 0xff;
        e.peGreen ^= 0xff;
        e.peBlue ^= 0xff;
    }
    return e;
}

static HRESULT make_indexed(IDirectDraw7 *dd, IDirectDrawSurface7 **surface)
{
    DDSURFACEDESC2 d = {0};
    d.dwSize = sizeof(d);
    d.dwFlags = DDSD_CAPS | DDSD_WIDTH | DDSD_HEIGHT | DDSD_PIXELFORMAT;
    d.dwWidth = WIDTH;
    d.dwHeight = HEIGHT;
    d.ddsCaps.dwCaps = DDSCAPS_OFFSCREENPLAIN | DDSCAPS_SYSTEMMEMORY;
    d.ddpfPixelFormat.dwSize = sizeof(d.ddpfPixelFormat);
    d.ddpfPixelFormat.dwFlags = DDPF_RGB | DDPF_PALETTEINDEXED8;
    d.ddpfPixelFormat.dwRGBBitCount = 8;
    return IDirectDraw7_CreateSurface(dd, &d, surface, NULL);
}

/* 0 initial source, 1 initial destination, 2 original source readback,
 * 3 destination readback after partial copy; honor actual row pitch. */
static BOOL indices(IDirectDrawSurface7 *surface, unsigned mode)
{
    DDSURFACEDESC2 d = {0};
    d.dwSize = sizeof(d);
    if (FAILED(IDirectDrawSurface7_Lock(surface, NULL, &d,
             DDLOCK_WAIT | (mode >= 2 ? DDLOCK_READONLY : 0), NULL))) return FALSE;
    BOOL ok = d.lpSurface && d.lPitch >= WIDTH && d.dwWidth == WIDTH &&
        d.dwHeight == HEIGHT && d.ddpfPixelFormat.dwRGBBitCount == 8 &&
        (d.ddpfPixelFormat.dwFlags & DDPF_PALETTEINDEXED8);
    for (unsigned y = 0; ok && y < HEIGHT; ++y) {
        BYTE *row = (BYTE *)d.lpSurface + y*d.lPitch;
        for (unsigned x = 0; x < WIDTH; ++x) {
            BYTE expected = mode == 0 || mode == 2 ? index_at(x,y) : 0xe3;
            if (mode == 3 && x >= 8 && x < 56 && y >= 12 && y < 52)
                expected = index_at(x-4,y-8);
            if (mode < 2) row[x] = expected;
            else if (row[x] != expected) { ok = FALSE; break; }
        }
    }
    return SUCCEEDED(IDirectDrawSurface7_Unlock(surface, NULL)) && ok;
}

static BOOL palette_matches(IDirectDrawPalette *p, unsigned phase)
{
    PALETTEENTRY got[ENTRIES];
    if (FAILED(IDirectDrawPalette_GetEntries(p, 0, 0, ENTRIES, got))) return FALSE;
    for (unsigned i = 0; i < ENTRIES; ++i) {
        PALETTEENTRY e = entry_at(i,phase);
        if (got[i].peRed != e.peRed || got[i].peGreen != e.peGreen ||
            got[i].peBlue != e.peBlue) return FALSE;
    }
    return TRUE;
}

static BOOL attached_matches(IDirectDrawSurface7 *s, unsigned phase)
{
    IDirectDrawPalette *p = NULL;
    if (FAILED(IDirectDrawSurface7_GetPalette(s, &p)) || !p) return FALSE;
    BOOL ok = palette_matches(p, phase);
    IDirectDrawPalette_Release(p);
    return ok;
}

int WINAPI WinMain(HINSTANCE instance, HINSTANCE previous, LPSTR command, int show)
{
    (void)previous; (void)command; (void)show;
    int result = 120;
    HWND window = NULL;
    HMODULE dll = LoadLibraryW(L"ddraw.dll");
    IDirectDraw7 *dd = NULL;
    IDirectDrawSurface7 *src = NULL, *dst = NULL;
    IDirectDrawPalette *palette = NULL;
    if (!dll) goto done;
    create_ex_fn create = (create_ex_fn)(void *)GetProcAddress(dll, "DirectDrawCreateEx");
    if (!create || FAILED(create(NULL, (void **)&dd, &iid_ddraw7, NULL)) || !dd) goto done;
    result = 121;
    window = CreateWindowExW(0, L"STATIC", L"Charoite DirectDraw indexed v52",
         WS_POPUP, 0, 0, WIDTH, HEIGHT, NULL, NULL, instance, NULL);
    if (!window || FAILED(IDirectDraw7_SetCooperativeLevel(dd, window, DDSCL_NORMAL))) goto done;
    result = 122;
    if (FAILED(make_indexed(dd, &src)) || !src ||
        FAILED(make_indexed(dd, &dst)) || !dst) goto done;
    PALETTEENTRY entries[ENTRIES];
    for (unsigned i = 0; i < ENTRIES; ++i) entries[i] = entry_at(i,0);
    result = 123;
    if (FAILED(IDirectDraw7_CreatePalette(dd, DDPCAPS_8BIT | DDPCAPS_ALLOW256,
          entries, &palette, NULL)) || !palette || !palette_matches(palette, 0)) goto done;
    result = 124;
    if (FAILED(IDirectDrawSurface7_SetPalette(src, palette)) ||
        FAILED(IDirectDrawSurface7_SetPalette(dst, palette)) ||
        !attached_matches(src,0) || !attached_matches(dst,0)) goto done;
    result = 125;
    if (!indices(src,0) || !indices(dst,1) || !indices(src,2)) goto done;
    RECT from = {4,4,52,44}, to = {8,12,56,52};
    result = 126;
    if (FAILED(IDirectDrawSurface7_Blt(dst,&to,src,&from,DDBLT_WAIT,NULL))) goto done;
    result = 127;
    if (!indices(src,2) || !indices(dst,3)) goto done;
    for (unsigned i = 32; i < 96; ++i) entries[i] = entry_at(i,1);
    result = 128;
    if (FAILED(IDirectDrawPalette_SetEntries(palette,0,32,64,entries+32)) ||
        !palette_matches(palette,1) || !attached_matches(src,1) ||
        !attached_matches(dst,1)) goto done;
    result = 129;
    if (!indices(src,2) || !indices(dst,3)) goto done;
    result = 130;
done:
    if (dst) IDirectDrawSurface7_Release(dst);
    if (src) IDirectDrawSurface7_Release(src);
    if (palette) IDirectDrawPalette_Release(palette);
    if (dd) IDirectDraw7_Release(dd);
    if (window) DestroyWindow(window);
    if (dll) FreeLibrary(dll);
    return result;
}
