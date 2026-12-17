#!/usr/bin/env python3
"""Add a screen GetPixel fallback for visible opaque Wine GDI windows."""
from pathlib import Path
import sys

HELPER = r"""#ifdef __ANDROID__
WINE_DECLARE_DEBUG_CHANNEL(android);

/* Android presents top-level windows separately. A desktop backing store
 * can be a dummy surface even when the virtual display is full size. */
COLORREF android_get_screen_pixel( DC *dc, INT x, INT y )
{
    POINT point = {x, y};
    struct window_rects rects;
    RECT bounds;
    INT hit;
    HWND hwnd;
    HDC window_dc;
    COLORREF pixel = CLR_INVALID;
    UINT dpi;
    BOOL client;
    const char *stage = "clip";

    if (!dc->dce || dc->dce->hwnd != get_desktop_window()) return CLR_INVALID;
    lp_to_dp( dc, &point, 1 );
    /* Preserve explicit clipping. Let the server resolve actual occlusion
     * instead of clipping separately presented windows to a dummy bitmap. */
    if (dc->dce->clip_rgn || (dc->dce->flags & DCX_CLIPCHILDREN) ||
        (dc->hClipRgn && !NtGdiPtInRegion( dc->hClipRgn, point.x, point.y )) ||
        (dc->hMetaRgn && !NtGdiPtInRegion( dc->hMetaRgn, point.x, point.y ))) goto done;
    dpi = get_thread_dpi();
    point.x += dc->attr->vis_rect.left;
    point.y += dc->attr->vis_rect.top;
    bounds = get_virtual_screen_rect( dpi, MDT_DEFAULT );
    stage = "bounds";
    if (!PtInRect( &bounds, point )) goto done;
    stage = "hit";
    hwnd = window_from_point( dc->dce->hwnd, point, &hit, FALSE );
    /* all_windows_from_point first tests the desktop itself. Android's
     * separate surfaces can extend beyond that desktop input region.
     * Only recover a missing/desktop hit. Never skip a covering window. */
    if (!hwnd || hwnd == dc->dce->hwnd)
    {
        HWND *windows, *pos;
        stage = hwnd ? "desktop-only" : "empty-hit";
        if (!(windows = list_window_children( 0 ))) goto done;
        hwnd = 0;
        for (pos = windows; *pos; ++pos)
        {
            LONG style = get_window_long( *pos, GWL_STYLE );
            if (!(style & WS_VISIBLE) || (style & WS_MINIMIZE)) continue;
            if (!get_window_rects( *pos, COORDS_SCREEN, &rects, dpi ))
            {
                stage = "unknown-cover";
                break;
            }
            if (!PtInRect( &rects.visible, point )) continue;
            hwnd = *pos;
            break;
        }
        free( windows );
        if (!hwnd || hwnd == dc->dce->hwnd) goto done;
    }
    stage = "foreign";
    if (!is_current_process_window( hwnd )) goto done;
    stage = "nonopaque";
    if (get_window_long( hwnd, GWL_EXSTYLE ) & (WS_EX_LAYERED | WS_EX_TRANSPARENT)) goto done;
    stage = "geometry";
    if (!get_window_rects( hwnd, COORDS_SCREEN, &rects, dpi ) ||
        !PtInRect( &rects.window, point )) goto done;
    client = PtInRect( &rects.client, point );
    stage = client ? "client-dc" : "frame-dc";
    window_dc = NtUserGetDCEx( hwnd, 0, DCX_CACHE | DCX_CLIPSIBLINGS |
                              (client ? DCX_CLIPCHILDREN : DCX_WINDOW) );
    if (!window_dc) goto done;
    x = point.x - (client ? rects.client.left : rects.window.left);
    y = point.y - (client ? rects.client.top : rects.window.top);
    stage = "visibility";
    if (NtGdiPtVisible( window_dc, x, y ))
    {
        stage = client ? "client-read" : "frame-read";
        pixel = NtGdiGetPixel( window_dc, x, y );
    }
    NtUserReleaseDC( hwnd, window_dc );
done:
    TRACE_(android)( "Wine29 screen v33 stage=%s point=%d,%d valid=%d\n",
                     stage, (int)point.x, (int)point.y, pixel != CLR_INVALID );
    return pixel;
}
#endif

"""

DECLARATION = """#ifdef __ANDROID__
extern COLORREF android_get_screen_pixel( DC *dc, INT x, INT y );
#endif
"""

DISPATCH = """#ifdef __ANDROID__
    /* The desktop backing bitmap can return a valid but stale color.
     * Prefer a real visible opaque window sample when available. */
    {
        COLORREF surface_pixel = android_get_screen_pixel( dc, x, y );
        if (surface_pixel != CLR_INVALID) ret = surface_pixel;
    }
#endif
"""


def patch_sources(root: Path) -> None:
    edits = {
        "dce.c": (
            "/***********************************************************************\n *           alloc_dce\n",
            HELPER,
        ),
        "ntgdi_private.h": ("extern BOOL delete_dce( struct dce *dce );", DECLARATION),
        "painting.c": (
            "    ret = physdev->funcs->pGetPixel( physdev, x, y );\n    release_dc_ptr( dc );",
            DISPATCH,
        ),
    }
    changed = {}
    for filename, (anchor, addition) in edits.items():
        path = root / filename
        source = path.read_text(encoding="utf-8")
        if source.count(anchor) != 1 or "android_get_screen_pixel" in source:
            raise ValueError(f"Unexpected pinned screen-readback source: {path}")
        if filename == "painting.c":
            first, rest = anchor.split("\n", 1)
            replacement = first + "\n" + addition + rest
        else:
            replacement = addition + anchor
        changed[path] = source.replace(anchor, replacement)
    for path, source in changed.items():
        path.write_text(source, encoding="utf-8")


if __name__ == "__main__":
    patch_sources(Path(sys.argv[1]))
