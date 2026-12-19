/* v50 compile-only AMD64 probe. Requires a NEW isolated runtime and explicit
 * owner consent. DirectDraw primary Blt only; no GDI painting fallback.
 * 99: two ordered frames verified by both Win32 DCs; Android independently
 * verifies presentation later. CPU renderer=no3d, not a GPU test. */
#define COBJMACROS
#include <windows.h>
#include <ddraw.h>

enum { WIDTH = 640, HEIGHT = 410 };
typedef HRESULT (WINAPI *create_ex_fn)(GUID *, void **, REFIID, IUnknown *);
static const GUID iid_ddraw7 = {0x15e65ec0,0x3b9c,0x11d2,{0xb9,0x2f,0x00,0x60,0x97,0x97,0xea,0x5b}};

static DWORD color_at(unsigned frame, unsigned x, unsigned y)
{
    BOOL patch = x >= 360 && x < 520 && y >= 220 && y < 340;
    return frame == 0 ? (patch ? 0x00ef8b32 : 0x007c40c0)
                      : (patch ? 0x007c40c0 : 0x001aafa0);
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

static HRESULT make_source(IDirectDraw7 *dd, IDirectDrawSurface7 **surface)
{
    DDSURFACEDESC2 d = {0};
    d.dwSize = sizeof(d);
    d.dwFlags = DDSD_CAPS | DDSD_WIDTH | DDSD_HEIGHT | DDSD_PIXELFORMAT;
    d.dwWidth = WIDTH;
    d.dwHeight = HEIGHT;
    d.ddsCaps.dwCaps = DDSCAPS_OFFSCREENPLAIN | DDSCAPS_SYSTEMMEMORY;
    d.ddpfPixelFormat.dwSize = sizeof(d.ddpfPixelFormat);
    d.ddpfPixelFormat.dwFlags = DDPF_RGB;
    d.ddpfPixelFormat.dwRGBBitCount = 32;
    d.ddpfPixelFormat.dwRBitMask = 0x00ff0000;
    d.ddpfPixelFormat.dwGBitMask = 0x0000ff00;
    d.ddpfPixelFormat.dwBBitMask = 0x000000ff;
    return IDirectDraw7_CreateSurface(dd, &d, surface, NULL);
}

static BOOL write_frame(IDirectDrawSurface7 *surface, unsigned frame)
{
    DDSURFACEDESC2 d = {0};
    d.dwSize = sizeof(d);
    if (FAILED(IDirectDrawSurface7_Lock(surface, NULL, &d, DDLOCK_WAIT, NULL))) return FALSE;
    BOOL ok = d.lpSurface && d.lPitch >= WIDTH * 4 &&
        d.dwWidth == WIDTH && d.dwHeight == HEIGHT &&
        d.ddpfPixelFormat.dwRGBBitCount == 32 &&
        d.ddpfPixelFormat.dwRBitMask == 0x00ff0000 &&
        d.ddpfPixelFormat.dwGBitMask == 0x0000ff00 &&
        d.ddpfPixelFormat.dwBBitMask == 0x000000ff;
    for (unsigned y = 0; ok && y < HEIGHT; ++y) {
        DWORD *row = (DWORD *)((BYTE *)d.lpSurface + y * d.lPitch);
        for (unsigned x = 0; x < WIDTH; ++x) row[x] = color_at(frame, x, y);
    }
    return SUCCEEDED(IDirectDrawSurface7_Unlock(surface, NULL)) && ok;
}

static BOOL match_samples(HDC dc, POINT origin, unsigned frame)
{
    static const POINT points[] = {{16,16}, {440,280}, {620,390}};
    if (!dc) return FALSE;
    for (unsigned i = 0; i < sizeof(points)/sizeof(points[0]); ++i) {
        DWORD c = color_at(frame, points[i].x, points[i].y);
        COLORREF expected = RGB((c >> 16) & 255, (c >> 8) & 255, c & 255);
        if (GetPixel(dc, origin.x + points[i].x, origin.y + points[i].y) != expected)
            return FALSE;
    }
    return TRUE;
}

/* 89: window closed/geometry changed; 97: client readback missing;
 * 98: screen readback missing. Require both at the SAME sample iteration.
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
            r.right != WIDTH || r.bottom != HEIGHT) return 89;
        HDC client = GetDC(window), screen = GetDC(NULL);
        POINT zero = {0,0};
        client_ok = match_samples(client, zero, frame);
        screen_ok = match_samples(screen, origin, frame);
        if (client) ReleaseDC(window, client);
        if (screen) ReleaseDC(NULL, screen);
        both = client_ok && screen_ok;
        if (both && GetTickCount64() - start >= 2000) return 99;
        Sleep(40);
    } while (GetTickCount64() - start < 6000);
    return !client_ok ? 97 : 98;
}

int WINAPI WinMain(HINSTANCE instance, HINSTANCE previous, LPSTR command, int show)
{
    (void)previous; (void)command; (void)show;
    int result = 90;
    HWND window = NULL;
    HMODULE dll = LoadLibraryW(L"ddraw.dll");
    IDirectDraw7 *dd = NULL;
    IDirectDrawSurface7 *src = NULL, *primary = NULL;
    IDirectDrawClipper *clipper = NULL;
    if (!dll) goto done;
    create_ex_fn create = (create_ex_fn)(void *)GetProcAddress(dll, "DirectDrawCreateEx");
    if (!create || FAILED(create(NULL, (void **)&dd, &iid_ddraw7, NULL)) || !dd) goto done;

    result = 91;
    typedef HANDLE (WINAPI *set_dpi_fn)(HANDLE);
    HMODULE user32 = GetModuleHandleW(L"user32.dll");
    set_dpi_fn dpi = user32 ? (set_dpi_fn)(void *)GetProcAddress(user32, "SetThreadDpiAwarenessContext") : NULL;
    if (!dpi || !dpi(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2)) SetProcessDPIAware();
    WNDCLASSW wc = {0};
    wc.lpfnWndProc = window_proc;
    wc.hInstance = instance;
    wc.lpszClassName = L"CharoiteDirectDrawPrimaryV50";
    if (!RegisterClassW(&wc)) goto done;
    window = CreateWindowExW(0, wc.lpszClassName, L"Charoite DirectDraw primary v50",
        WS_POPUP, 40, 40, WIDTH, HEIGHT, NULL, NULL, instance, NULL);
    if (!window) goto done;
    ShowWindow(window, SW_SHOWNORMAL);
    UpdateWindow(window);
    if (!pump(window) || FAILED(IDirectDraw7_SetCooperativeLevel(dd, window, DDSCL_NORMAL))) goto done;
    POINT origin = {0,0};
    RECT client;
    if (!ClientToScreen(window, &origin) || !GetClientRect(window, &client) ||
        client.right != WIDTH || client.bottom != HEIGHT) goto done;

    result = 92;
    DDSURFACEDESC2 d = {0};
    d.dwSize = sizeof(d);
    d.dwFlags = DDSD_CAPS;
    d.ddsCaps.dwCaps = DDSCAPS_PRIMARYSURFACE;
    if (FAILED(IDirectDraw7_CreateSurface(dd, &d, &primary, NULL)) || !primary) goto done;
    result = 93;
    if (FAILED(IDirectDraw7_CreateClipper(dd, 0, &clipper, NULL)) || !clipper ||
        FAILED(IDirectDrawClipper_SetHWnd(clipper, 0, window)) ||
        FAILED(IDirectDrawSurface7_SetClipper(primary, clipper))) goto done;
    result = 94;
    if (FAILED(make_source(dd, &src)) || !src) goto done;
    RECT from = {0,0,WIDTH,HEIGHT};
    RECT to = {origin.x, origin.y, origin.x + WIDTH, origin.y + HEIGHT};
    for (unsigned frame = 0; frame < 2; ++frame) {
        result = 95;
        if (!write_frame(src, frame)) goto done;
        result = 96;
        if (!pump(window) || FAILED(IDirectDrawSurface7_Blt(primary, &to, src, &from, DDBLT_WAIT, NULL)))
            goto done;
        result = observe(window, origin, frame);
        if (result != 99) goto done;
    }
done:
    if (primary) IDirectDrawSurface7_Release(primary);
    if (clipper) IDirectDrawClipper_Release(clipper);
    if (src) IDirectDrawSurface7_Release(src);
    if (dd) IDirectDraw7_Release(dd);
    if (window) DestroyWindow(window);
    if (dll) FreeLibrary(dll);
    return result;
}
