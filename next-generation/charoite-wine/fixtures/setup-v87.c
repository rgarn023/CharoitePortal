/* Versioned upgrade inside the existing V86 fixture. Publish the selector last. */
#include <windows.h>
void entry(void) {
    if (!SetCurrentDirectoryW(L"D:\\CrystalDrift")) ExitProcess(101);
    if (GetFileAttributesW(L"Drift.exe")==INVALID_FILE_ATTRIBUTES ||
        GetFileAttributesW(L"second.sav")==INVALID_FILE_ATTRIBUTES) ExitProcess(102);
    if (!CopyFileW(L"C:\\payload.exe",L"Drift87.exe",TRUE)) ExitProcess(103);
    if (!CopyFileW(L"C:\\active.dat",L"active.dat",TRUE)) ExitProcess(104);
    ExitProcess(87);
}
