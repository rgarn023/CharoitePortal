#!/usr/bin/env python3
"""DirectDraw CI-only no-Vulkan link repair for pinned Wine 10.

window.c calls vulkan_update_surfaces unconditionally. The pinned Vulkan
implementation supplies it only in SONAME_LIBVULKAN builds, although the
disabled branch already supplies a no-op vulkan_detach_surfaces. Supply
the corresponding no-op ONLY when Vulkan is disabled; do not fake GPU
capabilities or change the real Vulkan implementation.
"""
from pathlib import Path
import sys

ELSE = "#else /* SONAME_LIBVULKAN */\n\n"
END = "#endif /* SONAME_LIBVULKAN */"
DEFINITION = "void vulkan_update_surfaces( HWND hwnd )\n{"
ANCHOR = ELSE + "void vulkan_detach_surfaces( struct list *surfaces )\n{\n}"
STUB = """/* No Vulkan library means there are no Vulkan surfaces to update. */
void vulkan_update_surfaces( HWND hwnd )
{
    (void)hwnd;
}

"""


def repair(source: str) -> str:
    if source.count(ELSE) != 1 or source.count(END) != 1 or source.count(ANCHOR) != 1:
        raise ValueError("Pinned no-Vulkan branch changed; inspect source")
    enabled, disabled = source.split(ELSE, 1)
    if enabled.count(DEFINITION) != 1 or DEFINITION in disabled:
        raise ValueError("Unexpected existing vulkan_update_surfaces definition")
    if 'ERR( "Wine was built without Vulkan support.\\n" );' not in disabled:
        raise ValueError("Missing upstream disabled Vulkan initialization gate")
    return source.replace(ELSE, ELSE + STUB, 1)


def main():
    if len(sys.argv) != 2:
        raise SystemExit("Usage: patch_no_vulkan_surface_update.py FRESH_PREPARED_WINE")
    root = Path(sys.argv[1])
    if not (root / "charoite-source-validation.txt").is_file():
        raise SystemExit("Require validated CI scratch source")
    path = root / "dlls/win32u/vulkan.c"
    if path.is_symlink() or not path.is_file():
        raise SystemExit("Expected regular pinned vulkan.c")
    original = path.read_text()
    path.write_text(repair(original))
    print("CHAROITE_DIRECTDRAW_DISABLED_VULKAN_UPDATE_STUB=PASS")


if __name__ == "__main__":
    main()
