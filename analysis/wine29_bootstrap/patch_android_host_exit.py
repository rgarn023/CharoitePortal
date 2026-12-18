#!/usr/bin/env python3
"""Scope Windows process termination to the isolated Android JNI display host.

The JNI host embeds Wine in a live ART process. Wine's ordinary libc exit
runs process-wide C/C++ atexit handlers while other Android threads may
still be running. Keep Windows termination, server notification and status;
avoid running foreign host destructors in that one explicitly opted-in host.
"""
from pathlib import Path
import sys

FLAG = "CHAROITE_WINE29_ISOLATED_JNI_EXIT"
MARKER = "CHAROITE_WINE29_V46_ISOLATED_JNI_EXIT"

def replace_once(source, old, new):
    if source.count(old) != 1:
        raise ValueError("Pinned v46 exit anchor mismatch: " + old.splitlines()[0])
    return source.replace(old, new, 1)

def patch_loader(source):
    if FLAG in source or "charoite_isolated_jni_exit" in source:
        raise ValueError("v46 loader patch already present")
    source = replace_once(source, "JavaVM *java_vm = NULL;",
        "JavaVM *java_vm = NULL;\nBOOL charoite_isolated_jni_exit;")
    return replace_once(source, "    java_object = (*env)->NewGlobalRef( env, obj );",
        """    /* Only the JNI launch can arm this guard; consume the opt-in before
     * starting Wine so ordinary exec'd child processes never inherit it. */
    {
        const char *opt = getenv( "CHAROITE_WINE29_ISOLATED_JNI_EXIT" );
        charoite_isolated_jni_exit = opt && !strcmp( opt, "1" );
        unsetenv( "CHAROITE_WINE29_ISOLATED_JNI_EXIT" );
    }
    java_object = (*env)->NewGlobalRef( env, obj );""")

def patch_server(source):
    return replace_once(source, """    close( fd_socket );
    exit( status );""", """    close( fd_socket );
#ifdef __ANDROID__
    {
        extern BOOL charoite_isolated_jni_exit;
        if (charoite_isolated_jni_exit)
        {
            static const char marker[] = "CHAROITE_WINE29_V46_ISOLATED_JNI_EXIT\\n";
            /* Windows DLL detach and server termination already happened.
             * No process-wide libc/ART destructor pass on a Wine thread.
             * The kernel still terminates every thread and reclaims resources.
             * Do not change the exit code or intercept any fatal signal. */
            (void)write( STDERR_FILENO, marker, sizeof(marker) - 1 );
            _exit( status );
        }
    }
#endif
    exit( status );""")

def main(argv):
    if len(argv) != 3:
        raise SystemExit("Usage: patch_android_host_exit.py LOADER_C SERVER_C")
    paths = [Path(p) for p in argv[1:]]
    if any(not p.is_file() or p.is_symlink() for p in paths):
        raise SystemExit("Refusing missing/symlinked source")
    updated = [patch(p.read_text()) for p, patch in zip(paths, (patch_loader, patch_server))]
    for path, source in zip(paths, updated):
        path.write_text(source)
    print("WINE29_V46_ISOLATED_JNI_EXIT=PATCHED (source-only)")

if __name__ == "__main__":
    main(sys.argv)
