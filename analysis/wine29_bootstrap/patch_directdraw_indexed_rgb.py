#!/usr/bin/env python3
"""Pinned Wine DirectDraw no3d P8 -> XRGB sysmem blit, CI scratch only."""
from pathlib import Path
import subprocess
import sys

PIN = "c74acb09d51b447f5d5ac56c87608d3ec565a767"
ANCHOR = "static HRESULT ddraw_surface_blt(struct ddraw_surface *dst_surface, const RECT *dst_rect,"
CALL_ANCHOR = """    wined3d_flags = flags & ~DDBLT_ASYNC;
"""
HELPER = r'''/* Charoite v54: DirectDraw owns offscreen palettes, not WineD3D textures.
 * Resolve indexed pixels here before the palette-blind CPU blitter. Only
 * synchronous, unscaled, non-keyed system-memory offscreen copies are covered. */
static BOOL charoite_indexed_rgb_supported(const struct ddraw_surface *dst, const RECT *dr,
        const struct ddraw_surface *src, const RECT *sr, DWORD flags)
{
    const DDPIXELFORMAT *sp, *dp;
    const DWORD caps = DDSCAPS_OFFSCREENPLAIN | DDSCAPS_SYSTEMMEMORY;

    if (!src || !sr || !dr || src == dst || !(dst->ddraw->flags & DDRAW_NO3D)
            || src->ddraw != dst->ddraw || (flags & ~DDBLT_WAIT)
            || (long long)sr->right - sr->left != (long long)dr->right - dr->left
            || (long long)sr->bottom - sr->top != (long long)dr->bottom - dr->top
            || dst->clipper || (src->surface_desc.ddsCaps.dwCaps & caps) != caps
            || (dst->surface_desc.ddsCaps.dwCaps & caps) != caps)
        return FALSE;

    sp = &src->surface_desc.ddpfPixelFormat;
    dp = &dst->surface_desc.ddpfPixelFormat;
    return sp->dwFlags == (DDPF_RGB | DDPF_PALETTEINDEXED8) && sp->dwRGBBitCount == 8
            && dp->dwFlags == DDPF_RGB && dp->dwRGBBitCount == 32
            && dp->dwRBitMask == 0x00ff0000 && dp->dwGBitMask == 0x0000ff00
            && dp->dwBBitMask == 0x000000ff;
}

static HRESULT charoite_indexed_rgb_blt(struct ddraw_surface *dst, const RECT *dr,
        struct ddraw_surface *src, const RECT *sr)
{
    struct wined3d_resource *source, *dest;
    struct wined3d_map_desc sm, dm;
    PALETTEENTRY entries[256];
    HRESULT hr, unlock_hr;
    unsigned int x, y, width, height;

    if (sr->left < 0 || sr->top < 0 || dr->left < 0 || dr->top < 0
            || IsRectEmpty(sr) || IsRectEmpty(dr)
            || (DWORD)sr->right > src->surface_desc.dwWidth
            || (DWORD)sr->bottom > src->surface_desc.dwHeight
            || (DWORD)dr->right > dst->surface_desc.dwWidth
            || (DWORD)dr->bottom > dst->surface_desc.dwHeight)
        return DDERR_INVALIDRECT;
    width = sr->right - sr->left;
    height = sr->bottom - sr->top;
    if (width != (unsigned int)(dr->right - dr->left) || height != (unsigned int)(dr->bottom - dr->top))
        return WINED3DERR_NOTAVAILABLE;
    if (!src->palette)
        return DDERR_NOPALETTEATTACHED;
    if (FAILED(hr = IDirectDrawPalette_GetEntries(&src->palette->IDirectDrawPalette_iface,
            0, 0, ARRAY_SIZE(entries), entries)))
        return hr;

    source = wined3d_texture_get_resource(ddraw_surface_get_default_texture(src, DDRAW_SURFACE_READ));
    dest = wined3d_texture_get_resource(ddraw_surface_get_default_texture(dst, DDRAW_SURFACE_RW));
    if (source == dest)
        return DDERR_INVALIDPARAMS;
    if (FAILED(hr = wined3d_resource_map(source, src->sub_resource_idx, &sm, NULL, WINED3D_MAP_READ)))
        return hr == WINED3DERR_INVALIDCALL ? DDERR_SURFACEBUSY : hr;
    if (FAILED(hr = wined3d_resource_map(dest, dst->sub_resource_idx, &dm, NULL, WINED3D_MAP_WRITE)))
        goto unmap_source;

    if (!sm.data || !dm.data || sm.row_pitch < (DWORD)sr->right
            || dm.row_pitch / 4 < (DWORD)dr->right
            || (size_t)sm.row_pitch > SIZE_MAX / (DWORD)sr->bottom
            || (size_t)dm.row_pitch > SIZE_MAX / (DWORD)dr->bottom)
        hr = DDERR_INVALIDPARAMS;
    else
    {
        for (y = 0; y < height; ++y)
        {
            const BYTE *s = (const BYTE *)sm.data + (size_t)(sr->top + y) * sm.row_pitch + sr->left;
            BYTE *d = (BYTE *)dm.data + (size_t)(dr->top + y) * dm.row_pitch + (size_t)dr->left * 4;
            for (x = 0; x < width; ++x, d += 4)
            {
                const PALETTEENTRY *e = &entries[s[x]];
                d[0] = e->peBlue;
                d[1] = e->peGreen;
                d[2] = e->peRed;
                d[3] = 0;
            }
        }
    }
    unlock_hr = wined3d_resource_unmap(dest, dst->sub_resource_idx);
    if (SUCCEEDED(hr)) hr = unlock_hr;
unmap_source:
    unlock_hr = wined3d_resource_unmap(source, src->sub_resource_idx);
    if (SUCCEEDED(hr)) hr = unlock_hr;
    if (SUCCEEDED(hr))
        TRACE("CHAROITE_WINE29_V54_INDEXED_RGB_BLT %ux%u.\n", width, height);
    return hr == WINED3DERR_INVALIDCALL ? DDERR_SURFACEBUSY : hr;
}

'''
CALL = """    if (charoite_indexed_rgb_supported(dst_surface, dst_rect, src_surface, src_rect, flags))
        return charoite_indexed_rgb_blt(dst_surface, dst_rect, src_surface, src_rect);

"""

def repair(source):
    if source.count(ANCHOR) != 1 or source.count(CALL_ANCHOR) != 1 or "charoite_indexed_rgb_" in source:
        raise ValueError("Pinned DirectDraw blit changed or already patched")
    return source.replace(ANCHOR, HELPER + ANCHOR, 1).replace(CALL_ANCHOR, CALL + CALL_ANCHOR, 1)

def main():
    if len(sys.argv) != 2:
        raise SystemExit("Usage: patch_directdraw_indexed_rgb.py FRESH_PREPARED_WINE")
    root = Path(sys.argv[1])
    if not (root / "charoite-source-validation.txt").is_file():
        raise SystemExit("Require validated CI scratch source")
    if subprocess.check_output(["git", "-C", str(root), "rev-parse", "HEAD"], text=True).strip() != PIN:
        raise SystemExit("Unexpected pinned Wine revision")
    path = root / "dlls/ddraw/surface.c"
    if path.is_symlink() or not path.is_file():
        raise SystemExit("Require regular pinned DirectDraw source")
    path.write_text(repair(path.read_text()))
    print("CHAROITE_WINE29_V54_INDEXED_RGB_SOURCE_PATCH=PASS")

if __name__ == "__main__":
    main()
