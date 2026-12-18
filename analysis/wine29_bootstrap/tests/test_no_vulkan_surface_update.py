import pathlib
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1]))
import patch_no_vulkan_surface_update as p

SOURCE = """#ifdef SONAME_LIBVULKAN
void vulkan_update_surfaces( HWND hwnd )
{
    real_surface_update( hwnd );
}
void vulkan_detach_surfaces( struct list *surfaces )
{
    real_surface_detach( surfaces );
}
#else /* SONAME_LIBVULKAN */

void vulkan_detach_surfaces( struct list *surfaces )
{
}

static void vulkan_init_once(void)
{
    ERR( "Wine was built without Vulkan support.\\n" );
}

#endif /* SONAME_LIBVULKAN */
"""


class NoVulkanUpdateTest(unittest.TestCase):
    def test_only_disabled_branch_changes(self):
        fixed = p.repair(SOURCE)
        self.assertEqual(fixed.split(p.ELSE)[0], SOURCE.split(p.ELSE)[0])
        self.assertEqual(fixed.replace(p.STUB, ""), SOURCE)
        self.assertEqual(fixed.count(p.DEFINITION), 2)

    def test_fail_closed(self):
        for invalid in (SOURCE.replace(p.ELSE,"#else\n"), p.repair(SOURCE),
                        SOURCE.replace("real_surface_update", "other").replace(p.DEFINITION,"void other( HWND hwnd )\n{"),
                        SOURCE.replace("Wine was built without Vulkan support.", "Vulkan enabled")):
            with self.assertRaises(ValueError):
                p.repair(invalid)


if __name__ == "__main__":
    unittest.main()
