/* v55: two indexed frames. Only the palette changes. GetPixel is readback only. */
#define COBJMACROS
#include <windows.h>
#include <ddraw.h>

enum { WIDTH = 640, HEIGHT = 410 };
#define BASE_RGB 0x001aafa0u
#define LEFT_RGB 0x00ef8b32u
#define RIGHT_RGB 0x007c40c0u
typedef HRESULT (WINAPI *create_ex_fn)(GUID *, void **, REFIID, IUnknown *);
static const GUID iid_ddraw7 = {0x15e65ec0,0x3b9c,0x11d2,{0xb9,0x2f,0x00,0x60,0x97,0x97,0xea,0x5b}};

static BYTE index_at(unsigned x, unsigned y)
{
    if (x < 60 || x >= 580 || y < 50 || y >= 360 || (x >= 300 && x < 340)) return 1;
    return x < 320 ? 32 : 33;
}

static DWORD color_at(unsigned frame, unsigned x, unsigned y)
{
    BYTE i = index_at(x,y);
    if (i == 1) return BASE_RGB;
    return (i == 32) != (frame != 0) ? LEFT_RGB : RIGHT_RGB;
}

static LRESULT CALLBACK window_proc(HWND window, UINT message, WPARAM wp, LPARAM lp)
{
    if (message == WM_ERASEBKGND) return 1;
    if (message == WM_PAINT) {
        PAINTSTRUCT ps;
        BeginPaint(window, &ps);
        EndPaint(window, &ps);
        return 0;
    }
    return DefWindowProcW(window, message, wp, lp);
}

static BOOL pump(HWND window)
{
    MSG msg;
    /* Bound each drain so an input flood cannot prevent timeout. */
    for (unsigned i = 0; i < 128 && PeekMessageW(&msg, NULL, 0, 0, PM_REMOVE); ++i) {
        if (msg.message == WM_QUIT) return FALSE;
        TranslateMessage(&msg);
        DispatchMessageW(&msg);
    }
    return IsWindow(window) && IsWindowVisible(window);
}

static HRESULT make_surface(IDirectDraw7 *dd, IDirectDrawSurface7 **surface, unsigned width, unsigned height)
{
    DDSURFACEDESC2 d = {0};
    d.dwSize = sizeof(d);
    d.dwFlags = DDSD_CAPS | DDSD_WIDTH | DDSD_HEIGHT | DDSD_PIXELFORMAT;
    d.dwWidth = width;
    d.dwHeight = height;
    d.ddsCaps.dwCaps = DDSCAPS_OFFSCREENPLAIN | DDSCAPS_SYSTEMMEMORY;
    d.ddpfPixelFormat.dwSize = sizeof(d.ddpfPixelFormat);
    d.ddpfPixelFormat.dwFlags = DDPF_RGB;
    d.ddpfPixelFormat.dwRGBBitCount = 32;
    d.ddpfPixelFormat.dwRBitMask = 0x00ff0000;
    d.ddpfPixelFormat.dwGBitMask = 0x0000ff00;
    d.ddpfPixelFormat.dwBBitMask = 0x000000ff;
    return IDirectDraw7_CreateSurface(dd, &d, surface, NULL);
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

static BOOL check_rgb(IDirectDrawSurface7 *surface, unsigned frame)
{
    DDSURFACEDESC2 d = {0};
    d.dwSize = sizeof(d);
    if (FAILED(IDirectDrawSurface7_Lock(surface, NULL, &d, DDLOCK_WAIT | DDLOCK_READONLY, NULL))) return FALSE;
    BOOL ok = d.lpSurface && d.lPitch >= WIDTH * 4 && d.dwWidth == WIDTH && d.dwHeight == HEIGHT
        && d.ddpfPixelFormat.dwRGBBitCount == 32 && d.ddpfPixelFormat.dwRBitMask == 0xff0000
        && d.ddpfPixelFormat.dwGBitMask == 0xff00 && d.ddpfPixelFormat.dwBBitMask == 0xff;
    for (unsigned y = 0; ok && y < HEIGHT; ++y) {
        DWORD *row = (DWORD *)((BYTE *)d.lpSurface + y*d.lPitch);
        for (unsigned x = 0; x < WIDTH; ++x)
            if ((row[x] & 0xffffff) != color_at(frame,x,y)) { ok = FALSE; break; }
    }
    return SUCCEEDED(IDirectDrawSurface7_Unlock(surface, NULL)) && ok;
}

static BOOL match_samples(HDC dc, POINT origin, unsigned frame)
{
    static const POINT points[] = {
        {16,16}, {140,140}, {220,140}, {320,160}, {104,104},
        {400,260}, {480,260}, {440,280}, {364,224}, {620,390}};
    if (!dc) return FALSE;
    for (unsigned i = 0; i < sizeof(points)/sizeof(points[0]); ++i) {
        DWORD c = color_at(frame, points[i].x, points[i].y);
        COLORREF expected = RGB((c >> 16) & 255, (c >> 8) & 255, c & 255);
        if (GetPixel(dc, origin.x + points[i].x, origin.y + points[i].y) != expected)
            return FALSE;
    }
    return TRUE;
}

/* 115: window closed/geometry changed; 113: client readback missing;
 * 114: screen readback missing. Require both at the SAME sample iteration.
 * Both frames dwell for independent Android texture observation. */
static int observe(HWND window, POINT origin, unsigned frame)
{
    ULONGLONG start = GetTickCount64();
    BOOL client_ok = FALSE, screen_ok = FALSE, both = FALSE;
    do {
        POINT now = {0,0};
        RECT r;
        if (!pump(window) || !ClientToScreen(window, &now) ||
            now.x != origin.x || now.y != origin.y || !GetClientRect(window, &r) ||
            r.right != WIDTH || r.bottom != HEIGHT) return 115;
        HDC client = GetDC(window), screen = GetDC(NULL);
        POINT zero = {0,0};
        client_ok = match_samples(client, zero, frame);
        screen_ok = match_samples(screen, origin, frame);
        if (client) ReleaseDC(window, client);
        if (screen) ReleaseDC(NULL, screen);
        both = client_ok && screen_ok;
        if (both && GetTickCount64() - start >= 2000) return 160;
        Sleep(40);
    } while (GetTickCount64() - start < 6000);
    return !client_ok ? 113 : 114;
}

int WINAPI WinMain(HINSTANCE instance, HINSTANCE previous, LPSTR command, int show)
{
    (void)previous; (void)command; (void)show;
    int result = 150;
    HWND window = NULL;
    HMODULE dll = LoadLibraryW(L"ddraw.dll");
    IDirectDraw7 *dd = NULL;
    IDirectDrawSurface7 *src = NULL, *canvas = NULL, *primary = NULL;
    IDirectDrawPalette *palette = NULL;
    IDirectDrawClipper *clipper = NULL;
    if (!dll) goto done;
    create_ex_fn create = (create_ex_fn)(void *)GetProcAddress(dll, "DirectDrawCreateEx");
    if (!create || FAILED(create(NULL, (void **)&dd, &iid_ddraw7, NULL)) || !dd) goto done;

    result = 151;
    typedef HANDLE (WINAPI *set_dpi_fn)(HANDLE);
    HMODULE user32 = GetModuleHandleW(L"user32.dll");
    set_dpi_fn dpi = user32 ? (set_dpi_fn)(void *)GetProcAddress(user32, "SetThreadDpiAwarenessContext") : NULL;
    if (!dpi || !dpi(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2)) SetProcessDPIAware();
    WNDCLASSW wc = {0};
    wc.lpfnWndProc = window_proc;
    wc.hInstance = instance;
    wc.lpszClassName = L"CharoiteDirectDrawPrimaryV55";
    if (!RegisterClassW(&wc)) goto done;
    window = CreateWindowExW(0, wc.lpszClassName, L"Charoite DirectDraw primary v55",
        WS_POPUP, 40, 40, WIDTH, HEIGHT, NULL, NULL, instance, NULL);
    if (!window) goto done;
    ShowWindow(window, SW_SHOWNORMAL);
    UpdateWindow(window);
    if (!pump(window) || FAILED(IDirectDraw7_SetCooperativeLevel(dd, window, DDSCL_NORMAL))) goto done;
    POINT origin = {0,0};
    RECT client;
    if (!ClientToScreen(window, &origin) || !GetClientRect(window, &client) ||
        client.right != WIDTH || client.bottom != HEIGHT) goto done;

    result = 152;
    DDSURFACEDESC2 d = {0};
    d.dwSize = sizeof(d);
    d.dwFlags = DDSD_CAPS;
    d.ddsCaps.dwCaps = DDSCAPS_PRIMARYSURFACE;
    if (FAILED(IDirectDraw7_CreateSurface(dd, &d, &primary, NULL)) || !primary) goto done;
    result = 153;
    if (FAILED(IDirectDraw7_CreateClipper(dd, 0, &clipper, NULL)) || !clipper ||
        FAILED(IDirectDrawClipper_SetHWnd(clipper, 0, window)) ||
        FAILED(IDirectDrawSurface7_SetClipper(primary, clipper))) goto done;
    result = 154;
    if (FAILED(make_indexed(dd, &src)) || !src ||
        FAILED(make_surface(dd, &canvas, WIDTH, HEIGHT)) || !canvas) goto done;
    PALETTEENTRY entries[256] = {0};
    entries[1] = (PALETTEENTRY){26,175,160,0};
    entries[32] = (PALETTEENTRY){239,139,50,0};
    entries[33] = (PALETTEENTRY){124,64,192,0};
    result = 155;
    if (FAILED(IDirectDraw7_CreatePalette(dd, DDPCAPS_8BIT | DDPCAPS_ALLOW256, entries, &palette, NULL))
        || !palette || FAILED(IDirectDrawSurface7_SetPalette(src, palette)) || !indices(src, TRUE)) goto done;
    RECT from = {0,0,WIDTH,HEIGHT};
    RECT to = {origin.x, origin.y, origin.x + WIDTH, origin.y + HEIGHT};
    for (unsigned frame = 0; frame < 2; ++frame) {
        if (frame) {
            PALETTEENTRY swapped[2] = {entries[33],entries[32]};
            result = 156;
            if (FAILED(IDirectDrawPalette_SetEntries(palette, 0, 32, 2, swapped)) ||
                !check_rgb(canvas,0)) goto done;
        }
        result = 157;
        if (FAILED(IDirectDrawSurface7_Blt(canvas, &from, src, &from, DDBLT_WAIT, NULL))) goto done;
        result = 158;
        if (!indices(src,FALSE) || !check_rgb(canvas,frame)) goto done;
        result = 159;
        if (!pump(window) || FAILED(IDirectDrawSurface7_Blt(primary, &to, canvas, &from, DDBLT_WAIT, NULL))) goto done;
        result = observe(window, origin, frame);
        if (result != 160) goto done;
    }
done:
    if (primary) IDirectDrawSurface7_Release(primary);
    if (clipper) IDirectDrawClipper_Release(clipper);
    if (canvas) IDirectDrawSurface7_Release(canvas);
    if (palette) IDirectDrawPalette_Release(palette);
    if (src) IDirectDrawSurface7_Release(src);
    if (dd) IDirectDraw7_Release(dd);
    if (window) DestroyWindow(window);
    if (dll) FreeLibrary(dll);
    return result;
}
