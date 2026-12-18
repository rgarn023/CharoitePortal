import pathlib
import struct
import tempfile
import unittest
from unittest.mock import patch

import directdraw_inventory as inv


def pe(machine=0xAA64):
    data = bytearray(2048)
    data[:2] = b"MZ"
    struct.pack_into("<I", data, 0x3c, 64)
    data[64:68] = b"PE\0\0"
    struct.pack_into("<H", data, 68, machine)
    struct.pack_into("<H", data, 88, 0x20b)
    return bytes(data)


class InventoryTests(unittest.TestCase):
    def test_supported_machines(self):
        for machine in (0xAA64, 0xA641, 0xA64E):
            self.assertEqual(inv.pe_machine(pe(machine)), f"0x{machine:04X}")
        for machine in (0x8664, 0x14c):
            with self.assertRaises(ValueError):
                inv.pe_machine(pe(machine))

    def test_bad_header(self):
        with self.assertRaises(ValueError):
            inv.pe_machine(b"bad")

    def test_manifest_is_not_closure_or_runtime_claim(self):
        with tempfile.TemporaryDirectory() as temp:
            out = pathlib.Path(temp)
            for name in inv.MODULES:
                (out / name).write_bytes(pe())
            elf = bytearray(2048)
            elf[:6] = b"\x7fELF\x02\x01"
            struct.pack_into("<HH", elf, 16, 3, 183)
            (out / "opengl32.so").write_bytes(elf)
            (out / "opengl32-elf.txt").write_text(" (NEEDED) Shared library: [libc.so]\n")
            imports = [(["wined3d.dll", "user32.dll"], []),
                       (["opengl32.dll"], ["vulkan-1.dll"]),
                       (["win32u.dll"], ["glu32.dll"])]
            with patch.object(inv, "pe_imports", side_effect=imports):
                result = inv.manifest(out)
            self.assertEqual(result["providers"]["ddraw.dll"]["candidate_batch_names"], ["wined3d.dll"])
            self.assertEqual(result["providers"]["opengl32.dll"]["external_unverified"], ["glu32.dll", "win32u.dll"])
            self.assertEqual(result["native_companion"]["needed"], ["libc.so"])
            for key in ("full_pe_closure_verified", "native_closure_verified",
                        "runtime_verified", "gpu_verified", "apk_built"):
                self.assertIs(result[key], False)
            with patch.object(inv, "pe_imports", return_value=(["user32.dll"], [])):
                with self.assertRaisesRegex(ValueError, "WineD3D edge"):
                    inv.manifest(out)
            struct.pack_into("<H", elf, 18, 62)
            (out / "opengl32.so").write_bytes(elf)
            with patch.object(inv, "pe_imports", side_effect=imports):
                with self.assertRaisesRegex(ValueError, "AArch64"):
                    inv.manifest(out)


if __name__ == "__main__":
    unittest.main()
