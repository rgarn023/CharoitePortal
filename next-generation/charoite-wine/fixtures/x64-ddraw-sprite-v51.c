/* v51: original sprite composition fixture, compile-only until a separate
 * owner-authorized fresh prefix. CPU/no3d. Real DirectDraw stretch, color fill,
 * source color key, primary Blt, both DC readbacks; no GDI drawing fallback.
 * Exit 111 is success; Android texture presentation independently checked. */
#define COBJMACROS
#include <windows.h>
#include <ddraw.h>

enum { WIDTH = 640, HEIGHT = 410, SPRITE_W = 80, SPRITE_H = 60 };
#define BASE_RGB 0x001aafa0u
#define KEY_RGB 0x00ff00ffu
#define LEFT_RGB 0x00ef8b32u
#define RIGHT_RGB 0x007c40c0u
typedef HRESULT (WINAPI *create_ex_fn)(GUID *, void **, REFIID, IUnknown *);
static const GUID iid_ddraw7 = {0x15e65ec0,0x3b9c,0x11d2,{0xb9,0x2f,0x00,0x60,0x97,0x97,0xea,0x5b}};

static DWORD sprite_pixel(unsigned x, unsigned y)
{
    if (x < 8 || x >= 72 || y < 8 || y >= 52 ||
        (x >= 32 && x < 48 && y >= 22 && y < 38)) return KEY_RGB;
    return x < 40 ? LEFT_RGB : RIGHT_RGB;
}

static DWORD color_at(unsigned frame, unsigned x, unsigned y)
{
    unsigned left = frame == 0 ? 100 : 360;
    unsigned top = frame == 0 ? 100 : 220;
    if (x < left || x >= left + 2*SPRITE_W || y < top || y >= top + 2*SPRITE_H)
        return BASE_RGB;
    DWORD c = sprite_pixel((x-left)/2, (y-top)/2);
    return c == KEY_RGB ? BASE_RGB : c;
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

/* Every pixel of the source, stretched image, and composed destination
 * is checked; never infer a color-key or stretch pass from a few samples. */
static BOOL surface_pixels(IDirectDrawSurface7 *surface, unsigned width, unsigned height,
                           unsigned mode, unsigned frame)
{
    DDSURFACEDESC2 d = {0};
    d.dwSize = sizeof(d);
    if (FAILED(IDirectDrawSurface7_Lock(surface, NULL, &d,
            DDLOCK_WAIT | (mode ? DDLOCK_READONLY : 0), NULL))) return FALSE;
    BOOL ok = d.lpSurface && d.lPitch >= (LONG)(width * 4) &&
        d.dwWidth == width && d.dwHeight == height &&
        d.ddpfPixelFormat.dwRGBBitCount == 32 &&
        d.ddpfPixelFormat.dwRBitMask == 0x00ff0000 &&
        d.ddpfPixelFormat.dwGBitMask == 0x0000ff00 &&
        d.ddpfPixelFormat.dwBBitMask == 0x000000ff;
    for (unsigned y = 0; ok && y < height; ++y) {
        DWORD *row = (DWORD *)((BYTE *)d.lpSurface + y * d.lPitch);
        for (unsigned x = 0; x < width; ++x) {
            if (mode == 0) row[x] = sprite_pixel(x,y);
            else {
                DWORD expected = mode == 1 ? sprite_pixel(x/2,y/2) :
                                 mode == 2 ? BASE_RGB : color_at(frame,x,y);
                if ((row[x] & 0x00ffffff) != expected) { ok = FALSE; break; }
            }
        }
    }
    return SUCCEEDED(IDirectDrawSurface7_Unlock(surface, NULL)) && ok;
}

static BOOL match_samples(HDC dc, POINT origin, unsigned frame)
{
    static const POINT points[] = {
        {16,16}, {140,140}, {220,140}, {180,160}, {104,104},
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
        if (both && GetTickCount64() - start >= 2000) return 111;
        Sleep(40);
    } while (GetTickCount64() - start < 6000);
    return !client_ok ? 113 : 114;
}

int WINAPI WinMain(HINSTANCE instance, HINSTANCE previous, LPSTR command, int show)
{
    (void)previous; (void)command; (void)show;
    int result = 100;
    HWND window = NULL;
    HMODULE dll = LoadLibraryW(L"ddraw.dll");
    IDirectDraw7 *dd = NULL;
    IDirectDrawSurface7 *src = NULL, *scaled = NULL, *canvas = NULL, *primary = NULL;
    IDirectDrawClipper *clipper = NULL;
    if (!dll) goto done;
    create_ex_fn create = (create_ex_fn)(void *)GetProcAddress(dll, "DirectDrawCreateEx");
    if (!create || FAILED(create(NULL, (void **)&dd, &iid_ddraw7, NULL)) || !dd) goto done;

    result = 101;
    typedef HANDLE (WINAPI *set_dpi_fn)(HANDLE);
    HMODULE user32 = GetModuleHandleW(L"user32.dll");
    set_dpi_fn dpi = user32 ? (set_dpi_fn)(void *)GetProcAddress(user32, "SetThreadDpiAwarenessContext") : NULL;
    if (!dpi || !dpi(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2)) SetProcessDPIAware();
    WNDCLASSW wc = {0};
    wc.lpfnWndProc = window_proc;
    wc.hInstance = instance;
    wc.lpszClassName = L"CharoiteDirectDrawPrimaryV51";
    if (!RegisterClassW(&wc)) goto done;
    window = CreateWindowExW(0, wc.lpszClassName, L"Charoite DirectDraw primary v51",
        WS_POPUP, 40, 40, WIDTH, HEIGHT, NULL, NULL, instance, NULL);
    if (!window) goto done;
    ShowWindow(window, SW_SHOWNORMAL);
    UpdateWindow(window);
    if (!pump(window) || FAILED(IDirectDraw7_SetCooperativeLevel(dd, window, DDSCL_NORMAL))) goto done;
    POINT origin = {0,0};
    RECT client;
    if (!ClientToScreen(window, &origin) || !GetClientRect(window, &client) ||
        client.right != WIDTH || client.bottom != HEIGHT) goto done;

    result = 102;
    DDSURFACEDESC2 d = {0};
    d.dwSize = sizeof(d);
    d.dwFlags = DDSD_CAPS;
    d.ddsCaps.dwCaps = DDSCAPS_PRIMARYSURFACE;
    if (FAILED(IDirectDraw7_CreateSurface(dd, &d, &primary, NULL)) || !primary) goto done;
    result = 103;
    if (FAILED(IDirectDraw7_CreateClipper(dd, 0, &clipper, NULL)) || !clipper ||
        FAILED(IDirectDrawClipper_SetHWnd(clipper, 0, window)) ||
        FAILED(IDirectDrawSurface7_SetClipper(primary, clipper))) goto done;
    result = 104;
    if (FAILED(make_surface(dd, &src, SPRITE_W, SPRITE_H)) || !src ||
        FAILED(make_surface(dd, &scaled, 2*SPRITE_W, 2*SPRITE_H)) || !scaled ||
        FAILED(make_surface(dd, &canvas, WIDTH, HEIGHT)) || !canvas) goto done;
    result = 105;
    if (!surface_pixels(src, SPRITE_W, SPRITE_H, 0, 0)) goto done;
    RECT small = {0,0,SPRITE_W,SPRITE_H};
    RECT large = {0,0,2*SPRITE_W,2*SPRITE_H};
    result = 106;
    if (FAILED(IDirectDrawSurface7_Blt(scaled, &large, src, &small, DDBLT_WAIT, NULL))) goto done;
    result = 107;
    if (!surface_pixels(scaled, 2*SPRITE_W, 2*SPRITE_H, 1, 0)) goto done;
    DDCOLORKEY key = {KEY_RGB, KEY_RGB};
    result = 109;
    if (FAILED(IDirectDrawSurface7_SetColorKey(scaled, DDCKEY_SRCBLT, &key))) goto done;
    RECT from = {0,0,WIDTH,HEIGHT};
    RECT to = {origin.x, origin.y, origin.x + WIDTH, origin.y + HEIGHT};
    for (unsigned frame = 0; frame < 2; ++frame) {
        DDBLTFX fx = {0};
        fx.dwSize = sizeof(fx);
        fx.dwFillColor = BASE_RGB;
        result = 108;
        if (FAILED(IDirectDrawSurface7_Blt(canvas, NULL, NULL, NULL,
                DDBLT_COLORFILL | DDBLT_WAIT, &fx)) ||
            !surface_pixels(canvas, WIDTH, HEIGHT, 2, frame)) goto done;
        LONG x = frame == 0 ? 100 : 360, y = frame == 0 ? 100 : 220;
        RECT sprite = {x,y,x+2*SPRITE_W,y+2*SPRITE_H};
        result = 109;
        if (FAILED(IDirectDrawSurface7_Blt(canvas, &sprite, scaled, &large,
                DDBLT_KEYSRC | DDBLT_WAIT, NULL))) goto done;
        result = 110;
        if (!surface_pixels(canvas, WIDTH, HEIGHT, 3, frame)) goto done;
        result = 112;
        if (!pump(window) || FAILED(IDirectDrawSurface7_Blt(primary, &to, canvas, &from, DDBLT_WAIT, NULL))) goto done;
        result = observe(window, origin, frame);
        if (result != 111) goto done;
    }
done:
    if (primary) IDirectDrawSurface7_Release(primary);
    if (clipper) IDirectDrawClipper_Release(clipper);
    if (canvas) IDirectDrawSurface7_Release(canvas);
    if (scaled) IDirectDrawSurface7_Release(scaled);
    if (src) IDirectDrawSurface7_Release(src);
    if (dd) IDirectDraw7_Release(dd);
    if (window) DestroyWindow(window);
    if (dll) FreeLibrary(dll);
    return result;
}
