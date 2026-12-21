"""Check the two actual DIALOGEX LTEXT controls, not VERSIONINFO strings."""
import struct
import sys
from pathlib import Path

LABELS = ((7, 89, "Win32 Example Application"), (17, 86, "©2017 Transmission Zero"))


def verify_dialog(image):
    for top, width, text in LABELS:
        # DLGITEMTEMPLATEEX coordinates and extent, followed by DWORD id,
        # STATIC class atom, UTF-16LE title and its terminating NUL.
        bounds = struct.pack("<4h", 34, top, width, 8)
        if image.count(bounds) != 1:
            raise ValueError(f"Missing or ambiguous V93 control at y={top}")
        start = image.index(bounds) + len(bounds) + 4
        expected = struct.pack("<HH", 0xffff, 0x82) + (text + "\0").encode("utf-16le")
        if not image.startswith(expected, start):
            raise ValueError(f"Invalid compiled V93 label at y={top}")


if __name__ == "__main__":
    verify_dialog(Path(sys.argv[1]).read_bytes())
    print("V93 compiled Windows dialog labels verified")
