/* Orbit: inherit the working directory. No SetCurrentDirectory or absolute resource fallback. */
#include <windows.h>

static const WCHAR key[]=L"Software\\CharoiteOrbit";
static const WCHAR file[]=L"profile.dat";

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

static const WCHAR save[]=L"progress.sav";
static const WCHAR levelFile[]=L"Data\\Levels\\first.dat";
static const WCHAR defaultFile[]=L"Data\\Audio Defaults.ini";
static const WCHAR userFile[]=L"User\\Audio.ini";

static BOOL exact(const WCHAR *path,BYTE *buffer,DWORD size) {
    HANDLE f=CreateFileW(path,GENERIC_READ,FILE_SHARE_READ,NULL,OPEN_EXISTING,FILE_ATTRIBUTE_NORMAL,NULL);
    if (f==INVALID_HANDLE_VALUE) return FALSE;
    DWORD n=0;
    BOOL ok=ReadFile(f,buffer,size+1,&n,NULL) && n==size;
    CloseHandle(f);
    return ok;
}

static BOOL volume(const WCHAR *path,BYTE tens) {
    BYTE text[12];
    const char expected[]="Volume=65\r\n";
    if (!exact(path,text,11)) return FALSE;
    for (int i=0;i<11;i++) if (text[i]!=(i==7 ? tens : expected[i])) return FALSE;
    return TRUE;
}

static DWORD install(void) {
    if (!CreateDirectoryW(folder,NULL)) return 110;
    if (!CreateDirectoryW(L"C:\\CharoiteOrbit\\Data",NULL)) return 111;
    if (!CreateDirectoryW(L"C:\\CharoiteOrbit\\Data\\Levels",NULL)) return 112;
    if (!CreateDirectoryW(L"C:\\CharoiteOrbit\\User",NULL)) return 113;
    if (!CopyFileW(module,installed,TRUE)) return 114;
    if (!CopyFileW(L"C:\\Orbit Media\\first.dat",L"C:\\CharoiteOrbit\\Data\\Levels\\first.dat",TRUE)) return 115;
    if (!CopyFileW(L"C:\\Orbit Media\\Audio Defaults.ini",L"C:\\CharoiteOrbit\\Data\\Audio Defaults.ini",TRUE)) return 116;
    return 85;
}

static WCHAR cwd[1024];
static BOOL sameFolder(const WCHAR *expected) {
    const WCHAR *actual=cwd;
    if (actual[0]==L'\\' && actual[1]==L'\\' && actual[2]==L'?' && actual[3]==L'\\') actual+=4;
    while (*expected) {
        WCHAR a=*actual++,b=*expected++;
        if (a>=L'a' && a<=L'z') a-=32;
        if (b>=L'a' && b<=L'z') b-=32;
        if (a!=b) return FALSE;
    }
    return !*actual || (*actual==L'\\' && !actual[1]);
}

static BOOL missing(const WCHAR *path) {
    if (GetFileAttributesW(path)!=INVALID_FILE_ATTRIBUTES) return FALSE;
    DWORD err=GetLastError();
    return err==ERROR_FILE_NOT_FOUND || err==ERROR_PATH_NOT_FOUND;
}

static DWORD run(void) {
    const WCHAR *arg=GetCommandLineW();
    while (*arg) ++arg;
    while (arg>GetCommandLineW() && arg[-1]!=L' ') --arg;
    DWORD length=GetModuleFileNameW(NULL,module,1024);
    if (!length || length>=1024) return 81;
    DWORD n=0, kind=0;
    HKEY h;
    if (*arg==L'I' && !arg[1]) return inPlace(length) ? 80 : install();
    if (!inPlace(length)) return 83;
    DWORD count=GetCurrentDirectoryW(1024,cwd);
    if (!count || count>=1024) return 122;
    if (*arg==L'N' && !arg[1]) {
        if (!sameFolder(L"C:\\Orbit Check")) return 123;
        if (!missing(levelFile) || !missing(defaultFile)) return 124;
        return 86;
    }
    if (!sameFolder(folder)) return 125;
    BYTE level[9];
    if (!exact(levelFile,level,8) || level[0]!='L' || level[1]!='V' || level[2]!='L' ||
        level[3]!='1' || !level[4] || level[5] || !level[6] || level[7]) return 117;
    if (!volume(defaultFile,'6')) return 118;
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
        if (flush) return 68;
        f=CreateFileW(userFile,GENERIC_WRITE,0,NULL,CREATE_NEW,FILE_ATTRIBUTE_NORMAL,NULL);
        if (f==INVALID_HANDLE_VALUE) return 119;
        ok=WriteFile(f,"Volume=35\r\n",11,&n,NULL) && n==11 && FlushFileBuffers(f);
        CloseHandle(f);
        if (!ok) return 120;
        BYTE progress[40]={'O','R','B','1',0,0,0,0};
        progress[4]=level[4];
        progress[6]=level[6];
        for (unsigned i=0;i<32;i++) progress[i+8]=(BYTE)token[i];
        f=CreateFileW(save,GENERIC_WRITE,0,NULL,CREATE_NEW,FILE_ATTRIBUTE_NORMAL,NULL);
        if (f==INVALID_HANDLE_VALUE) return 97;
        ok=WriteFile(f,progress,sizeof(progress),&n,NULL) && n==sizeof(progress) && FlushFileBuffers(f);
        CloseHandle(f);
        return ok ? 77 : 98;
    }
    if (*arg!=L'R' || arg[1]) return 61;
    if (!volume(userFile,'3')) return 121;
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
    BYTE progress[41];
    f=CreateFileW(save,GENERIC_READ,FILE_SHARE_READ,NULL,OPEN_EXISTING,FILE_ATTRIBUTE_NORMAL,NULL);
    if (f==INVALID_HANDLE_VALUE) return 103;
    ok=ReadFile(f,progress,sizeof(progress),&n,NULL) && n==40;
    CloseHandle(f);
    if (!ok || progress[0]!='O' || progress[1]!='R' || progress[2]!='B' ||
        progress[3]!='1' || progress[4]!=level[4] || progress[5] || progress[6]!=level[6] || progress[7]) return 104;
    for (unsigned i=0;i<32;i++) if (progress[i+8]!=data[i]) return 105;
    line[32]='\n';
    if (!WriteFile(GetStdHandle(STD_OUTPUT_HANDLE),line,33,&n,NULL) || n!=33) return 76;
    return 78;
}

void entry(void) { ExitProcess(run()); }
