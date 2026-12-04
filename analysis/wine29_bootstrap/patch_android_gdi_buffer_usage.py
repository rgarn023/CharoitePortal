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


def patch_source(source):
    if source.count(OLD) != 1 or NEW in source:
        raise ValueError("Pinned WineAndroid GDI lock anchor mismatch")
    for before, after in REGISTRATION_CHANGES:
        if source.count(before) != 1:
            raise ValueError("Pinned WineAndroid buffer registration anchor mismatch")
        source = source.replace(before, after, 1)
    return source.replace(OLD, NEW)


if __name__ == "__main__":
    device = Path(sys.argv[1])
    device.write_text(patch_source(device.read_text(encoding="utf-8")), encoding="utf-8")
