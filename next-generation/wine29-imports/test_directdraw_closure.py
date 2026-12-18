import unittest
from unittest.mock import patch
import directdraw_closure as closure


class ClosureTests(unittest.TestCase):
    def test_import_gaps_distinguishes_delay(self):
        images = {"a.dll": b"a", "b.dll": b"b"}
        with patch.object(closure.inv, "pe_imports", side_effect=[
            (["b.dll"], ["optional.dll"]), (["missing.dll"], [])]):
            self.assertEqual(closure.import_gaps(images),
                             ({"missing.dll": ["b.dll"]}, {"optional.dll": ["a.dll"]}))

    def test_symbols_preserve_versions_and_ignore_weak_undefined(self):
        lines = """  1: 0000 0 FUNC GLOBAL DEFAULT UND __wine_call
  2: 0000 0 FUNC GLOBAL DEFAULT UND api@LIBC
  3: 0000 0 FUNC WEAK DEFAULT UND weak
  4: 1000 4 FUNC GLOBAL DEFAULT 12 api@@LIBC
  5: 1000 4 FUNC GLOBAL HIDDEN 12 hidden
  6: 1000 4 FUNC WEAK PROTECTED 12 public
"""
        self.assertEqual(closure.elf_symbols(lines),
                         ({"__wine_call", "api@LIBC"}, {"api", "api@LIBC", "public"}))


if __name__ == "__main__":
    unittest.main()
