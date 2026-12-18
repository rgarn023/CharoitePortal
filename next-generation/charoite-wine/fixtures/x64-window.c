#define WIN32_LEAN_AND_MEAN
#include <windows.h>

static const COLORREF paint_color = RGB(124, 64, 192);

#ifdef CHAROITE_INPUT
static BOOL pressed, clicked, saw_down, saw_up, inside_down, inside_up, lost_capture;
/* Fixed-size, test-only evidence in the fresh one-shot C drive.
 * No user paths, key data or screenshots are recorded. */
static struct {
    DWORD tag;
    RECT before, after, client;
    POINT down, up, origin;
    DWORD flags;
} coords;

static void save_coords(void)
{
    DWORD written;
    HANDLE out = CreateFileW(L"C:\\charoite-input.coords", GENERIC_WRITE, 0, NULL, CREATE_NEW,
                             FILE_ATTRIBUTE_NORMAL, NULL);
    if (out == INVALID_HANDLE_VALUE) return;
    coords.tag = 0x37335643;
    WriteFile(out, &coords, sizeof(coords), &written, NULL);
    CloseHandle(out);
}

static const COLORREF response_color = RGB(16, 192, 160);
#endif


#ifdef CHAROITE_FORM
static HWND field, first, verify, pressed_target, released_target;
static HWND popup, confirm;
static BOOL open_pending, close_pending, returned, popup_focused;
static unsigned popup_error, popup_cycles;
#define REQUIRED_POPUP_CYCLES 2u
static BOOL first_ok, pre_captured, other_target, out_of_order;
static BOOL resized;
static const COLORREF resize_color = RGB(240, 128, 32);
#define ANIMATION_FRAMES 6u
static unsigned animation_step;
static const COLORREF sprite_color = RGB(224, 48, 112);
/* v40 isolates text shaping from key translation in the minimal display
 * runtime. This subclass supports just digits and backspace. It never
 * sets the answer or manufactures key, character or button messages. */
static WNDPROC original_edit;
static WCHAR digits[3];
static unsigned length, trace_count;
static HANDLE trace_file = INVALID_HANDLE_VALUE;

static void mark(char stage)
{
    DWORD written;
    if (trace_file != INVALID_HANDLE_VALUE && trace_count++ < 96)
        WriteFile(trace_file, &stage, 1, &written, NULL);
}

/* GDI glyphs for the small test vocabulary, independent of installed fonts. */
static void label(HDC dc, RECT area, const WCHAR *text, int scale, HBRUSH ink)
{
    static const WCHAR alphabet[] = L"0123456789ENTRVIFYDAPOK";
    static const BYTE rows[][7] = {
        {14,17,19,21,25,17,14},{4,12,4,4,4,4,14},{14,17,1,2,4,8,31},
        {30,1,1,14,1,1,30},{2,6,10,18,31,2,2},{31,16,16,30,1,1,30},
        {14,16,16,30,17,17,14},{31,1,2,4,8,8,8},{14,17,17,14,17,17,14},
        {14,17,17,15,1,1,14},{31,16,16,30,16,16,31},{17,25,25,21,19,19,17},
        {31,4,4,4,4,4,4},{30,17,17,30,20,18,17},{17,17,17,17,17,10,4},
        {14,4,4,4,4,4,14},{31,16,16,30,16,16,16},{17,17,10,4,4,4,4},
        {30,17,17,17,17,17,30},{14,17,17,31,17,17,17},{30,17,17,30,16,16,16},
        {14,17,17,17,17,17,14},{17,18,20,24,20,18,17}
    };
    int count = lstrlenW(text);
    int left = (area.left + area.right - (6 * count - 1) * scale) / 2;
    int top = (area.top + area.bottom - 7 * scale) / 2;
    for (int n = 0; n < count; n++, left += 6 * scale) {
        int i = 0;
        while (alphabet[i] && alphabet[i] != text[n]) ++i;
        if (!alphabet[i]) continue;
        for (int y = 0; y < 7; y++) for (int x = 0; x < 5; x++) {
            if (!(rows[i][y] & (16 >> x))) continue;
            RECT cell = {left+x*scale, top+y*scale, left+(x+1)*scale, top+(y+1)*scale};
            FillRect(dc, &cell, ink);
        }
    }
}

static LRESULT CALLBACK numeric_edit(HWND hwnd, UINT msg, WPARAM key, LPARAM data)
{
    switch (msg) {
    case WM_KEYDOWN: case WM_KEYUP:
        return 0; /* TranslateMessage already ran in the pump. */
    case WM_CHAR:
        mark('C');
        if (key == VK_BACK && length) --length;
        else if (key >= '0' && key <= '9' && length < 2) digits[length++] = (WCHAR)key;
        digits[length] = 0;
        InvalidateRect(hwnd, NULL, FALSE);
        mark('E');
        return 0;
    case WM_GETTEXTLENGTH: return length;
    case WM_GETTEXT:
        if (!key || !data) return 0;
        lstrcpynW((WCHAR *)data, digits, key > 3 ? 3 : (int)key);
        return key > length ? length : key - 1;
    case WM_PAINT: {
        PAINTSTRUCT ps;
        RECT r;
        HDC dc = BeginPaint(hwnd, &ps);
        GetClientRect(hwnd, &r);
        FillRect(dc, &r, (HBRUSH)GetStockObject(WHITE_BRUSH));
        label(dc, r, digits, 9, (HBRUSH)GetStockObject(BLACK_BRUSH));
        EndPaint(hwnd, &ps);
        return 0;
    }
    }
    return CallWindowProcW(original_edit, hwnd, msg, key, data);
}
static unsigned held_keys, released_keys;
static BOOL saw_digit, saw_release, button_command, button_down, button_up;
static BOOL correct_text(void)
{
    WCHAR text[4];
    return field && GetWindowTextW(field, text, 4) == 2 && text[0] == '4' && text[1] == '2';
}

static void create_form(HWND parent, HINSTANCE module)
{
    field = CreateWindowExW(WS_EX_CLIENTEDGE, L"EDIT", L"",
            WS_CHILD | WS_VISIBLE | WS_TABSTOP | ES_NUMBER | ES_CENTER | ES_AUTOHSCROLL,
            40, 104, 560, 102, parent, (HMENU)101, module, NULL);
    first = CreateWindowExW(0, L"BUTTON", L"1",
            WS_CHILD | WS_VISIBLE | WS_TABSTOP | BS_OWNERDRAW,
            40, 240, 264, 130, parent, (HMENU)103, module, NULL);
    verify = CreateWindowExW(0, L"BUTTON", L"2",
            WS_CHILD | WS_VISIBLE | WS_TABSTOP | BS_OWNERDRAW,
            336, 240, 264, 130, parent, (HMENU)102, module, NULL);
    if (!field || !first || !verify) ExitProcess(54);
    trace_file = CreateFileW(L"C:\\charoite-form.steps", GENERIC_WRITE, FILE_SHARE_READ, NULL,
                             CREATE_NEW, FILE_ATTRIBUTE_NORMAL, NULL);
    original_edit = (WNDPROC)SetWindowLongPtrW(field, GWLP_WNDPROC, (LONG_PTR)numeric_edit);
    if (!original_edit) ExitProcess(54);
    SetFocus(field);
    mark(GetFocus() == field ? 'F' : 'N');
    RedrawWindow(parent, NULL, NULL, RDW_INVALIDATE | RDW_ALLCHILDREN | RDW_UPDATENOW);
}

static void observe_input(const MSG *msg)
{
    if (msg->hwnd == field && msg->wParam >= '0' && msg->wParam <= '9') {
        unsigned bit = 1u << (msg->wParam - '0');
        if (msg->message == WM_KEYDOWN) {
            saw_digit = TRUE;
            held_keys |= bit;
            released_keys &= ~bit;
        }
        if (msg->message == WM_KEYUP && (held_keys & bit)) {
            released_keys |= bit;
            held_keys &= ~bit;
        }
        const unsigned required = (1u << 4) | (1u << 2);
        saw_release = (released_keys & required) == required;
    }
    if (msg->message != WM_LBUTTONDOWN && msg->message != WM_LBUTTONUP) return;
    HWND target = msg->hwnd;
    BOOL down = msg->message == WM_LBUTTONDOWN;
    released_target = NULL;
    if (down) {
        pressed_target = NULL;
        button_down = button_up = button_command = FALSE;
    }
    if (!target || (popup ? target != confirm : (target != first && target != verify))) {
        mark('X');
        other_target = TRUE;
        pressed_target = NULL;
        return;
    }
    RECT bounds = {0};
    POINT p = {(short)LOWORD(msg->lParam), (short)HIWORD(msg->lParam)};
    BOOL inside = GetClientRect(target, &bounds) && PtInRect(&bounds, p);
    coords.client = bounds;
    coords.origin = (POINT){0, 0};
    ClientToScreen(target, &coords.origin);
    if (down) {
        coords.down = p;
        mark(target == confirm ? 'Y' : target == first ? 'L' : 'R');
        /* A standard BUTTON may capture during its own WM_LBUTTONDOWN.
         * Check before dispatch to test Wine's original target selection. */
        if (GetCapture() != NULL) {
            mark('K');
            pre_captured = TRUE;
            return;
        }
        button_down = inside;
        if (inside) pressed_target = target;
    } else {
        coords.up = p;
        button_up = inside && pressed_target == target;
        pressed_target = NULL;
        if (button_up) released_target = target;
        mark(button_up ? 'P' : 'M');
    }
}
#endif

static LRESULT CALLBACK window_proc(HWND window, UINT message, WPARAM wparam, LPARAM lparam)
{
#ifdef CHAROITE_FORM
    if (message == WM_DRAWITEM && (wparam == 102 || wparam == 103 || wparam == 104)) {
        DRAWITEMSTRUCT *item = (DRAWITEMSTRUCT *)lparam;
        FillRect(item->hDC, &item->rcItem, (HBRUSH)GetStockObject(
            item->itemState & ODS_SELECTED ? GRAY_BRUSH : LTGRAY_BRUSH));
        label(item->hDC, item->rcItem, wparam == 104 ? L"OK" : wparam == 103 ? L"1" : L"2", 10, (HBRUSH)GetStockObject(BLACK_BRUSH));
        return TRUE;
    }
    if (message == WM_COMMAND && HIWORD(wparam) == BN_CLICKED && lparam &&
            ((window == popup && (HWND)lparam == confirm && LOWORD(wparam) == 104) ||
             ((HWND)lparam == first && LOWORD(wparam) == 103) ||
             ((HWND)lparam == verify && LOWORD(wparam) == 102))) {
        BOOL paired = released_target == (HWND)lparam;
        released_target = NULL;
        button_command = TRUE;
        mark('B');
        if (paired && saw_digit && saw_release && button_up && correct_text()) {
            if ((HWND)lparam == first && !popup && !open_pending &&
                    (!first_ok || (returned && popup_cycles < REQUIRED_POPUP_CYCLES))) {
                first_ok = TRUE;
                returned = FALSE;
                popup_focused = FALSE;
                mark('1');
                open_pending = TRUE;
            } else if (window == popup && (HWND)lparam == confirm && first_ok && popup_focused) {
                mark('O');
                close_pending = TRUE;
            } else if (first_ok && returned && !popup && popup_cycles == REQUIRED_POPUP_CYCLES &&
                       (HWND)lparam == verify && GetActiveWindow() == window) {
                mark('2');
                clicked = TRUE;
            } else out_of_order = TRUE;
        } else if (!first_ok) SetFocus(field);
        return 0;
    }
#elif defined(CHAROITE_INPUT)
    if (message == WM_CAPTURECHANGED || message == WM_CANCELMODE) {
        pressed = FALSE;
        lost_capture = TRUE;
    }
    if (message == WM_LBUTTONDOWN || message == WM_LBUTTONUP) {
        RECT bounds;
        POINT p = {(short)LOWORD(lparam), (short)HIWORD(lparam)};
        BOOL have_bounds = GetClientRect(window, &bounds);
        BOOL inside = have_bounds && PtInRect(&bounds, p);
        if (have_bounds) coords.client = bounds;
        if (message == WM_LBUTTONDOWN) coords.down = p;
        else coords.up = p;
        if (message == WM_LBUTTONDOWN) {
            saw_down = TRUE;
            inside_down |= inside;
            pressed = inside;
        } else {
            saw_up = TRUE;
            inside_up |= inside;
            if (pressed && inside) clicked = TRUE;
            pressed = FALSE;
        }
        return 0;
    }
#endif
    if (message == WM_PAINT) {
        PAINTSTRUCT paint;
        HDC dc = BeginPaint(window, &paint);
        RECT client;
        GetClientRect(window, &client);
#ifdef CHAROITE_INPUT
        COLORREF color = clicked ? response_color : paint_color;
#ifdef CHAROITE_FORM
        if (window == popup) color = RGB(32, 104, 224);
#endif
        HBRUSH brush = CreateSolidBrush(color);
#else
        HBRUSH brush = CreateSolidBrush(paint_color);
#endif
        if (brush) {
            FillRect(dc, &client, brush);
            DeleteObject(brush);
        }
#ifdef CHAROITE_FORM
        if (resized && window != popup) {
            /* Paint only into the newly exposed lower/right region. */
            RECT patch = {656, 420, 720, 480};
            HBRUSH ink = CreateSolidBrush(resize_color);
            if (ink) { FillRect(dc, &patch, ink); DeleteObject(ink); }
            if (animation_step && animation_step <= ANIMATION_FRAMES) {
                LONG x = 96 + 100 * (animation_step - 1);
                RECT sprite = {x - 28, 424, x + 28, 472};
                HBRUSH moving = CreateSolidBrush(sprite_color);
                if (moving) { FillRect(dc, &sprite, moving); DeleteObject(moving); }
            }
        }
        RECT title = {110, 0, 530, 96};
        if (window == popup) title = (RECT){90, 0, 390, 88};
        label(dc, title, window == popup ? L"TAP OK" : clicked ? L"42 VERIFIED" :
              returned ? (popup_cycles < REQUIRED_POPUP_CYCLES ? L"TAP 1" : L"TAP 2") : L"ENTER 42", 6, (HBRUSH)GetStockObject(WHITE_BRUSH));
#endif
        EndPaint(window, &paint);
        return 0;
    }
    return DefWindowProcW(window, message, wparam, lparam);
}

/* Direct client-DC repaint is a recovery for an Android driver that
 * delivers the window surface but misses the first WM_PAINT invalidation.
 * It still uses standard GDI; it never writes into an Android surface
 * directly and does not weaken the two independent GetPixel gates. */
static void repaint_client_dc(HWND window)
{
    RECT client;
    HDC dc = GetDC(window);
    if (!dc) return;
    if (GetClientRect(window, &client))
    {
        HBRUSH brush = CreateSolidBrush(paint_color);
        if (brush)
        {
            FillRect(dc, &client, brush);
            DeleteObject(brush);
        }
    }
    GdiFlush();
    ReleaseDC(window, dc);
}

#ifdef CHAROITE_FORM
/* Change windows after the native button has finished dispatching the click. */
static void transition_popup(HWND parent, HINSTANCE module)
{
    if (open_pending) {
        open_pending = FALSE;
        popup = CreateWindowExW(0, L"CharoiteWine29WindowSmoke", L"Confirm",
                WS_POPUP | WS_CLIPCHILDREN, 120, 115, 480, 260, parent, NULL, module, NULL);
        if (!popup || GetWindow(popup, GW_OWNER) != parent) { popup_error = 69; return; }
        confirm = CreateWindowExW(0, L"BUTTON", L"OK",
                WS_CHILD | WS_VISIBLE | WS_TABSTOP | BS_OWNERDRAW,
                80, 88, 320, 130, popup, (HMENU)104, module, NULL);
        if (!confirm) { popup_error = 69; return; }
        mark('V');
        ShowWindow(popup, SW_SHOWNORMAL);
        EnableWindow(parent, FALSE);
        SetActiveWindow(popup);
        SetFocus(confirm);
        popup_focused = GetActiveWindow() == popup && GetFocus() == confirm;
        if (!popup_focused) { popup_error = 70; return; }
        mark('I');
        RedrawWindow(popup, NULL, NULL, RDW_INVALIDATE | RDW_ALLCHILDREN | RDW_UPDATENOW);
        GdiFlush();
    } else if (close_pending) {
        close_pending = FALSE;
        EnableWindow(parent, TRUE);
        SetActiveWindow(parent);
        if (!DestroyWindow(confirm) || !DestroyWindow(popup) || IsWindow(popup)) {
            popup_error = 72;
            return;
        }
        popup = confirm = NULL;
        mark('J');
        SetActiveWindow(parent);
        HWND next_button = popup_cycles + 1 < REQUIRED_POPUP_CYCLES ? first : verify;
        SetFocus(next_button);
        if (GetActiveWindow() != parent || GetFocus() != next_button || !IsWindowEnabled(parent)) {
            popup_error = 73;
            return;
        }
        ++popup_cycles;
        returned = TRUE;
        mark('F');
        RedrawWindow(parent, NULL, NULL, RDW_INVALIDATE | RDW_ALLCHILDREN | RDW_UPDATENOW);
        GdiFlush();
    }
}

static BOOL close_form(HWND parent)
{
    MSG msg;
    mark('Q');
    if (popup) {
        EnableWindow(parent, TRUE);
        if (IsWindow(confirm)) DestroyWindow(confirm);
        if (IsWindow(popup)) DestroyWindow(popup);
        popup = confirm = NULL;
    }
    SetFocus(NULL);
    BOOL clean = SetWindowLongPtrW(field, GWLP_WNDPROC, (LONG_PTR)original_edit) != 0;
    if (clean) mark('S');
    /* Reverse creation order. The controls paint into the still-live parent. */
    BOOL right_closed = DestroyWindow(verify);
    BOOL left_closed = DestroyWindow(first);
    BOOL field_closed = DestroyWindow(field);
    if (right_closed && left_closed && field_closed) mark('A');
    else clean = FALSE;
    GdiFlush();
    if (DestroyWindow(parent)) mark('H');
    else clean = FALSE;
    /* Allow pending driver events to run before process teardown. */
    DWORD start = GetTickCount();
    do {
        for (unsigned n = 0; n < 32 && PeekMessageW(&msg, NULL, 0, 0, PM_REMOVE); ++n) {
            if (msg.message == WM_QUIT) break;
            TranslateMessage(&msg);
            DispatchMessageW(&msg);
        }
        MsgWaitForMultipleObjectsEx(0, NULL, 15, QS_ALLINPUT, MWMO_INPUTAVAILABLE);
    } while (GetTickCount() - start < 200);
    mark('W');
    if (IsWindow(parent) || IsWindow(verify) || IsWindow(first) || IsWindow(field)) clean = FALSE;
    mark('Z');
    if (trace_file != INVALID_HANDLE_VALUE) CloseHandle(trace_file);
    return clean;
}
#endif

void fixture_entry(void)
{
#ifdef CHAROITE_INPUT
    /* Match Android physical pixels throughout the input and paint checks. */
    typedef HANDLE (WINAPI *set_dpi_fn)(HANDLE);
    HMODULE user32 = GetModuleHandleW(L"user32.dll");
    set_dpi_fn set_thread_dpi = user32 ?
        (set_dpi_fn)GetProcAddress(user32, "SetThreadDpiAwarenessContext") : NULL;
    if (!set_thread_dpi || !set_thread_dpi(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2))
        SetProcessDPIAware();
#endif
    HINSTANCE instance = GetModuleHandleW(NULL);
    WNDCLASSW window_class = {0};
    window_class.lpfnWndProc = window_proc;
    window_class.hInstance = instance;
    window_class.lpszClassName = L"CharoiteWine29WindowSmoke";
    if (!RegisterClassW(&window_class))
        ExitProcess(11);

    HWND window = CreateWindowExW(0, window_class.lpszClassName,
        L"Charoite Portal x64 window test", WS_POPUP,
#ifdef CHAROITE_FORM
        40, 40, 640, 410, NULL, NULL, instance, NULL);
#else
        80, 80, 360, 220, NULL, NULL, instance, NULL);
#endif
    if (!window)
        ExitProcess(12);

    ShowWindow(window, SW_SHOWNORMAL);

    POINT sample = {16, 16};

    COLORREF pixel = CLR_INVALID;
    COLORREF client_pixel = CLR_INVALID;
    BOOL sampled_screen = FALSE;
    for (unsigned attempt = 0; attempt < 100; ++attempt) {
        MSG message;
        while (PeekMessageW(&message, NULL, 0, 0, PM_REMOVE)) {
            TranslateMessage(&message);
            DispatchMessageW(&message);
        }
        RECT client;
        if (GetClientRect(window, &client) && client.right > 16 && client.bottom > 16
            && IsWindowVisible(window)) {
            sample = (POINT){16, 16};
            if (!ClientToScreen(window, &sample))
                ExitProcess(13);
            InvalidateRect(window, NULL, FALSE);
            UpdateWindow(window);
            /* Repaint through the HWND client DC if a normal WM_PAINT
             * has still not made pixels visible. Never synthesize a pass. */
            if (attempt == 0 || attempt == 20 || attempt == 60)
                repaint_client_dc(window);
            GdiFlush();
            HDC client_dc = GetDC(window);
            if (client_dc) {
                client_pixel = GetPixel(client_dc, 16, 16);
                ReleaseDC(window, client_dc);
            } else {
                client_pixel = CLR_INVALID;
            }

            /* Acquire the desktop DC after repaint so the probe samples the
             * current desktop geometry and visible region on each retry. */
            HDC screen = GetDC(NULL);
            if (screen) {
                sampled_screen = TRUE;
                pixel = GetPixel(screen, sample.x, sample.y);
                ReleaseDC(NULL, screen);
            } else {
                pixel = CLR_INVALID;
            }
            if (pixel == paint_color && client_pixel == paint_color)
                break;
        }
        Sleep(50);
    }
    if (!sampled_screen) {
        DestroyWindow(window);
        ExitProcess(14);
    }
    if (pixel != paint_color || client_pixel != paint_color || !IsWindowVisible(window)) {
        /* Distinguish client painting from desktop readback; never count
         * either one alone as a passed Windows display test.
         * 15 = neither pixel matched, 16 = client only, 17 = screen only. */
        unsigned code = client_pixel == paint_color ? 16
            : pixel == paint_color ? 17 : 15;
        DestroyWindow(window);
        ExitProcess(code);
    }

#ifdef CHAROITE_INPUT
    /* The Android host already limits forwarding to this one visible surface.
     * Capture only during the bounded interactive phase. */
    SetForegroundWindow(window);
    SetFocus(window);
    /* The Android display is published asynchronously, after desktop startup.
     * Refresh this isolated desktop's cursor bounds after the first real frame. */
    if (GetClipCursor(&coords.before)) coords.flags |= 1;
    if (ClipCursor(NULL)) coords.flags |= 2;
    if (GetClipCursor(&coords.after)) coords.flags |= 4;
    if (ClientToScreen(window, &coords.origin)) coords.flags |= 8;
#ifdef CHAROITE_FORM
    SetWindowLongW(window, GWL_STYLE, GetWindowLongW(window, GWL_STYLE) | WS_CLIPCHILDREN);
    create_form(window, instance);
#else
    SetCapture(window);
    BOOL captured = GetCapture() == window;
#endif
    DWORD deadline_start = GetTickCount();
#ifdef CHAROITE_FORM
    const DWORD timeout = 60000;
    DWORD last_popup_paint = 0;
#else
    const DWORD timeout = 20000;
#endif
    while (GetTickCount() - deadline_start < timeout) {
        MSG msg;
        while (PeekMessageW(&msg, NULL, 0, 0, PM_REMOVE)) {
#ifdef CHAROITE_FORM
            BOOL digit_down = msg.hwnd == field && msg.message == WM_KEYDOWN;
            if (digit_down) mark('D');
            if (msg.hwnd == field && msg.message == WM_KEYUP) mark('U');
            observe_input(&msg);
#endif
            TranslateMessage(&msg);
#ifdef CHAROITE_FORM
            if (digit_down) mark('T');
#endif
            DispatchMessageW(&msg);
#ifdef CHAROITE_FORM
            if (open_pending || close_pending) transition_popup(window, instance);
            if (popup_error) break;
#endif
        }
#ifdef CHAROITE_FORM
        if (popup_error) break;
        /* A new Android surface can arrive after the initial Win32 paint. */
        if (popup && GetTickCount() - last_popup_paint >= 240) {
            RedrawWindow(popup, NULL, NULL, RDW_INVALIDATE | RDW_ALLCHILDREN | RDW_UPDATENOW);
            GdiFlush();
            last_popup_paint = GetTickCount();
        }
#endif
        if (clicked) {
            InvalidateRect(window, NULL, FALSE);
            UpdateWindow(window);
            GdiFlush();
            HDC client = GetDC(window);
            COLORREF result = client ? GetPixel(client, 16, 16) : CLR_INVALID;
            if (client) ReleaseDC(window, client);
            HDC desktop = GetDC(NULL);
            COLORREF visible = desktop ? GetPixel(desktop, sample.x, sample.y) : CLR_INVALID;
            if (desktop) ReleaseDC(NULL, desktop);
            if (result == response_color && visible == response_color && IsWindowVisible(window)) {
                if (GetCapture() == window) ReleaseCapture();
                save_coords();
#ifdef CHAROITE_FORM
                mark('G');
#endif
                /* Wine flushes dirty window surfaces while servicing messages.
                 * Keep the HWND live through multiple presentation cycles. */
                DWORD started = GetTickCount();
                DWORD next_paint = 0;
                while (GetTickCount() - started < 2200 && IsWindowVisible(window)) {
                    DWORD elapsed = GetTickCount() - started;
                    if (elapsed >= next_paint) {
                        InvalidateRect(window, NULL, FALSE);
                        UpdateWindow(window);
                        GdiFlush();
                        next_paint = elapsed + 160;
                    }
                    for (unsigned n = 0; n < 32 && PeekMessageW(&msg, NULL, 0, 0, PM_REMOVE); ++n) {
                        TranslateMessage(&msg);
                        DispatchMessageW(&msg);
                    }
                    MsgWaitForMultipleObjectsEx(0, NULL, 20, QS_ALLINPUT, MWMO_INPUTAVAILABLE);
                }
#ifdef CHAROITE_FORM
                /* Retain the same HWND; move and grow only after the original
                 * teal frame had a full live presentation interval. */
                resized = TRUE;
                if (!SetWindowPos(window, NULL, 64, 70, 720, 480,
                                  SWP_NOZORDER | SWP_NOACTIVATE)) {
                    close_form(window); ExitProcess(75);
                }
                RECT moved, grown;
                if (!GetWindowRect(window, &moved) || moved.left != 64 || moved.top != 70 ||
                    !GetClientRect(window, &grown) || grown.right != 720 || grown.bottom != 480) {
                    close_form(window); ExitProcess(75);
                }
                mark('r');
                BOOL verified = FALSE;
                started = GetTickCount();
                DWORD verified_at = 0;
                while ((verified ? GetTickCount() - verified_at < 2200 :
                       GetTickCount() - started < 5000) && IsWindowVisible(window)) {
                    InvalidateRect(window, NULL, FALSE);
                    UpdateWindow(window);
                    GdiFlush();
                    POINT patch = {700, 450};
                    POINT teal = {16, 16};
                    if (!ClientToScreen(window, &patch) || !ClientToScreen(window, &teal)) break;
                    HDC local = GetDC(window);
                    HDC screen = GetDC(NULL);
                    BOOL match = local && screen && GetPixel(local, 700, 450) == resize_color &&
                        GetPixel(screen, patch.x, patch.y) == resize_color &&
                        GetPixel(local, 16, 16) == response_color &&
                        GetPixel(screen, teal.x, teal.y) == response_color;
                    if (local) ReleaseDC(window, local);
                    if (screen) ReleaseDC(NULL, screen);
                    if (match && !verified) { verified = TRUE; verified_at = GetTickCount(); mark('g'); }
                    for (unsigned n = 0; n < 32 && PeekMessageW(&msg, NULL, 0, 0, PM_REMOVE); ++n) {
                        TranslateMessage(&msg);
                        DispatchMessageW(&msg);
                    }
                    if (verified && GetTickCount() - verified_at >= 2200) break;
                    MsgWaitForMultipleObjectsEx(0, NULL, 120, QS_ALLINPUT, MWMO_INPUTAVAILABLE);
                }
                if (!verified) {
                    if (!close_form(window)) ExitProcess(67);
                    ExitProcess(76);
                }
                /* Exercise a changing GDI frame, not six samples of a static color.
                 * Every step requires the new sprite and all five cleared slots
                 * in both DCs, while the base and resize marker stay intact. */
                BOOL animation_ok = TRUE;
                for (unsigned frame = 0; frame < ANIMATION_FRAMES && animation_ok; ++frame) {
                    animation_step = frame + 1;
                    DWORD phase_start = GetTickCount(), stable_since = 0;
                    BOOL stable = FALSE, phase_ok = FALSE;
                    while (GetTickCount() - phase_start < 2000 && IsWindowVisible(window)) {
                        InvalidateRect(window, NULL, FALSE);
                        UpdateWindow(window);
                        GdiFlush();
                        HDC local = GetDC(window);
                        HDC screen = GetDC(NULL);
                        BOOL match = local && screen;
                        for (unsigned slot = 0; slot < ANIMATION_FRAMES && match; ++slot) {
                            POINT sample = {96 + 100 * slot, 450};
                            POINT screen_sample = sample;
                            COLORREF expected = slot == frame ? sprite_color : response_color;
                            match = ClientToScreen(window, &screen_sample) &&
                                GetPixel(local, sample.x, sample.y) == expected &&
                                GetPixel(screen, screen_sample.x, screen_sample.y) == expected;
                        }
                        POINT base_point = {16, 16}, orange_point = {700, 450};
                        if (match) match = ClientToScreen(window, &base_point) &&
                            ClientToScreen(window, &orange_point) &&
                            GetPixel(local, 16, 16) == response_color &&
                            GetPixel(screen, base_point.x, base_point.y) == response_color &&
                            GetPixel(local, 700, 450) == resize_color &&
                            GetPixel(screen, orange_point.x, orange_point.y) == resize_color;
                        if (local) ReleaseDC(window, local);
                        if (screen) ReleaseDC(NULL, screen);
                        if (!match) stable = FALSE;
                        else if (!stable) { stable = TRUE; stable_since = GetTickCount(); }
                        else if (GetTickCount() - stable_since >= 900) {
                            mark((char)('a' + frame));
                            phase_ok = TRUE;
                            break;
                        }
                        for (unsigned n = 0; n < 32 && PeekMessageW(&msg, NULL, 0, 0, PM_REMOVE); ++n) {
                            TranslateMessage(&msg);
                            DispatchMessageW(&msg);
                        }
                        MsgWaitForMultipleObjectsEx(0, NULL, 100, QS_ALLINPUT, MWMO_INPUTAVAILABLE);
                    }
                    animation_ok = phase_ok;
                }
                if (!close_form(window)) ExitProcess(67);
                ExitProcess(animation_ok ? 79 : 78);
#else
                DestroyWindow(window);
                ExitProcess(43);
#endif
            }
        }
        Sleep(40);
    }
    save_coords();
#ifdef CHAROITE_FORM
    unsigned outcome = popup_error ? popup_error : popup ? 71 : clicked ? 45 : !saw_digit ? 55 : !correct_text() ? 57 :
                       !saw_release ? 56 : pre_captured ? 63 :
                       !button_down && other_target ? 64 : !button_down ? 58 :
                       !button_up ? 59 : !button_command ? 60 :
                       first_ok ? 65 : out_of_order ? 66 : 61;
    close_form(window);
    ExitProcess(outcome);
#else
    BOOL lost = lost_capture || GetCapture() != window;
    if (GetCapture() == window) ReleaseCapture();
    DestroyWindow(window);
    if (!clicked) {
        if (saw_down && !inside_down) ExitProcess(48);
        if (saw_up && !inside_up) ExitProcess(49);
        if (saw_down && !saw_up) ExitProcess(50);
        if (saw_up && !saw_down) ExitProcess(51);
        if (!captured) ExitProcess(46);
        if (lost) ExitProcess(47);
        if (saw_down || saw_up) ExitProcess(52);
    }
    ExitProcess(clicked ? 45 : 44);
#endif
#else
    Sleep(1500);
    DestroyWindow(window);
    ExitProcess(42);
#endif
}
