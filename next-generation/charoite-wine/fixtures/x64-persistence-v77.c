/* Two separate x64 clients. Only the writer receives the random test value. */
#include <windows.h>

static const WCHAR key[]=L"Software\\CharoiteV77";
static const WCHAR file[]=L"C:\\charoite-v77.txt";

static DWORD run(void) {
    const WCHAR *arg=GetCommandLineW();
    while (*arg) ++arg;
    while (arg>GetCommandLineW() && arg[-1]!=L' ') --arg;
    HKEY h;
    DWORD n=0, kind=0;
    if (*arg==L'W') {
        WCHAR token[33];
        for (unsigned i=0;i<32;i++) {
            WCHAR c=arg[i+1];
            if (!((c>=L'0' && c<=L'9') || (c>=L'a' && c<=L'f'))) return 61;
            token[i]=c;
        }
        if (arg[33]) return 61;
        token[32]=0;
        HANDLE f=CreateFileW(file,GENERIC_WRITE,0,NULL,CREATE_NEW,FILE_ATTRIBUTE_NORMAL,NULL);
        if (f==INVALID_HANDLE_VALUE) return 62;
        BOOL ok=WriteFile(f,token,64,&n,NULL) && n==64 && FlushFileBuffers(f);
        CloseHandle(f);
        if (!ok) return 63;
        if (RegCreateKeyExW(HKEY_CURRENT_USER,key,0,NULL,REG_OPTION_NON_VOLATILE,KEY_SET_VALUE,NULL,&h,&kind)) return 64;
        if (kind!=REG_CREATED_NEW_KEY) { RegCloseKey(h); return 65; }
        LONG status=RegSetValueExW(h,L"Launch",0,REG_SZ,(const BYTE *)token,sizeof(token));
        LONG flush=status ? status : RegFlushKey(h);
        RegCloseKey(h);
        if (status) return 66;
        return flush ? 68 : 77;
    }
    if (*arg!=L'R' || arg[1]) return 61;
    WCHAR data[33], value[33];
    HANDLE f=CreateFileW(file,GENERIC_READ,FILE_SHARE_READ,NULL,OPEN_EXISTING,FILE_ATTRIBUTE_NORMAL,NULL);
    if (f==INVALID_HANDLE_VALUE) return 71;
    BOOL ok=ReadFile(f,data,sizeof(data),&n,NULL) && n==64;
    CloseHandle(f);
    if (!ok) return 72;
    if (RegOpenKeyExW(HKEY_CURRENT_USER,key,0,KEY_QUERY_VALUE,&h)) return 73;
    n=sizeof(value);
    LONG status=RegQueryValueExW(h,L"Launch",NULL,&kind,(BYTE *)value,&n);
    RegCloseKey(h);
    if (status || kind!=REG_SZ || n!=sizeof(value) || value[32]) return 74;
    char line[33];
    for (unsigned i=0;i<32;i++) {
        if (data[i]!=value[i] || data[i]>127) return 75;
        line[i]=(char)data[i];
    }
    line[32]='\n';
    if (!WriteFile(GetStdHandle(STD_OUTPUT_HANDLE),line,33,&n,NULL) || n!=33) return 76;
    return 78;
}

void entry(void) { ExitProcess(run()); }
