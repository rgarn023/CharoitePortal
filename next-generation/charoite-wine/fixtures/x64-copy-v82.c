/* Compare a loader-provided path, an explicit C: path and a non-running peer. */
#include <windows.h>

static WCHAR module[1024];
static BYTE bytes[3][65537];
static const WCHAR drive[]=L"C:\\probe.exe";
static const WCHAR peer[]=L"C:\\peer.exe";
static const WCHAR *destinations[2][3]={
    {L"C:\\CharoiteOrbit\\LM.exe",L"C:\\CharoiteOrbit\\LC.exe",L"C:\\CharoiteOrbit\\LP.exe"},
    {L"C:\\CharoiteOrbit\\DM.exe",L"C:\\CharoiteOrbit\\DC.exe",L"C:\\CharoiteOrbit\\DP.exe"}
};
static BOOL begins(const WCHAR *s,const WCHAR *prefix) {
    while (*prefix) {
        WCHAR c=*s++;
        if (c>=L'A' && c<=L'Z') c+=32;
        if (c!=*prefix++) return FALSE;
    }
    return TRUE;
}
static DWORD shape(void) {
    if (begins(module,L"\\\\?\\unix\\")) return 1;
    if (begins(module,L"c:\\")) return 2;
    if (begins(module,L"\\\\?\\c:\\")) return 3;
    if (begins(module,L"z:\\")) return 4;
    return 0;
}
/* Only fixed-width numeric fields go to stdout. Zero denotes a successful call. */
static DWORD error(void) {
    DWORD e=GetLastError();
    return e ? e : 0xffffffffu;
}
static BOOL emit(char mode,char source,DWORD fields[8]) {
    char line[104]="COPY82 X Y";
    line[7]=mode;
    line[9]=source;
    DWORD pos=10,n=0;
    for (int i=0;i<8;i++) {
        line[pos++]=' ';
        DWORD v=fields[i];
        for (int j=9;j>=0;j--) { line[pos+j]=(char)('0'+v%10); v/=10; }
        pos+=10;
    }
    line[pos++]='\n';
    return WriteFile(GetStdHandle(STD_OUTPUT_HANDLE),line,pos,&n,NULL) && n==pos;
}
static DWORD run(void) {
    const WCHAR *arg=GetCommandLineW();
    while (*arg) ++arg;
    while (arg>GetCommandLineW() && arg[-1]!=L' ') --arg;
    if ((*arg!=L'L' && *arg!=L'D') || arg[1]) return 61;
    int mode=*arg==L'D';
    DWORD length=GetModuleFileNameW(NULL,module,1024);
    if (!length || length>=1024) return 81;
    if (!mode && !CreateDirectoryW(L"C:\\CharoiteOrbit",NULL)) return 82;
    const WCHAR *src[3]={module,drive,peer};
    DWORD rows[3][8]={0};
    for (int i=0;i<3;i++) {
        DWORD *r=rows[i];
        r[0]=shape(); r[1]=length;
        /* Reproduce the original call before any open/read diagnostics. */
        if (!CopyFileW(src[i],destinations[mode][i],TRUE)) r[2]=error();
        if (GetFileAttributesW(src[i])==INVALID_FILE_ATTRIBUTES) r[3]=error();
        HANDLE h=CreateFileW(src[i],GENERIC_READ,FILE_SHARE_READ|FILE_SHARE_WRITE|FILE_SHARE_DELETE,
                             NULL,OPEN_EXISTING,FILE_ATTRIBUTE_NORMAL,NULL);
        if (h==INVALID_HANDLE_VALUE) { r[4]=error(); continue; }
        if (!ReadFile(h,bytes[i],sizeof(bytes[i]),&r[6],NULL)) r[5]=error();
        CloseHandle(h);
    }
    for (int i=0;i<3;i++) {
        DWORD *r=rows[i];
        if (!r[4] && !r[5] && !rows[2][4] && !rows[2][5] && r[6] && r[6]<=65536 && r[6]==rows[2][6]) {
            r[7]=1;
            for (DWORD j=0;j<r[6];j++) if (bytes[i][j]!=bytes[2][j]) { r[7]=0; break; }
        }
        if (!emit((char)*arg,"MCP"[i],r)) return 83;
    }
    return 84;
}
void entry(void) { ExitProcess(run()); }
