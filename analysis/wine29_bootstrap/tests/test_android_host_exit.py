"""Host regression for v46 exit boundary; does not execute Wine or Android."""
import importlib.util
from pathlib import Path
import subprocess
import tempfile
import unittest

path = Path(__file__).resolve().parents[1] / "patch_android_host_exit.py"
spec = importlib.util.spec_from_file_location("patch", path)
patch = importlib.util.module_from_spec(spec)
spec.loader.exec_module(patch)

class HostExitTest(unittest.TestCase):
    def test_loader_consumes_opt_in_before_start(self):
        src = 'JavaVM *java_vm = NULL;\n    java_object = (*env)->NewGlobalRef( env, obj );'
        out = patch.patch_loader(src)
        self.assertIn('opt && !strcmp( opt, "1" )', out)
        self.assertLess(out.index('unsetenv('), out.index('NewGlobalRef'))
        with self.assertRaises(ValueError):
            patch.patch_loader(out)

    def test_exit_preserves_status_and_non_jni_behavior(self):
        src = 'void process_exit_wrapper(int status)\n{\n    close( fd_socket );\n    exit( status );\n}'
        out = patch.patch_server(src)
        with self.assertRaises(ValueError):
            patch.patch_server(out)
        harness = '''#include <unistd.h>
#include <stdlib.h>
typedef int BOOL;
BOOL charoite_isolated_jni_exit;
static int fd_socket = -1;
static void host_destructor(void) { (void)write(2, "HOST_DESTRUCTOR", 15); }
''' + out + '''
int main(int argc, char **argv) {
    charoite_isolated_jni_exit = argc > 1;
    atexit(host_destructor);
    process_exit_wrapper(74);
}
'''
        with tempfile.TemporaryDirectory() as tmp:
            c = Path(tmp)/"test.c"
            exe = Path(tmp)/"test"
            c.write_text(harness)
            for android in (False, True):
                subprocess.run(["cc", *(["-D__ANDROID__"] if android else []), str(c), "-o", str(exe)], check=True)
                for opt_in in (False, True):
                    result = subprocess.run([str(exe), *(["yes"] if opt_in else [])], capture_output=True)
                    self.assertEqual(result.returncode, 74)
                    isolated = android and opt_in
                    self.assertEqual(patch.MARKER.encode() in result.stderr, isolated)
                    self.assertEqual(b"HOST_DESTRUCTOR" in result.stderr, not isolated)

if __name__ == "__main__":
    unittest.main()
