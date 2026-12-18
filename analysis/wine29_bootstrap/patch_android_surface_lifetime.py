#!/usr/bin/env python3
"""Wine29 v44: keep GDI backend references stable until their consumers retire.

Apply only to the pinned, freshly prepared provider source. The device-thread
APC and IOCTL paths own the native registry; the UI thread posts references,
not registry pointers. No changes to historical prefixes, Vulkan or pixels.
"""
from pathlib import Path
import sys

SCALE_OLD = """    /* reuse previous scaling surface, update its target to the driver surface */
    if ((previous = *window_surface) && previous->funcs == &scaled_surface_funcs)
    {
        struct scaled_surface *surface = get_scaled_surface( previous );
        scaled_surface_set_target( surface, driver_surface, monitor_dpi_num, monitor_dpi_den );
        window_surface_release( driver_surface );
        return;
    }"""
SCALE_NEW = """    /* A published scaled surface may be flushing on another thread.
     * Its backend and scale are immutable until the wrapper's last reference
     * goes away. Reuse only an identical target; otherwise allocate a new
     * wrapper and let the normal Win32u replacement path retire the old one. */
    if ((previous = *window_surface) && previous->funcs == &scaled_surface_funcs)
    {
        struct scaled_surface *surface = get_scaled_surface( previous );
        if (surface->target_surface == driver_surface && surface->dpi_from == dpi &&
            surface->dpi_to_num == monitor_dpi_num && surface->dpi_to_den == monitor_dpi_den)
        {
            window_surface_release( driver_surface );
            return;
        }
        TRACE( "Wine29 v44 replace scaled surface %p target %p without mutating live wrapper\\n",
               previous, driver_surface );
    }"""
SET_OLD = """    if (surface->target_surface) window_surface_release( surface->target_surface );
    window_surface_add_ref( (surface->target_surface = target) );"""
SET_NEW = """    /* Called only during construction, before publishing the wrapper. */
    assert( !surface->target_surface );
    window_surface_add_ref( target );
    surface->target_surface = target;"""

def replace_once(source, old, new):
    if source.count(old) != 1:
        raise ValueError("Pinned v44 lifecycle anchor mismatch: " + old.splitlines()[0])
    return source.replace(old, new, 1)

def patch_dce(source):
    source = replace_once(source, SCALE_OLD, SCALE_NEW)
    source = replace_once(source, SET_OLD, SET_NEW)
    return source

def patch_device(source):
    source = replace_once(source, """    LONG                          ref;
};""", """    LONG                          ref;
    LONG                          retired;
};""")
    source = replace_once(source, """void release_ioctl_window( struct ANativeWindow *window )
{""", """/* HWND retirement is independent from cached GDI wrapper references.
 * The owner-thread ioctl removes the live Android window exactly once;
 * a late flush fails the existing registry lookup rather than reviving it. */
void retire_ioctl_window( struct ANativeWindow *window )
{
    struct native_win_wrapper *win = (struct native_win_wrapper *)window;

    if (!InterlockedExchange( &win->retired, 1 ))
        destroy_ioctl_window( win->hwnd, win->opengl );
}

void release_ioctl_window( struct ANativeWindow *window )
{""")
    source = replace_once(source, """    destroy_ioctl_window( win->hwnd, win->opengl );
    free( win->gdi_frame );""", """    retire_ioctl_window( window );
    free( win->gdi_frame );""")
    # Retire the registry entry before releasing external references. The
    # native window and buffers cannot remain reachable during retirement.
    source = replace_once(source, """    if (data->parent) pANativeWindow_release( data->parent );
    for (i = 0; i < NB_CACHED_BUFFERS; i++)""", """    struct ANativeWindow *parent = data->parent;

    data->parent = NULL;
    for (i = 0; i < NB_CACHED_BUFFERS; i++)""")
    source = replace_once(source, """    memset( data->mappings, 0, sizeof(data->mappings) );
}""", """    memset( data->mappings, 0, sizeof(data->mappings) );
    if (parent) pANativeWindow_release( parent );
}""")
    source = replace_once(source, """    release_native_window( data );
    free( data );
    data_map[idx] = NULL;""", """    data_map[idx] = NULL;
    TRACE( "Wine29 v44 retire native HWND %p opengl %u\\n", data->hwnd, data->opengl );
    release_native_window( data );
    free( data );""")
    source = replace_once(source, """    if (!(object = load_java_method( &method, "destroyWindow", "(I)V" ))) return STATUS_NOT_SUPPORTED;

    wrap_java_call();""", """    /* Retire before notifying Java, whose UI callback may remove the texture
     * immediately. A delayed registration must see a missing HWND. */
    if (!win_data) return STATUS_INVALID_HANDLE;
    free_native_win_data( win_data );
    if (!(object = load_java_method( &method, "destroyWindow", "(I)V" ))) return STATUS_NOT_SUPPORTED;

    wrap_java_call();""")
    source = replace_once(source, """    if (win_data) free_native_win_data( win_data );
    return STATUS_SUCCESS;""", """    return STATUS_SUCCESS;""")
    source = replace_once(source, """    NtQueueApcThread( thread, register_window_callback, (ULONG_PTR)hwnd, (ULONG_PTR)win, opengl );""", """    NTSTATUS status = NtQueueApcThread( thread, register_window_callback, (ULONG_PTR)hwnd, (ULONG_PTR)win, opengl );
    if (status && win)
    {
        WARN( "Wine29 v44 rejected surface registration for %p status %08x\\n", hwnd, status );
        pANativeWindow_release( win );
    }""")
    return source

def patch_window(source):
    source = replace_once(source, """    if (data->window) release_ioctl_window( data->window );
    free( data );""", """    if (data->window)
    {
        /* Cached DC/surface references can outlive the HWND. They must not
         * delay Java popup retirement or keep the dead native surface live. */
        retire_ioctl_window( data->window );
        release_ioctl_window( data->window );
    }
    free( data );""")
    source = replace_once(source, """    if (!data || !data->window) return NULL;
    ret = grab_ioctl_window( data->window );""", """    if (!data) return NULL;
    if (!data->window)
    {
        release_win_data( data );
        return NULL;
    }
    ret = grab_ioctl_window( data->window );""")
    source = replace_once(source, """        ANativeWindow *win = pANativeWindow_fromSurface( env, surface );

        if (win->query""", """        ANativeWindow *win = pANativeWindow_fromSurface( env, surface );

        if (!win) return;
        if (win->query""")
    source = replace_once(source, """    data.type = SURFACE_CHANGED;
    send_event( &data );""", """    data.type = SURFACE_CHANGED;
    /* The event owns the acquired Android reference only after enqueue. */
    if (send_event( &data ) && data.surface.window)
        pANativeWindow_release( data.surface.window );""")
    return source

def patch_header(source):
    return replace_once(source, "extern void release_ioctl_window( struct ANativeWindow *window );",
                        "extern void retire_ioctl_window( struct ANativeWindow *window );\n"
                        "extern void release_ioctl_window( struct ANativeWindow *window );")

def main(argv):
    if len(argv) != 5:
        raise SystemExit("Usage: patch_android_surface_lifetime.py DCE_C DEVICE_C WINDOW_C ANDROID_H")
    paths = [Path(p) for p in argv[1:]]
    if any(not p.is_file() or p.is_symlink() for p in paths):
        raise SystemExit("Refusing missing/symlinked source")
    updated = [patch(p.read_text()) for p, patch in zip(paths, (patch_dce, patch_device, patch_window, patch_header))]
    for path, source in zip(paths, updated):
        path.write_text(source)
    print("WINE29_V44_SURFACE_LIFETIME=PATCHED (source-only)")

if __name__ == "__main__":
    main(sys.argv)
