/* Copy only to a new directory on the private V86 game drive. */
#include <windows.h>
void entry(void) {
    if (!CreateDirectoryW(L"D:\\CrystalDrift",NULL)) ExitProcess(101);
    if (!CopyFileW(L"C:\\payload.exe",L"D:\\CrystalDrift\\Drift.exe",TRUE)) ExitProcess(102);
    if (!CopyFileW(L"C:\\stars.dat",L"D:\\CrystalDrift\\stars.dat",TRUE)) ExitProcess(103);
    ExitProcess(86);
}
