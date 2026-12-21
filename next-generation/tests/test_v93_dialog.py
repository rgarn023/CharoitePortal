import runpy
import struct
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
verify = runpy.run_path(str(ROOT / "verify_v93_dialog.py"))["verify_dialog"]


def control(y, width, text):
    return struct.pack("<4hIHH", 34, y, width, 8, 0xffffffff, 0xffff, 0x82) + (text + "\0").encode("utf-16le")


class V93Dialog(unittest.TestCase):
    def test_resources(self):
        title = control(7, 89, "Win32 Example Application")
        credit = control(17, 86, "©2017 Transmission Zero")
        verify(title + credit)
        # Reproduce the blank STATIC from 1360, even if metadata has the credit.
        for image in (title + control(17, 86, "") + "©2017 Transmission Zero".encode("utf-16le"),
                      title + control(17, 86, "2017 Transmission Zero"),
                      title + credit + credit, credit):
            with self.assertRaises(ValueError):
                verify(image)

    def test_compiler_encoding(self):
        script = (ROOT / "build-v93.sh").read_text()
        self.assertIn("-c 1252 -i Resource.rc", script)
        self.assertNotIn("-c 65001", script)
        self.assertLess(script.index('python3 "$verify" Win32App.exe'), script.index('cp Win32App.exe "$dest/"'))
