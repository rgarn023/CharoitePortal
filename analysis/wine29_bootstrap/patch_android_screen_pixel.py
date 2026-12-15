#!/usr/bin/env python3
"""Add a screen GetPixel fallback for visible opaque Wine GDI windows."""
from pathlib import Path
import sys

HELPER = r"""#ifdef __ANDROID__
/* Android presents these opaque GDI surfaces separately. Resolve the screen
 * point by Wine's window order and read the visible window surface. */
COLORREF android_get_screen_pixel( DC *dc, INT x, INT y )
{
    POINT point = {x, y}, origin;
    RECT sample;
    INT hit;
    HWND hwnd;
    HDC window_dc;
    COLORREF pixel = CLR_INVALID;

    if (!dc->dce || dc->dce->hwnd != get_desktop_window()) return CLR_INVALID;
    lp_to_dp( dc, &point, 1 );
    SetRect( &sample, point.x, point.y, point.x + 1, point.y + 1 );
    if (!clip_visrect( dc, &sample, &sample )) return CLR_INVALID;
    if (!NtGdiGetDCPoint( dc->hSelf, NtGdiGetDCOrg, &origin )) return CLR_INVALID;
    point.x += origin.x;
    point.y += origin.y;

    hwnd = window_from_point( dc->dce->hwnd, point, &hit, FALSE );
    if (!hwnd || hwnd == dc->dce->hwnd || !is_current_process_window( hwnd ) ||
        get_window_long( hwnd, GWL_EXSTYLE ) & (WS_EX_LAYERED | WS_EX_TRANSPARENT))
        return CLR_INVALID;

    window_dc = NtUserGetDCEx( hwnd, 0, DCX_WINDOW | DCX_CACHE | DCX_CLIPSIBLINGS );
    if (!window_dc) return CLR_INVALID;
    if (NtGdiGetDCPoint( window_dc, NtGdiGetDCOrg, &origin ))
    {
        x = point.x - origin.x;
        y = point.y - origin.y;
        if (NtGdiPtVisible( window_dc, x, y ))
            pixel = NtGdiGetPixel( window_dc, x, y );
    }
    NtUserReleaseDC( hwnd, window_dc );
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
