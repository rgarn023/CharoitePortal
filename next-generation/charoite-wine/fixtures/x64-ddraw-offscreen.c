/* Compile-only AMD64 probe; never run against an existing prefix.
 * Exercises real DirectDraw system-memory surfaces, not GDI or a GPU.
 * Success 88 means only offscreen lock, blit, and exact CPU readback.
 */
#define COBJMACROS
#include <windows.h>
#include <ddraw.h>

typedef HRESULT (WINAPI *create_ex_fn)(GUID *, void **, REFIID, IUnknown *);
static const GUID iid_ddraw7 = {0x15e65ec0,0x3b9c,0x11d2,{0xb9,0x2f,0x00,0x60,0x97,0x97,0xea,0x5b}};

static HRESULT make_surface(IDirectDraw7 *dd, IDirectDrawSurface7 **surface)
{
    DDSURFACEDESC2 desc = {0};
    desc.dwSize = sizeof(desc);
    desc.dwFlags = DDSD_CAPS | DDSD_WIDTH | DDSD_HEIGHT | DDSD_PIXELFORMAT;
    desc.dwWidth = desc.dwHeight = 64;
    desc.ddsCaps.dwCaps = DDSCAPS_OFFSCREENPLAIN | DDSCAPS_SYSTEMMEMORY;
    desc.ddpfPixelFormat.dwSize = sizeof(desc.ddpfPixelFormat);
    desc.ddpfPixelFormat.dwFlags = DDPF_RGB;
    desc.ddpfPixelFormat.dwRGBBitCount = 32;
    desc.ddpfPixelFormat.dwRBitMask = 0x00ff0000;
    desc.ddpfPixelFormat.dwGBitMask = 0x0000ff00;
    desc.ddpfPixelFormat.dwBBitMask = 0x000000ff;
    return IDirectDraw7_CreateSurface(dd, &desc, surface, NULL);
}

static DWORD pattern(unsigned x, unsigned y)
{
    return ((x * 3u + 1u) << 16) | ((y * 3u + 2u) << 8) | (x ^ y);
}

static BOOL pixels(IDirectDrawSurface7 *surface, unsigned mode)
{
    DDSURFACEDESC2 d = {0};
    d.dwSize = sizeof(d);
    HRESULT hr = IDirectDrawSurface7_Lock(surface, NULL, &d,
        DDLOCK_WAIT | (mode == 2 ? DDLOCK_READONLY : 0), NULL);
    if (FAILED(hr)) return FALSE;
    BOOL ok = d.lpSurface && d.lPitch >= 64 * 4 &&
        d.dwWidth == 64 && d.dwHeight == 64 &&
        d.ddpfPixelFormat.dwRGBBitCount == 32 &&
        d.ddpfPixelFormat.dwRBitMask == 0x00ff0000 &&
        d.ddpfPixelFormat.dwGBitMask == 0x0000ff00 &&
        d.ddpfPixelFormat.dwBBitMask == 0x000000ff;
    for (unsigned y = 0; ok && y < 64; ++y) {
        DWORD *row = (DWORD *)((BYTE *)d.lpSurface + y * d.lPitch);
        for (unsigned x = 0; x < 64; ++x) {
            if (mode == 0) row[x] = pattern(x,y);
            else if (mode == 1) row[x] = 0x00112233;
            else {
                DWORD expected = (x >= 16 && x < 48 && y >= 16 && y < 48)
                    ? pattern(x-16,y-16) : 0x00112233;
                if ((row[x] & 0x00ffffff) != expected) { ok = FALSE; break; }
            }
        }
    }
    return SUCCEEDED(IDirectDrawSurface7_Unlock(surface, NULL)) && ok;
}

int WINAPI WinMain(HINSTANCE instance, HINSTANCE previous, LPSTR command, int show)
{
    (void)previous; (void)command; (void)show;
    int result = 80;
    HWND window = NULL;
    HMODULE dll = LoadLibraryW(L"ddraw.dll");
    IDirectDraw7 *dd = NULL;
    IDirectDrawSurface7 *src = NULL, *dst = NULL;
    if (!dll) goto done;
    result = 81;
    create_ex_fn create = (create_ex_fn)(void *)GetProcAddress(dll, "DirectDrawCreateEx");
    if (!create) goto done;
    result = 82;
    if (FAILED(create(NULL, (void **)&dd, &iid_ddraw7, NULL)) || !dd) goto done;
    result = 83;
    window = CreateWindowExW(0, L"STATIC", L"Charoite DirectDraw probe",
        WS_POPUP, 0, 0, 64, 64, NULL, NULL, instance, NULL);
    if (!window || FAILED(IDirectDraw7_SetCooperativeLevel(dd, window, DDSCL_NORMAL))) goto done;
    result = 84;
    if (FAILED(make_surface(dd, &src)) || !src ||
        FAILED(make_surface(dd, &dst)) || !dst) goto done;
    result = 85;
    if (!pixels(src, 0) || !pixels(dst, 1)) goto done;
    result = 86;
    RECT from = {0,0,32,32}, to = {16,16,48,48};
    if (FAILED(IDirectDrawSurface7_Blt(dst, &to, src, &from, DDBLT_WAIT, NULL))) goto done;
    result = 87;
    if (!pixels(dst, 2)) goto done;
    result = 88;
done:
    if (dst) IDirectDrawSurface7_Release(dst);
    if (src) IDirectDrawSurface7_Release(src);
    if (dd) IDirectDraw7_Release(dd);
    if (window) DestroyWindow(window);
    if (dll) FreeLibrary(dll);
    return result;
}
