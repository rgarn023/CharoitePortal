"""Host-only v44 lifetime regressions; no Wine execution or installed data."""
import pathlib
import subprocess
import tempfile
import unittest
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1]))
import patch_android_surface_lifetime as patch

class SurfaceLifetimeTests(unittest.TestCase):
    def test_scaled_target_is_immutable(self):
        source = patch.SET_OLD + "\n" + patch.SCALE_OLD
        out = patch.patch_dce(source)
        self.assertIn("assert( !surface->target_surface )", out)
        self.assertIn("surface->target_surface == driver_surface", out)
        self.assertNotIn("scaled_surface_set_target( surface, driver_surface", out)
        self.assertNotIn("window_surface_release( surface->target_surface )", out)
        with self.assertRaises(ValueError):
            patch.patch_dce(out)

    def test_missing_anchor_fails_closed(self):
        for fn in (patch.patch_device, patch.patch_window, patch.patch_dce, patch.patch_header):
            with self.assertRaises(ValueError):
                fn("not pinned")

    def test_native_retire_before_java_and_failed_apc(self):
        source = '''
    LONG                          ref;
};
void release_ioctl_window( struct ANativeWindow *window )
{
    destroy_ioctl_window( win->hwnd, win->opengl );
    free( win->gdi_frame );
    if (data->parent) pANativeWindow_release( data->parent );
    for (i = 0; i < NB_CACHED_BUFFERS; i++)
    memset( data->mappings, 0, sizeof(data->mappings) );
}
    release_native_window( data );
    free( data );
    data_map[idx] = NULL;
    if (!(object = load_java_method( &method, "destroyWindow", "(I)V" ))) return STATUS_NOT_SUPPORTED;

    wrap_java_call();
    if (win_data) free_native_win_data( win_data );
    return STATUS_SUCCESS;
    NtQueueApcThread( thread, register_window_callback, (ULONG_PTR)hwnd, (ULONG_PTR)win, opengl );
'''
        out = patch.patch_device(source)
        self.assertLess(out.index("data_map[idx] = NULL;"), out.index("release_native_window( data );"))
        self.assertLess(out.index("free_native_win_data( win_data );"), out.index('load_java_method( &method, "destroyWindow"'))
        self.assertLess(out.index("data->parent = NULL;"), out.index("pANativeWindow_release( parent );"))
        self.assertIn("if (status && win)", out)
        self.assertIn("if (!InterlockedExchange( &win->retired, 1 ))", out)
        self.assertIn("retire_ioctl_window( window );", out)
        self.assertIn("pANativeWindow_release( win );", out)

    def test_rejected_event_releases_reference_and_unlocks(self):
        source = '''
    if (data->window) release_ioctl_window( data->window );
    free( data );
    if (!data || !data->window) return NULL;
    ret = grab_ioctl_window( data->window );
        ANativeWindow *win = pANativeWindow_fromSurface( env, surface );

        if (win->query
    data.type = SURFACE_CHANGED;
    send_event( &data );
'''
        out = patch.patch_window(source)
        self.assertIn("release_win_data( data );", out)
        self.assertLess(out.index("retire_ioctl_window( data->window );"), out.index("release_ioctl_window( data->window );"))
        self.assertIn("extern void retire_ioctl_window", patch.patch_header("extern void release_ioctl_window( struct ANativeWindow *window );"))
        self.assertIn("if (!win) return;", out)
        self.assertIn("if (send_event( &data ) && data.surface.window)", out)
        self.assertIn("pANativeWindow_release( data.surface.window )", out)

    def test_compiled_reference_lifetime(self):
        # Compile the exact transformed reuse branch with ref-counted stand-ins.
        # Holding a reader ref models an in-flight flush of the old wrapper.
        code = r'''
#include <assert.h>
#include <stdlib.h>
#include <stdint.h>
#define TRACE(...) ((void)0)
typedef unsigned UINT;
struct window_surface { int refs; const void *funcs; };
struct scaled_surface { struct window_surface header; struct window_surface *target_surface; UINT dpi_from, dpi_to_num, dpi_to_den; };
static int scaled_surface_funcs;
static struct scaled_surface *get_scaled_surface(struct window_surface *s) { return (void *)s; }
static void window_surface_add_ref(struct window_surface *s) { assert(s->refs > 0); ++s->refs; }
static void window_surface_release(struct window_surface *s) {
    assert(s->refs > 0);
    if (!--s->refs && s->funcs == &scaled_surface_funcs)
        window_surface_release(get_scaled_surface(s)->target_surface);
}
static void set_target(struct scaled_surface *surface, struct window_surface *target) {
''' + patch.SET_NEW + r'''
}
static void replace(struct window_surface **window_surface, struct window_surface *driver_surface, UINT dpi, UINT monitor_dpi_num, UINT monitor_dpi_den) {
    struct window_surface *previous;
''' + patch.SCALE_NEW + r'''
    if (previous) window_surface_release(previous);
    struct scaled_surface *next = calloc(1, sizeof(*next));
    next->header.refs = 1;
    next->header.funcs = &scaled_surface_funcs;
    next->dpi_from = dpi;
    next->dpi_to_num = monitor_dpi_num;
    next->dpi_to_den = monitor_dpi_den;
    set_target(next, driver_surface);
    *window_surface = &next->header;
    window_surface_release(driver_surface);
}
int main(void) {
    struct window_surface a = {1, NULL}, b = {1, NULL};
    struct window_surface *current = NULL;
    replace(&current, &a, 96, 144, 1);
    struct window_surface *reader = current;
    window_surface_add_ref(reader);
    window_surface_add_ref(&a);
    replace(&current, &a, 96, 144, 1);
    assert(current == reader && a.refs == 1);
    replace(&current, &b, 96, 192, 1);
    assert(current != reader && get_scaled_surface(reader)->target_surface == &a);
    assert(a.refs == 1 && b.refs == 1);
    window_surface_release(reader);
    assert(a.refs == 0 && b.refs == 1);
    window_surface_release(current);
    assert(b.refs == 0);
    free(reader);
    free(current);
    return 0;
}
'''
        with tempfile.TemporaryDirectory() as d:
            src = pathlib.Path(d) / "lifetime.c"
            exe = pathlib.Path(d) / "lifetime"
            src.write_text(code)
            subprocess.run(["cc", "-std=c11", "-Wall", "-Wextra", "-Werror", str(src), "-o", str(exe)], check=True)
            subprocess.run([str(exe)], check=True)

if __name__ == "__main__":
    unittest.main()
