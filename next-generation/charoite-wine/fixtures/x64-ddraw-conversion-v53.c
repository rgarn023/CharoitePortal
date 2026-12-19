/* v53: actual DirectDraw indexed 8-bit to XRGB32 Blt, offscreen CPU-only.
 * Two palette phases, all 256 indices and full RGB destination checked.
 * No software conversion fallback, display mode change or GPU claim.
 * 150 = all gates passed; compile only until explicit fresh-scratch consent. */
#define COBJMACROS
#include <windows.h>
#include <ddraw.h>

enum { WIDTH = 64, HEIGHT = 64, ENTRIES = 256, RGB_W = 80, RGB_H = 72 };
#define GUARD_RGB 0x00123456u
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

/* Source indices stay constant across both palette phases. */
static BOOL indices(IDirectDrawSurface7 *surface, BOOL write)
{
    DDSURFACEDESC2 d = {0};
    d.dwSize = sizeof(d);
    if (FAILED(IDirectDrawSurface7_Lock(surface, NULL, &d,
            DDLOCK_WAIT | (write ? 0 : DDLOCK_READONLY), NULL))) return FALSE;
    BOOL ok = d.lpSurface && d.lPitch >= WIDTH && d.dwWidth == WIDTH &&
        d.dwHeight == HEIGHT && d.ddpfPixelFormat.dwRGBBitCount == 8 &&
        (d.ddpfPixelFormat.dwFlags & DDPF_PALETTEINDEXED8);
    for (unsigned y = 0; ok && y < HEIGHT; ++y) {
        BYTE *row = (BYTE *)d.lpSurface + y*d.lPitch;
        for (unsigned x = 0; x < WIDTH; ++x) {
            BYTE expected = index_at(x,y);
            if (write) row[x] = expected;
            else if (row[x] != expected) { ok = FALSE; break; }
        }
    }
    return SUCCEEDED(IDirectDrawSurface7_Unlock(surface, NULL)) && ok;
}

static HRESULT make_rgb(IDirectDraw7 *dd, IDirectDrawSurface7 **surface)
{
    DDSURFACEDESC2 d = {0};
    d.dwSize = sizeof(d);
    d.dwFlags = DDSD_CAPS | DDSD_WIDTH | DDSD_HEIGHT | DDSD_PIXELFORMAT;
    d.dwWidth = RGB_W; d.dwHeight = RGB_H;
    d.ddsCaps.dwCaps = DDSCAPS_OFFSCREENPLAIN | DDSCAPS_SYSTEMMEMORY;
    d.ddpfPixelFormat.dwSize = sizeof(d.ddpfPixelFormat);
    d.ddpfPixelFormat.dwFlags = DDPF_RGB;
    d.ddpfPixelFormat.dwRGBBitCount = 32;
    d.ddpfPixelFormat.dwRBitMask = 0x00ff0000;
    d.ddpfPixelFormat.dwGBitMask = 0x0000ff00;
    d.ddpfPixelFormat.dwBBitMask = 0x000000ff;
    return IDirectDraw7_CreateSurface(dd, &d, surface, NULL);
}

/* Oracle only: never writes converted RGB content, only the guard color. */
static DWORD rgb_at(unsigned x, unsigned y, unsigned phase)
{
    if (x < 8 || x >= 72 || y < 4 || y >= 68) return GUARD_RGB;
    PALETTEENTRY e = entry_at(index_at(x-8,y-4),phase);
    return ((DWORD)e.peRed << 16) | ((DWORD)e.peGreen << 8) | e.peBlue;
}

static BOOL rgb_pixels(IDirectDrawSurface7 *surface, BOOL initialize, unsigned phase)
{
    DDSURFACEDESC2 d = {0};
    d.dwSize = sizeof(d);
    if (FAILED(IDirectDrawSurface7_Lock(surface, NULL, &d,
            DDLOCK_WAIT | (initialize ? 0 : DDLOCK_READONLY), NULL))) return FALSE;
    BOOL ok = d.lpSurface && d.lPitch >= RGB_W*4 && d.dwWidth == RGB_W &&
        d.dwHeight == RGB_H && d.ddpfPixelFormat.dwRGBBitCount == 32 &&
        d.ddpfPixelFormat.dwRBitMask == 0x00ff0000 &&
        d.ddpfPixelFormat.dwGBitMask == 0x0000ff00 &&
        d.ddpfPixelFormat.dwBBitMask == 0x000000ff;
    for (unsigned y = 0; ok && y < RGB_H; ++y) {
        DWORD *row = (DWORD *)((BYTE *)d.lpSurface + y*d.lPitch);
        for (unsigned x = 0; x < RGB_W; ++x) {
            if (initialize) row[x] = GUARD_RGB;
            else if ((row[x] & 0x00ffffffu) != rgb_at(x,y,phase)) { ok = FALSE; break; }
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
    int result = 140;
    HWND window = NULL;
    HMODULE dll = LoadLibraryW(L"ddraw.dll");
    IDirectDraw7 *dd = NULL;
    IDirectDrawSurface7 *src = NULL, *dst = NULL;
    IDirectDrawPalette *palette = NULL;
    if (!dll) goto done;
    create_ex_fn create = (create_ex_fn)(void *)GetProcAddress(dll, "DirectDrawCreateEx");
    if (!create || FAILED(create(NULL, (void **)&dd, &iid_ddraw7, NULL)) || !dd) goto done;
    result = 141;
    window = CreateWindowExW(0, L"STATIC", L"Charoite DirectDraw conversion v53",
         WS_POPUP, 0, 0, WIDTH, HEIGHT, NULL, NULL, instance, NULL);
    if (!window || FAILED(IDirectDraw7_SetCooperativeLevel(dd, window, DDSCL_NORMAL))) goto done;
    result = 142;
    if (FAILED(make_indexed(dd, &src)) || !src ||
        FAILED(make_rgb(dd, &dst)) || !dst) goto done;
    PALETTEENTRY entries[ENTRIES];
    for (unsigned i = 0; i < ENTRIES; ++i) entries[i] = entry_at(i,0);
    result = 143;
    if (FAILED(IDirectDraw7_CreatePalette(dd, DDPCAPS_8BIT | DDPCAPS_ALLOW256,
          entries, &palette, NULL)) || !palette ||
        FAILED(IDirectDrawSurface7_SetPalette(src, palette)) ||
        !attached_matches(src,0)) goto done;
    result = 144;
    if (!indices(src,TRUE) || !indices(src,FALSE) || !rgb_pixels(dst,TRUE,0)) goto done;
    RECT from = {0,0,64,64}, to = {8,4,72,68};
    result = 145;
    if (FAILED(IDirectDrawSurface7_Blt(dst,&to,src,&from,DDBLT_WAIT,NULL))) goto done;
    result = 146;
    if (!rgb_pixels(dst,FALSE,0) || !indices(src,FALSE)) goto done;
    result = 147;
    for (unsigned i = 32; i < 96; ++i) entries[i] = entry_at(i,1);
    if (FAILED(IDirectDrawPalette_SetEntries(palette,0,32,64,entries+32)) ||
        !attached_matches(src,1) || !indices(src,FALSE) ||
        !rgb_pixels(dst,FALSE,0)) goto done;
    result = 148;
    if (!rgb_pixels(dst,TRUE,1) ||
        FAILED(IDirectDrawSurface7_Blt(dst,&to,src,&from,DDBLT_WAIT,NULL))) goto done;
    result = 149;
    if (!rgb_pixels(dst,FALSE,1) || !indices(src,FALSE)) goto done;
    result = 150;
done:
    if (dst) IDirectDrawSurface7_Release(dst);
    if (src) IDirectDrawSurface7_Release(src);
    if (palette) IDirectDrawPalette_Release(palette);
    if (dd) IDirectDraw7_Release(dd);
    if (window) DestroyWindow(window);
    if (dll) FreeLibrary(dll);
    return result;
}
