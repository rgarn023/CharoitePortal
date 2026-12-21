#!/usr/bin/env bash
set -euo pipefail
dest="$PWD/upstream/app/src/main/assets/wine29-v93"
tools="$RUNNER_TEMP/charoite-legacy-pe-readobj/bin"
rev=bc301713c6af4af0c316144724f42413d2fef403
repo=TransmissionZero/MinGW-Win32-Application
verify="$PWD/next-generation/verify_v93_dialog.py"
mkdir "$dest"
cd "$(mktemp -d)"
mkdir include src res
while read -r blob path; do
    curl -fsSL --retry 3 "https://raw.githubusercontent.com/$repo/$rev/$path" -o "$path"
    test "$(git hash-object --no-filters "$path")" = "$blob"
done <<'PINS'
e5009c5f913fe45f6fd9efe1a4e129e57cc19268 include/Resource.h
c413be3ed72fe4f72c468ebda8f822563f04c230 include/Globals.h
5a80306c3a8b424eed310f31abe14141bfd0abc8 src/MainWindow.c
809fd9f27ea14d52e58eee4efbb00da31ddf17f8 include/MainWindow.h
cbb00bbbd90d788ca54d0133898255081b328c4f src/WinMain.c
425a8f979b3aa6c86b83d33db9b18a825fbe4d65 res/Resource.rc
da9912a4b557915614fcaeac197c23f7f7c456df include/AboutDialog.h
d7582813055c3e3465746c74f34b1873c99457a7 src/AboutDialog.c
ea89a5dfef89ed591d9d3d39921bffe8685aef12 License.txt
584808b7d859ef7d6ac692163456ccc3590d0f43 res/Application.manifest
1073447c20ca46dca11c7f8ed0297cdf1188a5e0 res/Application.ico
PINS
grep -Fq 'released into the public domain' License.txt
cp License.txt "$dest/"
echo "https://github.com/$repo/tree/$rev" > "$dest/ORIGIN.txt"
sha256sum License.txt include/* src/* res/* >> "$dest/ORIGIN.txt"
# Pinned Resource.rc starts the second label with a single 0xA9 byte.
# UTF-8 drops this entire label in llvm-windres without failing the build.
echo "Resource.rc code page: Windows-1252" >> "$dest/ORIGIN.txt"
for pass in 1 2; do
    (cd res && "$tools/x86_64-w64-mingw32-windres" -I ../include -c 1252 -i Resource.rc -O coff -o Resource.o)
    "$tools/x86_64-w64-mingw32-clang" -O2 -std=c99 -DUNICODE -D_UNICODE -D_WIN32_IE=0x0500 -DWINVER=0x0500 \
        -Iinclude src/*.c res/Resource.o -mwindows -s -Wl,--no-insert-timestamp -lcomctl32 -o Win32App.exe
    cp Win32App.exe "$pass.exe"
done
cmp 1.exe 2.exe
python3 "$verify" Win32App.exe
"$tools/llvm-readobj" --file-headers --coff-imports Win32App.exe > headers
grep -q IMAGE_FILE_MACHINE_AMD64 headers
grep -q IMAGE_SUBSYSTEM_WINDOWS_GUI headers
grep -q DialogBoxParamW headers
grep -q TranslateAcceleratorW headers
sha256sum Win32App.exe | tee "$dest/SHA256SUMS"
cp Win32App.exe "$dest/"
(cd "$dest" && sha256sum -c SHA256SUMS)
