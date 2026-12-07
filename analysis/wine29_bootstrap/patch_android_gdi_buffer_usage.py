"""Request CPU-readable and CPU-writable buffers on WineAndroid's GDI lock path."""
from pathlib import Path
import sys

OLD = "        int ret = window->dequeueBuffer_DEPRECATED( window, &buffer );\n        if (!ret)\n        {\n            if ((ret = gralloc_lock( buffer, &buffer_ret->bits )))"
NEW = "        int ret = 0;\n\n        buffer_ret->bits = NULL;\n        /* The TextureView consumer needs GPU sampling, while GDI maps the\n         * producer buffer for CPU access. Request both before allocation. */\n        if (gralloc1_device || gralloc_module)\n            ret = window->perform( window, NATIVE_WINDOW_SET_USAGE,\n                                   GRALLOC_USAGE_HW_TEXTURE | GRALLOC_USAGE_SW_READ_OFTEN |\n                                   GRALLOC_USAGE_SW_WRITE_OFTEN );\n        if (!ret) ret = window->dequeueBuffer_DEPRECATED( window, &buffer );\n        if (!ret)\n        {\n            if ((ret = gralloc_lock( buffer, &buffer_ret->bits )))"


# Retain only successfully registered handles. Keep a failed import cached so
# the next dequeue can retry registration when the host reuses that buffer ID.
REGISTRATION_CHANGES = (
    ("    int                        generation;\n    union native_handle_buffer native_handle;",
     "    int                        generation;\n    BOOL                       gralloc_registered;\n    union native_handle_buffer native_handle;"),
    ("        if (!is_in_desktop_process()) gralloc_release_buffer( &buffer->buffer );",
     "        if (buffer->gralloc_registered) gralloc_release_buffer( &buffer->buffer );\n        else if (!is_in_desktop_process() && (gralloc_module || gralloc1_device))\n            close_native_handle( (native_handle_t *)buffer->buffer.handle );"),
    ("        else if (!is_in_desktop_process())\n        {\n            if ((ret = gralloc_grab_buffer( &buf->buffer )) < 0)\n                WARN( \"hwnd %p, buffer %p failed to register %d %s\\n\",\n                      win->hwnd, &buf->buffer, ret, strerror(-ret) );\n        }\n    }\n\n    *buffer = &win->buffers[res.buffer_id]->buffer;",
     "    }\n\n    if (!use_win32 && !is_in_desktop_process())\n    {\n        struct native_buffer_wrapper *buf = win->buffers[res.buffer_id];\n\n        if (!buf->gralloc_registered)\n        {\n            ret = gralloc_grab_buffer( &buf->buffer );\n            if (ret)\n            {\n                struct ioctl_android_cancelBuffer cancel = { res.hdr, res.buffer_id, res.generation };\n\n                WARN( \"hwnd %p failed to register buffer %d, error %d\\n\",\n                      win->hwnd, res.buffer_id, ret );\n                android_ioctl( IOCTL_CANCEL_BUFFER, &cancel, sizeof(cancel), NULL, NULL );\n                return ret < 0 ? ret : -EINVAL;\n            }\n            buf->gralloc_registered = TRUE;\n        }\n    }\n\n    *buffer = &win->buffers[res.buffer_id]->buffer;"),
)


OWNER_SURFACE_CHANGES = (
    ("    NB_IOCTLS\n",
     "    IOCTL_GDI_FRAME,\n    NB_IOCTLS\n"),
    ("    struct ANativeWindowBuffer   *locked_buffer;\n",
     "    struct ANativeWindowBuffer   *locked_buffer;\n    struct ioctl_gdi_frame       *gdi_frame;\n"),
    ("struct ioctl_android_create_window\n",
     "/* A packed BGRA frame rendered by Wine. No native buffer handles cross this path. */\nstruct ioctl_gdi_frame\n{\n    struct ioctl_header hdr;\n    int generation, width, height;\n    DWORD pixels[];\n};\n\n#define MAX_GDI_PIXELS (4096u * 4096u)\n\nstruct ioctl_android_create_window\n"),
    ("static const ioctl_func ioctl_funcs[] =",
     "static NTSTATUS gdi_frame_ioctl( void *data, DWORD in_size, DWORD out_size, ULONG_PTR *ret_size )\n{\n    struct ioctl_gdi_frame *frame = data;\n    struct native_win_data *win;\n    struct ANativeWindow *parent;\n    ANativeWindow_Buffer buffer;\n    int width, height, ret, y;\n    BOOL copied = FALSE;\n\n    if (in_size < sizeof(*frame) || frame->hdr.opengl) return STATUS_INVALID_PARAMETER;\n    if (!(win = get_ioctl_native_win_data( &frame->hdr ))) return STATUS_INVALID_HANDLE;\n    if (!(parent = win->parent)) return STATUS_DEVICE_NOT_READY;\n\n    wrap_java_call();\n    ret = parent->query( parent, 0 /* NATIVE_WINDOW_WIDTH */, &width );\n    if (!ret) ret = parent->query( parent, 1 /* NATIVE_WINDOW_HEIGHT */, &height );\n    unwrap_java_call();\n    if (ret) return android_error_to_status( ret );\n    if (width <= 0 || height <= 0 || (UINT64)width * height > MAX_GDI_PIXELS)\n        return STATUS_INVALID_PARAMETER;\n\n    if (in_size == sizeof(*frame))\n    {\n        if (out_size < sizeof(*frame)) return STATUS_BUFFER_OVERFLOW;\n        frame->generation = win->generation;\n        frame->width = width;\n        frame->height = height;\n        *ret_size = sizeof(*frame);\n        return STATUS_SUCCESS;\n    }\n    if (frame->generation != win->generation || frame->width != width || frame->height != height ||\n        in_size != sizeof(*frame) + (SIZE_T)width * height * sizeof(DWORD))\n        return STATUS_INVALID_PARAMETER;\n\n    wrap_java_call();\n    ret = parent->perform( parent, NATIVE_WINDOW_LOCK, &buffer, NULL );\n    unwrap_java_call();\n    if (ret) return android_error_to_status( ret );\n\n    /* Android can return a different layout after a concurrent resize. */\n    if (buffer.bits && buffer.width == width && buffer.height == height &&\n        buffer.stride >= width && (buffer.format == 5 || buffer.format == 1 || buffer.format == 2))\n    {\n        for (y = 0; y < height; y++)\n        {\n            DWORD *dst = (DWORD *)buffer.bits + (SIZE_T)y * buffer.stride;\n            const DWORD *src = frame->pixels + (SIZE_T)y * width;\n            int x;\n\n            if (buffer.format == 5) memcpy( dst, src, width * sizeof(*dst) );\n            else for (x = 0; x < width; x++)\n                dst[x] = (src[x] & 0xff00ff00) | ((src[x] & 0xff) << 16) | ((src[x] >> 16) & 0xff);\n        }\n        copied = TRUE;\n    }\n\n    /* Pair every successful Surface lock with unlockAndPost. A layout\n     * mismatch never copies pixels and is returned as a failed submission. */\n    wrap_java_call();\n    ret = parent->perform( parent, NATIVE_WINDOW_UNLOCK_AND_POST );\n    unwrap_java_call();\n    return copied ? android_error_to_status( ret ) : STATUS_INVALID_PARAMETER;\n}\n\nstatic const ioctl_func ioctl_funcs[] ="),
    ("    setCursor_ioctl,            /* IOCTL_SET_CURSOR */",
     "    setCursor_ioctl,            /* IOCTL_SET_CURSOR */\n    gdi_frame_ioctl,            /* IOCTL_GDI_FRAME */"),
    ("        buffer_ret->bits = NULL;\n",
     "        buffer_ret->bits = NULL;\n        if (!win->opengl)\n        {\n            struct ioctl_gdi_frame geometry = { { HandleToLong( win->hwnd ), FALSE } };\n            DWORD size = sizeof(geometry);\n\n            if (win->gdi_frame) ret = -EINVAL;\n            else ret = android_ioctl( IOCTL_GDI_FRAME, &geometry, sizeof(geometry), &geometry, &size );\n            if (!ret && (size != sizeof(geometry) || geometry.width <= 0 || geometry.height <= 0 ||\n                         (UINT64)geometry.width * geometry.height > MAX_GDI_PIXELS)) ret = -EINVAL;\n            if (!ret)\n            {\n                win->gdi_frame = calloc( 1, sizeof(geometry) +\n                                            (SIZE_T)geometry.width * geometry.height * sizeof(DWORD) );\n                if (!win->gdi_frame) ret = -ENOMEM;\n            }\n            if (!ret)\n            {\n                *win->gdi_frame = geometry;\n                buffer_ret->bits = win->gdi_frame->pixels;\n                buffer_ret->width = buffer_ret->stride = geometry.width;\n                buffer_ret->height = geometry.height;\n                buffer_ret->format = 5; /* BGRA_8888 */\n                if (bounds) *bounds = (ARect){ 0, 0, geometry.width, geometry.height };\n            }\n            va_end( args );\n            return ret;\n        }\n"),
    ("        if (win->locked_buffer)\n",
     "        if (win->gdi_frame)\n        {\n            struct ioctl_gdi_frame *frame = win->gdi_frame;\n            DWORD size = sizeof(*frame) + (SIZE_T)frame->width * frame->height * sizeof(DWORD);\n\n            win->gdi_frame = NULL;\n            ret = android_ioctl( IOCTL_GDI_FRAME, frame, size, NULL, NULL );\n            free( frame );\n        }\n        else if (win->locked_buffer)\n"),
    ("    destroy_ioctl_window( win->hwnd, win->opengl );\n    free( win );",
     "    destroy_ioctl_window( win->hwnd, win->opengl );\n    free( win->gdi_frame );\n    free( win );"),
)


def patch_source(source):
    if source.count(OLD) != 1 or NEW in source:
        raise ValueError("Pinned WineAndroid GDI lock anchor mismatch")
    for before, after in REGISTRATION_CHANGES:
        if source.count(before) != 1:
            raise ValueError("Pinned WineAndroid buffer registration anchor mismatch")
        source = source.replace(before, after, 1)
    source = source.replace(OLD, NEW)
    for before, after in OWNER_SURFACE_CHANGES:
        if source.count(before) != 1:
            raise ValueError("Pinned WineAndroid owner-surface anchor mismatch")
        source = source.replace(before, after, 1)
    return source


if __name__ == "__main__":
    device = Path(sys.argv[1])
    device.write_text(patch_source(device.read_text(encoding="utf-8")), encoding="utf-8")
