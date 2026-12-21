/* Crystal Drift audio. Win32 drives a timed game pause and verifies key recovery. */
#include <string.h>
#define COBJMACROS
#include <windows.h>
#include <ddraw.h>
#include <mmsystem.h>

enum { WIDTH = 640, HEIGHT = 410 };
typedef HRESULT (WINAPI *create_ex_fn)(GUID *, void **, REFIID, IUnknown *);
static const GUID iid_ddraw7 = {0x15e65ec0,0x3b9c,0x11d2,{0xb9,0x2f,0x00,0x60,0x97,0x97,0xea,0x5b}};

enum { LEFT_BIT=1, RIGHT_BIT=2, UP_BIT=4, DOWN_BIT=8, FIRE_BIT=16 };
static BOOL active, ready, finished;
static int fault;
enum { RUNNING=2, PAUSED=1, RESUMED=3 };
static unsigned phase=RUNNING, play_steps, pause_steps, neutral_steps;
static BYTE star;
static DWORD previous;
static unsigned old_hits, old_shots, old_travel;
static unsigned held, shots, hits, travel, tick;
static int px=320, py=338;
static struct { int x,y; } bolts[12];
static int burst[5];
static BYTE pixels[HEIGHT][WIDTH];
static const DWORD colors[] = {
    0x06162e,0x11264a,0x4940ad,0xd6a6ff,0x55f5ec,0xffab43,
    0xff507e,0xfff1c9,0xffffff,0x33265e,0x23cc96,0x9957e8
};

static int bounded(int n,int low,int high) { return n<low ? low : n>high ? high : n; }
static int magnitude(int n) { return n<0 ? -n : n; }
static int target_x(int i) {
    int phase=(tick+24*i)%160;
    return 80+120*i+(40-magnitude(80-phase));
}
static int target_y(int i) { return 76+24*(i%2)+magnitude((int)((tick+9*i)%48)-24); }

/* 25 ms simulation steps, independent of DirectDraw frame cost. */
static void advance(void)
{
    if (phase==PAUSED) {
        ++pause_steps;
        neutral_steps=held ? 0 : neutral_steps+1;
        if (pause_steps>=120 && neutral_steps>=40) phase=RESUMED;
        return;
    }
    if (play_steps || (held&FIRE_BIT)) ++play_steps;
    ++tick;
    int dx=!!(held&RIGHT_BIT)-!!(held&LEFT_BIT), dy=!!(held&DOWN_BIT)-!!(held&UP_BIT);
    int speed=dx && dy ? 4 : 6;
    int x=bounded(px+dx*speed,26,613), y=bounded(py+dy*speed,174,376);
    if (held&FIRE_BIT) travel+=magnitude(px-x)+magnitude(py-y);
    px=x; py=y;
    if ((held&FIRE_BIT) && tick%6==0) {
        int slot=shots++%12;
        bolts[slot].x=px;
        bolts[slot].y=py-20;
    }
    for (int i=0;i<5;i++) if (burst[i]) --burst[i];
    for (int b=0;b<12;b++) {
        if (bolts[b].y<=0) continue;
        bolts[b].y-=12;
        for (int i=0;i<5;i++) {
            if (!burst[i] && magnitude(bolts[b].x-target_x(i))<=26
                    && magnitude(bolts[b].y-target_y(i))<=21) {
                bolts[b].y=0;
                burst[i]=24;
                if (hits<255) ++hits;
                break;
            }
        }
    }
    if (phase==RUNNING && play_steps>=480 && hits && travel>=48 && (held&FIRE_BIT)) {
        phase=PAUSED;
        old_hits=hits;
        old_shots=shots;
        old_travel=travel;
        // A hit after resuming must come from a new shot.
        memset(bolts,0,sizeof(bolts));
    }
    ready=phase==RESUMED && play_steps>=1600 && hits>old_hits
            && travel>=old_travel+48 && shots>=old_shots+3;
}

static void box(int x,int y,int w,int h,BYTE c)
{
    int end=bounded(x+w,0,WIDTH);
    x=bounded(x,0,WIDTH);
    if (x>=end) return;
    for (int j=bounded(y,0,HEIGHT);j<y+h && j<HEIGHT;j++)
        memset(&pixels[j][x],c,end-x);
}

/* Green is the imported score. Cyan counts the live total. */
static void counter(int x,DWORD score,BYTE color)
{
    static const unsigned glyphs[]={075557,026227,071747,071717,055711,074717,074757,071111,075757,075717};
    for (int i=8;i>=0;i--) {
        if (i<6 && !score) break;
        unsigned bits=glyphs[score%10];
        score/=10;
        for (int j=0;j<15;j++) if (bits & (1u<<j))
            box(x+i*16+(2-j%3)*4,20+(4-j/3)*4,4,4,color);
    }
}

static void draw_scene(unsigned frame)
{
    memset(pixels,0,sizeof(pixels));
    for (int i=0;i<7;i++) box(0,16+i*22,WIDTH,21,1);
    for (int i=0;i<112;i++) {
        int x=(i*i*31+57*i+11)%WIDTH, y=16+(i*73+tick*(1+i%3))%380;
        box(x,y,2,2+i%5,i%4 ? 9 : star);
    }
    for (int i=0;i<5;i++) {
        int x=target_x(i),y=target_y(i);
        if (burst[i]) {
            int r=28-burst[i];
            for (int j=-1;j<=1;j++) for (int k=-1;k<=1;k++)
                if (j || k) box(x+j*r-3,y+k*r-3,6,6,r<15 ? 7 : 6);
            continue;
        }
        for (int j=-19;j<=19;j++) {
            int w=26-magnitude(j);
            box(x-w,y+j,2*w,1,j<0 ? 5 : 6);
            box(x-w+4,y+j,w-4,1,j<0 ? 7 : 2);
        }
        box(x-12,y-5,24,10,0);
        box(x-5,y-3,10,6,5);
    }
    for (int b=0;b<12;b++) if (bolts[b].y>0) {
        box(bolts[b].x-4,bolts[b].y,8,17,4);
        box(bolts[b].x-2,bolts[b].y,4,10,8);
    }
    for (int j=-20;j<=16;j++) {
        int w=3+(j+20)*3/5;
        box(px-w,py+j,w,1,3);
        box(px,py+j,w,1,11);
        box(px-w/3,py+j,2*w/3,1,4);
    }
    box(px-6,py-6,13,13,8);
    box(px-5,py+17,10,5+tick%7,5);
    box(0,402,WIDTH,8,9);
    box(0,402,ready ? WIDTH : bounded(play_steps,0,1600)*WIDTH/1600,8,ready ? 10 : phase==PAUSED ? 5 : 4);
    box(150,16,350,28,0);
    counter(162,previous,10);
    counter(338,previous+hits,4);
    box(311,29,15,2,8);
    for (int j=-5;j<=5;j++) box(325-magnitude(j),30+j,3,1,8);

    unsigned seconds=play_steps/40;
    if (seconds>40) seconds=40;
    for (int i=0;i<7;i++) box(558+10*i,30,9,10,(seconds>>i)&1 ? 4 : 2);
    /* Binary telemetry in the top trim. Sample cell interiors at half scale. */
    unsigned long long data=49ull | ((unsigned long long)frame<<6)
        | ((unsigned long long)held<<18) | ((unsigned long long)px<<23)
        | ((unsigned long long)py<<33) | ((unsigned long long)hits<<42)
        | ((unsigned long long)shots<<50) | ((unsigned long long)ready<<60)
        | ((unsigned long long)finished<<61) | ((unsigned long long)phase<<62);
    for (int i=0;i<64;i++) box(i*10,2,9,10,(data>>i)&1 ? 4 : 2);
}

/* Six reusable 25 ms stereo buffers. Keep the v67 synth at 24 kHz,
 * expanding each sample to two frames at the v68 device rate. */
enum { SAMPLES=600, SLOTS=6, LIMIT=4000 };
static unsigned blocks, laser, bell, tone, bass, spark, ring1, ring2;
static short pcm[SLOTS][SAMPLES*4];
static WAVEHDR headers[SLOTS];
static HWAVEOUT output;
static WAVEFORMATEX fmt={WAVE_FORMAT_PCM,2,48000,192000,4,16,0};
static unsigned prepared, submitted;
static BOOL pausedOnce, resumedOnce;

static BOOL completed(unsigned index, unsigned timeout)
{
    ULONGLONG start=GetTickCount64();
    volatile WAVEHDR *h=&headers[index];
    while (!(h->dwFlags & WHDR_DONE)) {
        if (GetTickCount64()-start>=timeout) return FALSE;
        Sleep(1);
    }
    return TRUE;
}

static int open_audio(void)
{
    // A restarted private Wine server may need time to expose its default endpoint.
    for (unsigned attempt=0;attempt<5;attempt++) {
        if (attempt) Sleep(100u<<(attempt-1));
        if (!waveOutGetNumDevs()) {
            if (attempt==4) return 240;
            continue;
        }
        HWAVEOUT candidate=NULL;
        MMRESULT status=waveOutOpen(&candidate,WAVE_MAPPER,&fmt,0,0,CALLBACK_NULL);
        if (!status && candidate) {
            output=candidate;
            break;
        }
        if (attempt==4 || status==WAVERR_BADFORMAT || status==MMSYSERR_INVALPARAM) {
            if (status==WAVERR_BADFORMAT) return 219;
            if (status>=1 && status<=18) return 200+(int)status;
            return 220;
        }
    }
    for (;prepared<SLOTS;prepared++) {
        WAVEHDR *h=&headers[prepared];
        h->lpData=(LPSTR)pcm[prepared];
        h->dwBufferLength=sizeof(pcm[prepared]);
        if (waveOutPrepareHeader(output,h,sizeof(*h))) return 242;
    }
    return waveOutPause(output) ? 243 : 0;
}

static int close_audio(int result)
{
    if (!output) return result;
    if (result==250) {
        if (!pausedOnce || !resumedOnce || submitted<1600 || submitted!=blocks) result=248;
        for (unsigned i=0;i<SLOTS && result==250;i++)
            if (!completed(i,1500)) result=249;
    }
    if (result!=250) waveOutReset(output);
    for (unsigned i=0;i<prepared;i++)
        if (waveOutUnprepareHeader(output,&headers[i],sizeof(WAVEHDR)) && result==250) result=251;
    if (waveOutClose(output) && result==250) result=252;
    return result==250 ? 253 : result;
}

static int triangle(unsigned phase_value)
{
    int n=(int)(phase_value>>16);
    return (n<32768 ? n : 65535-n)-16384;
}
static unsigned increment(unsigned hz) { return hz*178957u; }

static void mix_block(BOOL fired,BOOL hit)
{
    static const unsigned melody[]={
        440,659,880,988, 784,659,523,659, 392,587,784,880, 740,587,494,587,
        349,523,698,880, 1047,880,698,523, 330,494,659,784, 988,784,659,494
    };
    static const unsigned roots[]={110,98,87,82};
    unsigned beat=(blocks/10)%32;
    if (fired) { laser=1800; spark=0; }
    if (hit) { bell=4800; ring1=ring2=0; }
    short *dst=pcm[blocks%SLOTS];
    for (int i=0;i<SAMPLES;i++) {
        int t=(int)(blocks%10)*SAMPLES+i;
        int env=bounded(t*16,0,6000-t);
        tone+=increment(melody[beat]);
        bass+=increment(roots[beat/8]);
        int sample=triangle(tone)*env/40000 + triangle(bass)*env/60000;
        if (laser) {
            spark+=increment(340+laser/2);
            sample+=triangle(spark)*bounded((1800-(int)laser)*15,0,(int)laser)/11000;
            --laser;
        }
        if (bell) {
            ring1+=increment(1319);
            ring2+=increment(1976);
            sample+=(triangle(ring1)+triangle(ring2)/2)*bounded((4800-(int)bell)*30,0,(int)bell)/23500;
            --bell;
        }
        for (int j=0;j<4;j++) dst[4*i+j]=(short)sample;
    }
    ++blocks;
}

static unsigned keyboard(void)
{
    return ((GetKeyState('A')&0x8000)?LEFT_BIT:0) | ((GetKeyState('D')&0x8000)?RIGHT_BIT:0)
        | ((GetKeyState('W')&0x8000)?UP_BIT:0) | ((GetKeyState('S')&0x8000)?DOWN_BIT:0)
        | ((GetKeyState('Z')&0x8000)?FIRE_BIT:0);
}

static LRESULT CALLBACK window_proc(HWND window, UINT message, WPARAM wp, LPARAM lp)
{
    if (message == WM_KEYDOWN || message == WM_KEYUP || message == WM_KILLFOCUS || message == WM_CANCELMODE) {
        if (active && (message==WM_KILLFOCUS || message==WM_CANCELMODE)) fault=236;
        if (active && finished && (message==WM_KEYDOWN || message==WM_KEYUP)) fault=237;
        if (message == WM_KEYDOWN || message == WM_KEYUP) return 0;
    }
    if (message == WM_ERASEBKGND) return 1;
    if (message == WM_PAINT) {
        PAINTSTRUCT ps;
        BeginPaint(window, &ps);
        EndPaint(window, &ps);
        return 0;
    }
    return DefWindowProcW(window, message, wp, lp);
}

static int window_status(HWND window)
{
    MSG msg;
    /* Bound each drain so an input flood cannot prevent timeout. */
    for (unsigned i = 0; i < 128 && PeekMessageW(&msg, NULL, 0, 0, PM_REMOVE); ++i) {
        if (msg.message == WM_QUIT) return 162;
        TranslateMessage(&msg);
        DispatchMessageW(&msg);
    }
    if (!IsWindow(window)) return 163;
    return IsWindowVisible(window) ? 0 : 164;
}

static BOOL pump(HWND window)
{
    return window_status(window)==0;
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

/* Verify that conversion preserves each new indexed source. */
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
        if (write) memcpy(row,pixels[y],WIDTH);
        else if (memcmp(row,pixels[y],WIDTH)) ok=FALSE;
    }
    return SUCCEEDED(IDirectDrawSurface7_Unlock(surface, NULL)) && ok;
}

static BOOL check_rgb(IDirectDrawSurface7 *surface)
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
            if ((row[x] & 0xffffff) != colors[pixels[y][x]]) { ok = FALSE; break; }
    }
    return SUCCEEDED(IDirectDrawSurface7_Unlock(surface, NULL)) && ok;
}

static BOOL match_samples(HDC dc, POINT origin)
{
    POINT points[] = {{4,6},{14,6},{64,6},{624,6},{px,py},{px-10,py+10},{12,404},{620,390}};
    if (!dc) return FALSE;
    for (unsigned i = 0; i < sizeof(points)/sizeof(points[0]); ++i) {
        DWORD c = colors[pixels[points[i].y][points[i].x]];
        COLORREF expected = RGB((c >> 16) & 255, (c >> 8) & 255, c & 255);
        if (GetPixel(dc, origin.x + points[i].x, origin.y + points[i].y) != expected)
            return FALSE;
    }
    return TRUE;
}

/* ClientToScreen transforms its point in place. Always start at client (0,0)
 * even when refreshing an origin that already contains screen coordinates. */
static int client_origin(HWND window, POINT *out)
{
    POINT point={0,0};
    RECT r;
    if (!ClientToScreen(window,&point)) return 116;
    if (!GetClientRect(window,&r)) return 117;
    if (r.right!=WIDTH || r.bottom!=HEIGHT) return 118;
    *out=point;
    return 0;
}

/* Require client and screen readback in the same sample iteration. */
static int observe(HWND window, POINT origin)
{
    ULONGLONG start = GetTickCount64();
    BOOL client_ok = FALSE, screen_ok = FALSE, both = FALSE;
    do {
        POINT now;
        if (!pump(window)) return 115;
        int error=client_origin(window,&now);
        if (error) return error;
        if (now.x!=origin.x || now.y!=origin.y) return 119;
        HDC client = GetDC(window), screen = GetDC(NULL);
        POINT zero = {0,0};
        client_ok = match_samples(client, zero);
        screen_ok = match_samples(screen, origin);
        if (client) ReleaseDC(window, client);
        if (screen) ReleaseDC(NULL, screen);
        both = client_ok && screen_ok;
        if (both && (!finished || GetTickCount64()-start >= 1200)) return 250;
        MsgWaitForMultipleObjectsEx(0, NULL, 15, QS_ALLINPUT, MWMO_INPUTAVAILABLE);
    } while (GetTickCount64() - start < 6000);
    return !client_ok ? 113 : 114;
}

/* Keep the first abnormal presentation, or the last failure. Never
 * advance simulation, audio or the score during a display retry. */
static DWORD presentation[9];
static int present89(HWND window, IDirectDrawSurface7 *primary, IDirectDrawSurface7 *canvas,
                     RECT *from, POINT *origin, unsigned frame)
{
    DWORD row[9]={frame,0,0,0,0,0,0,0,0};
    int status=0;
    for (unsigned attempt=0;attempt<4;attempt++) {
        if (attempt) Sleep(20u<<(attempt-1));
        row[1]=attempt+1;
        status=window_status(window);
        if (status==164 && frame==1 && attempt<3) { row[7]++; continue; }
        if (status) break;
        if (frame==1 || attempt) {
            status=client_origin(window,origin);
            if (status) break;
        }
        RECT to={origin->x,origin->y,origin->x+WIDTH,origin->y+HEIGHT};
        HRESULT hr=IDirectDrawSurface7_Blt(primary,&to,canvas,from,DDBLT_WAIT,NULL);
        if (!row[2]++) row[3]=(DWORD)hr;
        row[4]=(DWORD)hr;
        if (SUCCEEDED(hr)) { status=0; break; }
        status=165;
        if (attempt==3) break;
        if (hr==DDERR_SURFACELOST) {
            row[5]++;
            HRESULT restored=IDirectDrawSurface7_Restore(primary);
            row[6]=(DWORD)restored;
            if (FAILED(restored)) { status=166; break; }
        } else if (hr!=DDERR_WASSTILLDRAWING && hr!=DDERR_SURFACEBUSY &&
                   !(frame==1 && hr==DDERR_GENERIC)) break;
    }
    row[8]=(DWORD)status;
    if (status || !presentation[0] || (row[1]>1 && presentation[1]==1))
        for (unsigned i=0;i<9;i++) presentation[i]=row[i];
    return status;
}

static void save_presentation(void)
{
    if (!presentation[0]) return;
    HANDLE file=CreateFileW(L"C:\\present.bin",GENERIC_WRITE,0,NULL,CREATE_NEW,0,NULL);
    if (file!=INVALID_HANDLE_VALUE) {
        DWORD written=0;
        WriteFile(file,presentation,sizeof(presentation),&written,NULL);
        CloseHandle(file);
    }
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
    wc.lpszClassName = L"CharoiteDirectDrawPrimaryV69";
    if (!RegisterClassW(&wc)) goto done;
    window = CreateWindowExW(0, wc.lpszClassName, L"Charoite DirectDraw primary v69",
        WS_POPUP, 40, 40, WIDTH, HEIGHT, NULL, NULL, instance, NULL);
    if (!window) goto done;
    ShowWindow(window, SW_SHOWNORMAL);
    UpdateWindow(window);
    if (!pump(window) || FAILED(IDirectDraw7_SetCooperativeLevel(dd, window, DDSCL_NORMAL))) goto done;
    POINT origin;
    result=client_origin(window,&origin);
    if (result) goto done;

    /* Wine can show the Win32 window before Android attaches its texture.
     * Only wait briefly: some drivers publish a texture after the first blit. */
    result = 152;
    ULONGLONG began=GetTickCount64();
    DWORD trace[11]={0};
    for (unsigned attempt=0;attempt<4;attempt++) {
        DWORD delay=attempt==0 ? 1200 : 80u<<attempt;
        ULONGLONG deadline=GetTickCount64()+delay;
        do {
            if (!pump(window)) { result=121; goto done; }
            if (!trace[0] && GetFileAttributesW(L"C:\\surface.ready")!=INVALID_FILE_ATTRIBUTES) trace[0]=1;
            if (!attempt && trace[0]) break;
            Sleep(10);
        } while (GetTickCount64()<deadline);
        DDSURFACEDESC2 d = {0};
        d.dwSize = sizeof(d);
        d.dwFlags = DDSD_CAPS;
        d.ddsCaps.dwCaps = DDSCAPS_PRIMARYSURFACE;
        IDirectDrawSurface7 *candidate=NULL;
        HRESULT hr=IDirectDraw7_CreateSurface(dd,&d,&candidate,NULL);
        trace[1]=attempt+1;
        trace[2+2*attempt]=(DWORD)hr;
        trace[3+2*attempt]=(DWORD)(GetTickCount64()-began);
        if (SUCCEEDED(hr) && candidate) { primary=candidate; trace[10]=1; break; }
    }
    HANDLE diag=CreateFileW(L"C:\\primary.bin",GENERIC_WRITE,0,NULL,CREATE_NEW,0,NULL);
    if (diag!=INVALID_HANDLE_VALUE) {
        DWORD written=0;
        WriteFile(diag,trace,sizeof(trace),&written,NULL);
        CloseHandle(diag);
    }
    if (!primary) goto done;
    if (!pump(window)) { result=120; goto done; }
    result=client_origin(window,&origin);
    if (result) goto done;
    result = 153;
    if (FAILED(IDirectDraw7_CreateClipper(dd, 0, &clipper, NULL)) || !clipper ||
        FAILED(IDirectDrawClipper_SetHWnd(clipper, 0, window)) ||
        FAILED(IDirectDrawSurface7_SetClipper(primary, clipper))) goto done;
    result = 154;
    if (FAILED(make_indexed(dd, &src)) || !src ||
        FAILED(make_surface(dd, &canvas, WIDTH, HEIGHT)) || !canvas) goto done;
    PALETTEENTRY entries[256] = {0};
    for (unsigned i=0;i<sizeof(colors)/sizeof(colors[0]);i++)
        entries[i]=(PALETTEENTRY){(BYTE)(colors[i]>>16),(BYTE)(colors[i]>>8),(BYTE)colors[i],0};
    result = 155;
    if (FAILED(IDirectDraw7_CreatePalette(dd, DDPCAPS_8BIT | DDPCAPS_ALLOW256, entries, &palette, NULL))
        || !palette || FAILED(IDirectDrawSurface7_SetPalette(src, palette))) goto done;
    RECT from = {0,0,WIDTH,HEIGHT};

    int opened=open_audio();
    if (opened) { result=opened; goto done; }
    unsigned frame=0;
    ULONGLONG start=GetTickCount64(), last=start, next=start, released=0;
    for (;;) {
        result=window_status(window);
        if (result && !(result==164 && frame==0)) {
            for (unsigned i=1;i<8;i++) presentation[i]=0;
            presentation[0]=frame+1;
            presentation[8]=(DWORD)result;
            goto done;
        }
        if (fault) { result=fault; goto done; }
        ULONGLONG now=GetTickCount64();
        if (now-start>=97000) {
            result=phase==RUNNING ? 231 : phase==PAUSED ? 232 :
                    hits==old_hits ? 233 : !ready ? 234 : 235;
            goto done;
        }
        if (now<next) {
            MsgWaitForMultipleObjectsEx(0,NULL,(DWORD)(next-now),QS_ALLINPUT,MWMO_INPUTAVAILABLE);
            continue;
        }
        next=now+50;
        held=keyboard();
        if (now-last>200) last=now-200;
        while (now-last>=25) {
            unsigned prior=tick, fired=shots, scored=hits;
            advance();
            last+=25;
            if (phase==RESUMED && !resumedOnce) {
                if (!pausedOnce || waveOutRestart(output)) { result=247; goto done; }
                resumedOnce=TRUE;
            }
            if (prior==tick) continue;
            unsigned slot=submitted%SLOTS;
            if (blocks>=LIMIT || (submitted>=SLOTS && !completed(slot,500))) { result=244; goto done; }
            mix_block(shots!=fired,hits!=scored);
            if (waveOutWrite(output,&headers[slot],sizeof(WAVEHDR))) { result=245; goto done; }
            ++submitted;
            if (submitted==4 && waveOutRestart(output)) { result=247; goto done; }
            if (phase==PAUSED && !pausedOnce) {
                if (waveOutPause(output)) { result=246; goto done; }
                pausedOnce=TRUE;
            }
        }
        if (!ready || held) released=0;
        else if (!released) released=now;
        finished=released && now-released>=650;
        draw_scene(++frame);
        result = 161;
        if (!indices(src, TRUE)) goto done;
        result = 157;
        if (FAILED(IDirectDrawSurface7_Blt(canvas, &from, src, &from, DDBLT_WAIT, NULL))) goto done;
        result = 158;
        if (!indices(src,FALSE) || !check_rgb(canvas)) goto done;
        result=present89(window,primary,canvas,&from,&origin,frame);
        if (result) goto done;
        /* Re-establish the isolated desktop routing after the first primary
         * blit and before pumping messages for the visible target. */
        if (!active) {
            SetForegroundWindow(window);
            SetActiveWindow(window);
            SetFocus(window);
            if (GetActiveWindow() != window || GetFocus() != window) { result = 181; goto done; }
        }
        active = TRUE;
        if (frame==1 || frame%20==0 || finished) {
            result=observe(window,origin);
            if (result!=250) goto done;
        }
        if (fault) { result=fault; goto done; }
        if (finished) {
            if (keyboard()) result=237;
            break;
        }
    }
done:
    save_presentation();
    result=close_audio(result);
    active = FALSE;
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

static BOOL read_exact(LPCWSTR path, void *data, DWORD size) {
    HANDLE h=CreateFileW(path,GENERIC_READ,FILE_SHARE_READ,NULL,OPEN_EXISTING,0,NULL);
    if (h==INVALID_HANDLE_VALUE) return FALSE;
    DWORD n=0;
    BOOL ok=GetFileSize(h,NULL)==size && ReadFile(h,data,size,&n,NULL) && n==size;
    return CloseHandle(h) && ok;
}

void entry(void) {
    if (!SetCurrentDirectoryW(L"D:\\CrystalDrift")) ExitProcess(104);
    char config[13];
    if (!read_exact(L"align.dat",config,sizeof(config)) || config[11]!=':' || config[12]!='4') ExitProcess(105);
    star=(BYTE)(config[12]-'0');
    DWORD save[4]={0};
    if (!read_exact(L"first.sav",save,sizeof(save)) || save[0]!=86 || save[1] ||
        !save[2] || save[2]>255 || save[2]!=save[3]) ExitProcess(106);
    DWORD first=save[3];
    if (!read_exact(L"second.sav",save,sizeof(save)) || save[0]!=86 || save[1]!=first ||
        !save[2] || save[2]>255 || save[3]!=first+save[2]) ExitProcess(107);
    DWORD prior=save[3];
    if (!read_exact(L"upgrade.sav",save,sizeof(save)) || save[0]!=87 || save[1]!=prior ||
        !save[2] || save[2]>255 || save[3]!=prior+save[2]) ExitProcess(123);
    previous=save[3];
    if (!read_exact(L"resume.sav",save,sizeof(save)) || save[0]!=88 || save[1]!=previous ||
        !save[2] || save[2]>255 || save[3]!=previous+save[2]) ExitProcess(124);
    previous=save[3];
    if (!read_exact(L"return.sav",save,sizeof(save)) || save[0]!=88 || save[1]!=previous ||
        !save[2] || save[2]>255 || save[3]!=previous+save[2]) ExitProcess(125);
    previous=save[3];
    /* Append a new checkpoint each play. Never replace an earlier score. */
    WCHAR path[]=L"lib000000.sav";
    for (DWORD id=1;;id++) {
        if (id>999999) ExitProcess(126);
        DWORD value=id;
        for (int i=8;i>=3;i--) { path[i]=(WCHAR)('0'+value%10); value/=10; }
        if (GetFileAttributesW(path)==INVALID_FILE_ATTRIBUTES) {
            if (GetLastError()!=ERROR_FILE_NOT_FOUND) ExitProcess(127);
            break;
        }
        if (!read_exact(path,save,sizeof(save)) || save[0]!=89 || save[1]!=previous ||
            !save[2] || save[2]>255 || save[3]!=previous+save[2]) ExitProcess(128);
        previous=save[3];
    }
    DWORD result=WinMain(GetModuleHandleW(NULL),NULL,NULL,SW_SHOW);
    if (result!=253) ExitProcess(result);
    save[0]=89; save[1]=previous; save[2]=hits; save[3]=previous+hits;
    HANDLE h=CreateFileW(path,GENERIC_WRITE,0,NULL,CREATE_NEW,0,NULL);
    if (h==INVALID_HANDLE_VALUE) ExitProcess(108);
    DWORD n=0;
    BOOL ok=WriteFile(h,save,sizeof(save),&n,NULL) && n==sizeof(save) && FlushFileBuffers(h);
    ExitProcess(CloseHandle(h) && ok ? 253 : 109);
}
