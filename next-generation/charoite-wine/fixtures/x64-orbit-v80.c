/* Orbit: self-install once, verify and edit an existing profile, then reopen read-only. */
#include <windows.h>

static const WCHAR key[]=L"Software\\CharoiteOrbit";
static const WCHAR file[]=L"C:\\CharoiteOrbit\\profile.dat";

static const WCHAR folder[]=L"C:\\CharoiteOrbit";
static const WCHAR installed[]=L"C:\\CharoiteOrbit\\Orbit.exe";
static WCHAR module[1024];

static BOOL inPlace(DWORD length) {
    /* Wine may present the C: mapping or a Unix-prefixed module path. */
    const WCHAR *suffix=installed+2;
    DWORD n=(DWORD)(sizeof(installed)/sizeof(WCHAR))-3;
    if (length<n) return FALSE;
    for (DWORD i=0;i<n;i++) {
        WCHAR ch=module[length-n+i];
        if (ch==L'/') ch=L'\\';
        if (ch!=suffix[i]) return FALSE;
    }
    return TRUE;
}

/* Only fixed event letters and numeric Win32 codes leave the installer. */
static void event(char step,DWORD code) {
    char line[]="ORBIT79 X 0000000000\n";
    line[8]=step;
    for (int i=19;i>=10;i--) { line[i]=(char)('0'+code%10); code/=10; }
    DWORD sent=0;
    WriteFile(GetStdHandle(STD_OUTPUT_HANDLE),line,sizeof(line)-1,&sent,NULL);
}

static BYTE payload[65537];
static DWORD installPayload(void) {
    HANDLE src=CreateFileW(L"C:\\orbit-package.bin",GENERIC_READ,FILE_SHARE_READ,NULL,
                           OPEN_EXISTING,FILE_ATTRIBUTE_NORMAL,NULL);
    if (src==INVALID_HANDLE_VALUE) { event('S',GetLastError()); return 86; }
    DWORD n=0;
    if (!ReadFile(src,payload,sizeof(payload),&n,NULL)) {
        event('R',GetLastError()); CloseHandle(src); return 87;
    }
    CloseHandle(src);
    if (n<2 || n>65536 || payload[0]!='M' || payload[1]!='Z') { event('N',n); return 88; }
    HANDLE dst=CreateFileW(installed,GENERIC_WRITE,0,NULL,CREATE_NEW,FILE_ATTRIBUTE_NORMAL,NULL);
    if (dst==INVALID_HANDLE_VALUE) { event('D',GetLastError()); return 89; }
    DWORD sent=0;
    if (!WriteFile(dst,payload,n,&sent,NULL) || sent!=n || !FlushFileBuffers(dst)) {
        event('W',GetLastError()); CloseHandle(dst); return 90;
    }
    CloseHandle(dst);
    event('P',sent);
    return 79;
}

static DWORD run(void) {
    const WCHAR *arg=GetCommandLineW();
    while (*arg) ++arg;
    while (arg>GetCommandLineW() && arg[-1]!=L' ') --arg;
    DWORD length=GetModuleFileNameW(NULL,module,1024);
    if (!length || length>=1024) return 81;
    if (*arg==L'I' && !arg[1]) {
        if (inPlace(length) || !CreateDirectoryW(folder,NULL)) return 82;
        if (!CopyFileW(module,installed,TRUE)) {
            DWORD error=GetLastError();
            event('C',error);
            if (error==ERROR_FILE_EXISTS || error==ERROR_ALREADY_EXISTS) return 83;
            /* A failed original attempt must never overwrite a partial or preexisting file. */
            return installPayload();
        }
        event('M',0);
        return 79;
    }
    if (!inPlace(length)) return 84;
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
        LONG status=RegSetValueExW(h,L"Profile",0,REG_SZ,(const BYTE *)token,sizeof(token));
        DWORD accent=(token[0]&1)?0x734ad8:0x239cbe;
        if (!status) status=RegSetValueExW(h,L"Accent",0,REG_DWORD,(const BYTE *)&accent,sizeof(accent));
        LONG flush=status ? status : RegFlushKey(h);
        RegCloseKey(h);
        if (status) return 66;
        return flush ? 68 : 77;
    }
    BOOL edit=(*arg==L'U');
    if ((!edit && *arg!=L'R') || arg[1]) return 61;
    WCHAR data[33], value[33];
    HANDLE f=CreateFileW(file,GENERIC_READ,FILE_SHARE_READ,NULL,OPEN_EXISTING,FILE_ATTRIBUTE_NORMAL,NULL);
    if (f==INVALID_HANDLE_VALUE) return 71;
    BOOL ok=ReadFile(f,data,sizeof(data),&n,NULL) && n==64;
    CloseHandle(f);
    if (!ok) return 72;
    if (RegOpenKeyExW(HKEY_CURRENT_USER,key,0,KEY_QUERY_VALUE,&h)) return 73;
    n=sizeof(value);
    LONG status=RegQueryValueExW(h,L"Profile",NULL,&kind,(BYTE *)value,&n);
    DWORD accent=0,type=0,size=sizeof(accent);
    LONG theme=RegQueryValueExW(h,L"Accent",NULL,&type,(BYTE *)&accent,&size);
    RegCloseKey(h);
    if (status || kind!=REG_SZ || n!=sizeof(value) || value[32]) return 74;
    if (theme || type!=REG_DWORD || size!=sizeof(accent) ||
        accent!=((data[0]&1)?0x734ad8u:0x239cbeu)) return 85;
    char line[33];
    for (unsigned i=0;i<32;i++) {
        if (data[i]!=value[i] || data[i]>127) return 75;
        line[i]=(char)data[i];
    }
    /* Only the edit command may change existing values, after full readback. */
    if (edit) {
        if (value[0]!=L'0') return 91;
        value[0]=L'1';
        accent=0x734ad8;
        if (RegOpenKeyExW(HKEY_CURRENT_USER,key,0,KEY_SET_VALUE,&h)) return 92;
        f=CreateFileW(file,GENERIC_WRITE,0,NULL,OPEN_EXISTING,FILE_ATTRIBUTE_NORMAL,NULL);
        if (f==INVALID_HANDLE_VALUE) { RegCloseKey(h); return 93; }
        ok=WriteFile(f,value,64,&n,NULL) && n==64 && FlushFileBuffers(f);
        CloseHandle(f);
        if (!ok) { RegCloseKey(h); return 94; }
        status=RegSetValueExW(h,L"Profile",0,REG_SZ,(const BYTE *)value,sizeof(value));
        if (!status) status=RegSetValueExW(h,L"Accent",0,REG_DWORD,(const BYTE *)&accent,sizeof(accent));
        LONG flush=status ? status : RegFlushKey(h);
        RegCloseKey(h);
        if (status) return 95;
        if (flush) return 96;
    }
    line[32]='\n';
    if (!WriteFile(GetStdHandle(STD_OUTPUT_HANDLE),line,33,&n,NULL) || n!=33) return 76;
    return edit ? 80 : 78;
}

void entry(void) { ExitProcess(run()); }
