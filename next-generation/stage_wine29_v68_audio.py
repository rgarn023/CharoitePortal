"""Stage only the six v68 audio files. No live prefix or device access."""
import hashlib
import json
from pathlib import Path
import sys
import tempfile
import zipfile

PINS = {
    "mmdevapi.dll": "5ebac5fee736adbc26dc9c8157171389f1d1ee42afc924235fbc57b59d34fefa",
    "msacm32.dll": "e0398bf6078684489788df705e8f0f9166f606060f801902737afc57adac5732",
    "winedirectaudio.drv": "27e9e1a8b2ecc22e54c25d24140c940530f467e9200eee81b9a527f757f3c13c",
    "winedirectaudio.so": "9b62703eb8cba22bc87ecd32035bfa08b1805565b246128a77d5b59c97365bd1",
    "winmm.dll": "1c330a439e25480270d8c1c35f919bae268a70a96f722ad032356f3428ca7499",
    "x64-waveout-v68.exe": "9fdffb362569dc4d1d091160a48e2d73aa09762046b407884d73337d4e368774"
}
FIXTURE = "x64-waveout-v68.exe"


def read_candidate(archive, name):
    with zipfile.ZipFile(archive) as source:
        entries = [e for e in source.infolist() if e.filename == name]
        if len(entries) != 1 or not 0 < entries[0].file_size <= 16 * 1024 * 1024:
            raise ValueError("Missing, duplicate or oversized " + name)
        data = source.read(entries[0])
    if hashlib.sha256(data).hexdigest() != PINS[name]:
        raise ValueError("Digest mismatch for " + name)
    return data


def stage(tone, providers, assets):
    files = {n: read_candidate(tone if n == FIXTURE else providers, n) for n in PINS}
    destination = assets / "wine29-v68-audio"
    if destination.exists() or destination.is_symlink():
        raise FileExistsError(destination)
    with tempfile.TemporaryDirectory(dir=assets) as tmp:
        folder = Path(tmp) / "bundle"
        folder.mkdir()
        for name, raw in files.items():
            (folder / name).write_bytes(raw)
        (folder / "manifest.json").write_text(json.dumps(PINS, sort_keys=True, indent=2) + "\n")
        folder.rename(destination)
    return destination


if __name__ == "__main__":
    stage(*(Path(arg) for arg in sys.argv[1:]))
