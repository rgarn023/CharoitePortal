package com.charoitegames.core;

import android.content.Context;
import android.os.Build;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Explicit opt-in, one-shot V28 focused SetupAPI debug and independent sc.exe RpcSs query test.
 * Uses the matched V6 NOEXEC=1 environment for direct Wineboot -i, then ONE independent sc.exe query RpcSs only after successful initialization.
 * A brand-new V28 private prefix only; Wineboot and internal helpers may run.
 * Only sc.exe query RpcSs may execute after gated init; no other SCM operations or games.
 * Previous V1–V25 scratch, user prefixes, games, saves, rootfs and stable Portal
 * are never accessed. The V28 scratch is retained and never retried or deleted.
 */
public final class CharoiteWine29V28FocusedInfProbe {
    private static final String PACKAGE = "com.charoitx";
    private static final String STAGE_ROOT = "charoite-next-wine29-012-sealed-pe-nls/wine10-arm64ec-dependencies-0.12-sealed-pe-nls";
    private static final String SCRATCH = "charoite-next-wine29-entry-v28";
    private static final String INDEX = "charoite-next/wine29-sealed012/wine29-sealed012-index.json";
    private static final String NATIVE_LOADER = "libcharoite_wine29_v6_loader.so";
    private static final String NATIVE_SERVER = "libcharoite_wine29_v6_wineserver.so";
    private static final String V6_INDEX = "charoite-next/wine29-v6/wine29-v6-native-index.json";
    private static final String V6_NTDLL = "libcharoite_wine29_v6_ntdll.so";
    private static final String SERVICES_INDEX = "charoite-next/wine29-v7-services/services-index.json";
    private static final String SERVICES_ASSET = "charoite-next/wine29-v7-services/services-arm64.exe.bin";
    private static final String USERENV_INDEX = "charoite-next/wine29-v8-userenv/userenv-index.json";
    private static final String USERENV_ASSET = "charoite-next/wine29-v8-userenv/userenv-arm64.dll.bin";
    private static final String SC_INDEX = "charoite-next/wine29-v9-sc/sc-index.json";
    private static final String SC_ASSET = "charoite-next/wine29-v9-sc/sc-arm64.exe.bin";
    private static final String SETUP_INDEX="charoite-next/wine29-v23-setup/setup-index.json";
    private static final String SETUP_ROOT="charoite-next/wine29-v23-setup/";
    private static final String PINNED_RUNDLL32_SHA="8dce8c98e0c6e443987ae810efbc3e15c23e9947583c5a00e713cf58124316ee";
    private static final String PINNED_RPCSS_SHA="5af9d9557d6a12cb9a91c2fb3cb2cd33119e9c3c30bad66c7b1b122ef30694ff";
    private static final String PINNED_WINE_INF_SHA="5c7a7041399370937bdaaec11bac8ab64b910d6a1877b6afb582ad1d6a2f894a";
    private static final int COUNT = 111;
    private static final long LIMIT = 128L * 1024L * 1024L;
    private static final long TIMEOUT = 25L;
    private static final long MAX_LOG = 8L * 1024L * 1024L;
    private CharoiteWine29V28FocusedInfProbe() {}

    private static File child(File parent, String name) throws Exception {
        File base = parent.getCanonicalFile();
        File file = new File(base, name);
        if (!file.getCanonicalFile().toPath().startsWith(base.toPath())
                || file.getCanonicalFile().equals(base))
            throw new SecurityException("Wine29 path escapes isolated private directory");
        return file;
    }

    private static void mkdir(File dir) throws Exception {
        if ((!dir.exists() && !dir.mkdirs()) || !dir.isDirectory()
                || !dir.getCanonicalFile().equals(dir.getAbsoluteFile()))
            throw new SecurityException("Wine29 scratch directory is unsafe");
    }

    /**
     * Reproduce Wine 10's default initial C: mapping ONLY in fresh v28 scratch.
     * Native Wine normally creates drive_c and dosdevices/c: when it creates
     * dosdevices; if dosdevices was already created, the native routine skips
     * that block. This never visits an old prefix, never removes any file,
     * never creates Windows/Users/Program Files (those are Wine's work).
     */
    private static File prepareFreshDriveC(File prefix) throws Exception {
        File disk = child(prefix,"drive_c");
        File dos = child(prefix,"dosdevices");
        if (disk.exists() || dos.exists())
            throw new SecurityException("V28 C: preseed must start with no existing drive mapping");
        mkdir(disk);
        mkdir(dos);
        File link = child(dos,"c:");
        if (link.exists() || !disk.getCanonicalFile().equals(disk.getAbsoluteFile()))
            throw new SecurityException("V6 C: drive directory or link is unsafe");
        // A relative link cannot point outside this new prefix.
        Os.symlink("../drive_c",link.getAbsolutePath());
        StructStat stat = Os.lstat(link.getAbsolutePath());
        if (!OsConstants.S_ISLNK(stat.st_mode)
                || !"../drive_c".equals(Os.readlink(link.getAbsolutePath()))
                || !link.getCanonicalFile().equals(disk.getCanonicalFile()))
            throw new SecurityException("V6 C: mapping is not exact isolated relative symlink");
        return link;
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder();
        for (byte b:bytes)
            out.append(String.format(Locale.US, "%02x", b & 255));
        return out.toString();
    }

    private static void copyVerified(File src, File dst, long size, String sha)
            throws Exception {
        if (!src.isFile() || size <= 0 || size > 32L*1024*1024
                || src.length() != size || dst.exists()
                || !src.getCanonicalFile().equals(src.getAbsoluteFile()))
            throw new SecurityException("Unsafe staged Wine29 module");
        mkdir(dst.getParentFile());
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        long count = 0;
        try (InputStream input = new FileInputStream(src);
             FileOutputStream output = new FileOutputStream(dst)) {
            byte[] block = new byte[32768];
            int n;
            while ((n = input.read(block)) != -1) {
                count += n;
                if (count > size)
                    throw new SecurityException("Wine29 copy exceeds source size");
                md.update(block, 0, n);
                output.write(block, 0, n);
            }
            output.getFD().sync();
        }
        if (count != size || !sha.equals(hex(md.digest())))
            throw new SecurityException("Wine29 scratch module source SHA mismatch");
    }

    private static Map<String,String> cleanEnv(ProcessBuilder pb,
            File nativeDir, File server, File scratch, File prefix, File library)
            throws Exception {
        Map<String,String> environment = pb.environment();
        environment.clear();
        environment.putAll(privateEnvironment(nativeDir, server, scratch, prefix, library));
        return environment;
    }

    private static Map<String,String> privateEnvironment(
            File nativeDir, File server, File scratch, File prefix, File library)
            throws Exception {
        Map<String,String> env = new java.util.LinkedHashMap<>();
        env.put("PATH", "/system/bin:/system/xbin");
        env.put("HOME", child(scratch,"home").getCanonicalPath());
        env.put("TMPDIR", child(scratch,"tmp").getCanonicalPath());
        env.put("TMP", child(scratch,"tmp").getCanonicalPath());
        env.put("TEMP", child(scratch,"tmp").getCanonicalPath());
        env.put("XDG_CACHE_HOME", child(scratch,"cache").getCanonicalPath());
        env.put("XDG_CONFIG_HOME", child(scratch,"config").getCanonicalPath());
        env.put("XDG_RUNTIME_DIR", child(scratch,"xdg-runtime").getCanonicalPath());
        env.put("WINEPREFIX", prefix.getCanonicalPath());
        env.put("WINEARCH", "win64");
        env.put("WINEDEBUG", "-all,err+all,+loaddll,+module,+process,+seh,+server,+file,+setupapi,+service,+wineboot");
        // Do NOT globally force bootstrap mode. Wine controls it during internal --init.
        if (env.containsKey("WINEBOOTSTRAPMODE"))
            throw new SecurityException("Bootstrap mode leaked into explicit help environment");
        // Skip only Wine initial pre-exec; later Wine child-process exec still happens.
        // The source-patched v6 NTDLL redirects that child to the verified APK path.
        env.put("WINELOADERNOEXEC", "1");
        env.put("WINESERVER", server.getCanonicalPath());
        // Wine's ARM64 get_pe_dir() appends /aarch64-windows to each search ROOT.
        // Previous v7 mistakenly supplied a directory of PE DLLs directly.
        // The v28 scratch uses the correct root and directory layout.
        env.put("WINEDLLPATH", child(scratch,"runtime/lib/wine").getCanonicalPath());
        env.put("CHAROITE_WINE29_V6_NATIVE_DIR", nativeDir.getCanonicalPath());
        File childLoader = child(nativeDir, NATIVE_LOADER);
        if (!childLoader.isFile() || !childLoader.getCanonicalFile().equals(childLoader.getAbsoluteFile()))
            throw new SecurityException("V6 source-verified child loader absent from nativeLibraryDir");
        env.put("CHAROITE_WINE29_V6_LOADER_EXEC", childLoader.getCanonicalPath());
        // Initial PE NTDLL lookup, before ordinary WINEDLLPATH DLL resolution.
        // The 111 PE/NLS files were copied with SHA-256 verification in v6 only.
        File peNtdll = child(library,"ntdll.dll");
        if (!peNtdll.isFile()
                || !peNtdll.getCanonicalFile().equals(peNtdll.getAbsoluteFile()))
            throw new SecurityException("Wine29 verified Windows NTDLL PE absent");
        env.put("CHAROITE_WINE29_V6_PE_DIR", library.getCanonicalPath());
        // Native Wine 10 ntdll and wineserver must use the new, verified
        // scratch-local NLS directory, never the read-only APK library tree.
        File dataDir = child(scratch,"runtime/share/wine");
        if (!child(dataDir,"nls/locale.nls").isFile()
                || !child(dataDir,"nls/l_intl.nls").isFile())
            throw new SecurityException("Fresh Wine29 NLS layout incomplete");
        env.put("CHAROITE_WINE29_V6_DATA_DIR", dataDir.getCanonicalPath());
        File wineInf=child(dataDir,"wine.inf");
        if(!wineInf.isFile() || !wineInf.getCanonicalFile().equals(wineInf.getAbsoluteFile())
                || wineInf.length()!=163451L)
            throw new SecurityException("V28 isolated WINEDATADIR/wine.inf missing");
        env.put("WINEDATADIR",dataDir.getCanonicalPath());
        env.put("LC_ALL", "C");
        return env;
    }

    private static String sanitizeLog(String value, File root) {
        StringBuilder safe = new StringBuilder();
        String prefix = root.getAbsolutePath();
        for (String line : value.split("\n", -1)) {
            String lower = line.toLowerCase(Locale.US);
            if (lower.contains("env=") || lower.contains("password")
                    || lower.contains("secret") || lower.contains("token=")) {
                safe.append("[redacted sensitive process line]\n");
                continue;
            }
            String cleaned = line.replace(prefix, "[v6-private-scratch]")
                    .replace('\r', ' ').replace('\0', ' ');
            safe.append(cleaned.length() > 760 ? cleaned.substring(0, 760) + " [clipped]" : cleaned).append('\n');
            if (safe.length() >= 16000) break;
        }
        return safe.toString();
    }

    private static String boundedLog(File file) throws Exception {
        if (!file.isFile()) return "(no process output)";
        long size = file.length();
        if (size == 0) return "(empty)";
        try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
            if (size <= 12288) {
                byte[] full = new byte[(int) size];
                input.readFully(full);
                return sanitizeLog(new String(full, "UTF-8"), file.getParentFile());
            }
            byte[] head = new byte[6144];
            byte[] tail = new byte[6144];
            input.readFully(head);
            input.seek(size - tail.length);
            input.readFully(tail);
            return sanitizeLog(new String(head,"UTF-8")
                + "\n[... skipped middle of " + size + " bytes ...]\n"
                + new String(tail,"UTF-8"), file.getParentFile());
        }
    }


    private static boolean[] socketAndLock(File prefix) throws Exception {
        File top = child(prefix, ".wineserver");
        boolean[] observed = new boolean[]{false, false};
        if (!top.isDirectory() || !top.getCanonicalFile().equals(top.getAbsoluteFile()))
            return observed;
        File[] entries = top.listFiles();
        if (entries == null) return observed;
        int count = 0;
        for (File dir:entries) {
            if (count++ >= 16) break;
            if (!dir.getName().matches("server-[0-9a-f]+-[0-9a-f]+")
                    || !dir.getCanonicalFile().equals(dir.getAbsoluteFile())
                    || !dir.isDirectory()) continue;
            for (String name:new String[]{"socket","lock"}) {
                File candidate = child(dir,name);
                try {
                    StructStat stat = Os.lstat(candidate.getAbsolutePath());
                    if ("socket".equals(name) && OsConstants.S_ISSOCK(stat.st_mode))
                        observed[0] = true;
                    if ("lock".equals(name) && OsConstants.S_ISREG(stat.st_mode))
                        observed[1] = true;
                } catch (android.system.ErrnoException ignored) {
                    // A missing socket or lock is not a positive result.
                }
            }
        }
        return observed;
    }

    /** Verify v6 APK-owned native ELF cohort BEFORE a private scratch exists. */
    private static void verifyV6Native(Context context) throws Exception {
        if (!PACKAGE.equals(context.getPackageName()))
            throw new SecurityException("Only experimental Next app may run v6");
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        try (InputStream input = context.getAssets().open(V6_INDEX)) {
            byte[] block = new byte[4096];
            int n;
            while ((n = input.read(block)) != -1) {
                if (raw.size() + n > 8192)
                    throw new SecurityException("Oversized v6 native sealed index");
                raw.write(block, 0, n);
            }
        }
        JSONObject index = new JSONObject(raw.toString("UTF-8"));
        if (index.getInt("schema_version") != 1
                || !PACKAGE.equals(index.getString("package"))
                || !index.getBoolean("preflight_verified")
                || !index.getBoolean("apk_only_native_stage")
                || index.getBoolean("launch_ready")
                || index.getBoolean("native_executed")
                || index.getBoolean("wineboot_executed")
                || index.getBoolean("prefix_created")
                || index.getBoolean("device_tested")
                || index.getBoolean("games_tested")
                || !"c74acb09d51b447f5d5ac56c87608d3ec565a767".equals(index.getString("native_source_revision"))
                || !"wine10-arm64ec-dependencies.0.12-sealed-data-candidate".equals(index.getString("sealed_111_file_cohort")))
            throw new SecurityException("V6 native APK source or readiness manifest incorrect");
        JSONObject files = index.getJSONObject("native_files");
        if (files.length() != 3)
            throw new SecurityException("V6 native cohort is not exactly three files");
        File nativeDir = new File(context.getApplicationInfo().nativeLibraryDir).getCanonicalFile();
        if (!nativeDir.isDirectory() || !nativeDir.getAbsolutePath().contains("/lib/arm64"))
            throw new SecurityException("V6 native cohort not in APK-owned ARM64 library directory");
        for (String key : new String[]{"loader", "ntdll", "wineserver"}) {
            String filename = "libcharoite_wine29_v6_" + key + ".so";
            JSONObject rec = files.getJSONObject(key);
            long size = rec.getLong("size");
            if (!filename.equals(rec.getString("filename"))
                    || !"AArch64".equals(rec.getString("elf_machine"))
                    || rec.getLong("min_load_alignment") < 16384L
                    || size < 1024L || size > 32L*1024L*1024L
                    || !rec.getString("sha256").matches("[0-9a-f]{64}"))
                throw new SecurityException("V6 APK native manifest rejects " + key);
            File file = child(nativeDir,filename);
            StructStat stat = Os.lstat(file.getAbsolutePath());
            if (!OsConstants.S_ISREG(stat.st_mode)
                    || file.length()!=size || !file.canExecute()
                    || !file.getCanonicalFile().equals(file.getAbsoluteFile()))
                throw new SecurityException("V6 APK native ELF unsafe: " + key);
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            long count=0;
            try (InputStream in = new FileInputStream(file)) {
                int n; byte[] buf = new byte[16384];
                while ((n=in.read(buf))!=-1) {
                    count += n;
                    if (count > size) throw new SecurityException("V6 native ELF oversized");
                    md.update(buf,0,n);
                }
            }
            if (count != size || !rec.getString("sha256").equals(hex(md.digest())))
                throw new SecurityException("V6 native ELF hash mismatch: " + key);
        }
    }


    /** Inspect and SHA-256-verify the source-built ARM64 services.exe APK asset
     * BEFORE creating a new scratch or launching anything. The historical v6
     * scratch is neither visited nor used. */
    private static byte[] verifyV7Services(Context context) throws Exception {
        ByteArrayOutputStream indexBytes = new ByteArrayOutputStream();
        try (InputStream src = context.getAssets().open(SERVICES_INDEX)) {
            byte[] buf=new byte[4096]; int n;
            while ((n=src.read(buf))!=-1) {
                if (indexBytes.size()+n>8192) throw new SecurityException("V7 source index oversized");
                indexBytes.write(buf,0,n);
            }
        }
        JSONObject index = new JSONObject(indexBytes.toString("UTF-8"));
        if (index.getInt("schema_version")!=1 || !PACKAGE.equals(index.getString("package"))
                || !"c74acb09d51b447f5d5ac56c87608d3ec565a767".equals(index.getString("wine_source_commit"))
                || index.getLong("source_run")!=42409561051L
                || !"f32a3563254b2ae6447d6cf2e6639be3e7e6d9d9".equals(index.getString("source_build_commit"))
                || index.getLong("source_artifact_id")!=13589325323L
                || !"sha256:fba183ee44a632c2e45608dace22ce71108129882e2854fd51bf077c04247a34".equals(index.getString("source_artifact_digest"))
                || !"services.exe".equals(index.getString("image_name"))
                || !"0xAA64".equals(index.getString("pe_machine"))
                || !SERVICES_ASSET.equals(index.getString("asset"))
                || !index.getBoolean("apk_stage_only")
                || index.getBoolean("windows_executed")
                || index.getBoolean("prefix_initialized")
                || index.getBoolean("launch_ready")
                || index.getJSONArray("ordinary_imports").length()!=7
                || index.getJSONArray("delay_imports").length()!=0)
            throw new SecurityException("V7 services.exe source integrity metadata mismatch");
        long expectedSize=index.getLong("size");
        String expectedHash=index.getString("sha256");
        if (expectedSize<1024 || expectedSize>16L*1024L*1024L || !expectedHash.matches("[a-f0-9]{64}"))
            throw new SecurityException("V7 services.exe index size/hash unsafe");
        ByteArrayOutputStream data=new ByteArrayOutputStream((int)expectedSize);
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        try(InputStream src=context.getAssets().open(SERVICES_ASSET)) {
            byte[] buf=new byte[16384]; int n;
            while ((n=src.read(buf))!=-1) {
                if (data.size()+n>expectedSize)
                    throw new SecurityException("V7 services.exe asset oversized");
                digest.update(buf,0,n);
                data.write(buf,0,n);
            }
        }
        byte[] pe=data.toByteArray();
        if (pe.length!=expectedSize || !expectedHash.equals(hex(digest.digest())))
            throw new SecurityException("V7 services.exe packaged PE SHA-256 mismatch");
        int offset=(pe[0x3c]&255)|((pe[0x3d]&255)<<8)|((pe[0x3e]&255)<<16)|((pe[0x3f]&255)<<24);
        if (pe.length<128 || pe[0]!='M' || pe[1]!='Z'
                || offset<64 || offset>pe.length-24
                || pe[offset]!='P' || pe[offset+1]!='E'
                || pe[offset+2]!=0 || pe[offset+3]!=0
                || (pe[offset+4]&255)!=0x64 || (pe[offset+5]&255)!=0xaa)
            throw new SecurityException("V7 services.exe is not Windows ARM64 PE AA64");
        return pe;
    }

    private static byte[] verifyV8Userenv(Context context) throws Exception {
        ByteArrayOutputStream indexBytes = new ByteArrayOutputStream();
        try (InputStream src = context.getAssets().open(USERENV_INDEX)) {
            byte[] buf=new byte[4096]; int n;
            while ((n=src.read(buf))!=-1) {
                if (indexBytes.size()+n>8192) throw new SecurityException("V8 source index oversized");
                indexBytes.write(buf,0,n);
            }
        }
        JSONObject index = new JSONObject(indexBytes.toString("UTF-8"));
        if (index.getInt("schema_version")!=1 || !PACKAGE.equals(index.getString("package"))
                || !"c74acb09d51b447f5d5ac56c87608d3ec565a767".equals(index.getString("wine_source_commit"))
                || index.getLong("source_run")!=42419386776L
                || !"523e66511a3504f0705eee508c0fc935999dca2f".equals(index.getString("source_build_commit"))
                || index.getLong("source_artifact_id")!=13593275372L
                || !"sha256:524ed4e41b418095c8cb546e31f0754522ce6c3b8501c643feea826c661fc887".equals(index.getString("source_artifact_digest"))
                || !"userenv.dll".equals(index.getString("image_name"))
                || !"0xAA64".equals(index.getString("pe_machine"))
                || !USERENV_ASSET.equals(index.getString("asset"))
                || !index.getBoolean("apk_stage_only")
                || index.getBoolean("windows_executed")
                || index.getBoolean("prefix_initialized")
                || index.getBoolean("launch_ready")
                || (index.getJSONArray("ordinary_imports").length()<1 || index.getJSONArray("ordinary_imports").length()>12)
                || index.getJSONArray("delay_imports").length()!=0
                || index.getJSONArray("ordinary_imports_unbundled_after_candidate").length()!=0
                || index.getJSONArray("all_unbundled_after_candidate").length()!=0
                || !"0xA64E".equals(index.getString("arm64x_container_machine")))
            throw new SecurityException("V8 userenv.dll source integrity metadata mismatch");
        long expectedSize=index.getLong("size");
        String expectedHash=index.getString("sha256");
        if (expectedSize<1024 || expectedSize>16L*1024L*1024L || !expectedHash.matches("[a-f0-9]{64}"))
            throw new SecurityException("V8 userenv.dll index size/hash unsafe");
        ByteArrayOutputStream data=new ByteArrayOutputStream((int)expectedSize);
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        try(InputStream src=context.getAssets().open(USERENV_ASSET)) {
            byte[] buf=new byte[16384]; int n;
            while ((n=src.read(buf))!=-1) {
                if (data.size()+n>expectedSize)
                    throw new SecurityException("V8 userenv.dll asset oversized");
                digest.update(buf,0,n);
                data.write(buf,0,n);
            }
        }
        byte[] pe=data.toByteArray();
        if (pe.length!=expectedSize || !expectedHash.equals(hex(digest.digest())))
            throw new SecurityException("V8 userenv.dll packaged PE SHA-256 mismatch");
        int offset=(pe[0x3c]&255)|((pe[0x3d]&255)<<8)|((pe[0x3e]&255)<<16)|((pe[0x3f]&255)<<24);
        if (pe.length<128 || pe[0]!='M' || pe[1]!='Z'
                || offset<64 || offset>pe.length-24
                || pe[offset]!='P' || pe[offset+1]!='E'
                || pe[offset+2]!=0 || pe[offset+3]!=0
                || (pe[offset+4]&255)!=0x64 || (pe[offset+5]&255)!=0xaa)
            throw new SecurityException("V8 userenv.dll is not Windows ARM64 PE AA64");
        return pe;
    }


    /** Fail closed on all pinned v9 sc.exe evidence BEFORE any new scratch exists. */
    private static byte[] verifyV17Sc(Context context) throws Exception {
        ByteArrayOutputStream rawIndex = new ByteArrayOutputStream();
        try (InputStream input=context.getAssets().open(SC_INDEX)) {
            int n; byte[] buf=new byte[4096];
            while ((n=input.read(buf))!=-1) {
                if (rawIndex.size()+n>8192) throw new SecurityException("V28 SCM index oversized");
                rawIndex.write(buf,0,n);
            }
        }
        JSONObject index=new JSONObject(rawIndex.toString("UTF-8"));
        if (index.getInt("schema_version")!=1
                || !PACKAGE.equals(index.getString("package"))
                || !"c74acb09d51b447f5d5ac56c87608d3ec565a767".equals(index.getString("wine_source_commit"))
                || index.getLong("source_run")!=42426173638L
                || !"311a141fa255886020c5e2adab643db0e954a07a".equals(index.getString("source_build_commit"))
                || index.getLong("source_artifact_id")!=13595845868L
                || !"sha256:f8ac4ddbdca513a07ee15b29101b78203d07cd9094e65357e50b9709887e6c54".equals(index.getString("source_artifact_digest"))
                || !"sc.exe".equals(index.getString("image_name"))
                || !"0xAA64".equals(index.getString("pe_machine"))
                || !SC_ASSET.equals(index.getString("asset"))
                || !index.getBoolean("apk_stage_only")
                || index.getBoolean("windows_executed")
                || index.getBoolean("device_tested")
                || index.getBoolean("prefix_initialized")
                || index.getBoolean("scm_verified")
                || index.getBoolean("launch_ready")
                || !index.getBoolean("previous_sealed_111_unchanged")
                || !index.getBoolean("prior_v6_native_cohort_unchanged")
                || !index.getBoolean("prior_v7_services_unchanged")
                || !index.getBoolean("prior_v8_userenv_unchanged")
                || index.getJSONArray("unbundled_imports").length()!=0
                || index.getJSONArray("delay_imports").length()!=0) {
            throw new SecurityException("V28 pinned ARM64 sc.exe source or ancestry mismatch");
        }
        JSONArray imports=index.getJSONArray("ordinary_imports");
        boolean advapi=false;
        for(int i=0;i<imports.length();i++)
            if ("advapi32.dll".equals(imports.getString(i))) advapi=true;
        if (!advapi || imports.length()>8) throw new SecurityException("V28 SCM PE imports invalid");
        long length=index.getLong("size");
        String hash=index.getString("sha256");
        if (length<1024 || length>16L*1024*1024 || !hash.matches("[a-f0-9]{64}"))
            throw new SecurityException("V28 SCM PE asset index size/hash unsafe");
        ByteArrayOutputStream data=new ByteArrayOutputStream((int)length);
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        try(InputStream input=context.getAssets().open(SC_ASSET)) {
            int n;byte[] buf=new byte[16384];
            while((n=input.read(buf))!=-1) {
                if (data.size()+n>length) throw new SecurityException("V28 SCM PE asset too large");
                data.write(buf,0,n);digest.update(buf,0,n);
            }
        }
        byte[] pe=data.toByteArray();
        if (pe.length!=length || !hash.equals(hex(digest.digest())) || pe.length<128
                || pe[0]!='M' || pe[1]!='Z')
            throw new SecurityException("V28 SCM asset SHA-256/DOS header failed");
        int offset=(pe[0x3c]&255)|((pe[0x3d]&255)<<8)|((pe[0x3e]&255)<<16)|((pe[0x3f]&255)<<24);
        if(offset<64 || offset>pe.length-24 || pe[offset]!='P' || pe[offset+1]!='E'
                || pe[offset+2]!=0 || pe[offset+3]!=0
                || (pe[offset+4]&255)!=0x64 || (pe[offset+5]&255)!=0xaa)
            throw new SecurityException("V28 SCM client not ARM64 PE AA64");
        return pe;
    }


    /** Verify the NEW independently cross-built Wine prefix-setup cohort BEFORE
     * allocating V28 scratch. No historic scratch or registry is ever inspected. */
    private static byte[][] verifyV28Setup(Context context) throws Exception {
        ByteArrayOutputStream indexBytes=new ByteArrayOutputStream();
        try(InputStream input=context.getAssets().open(SETUP_INDEX)) {
            byte[] buf=new byte[4096];int n;
            while((n=input.read(buf))!=-1) {
                if(indexBytes.size()+n>16384) throw new SecurityException("V28 setup index oversized");
                indexBytes.write(buf,0,n);
            }
        }
        JSONObject index=new JSONObject(indexBytes.toString("UTF-8"));
        if(index.getInt("schema_version")!=1
                || !PACKAGE.equals(index.getString("package"))
                || !"c74acb09d51b447f5d5ac56c87608d3ec565a767".equals(index.getString("wine_source_commit"))
                || index.getLong("source_run")!=42552476223L
                || !"b6d180240adf2e8c354e9a5a016c828ca04a9911".equals(index.getString("source_build_commit"))
                || index.getLong("source_artifact_id")!=13645473200L
                || !"sha256:6d86ac6848e81af2190074c0e93f2ecf4aa6fc41cb7a72d15a55dc79d55b8581".equals(index.getString("source_artifact_digest"))
                || !index.getBoolean("prior_sealed_111_unchanged")
                || !index.getBoolean("prior_v6_native_unchanged")
                || !index.getBoolean("prior_v7_services_unchanged")
                || !index.getBoolean("prior_v8_userenv_unchanged")
                || !index.getBoolean("prior_v9_sc_unchanged")
                || !index.getBoolean("apk_stage_only")
                || index.getBoolean("wine_executed") || index.getBoolean("prefix_initialized")
                || index.getBoolean("device_tested") || index.getBoolean("scm_verified")
                || index.getBoolean("launch_ready"))
            throw new SecurityException("V28 pinned INF/PE setup provenance mismatch");
        JSONObject assets=index.getJSONObject("assets");
        if(assets.length()!=3)
            throw new SecurityException("V28 setup index must contain precisely three files");
        String[] names={"rundll32","rpcss","wine_inf"};
        String[] files={"rundll32-arm64.exe.bin","rpcss-arm64.exe.bin","wine.inf"};
        String[] expected={PINNED_RUNDLL32_SHA,PINNED_RPCSS_SHA,PINNED_WINE_INF_SHA};
        byte[][] verified=new byte[3][];
        for(int i=0;i<names.length;i++) {
            JSONObject item=assets.getJSONObject(names[i]);
            String asset=SETUP_ROOT+files[i];
            long length=item.getLong("size");
            if(!asset.equals(item.getString("asset")) || length<1024 || length>1024*1024
                    || !expected[i].equals(item.getString("sha256")))
                throw new SecurityException("V28 setup asset identity/size/hash is not pinned");
            if(i<2) {
                if(!"0xAA64".equals(item.getString("pe_machine"))
                        || item.getJSONArray("delay_imports").length()!=0
                        || item.getJSONArray("unbundled_imports").length()!=0)
                    throw new SecurityException("V28 ARM64 setup PE import closure missing");
                JSONArray imports=item.getJSONArray("ordinary_imports");
                String required=(i==0?"kernelbase.dll":"rpcrt4.dll");
                boolean present=false;
                for(int j=0;j<imports.length();j++) {
                    if(required.equals(imports.getString(j))) present=true;
                }
                if(!present || imports.length()<1 || imports.length()>10)
                    throw new SecurityException("V28 setup PE imports do not match source");
            }
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            ByteArrayOutputStream content=new ByteArrayOutputStream((int)length);
            try(InputStream input=context.getAssets().open(asset)) {
                byte[] buf=new byte[16384];int n;
                while((n=input.read(buf))!=-1) {
                    if(content.size()+n>length)
                        throw new SecurityException("V28 setup asset exceeds source-bound size");
                    digest.update(buf,0,n);content.write(buf,0,n);
                }
            }
            byte[] bytes=content.toByteArray();
            if(bytes.length!=length || !expected[i].equals(hex(digest.digest())))
                throw new SecurityException("V28 setup asset SHA-256 differs from source");
            if(i<2) {
                if(bytes.length<128 || bytes[0]!='M' || bytes[1]!='Z')
                    throw new SecurityException("V28 source-built setup PE DOS signature absent");
                int off=(bytes[0x3c]&255)|((bytes[0x3d]&255)<<8)|
                        ((bytes[0x3e]&255)<<16)|((bytes[0x3f]&255)<<24);
                if(off<64 || off>bytes.length-24 || bytes[off]!='P' || bytes[off+1]!='E'
                        || bytes[off+2]!=0 || bytes[off+3]!=0
                        || (bytes[off+4]&255)!=0x64 || (bytes[off+5]&255)!=0xaa)
                    throw new SecurityException("V28 setup file is not source-built ARM64 PE AA64");
            } else {
                String inf=new String(bytes,"UTF-8");
                if(!inf.contains("[DefaultInstall.ntarm64.Services]")
                        || !inf.contains("AddService=RpcSs") || !inf.contains("[RpcSsService]")
                        || !inf.contains("ServiceBinary="))
                    throw new SecurityException("V28 pinned Wine INF does not install RpcSs");
            }
            verified[i]=bytes;
        }
        return verified;
    }

    /** Copy only verified bundled inputs to a brand-new v28 scratch path. */
    private static void stageV28SetupModule(byte[] content,File dst,String expectedSha)
            throws Exception {
        if(content==null || content.length<1024 || dst.exists()
                || !dst.getCanonicalFile().equals(dst.getAbsoluteFile()))
            throw new SecurityException("V28 setup scratch destination is unsafe");
        mkdir(dst.getParentFile());
        try(FileOutputStream output=new FileOutputStream(dst)) {
            output.write(content);output.getFD().sync();
        }
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        try(InputStream input=new FileInputStream(dst)) {
            byte[] buf=new byte[16384];int n;
            while((n=input.read(buf))!=-1) digest.update(buf,0,n);
        }
        if(dst.length()!=content.length || !expectedSha.equals(hex(digest.digest())))
            throw new SecurityException("V28 setup scratch module SHA-256 mismatch");
    }


    /** V28 new-prefix-only post-finalization read, bounded to 1 MiB; no raw registry output. */
    private static void appendV28RegistryMarkers(StringBuilder out, File scratch) throws Exception {
        File prefix = child(scratch, "prefix");
        File file = child(prefix, "system.reg");
        if (!file.isFile() || !file.getCanonicalFile().equals(file.getAbsoluteFile())) {
            out.append("V28 finalized system.reg safe-file gate: false; no contents read\n");
            return;
        }
        StructStat st = Os.lstat(file.getAbsolutePath());
        if (!OsConstants.S_ISREG(st.st_mode) || file.length() <= 0 || file.length() > 1024L*1024L) {
            out.append("V28 finalized system.reg bounded regular-file gate: false; no contents read\n");
            return;
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (InputStream in = new FileInputStream(file)) {
            byte[] chunk = new byte[8192]; int read;
            while ((read=in.read(chunk))!=-1) {
                if(bytes.size()+read > 1024*1024) throw new SecurityException("V28 registry grew beyond 1 MiB");
                bytes.write(chunk,0,read);
            }
        }
        String data = bytes.toString("UTF-8");
        boolean validHeader=data.startsWith("WINE REGISTRY Version");
        boolean anyServices=false, rpcss=false, image=false, start=false, type=false, inside=false;
        int serviceRoots=0;
        for (String line : data.split("\n")) {
            String t=line.trim();
            if (t.startsWith("[") && t.contains("]")) {
                String key=t.substring(1,t.indexOf(']')).toLowerCase(Locale.US).replace("\\\\","\\");
                int at=key.indexOf("\\services\\");
                anyServices|=at>=0;
                String tail=at<0 ? "" : key.substring(at+"\\services\\".length());
                boolean root=at>=0 && tail.length()>0 && !tail.contains("\\");
                if(root) serviceRoots++;
                inside=root && "rpcss".equals(tail);
                rpcss|=inside;
            } else if(inside) {
                String lower=t.toLowerCase(Locale.US);
                image|=lower.startsWith("\"imagepath\"=");
                start|=lower.startsWith("\"start\"=");
                type|=lower.startsWith("\"type\"=");
            }
        }
        out.append("V28 POST-FINALIZATION system.reg format recognized: ").append(validHeader).append('\n');
        out.append("V28 POST-FINALIZATION any Services registry section: ").append(anyServices).append('\n');
        out.append("V28 POST-FINALIZATION service-root section count: ").append(serviceRoots).append('\n');
        out.append("V28 POST-FINALIZATION exact RpcSs service-root section: ").append(rpcss).append('\n');
        out.append("V28 POST-FINALIZATION RpcSs ImagePath field present: ").append(image).append('\n');
        out.append("V28 POST-FINALIZATION RpcSs Start field present: ").append(start).append('\n');
        out.append("V28 POST-FINALIZATION RpcSs Type field present: ").append(type).append('\n');
        out.append("V28 registry raw values, keys, identities, paths NOT copied to report\n");
    }


    /** Scan ONLY the fresh V28 private output after the single Wineboot process
     * finishes. At most 2 MiB read; emit ONLY bounded booleans, never raw logs. */
    private static boolean appendV28InfTraceMarkers(StringBuilder out, File log) throws Exception {
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) {
            out.append("V28 Wineboot trace safe-file gate: false\n");
            return false;
        }
        StructStat st=Os.lstat(log.getAbsolutePath());
        long size=log.length();
        if (!OsConstants.S_ISREG(st.st_mode) || size>2L*1024L*1024L || size<0) {
            out.append("V28 Wineboot trace bounded regular-file gate: false\n");
            return false;
        }
        ByteArrayOutputStream bytes=new ByteArrayOutputStream((int)Math.min(size,65536L));
        try(InputStream input=new FileInputStream(log)) {
            byte[] buf=new byte[8192]; int n;
            while((n=input.read(buf))!=-1) {
                if(bytes.size()+n>2L*1024L*1024L)
                    throw new SecurityException("V28 trace exceeded 2 MiB");
                bytes.write(buf,0,n);
            }
        }
        String data=bytes.toString("UTF-8").toLowerCase(Locale.US);
        out.append("V28 Wineboot trace channel observed: ").append(data.contains("trace:wineboot:")).append('\n');
        out.append("V28 Wineboot start_rundll32 trace observed: ")
           .append(data.contains("trace:wineboot:start_rundll32")).append('\n');
        out.append("V28 internal PreInstall command marker observed: ")
           .append(data.contains("installhinfsection preinstall")).append('\n');
        out.append("V28 internal DefaultInstall command marker observed: ")
           .append(data.contains("installhinfsection defaultinstall")).append('\n');
        out.append("V28 Wineboot INF not-found/update complaint observed: ")
           .append(data.contains("wine.inf not found") || data.contains("failed to update")).append('\n');
        out.append("V28 process trace rundll32.exe mentioned: ")
           .append(data.contains("rundll32.exe")).append('\n');
        out.append("V28 process trace SetupAPI InstallHinfSection mentioned: ")
           .append(data.contains("installhinfsection")).append('\n');
        out.append("V28 private Wineboot trace bounded scan: PASS; raw lines/paths NOT copied\n");
        return data.contains("installhinfsection defaultinstall");
    }

    /** Bounded V28-only helper trace; report booleans, no raw paths. */
    private static void appendV28HelperTraceMarkers(StringBuilder out, File log, boolean classify) throws Exception {
        if (!log.isFile() || !log.getCanonicalFile().equals(log.getAbsoluteFile())) {
            out.append("V28 helper trace safe-file gate: false\n");
            return;
        }
        StructStat st=Os.lstat(log.getAbsolutePath());
        long size=log.length();
        if (!OsConstants.S_ISREG(st.st_mode) || size<=0 || size>4L*1024L*1024L) {
            out.append("V28 helper trace bounded regular-file gate: false\n");
            return;
        }
        ByteArrayOutputStream buf=new ByteArrayOutputStream((int)Math.min(size,65536L));
        try(InputStream in=new FileInputStream(log)) {
            byte[] chunk=new byte[8192]; int n;
            while ((n=in.read(chunk))!=-1) {
                if (buf.size()+n>4L*1024L*1024L) throw new SecurityException("V28 helper trace bound");
                buf.write(chunk,0,n);
            }
        }
        String helper = buf.toString("UTF-8");
        String data = helper.toLowerCase(Locale.US);
        if (classify) {
            StringBuilder categories = new StringBuilder();
            CharoiteWine29V28ScopedTriage.describeSetupErrorSites(categories, helper);
            CharoiteWine29V28ScopedTriage.classifySetupApi(categories, helper);
            out.insert(out.indexOf("\n", out.indexOf("\n") + 1) + 1, categories);
        }
        out.append("V28 helper trace INF open failure marker: ")
           .append(data.contains("failed to open") || data.contains("cannot open") || data.contains("invalid inf")).append('\n');
        out.append("V28 helper trace SetupAPI InstallHinfSection mention: ")
           .append(data.contains("installhinfsection")).append('\n');
        out.append("V28 helper trace ARM64 DefaultInstall selection mention: ")
           .append(data.contains("defaultinstall.ntarm64")).append('\n');
        out.append("V28 helper trace RpcSs service creation attempt mention: ")
           .append(data.contains("trace:setupapi:add_service service l\"rpcss\"")).append('\n');
        out.append("V28 helper trace SetupAPI failure marker: ")
           .append(data.contains("err:setupapi") || data.contains("failed err ")).append('\n');
        out.append("V28 helper trace complete bounded scan: PASS; raw output/paths NOT copied\n");
    }

    private static final String[] V32_PAYLOADS = {
        "srgb color space profile.icm", "input.inf", "mouhid.inf", "winebth.inf",
        "winebus.inf", "winehid.inf", "wineusb.inf", "winexinput.inf"
    };

    private static void stageV32Media(Context context, File media, JSONObject manifest)
            throws Exception {
        for (String name : V32_PAYLOADS)
            stageV32File(context, media, manifest, name);
        stageV32File(context, media, manifest, "charoite-v32.inf");
    }

    private static void stageV32File(Context context, File media, JSONObject manifest, String name)
            throws Exception {
        byte[] data = readStandaloneAsset(context, "wine29-v32/" + name, 262144);
        if (!manifest.getString(name).equals(hex(MessageDigest.getInstance("SHA-256").digest(data))))
            throw new SecurityException("Setup media hash mismatch");
        java.nio.file.Files.write(child(media, name).toPath(), data,
                                 java.nio.file.StandardOpenOption.CREATE_NEW);
    }

    private static int countV32Installed(File prefix, JSONObject manifest) throws Exception {
        int verified = 0;
        for (String name : V32_PAYLOADS) {
            String directory = name.endsWith(".icm") ? "windows/system32/spool/drivers/color/" : "windows/inf/";
            File file = child(prefix, "drive_c/" + directory + name);
            if (file.isFile() && file.length() > 0 && file.length() <= 65536
                    && manifest.getString(name).equals(hex(MessageDigest.getInstance("SHA-256")
                        .digest(java.nio.file.Files.readAllBytes(file.toPath())))))
                verified++;
        }
        return verified;
    }

    private static byte[] readStandaloneAsset(Context context, String name, int limit)
            throws Exception {
        try (InputStream source = context.getAssets().open(name)) {
            ByteArrayOutputStream result = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int count;
            while ((count = source.read(chunk)) != -1) {
                if (result.size() + count > limit)
                    throw new SecurityException("Standalone PE asset exceeds bound");
                result.write(chunk, 0, count);
            }
            return result.toByteArray();
        }
    }

    private static int runBoundedPe(File nativeDir, File loader, File server, File scratch,
                                       File prefix, File lib, File executable, File log, String... arguments)
            throws Exception {
        java.util.ArrayList<String> command = new java.util.ArrayList<>();
        command.add(loader.getAbsolutePath());
        command.add(executable.getAbsolutePath());
        java.util.Collections.addAll(command, arguments);
        ProcessBuilder process = new ProcessBuilder(command);
        process.directory(clientDirectory(scratch,prefix,executable,arguments));
        process.redirectErrorStream(true);
        process.redirectOutput(log);
        cleanEnv(process, nativeDir, server, scratch, prefix, lib)
            .put("WINEDEBUG", "-all,err+all");
        Process child = process.start();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        try {
            while (System.nanoTime() < deadline && log.length() <= 65536) {
                if (child.waitFor(100, TimeUnit.MILLISECONDS))
                    return log.length() <= 65536 ? child.exitValue() : -1;
            }
            return -1;
        } finally {
            if (child.isAlive()) {
                child.destroyForcibly();
                child.waitFor(2, TimeUnit.SECONDS);
            }
        }
    }

    private static boolean verifyRpcss(StringBuilder out, File nativeDir, File loader, File server,
                                       Process privateServer, File scratch, File prefix, File lib, File sc, boolean setupPassed)
            throws Exception {
        boolean requestedStart = false;
        for (int attempt = 0; attempt < 4 && privateServer.isAlive(); attempt++) {
            File queryLog = child(scratch, "v29-rpcss-query-" + attempt + ".log");
            int queryExit = runBoundedPe(nativeDir, loader, server, scratch, prefix, lib,
                                            sc, queryLog, "query", "RpcSs");
            String queryOutput = queryExit >= 0
                ? new String(java.nio.file.Files.readAllBytes(queryLog.toPath()),
                             java.nio.charset.StandardCharsets.UTF_8).replace("\r\n", "\n")
                : "";
            String state = queryExit == 0
                ? CharoiteWine29V28ScopedTriage.liveScmState(queryOutput)
                : "UNKNOWN";
            out.append("V29 independent SCM query ").append(attempt + 1)
               .append(" exit=").append(queryExit).append(" state=").append(state).append('\n');
            if (!setupPassed) {
                out.append("V29 failed setup SCM query only; service start and PE smoke skipped\n");
                out.append("V29 SCM service missing marker: ").append(
                    queryOutput.contains("failed to open service 1060\n") || queryOutput.endsWith("failed to open service 1060")).append('\n');
                out.append("V29 SCM RPC unavailable marker: ").append(
                    queryOutput.contains("failed to open service manager: 1722\n") || queryOutput.endsWith("failed to open service manager: 1722")).append('\n');
                return false;
            }
            if ("RUNNING".equals(state)) return privateServer.isAlive();
            if ("STOPPED".equals(state) && !requestedStart && privateServer.isAlive()) {
                File startLog = child(scratch, "v29-rpcss-start.log");
                int startExit = runBoundedPe(nativeDir, loader, server, scratch, prefix, lib,
                                                sc, startLog, "start", "RpcSs");
                requestedStart = true;
                out.append("V29 RpcSs start native exit=").append(startExit).append('\n');
                if (startExit < 0) return false;
            } else if (!"START_PENDING".equals(state)) {
                return false;
            }
            Thread.sleep(500);
        }
        return false;
    }

    private static String shortReport(StringBuilder report, boolean verifyRunning) {
        final String tail=verifyRunning ? "\nEND OF WINE29 V35 BASELINE SETUP AND SCM REPORT\n" : "\nEND OF SHORT V28 PREFIX SETUP SCM REPORT — V28 evidence preserved if generated; all previous generations untouched.\n";
        final int limit=9000-tail.length();
        String summary=report.toString();
        if (verifyRunning) summary=summary.replace("V28 ", "V35 ").replace("v28 ", "v35 ").replace("V29 ", "V35 ");
        if(summary.length()>limit)
            summary=summary.substring(0,limit-100)+"\n[Clipped to 9,000 characters; log evidence retained.]\n";
        return summary+tail;
    }

    public static String run(Context context) {
        return run(context, false, false, null);
    }

    public static String verifyFreshPrefix(Context context) {
        return run(context, true, false, null);
    }

    private static void stageWindowInputs(Context context, File scratch, File prefix, boolean directDraw, boolean primary, boolean sprite, boolean palette, boolean conversion, boolean patched, boolean touch, boolean drag, boolean keys, boolean switching, boolean drift, boolean endurance, boolean audio)
            throws Exception {
        stageX64Emulator(context, prefix);
        String root = "wine29-java-host/";
        String manifest = new String(readStandaloneAsset(context, root + "SHA256SUMS", 1024),
                                     java.nio.charset.StandardCharsets.US_ASCII);
        File host = child(scratch, "display-host/lib/wine");
        // The JNI host derives DATADIR from the location of ntdll.so.
        File sourceNls = child(scratch, "runtime/share/wine/nls");
        File hostNls = child(scratch, "display-host/share/wine/nls");
        File[] tables = sourceNls.listFiles();
        if (tables == null || tables.length != 76)
            throw new SecurityException("Window runtime NLS cohort incomplete");
        // init_paths() derives share/wine through bin/../share/wine.
        // The kernel must be able to traverse bin even when it is empty.
        mkdir(child(scratch, "display-host/bin"));
        mkdir(hostNls);
        for (File table : tables) {
            if (!table.getName().matches("[a-z0-9_]+\\.nls") || !table.isFile()
                    || !table.getCanonicalFile().equals(table.getAbsoluteFile()))
                throw new SecurityException("Unexpected window runtime NLS table");
            java.nio.file.Files.copy(table.toPath(), child(hostNls, table.getName()).toPath());
        }
        boolean controls93=scratch.getName().equals("charoite-next-gui-v93-11")
                || scratch.getName().equals("charoite-next-gui-v93-12");
        for (String name : new String[] {"ntdll.dll", "ntdll.so", "wineandroid.drv",
                                         "wineandroid.so", "win32u.dll", "win32u.so"}) {
            if(controls93 && "wineandroid.so".equals(name)) continue;
            if(controls93 && "win32u.so".equals(name)) {
                String fonts="wine29-v93-font/";
                String sums=new String(readStandaloneAsset(context,fonts+"SHA256SUMS",1024),
                        java.nio.charset.StandardCharsets.US_ASCII);
                for(String module:new String[]{"libfreetype.so","win32u.so","wineandroid.so"}) {
                    byte[] image=readStandaloneAsset(context,fonts+module,32*1024*1024);
                    stageV28SetupModule(image,child(host,"aarch64-unix/"+module),verifyX64Asset(sums,module,image));
                }
                continue;
            }
            byte[] bytes = readStandaloneAsset(context, root + name, 32 * 1024 * 1024);
            File destination = child(host, name.endsWith(".so") ? "aarch64-unix/" + name
                    : "aarch64-windows/" + name);
            stageV28SetupModule(bytes, destination, verifyX64Asset(manifest, name, bytes));
        }
        // JNI's early API-set lookup uses the same PE directory as ntdll.dll.
        File apiSet = child(scratch, "runtime/lib/wine/aarch64-windows/apisetschema.dll");
        if (!apiSet.isFile() || !apiSet.getCanonicalFile().equals(apiSet.getAbsoluteFile()))
            throw new SecurityException("Verified API-set schema is unavailable");
        java.nio.file.Files.copy(apiSet.toPath(), child(host, "aarch64-windows/apisetschema.dll").toPath());

        String explorerManifest = new String(readStandaloneAsset(context, root + "explorer.sha256", 512),
                                             java.nio.charset.StandardCharsets.US_ASCII);
        for (String name : new String[] {"explorer.exe", "ntoskrnl.exe", "hal.dll"}) {
            byte[] image = readStandaloneAsset(context, root + name, 32 * 1024 * 1024);
            stageV28SetupModule(image, child(host, "aarch64-windows/" + name),
                    verifyX64Asset(explorerManifest, name, image));
        }
        // Make the display PEs visible to ordinary System32 imports as well as
        // Wine's builtin lookup, which associates them with their Unix companions.
        File system32 = child(prefix, "drive_c/windows/system32");
        if (!system32.isDirectory() || !system32.getCanonicalFile().equals(system32.getAbsoluteFile()))
            throw new SecurityException("Unexpected window System32 path");
        if(controls93) {
            String dir="wine29-v93-theme/";
            String sums=new String(readStandaloneAsset(context,dir+"SHA256SUMS",2048),
                    java.nio.charset.StandardCharsets.US_ASCII);
            for(String dll:new String[]{"uxtheme.dll","msimg32.dll"}) {
                byte[] image=readStandaloneAsset(context,dir+dll,16*1024*1024);
                String digest=verifyX64Asset(sums,dll,image);
                stageV28SetupModule(image,child(host,"aarch64-windows/"+dll),digest);
                File dest=child(system32,dll);
                if(!dest.exists()) stageV28SetupModule(image,dest,digest);
                else if(!dest.isFile() || !dest.getAbsoluteFile().equals(dest.getCanonicalFile())
                        || !digest.equals(digest78(dest)))
                    throw new SecurityException("Conflicting private V93 provider: "+dll);
            }
            for(String font:new String[]{"tahoma.ttf","tahomabd.ttf","marlett.ttf",
                    "LiberationSans-Regular.ttf","LiberationSans-Bold.ttf"}) {
                byte[] image=readStandaloneAsset(context,dir+font,2*1024*1024);
                stageV28SetupModule(image,child(prefix,"drive_c/windows/fonts/"+font),
                        verifyX64Asset(sums,font,image));
            }
        }
        for (String name : new String[] {"explorer.exe", "wineandroid.drv", "ntoskrnl.exe", "hal.dll"}) {
            File destination = child(system32, name);
            if (!destination.getCanonicalFile().equals(destination.getAbsoluteFile()))
                throw new SecurityException("Unexpected window System32 module path");
            java.nio.file.Files.copy(child(host, "aarch64-windows/" + name).toPath(),
                    destination.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }

        if (directDraw) {
            if (patched) stageDirectDrawV54(context, scratch, prefix, host, primary, sprite, touch, drag, keys, switching, drift, endurance, audio);
            else if (conversion) stageDirectDrawV53(context, scratch, prefix, host);
            else if (palette) stageDirectDrawV52(context, scratch, prefix, host);
            else if (sprite) stageDirectDrawV51(context, scratch, prefix, host);
            else if (primary) stageDirectDrawV50(context, scratch, prefix, host);
            else stageDirectDrawV49(context, scratch, prefix, host);
            return;
        }
        String executable = "x64-input.exe";
        String executableManifest = new String(readStandaloneAsset(context, root + "x64-input.sha256", 512),
                                               java.nio.charset.StandardCharsets.US_ASCII);
        byte[] bytes = readStandaloneAsset(context, root + executable, 65536);
        stageV28SetupModule(bytes, child(host, "x64-window.exe"),
                           verifyX64Asset(executableManifest, executable, bytes));
    }

    private static final String V49_SCRATCH = "charoite-next-wine29-directdraw-v49";
    private static final String[] V49_NAMES = {"ddraw.dll", "wined3d.dll", "opengl32.dll",
        "opengl32.so", "x64-ddraw-offscreen.exe"};
    private static final String[] V49_HASHES = {
        "9ca2036a900a210b8306b26ab6164010e370440da435f1a591d93e3542d08c02",
        "0ed81d579c63a25f9b12d5e707106325e53a8eb3989f5f0323eb4cd9c5ee3648",
        "32061d8c60af333cb0933954862ed3022ecb513708ff4ffef7b427faddea9bee",
        "76d7ebec116b91d179ea208f8da92a7cb252d328d5e592b728fc7e4a5666ccf3",
        "88ca23074b194cdc46bd9c30afb924b7190e13260fed6bd7f90eee6231f02e2c"};
    private static final int[] V49_SIZES = {1098752, 5715456, 2042880, 1752848, 67584};

    private static byte[] readDirectDrawV49(Context context, int index) throws Exception {
        byte[] raw = readStandaloneAsset(context, "wine29-v49-directdraw/" + V49_NAMES[index],
                index == 4 ? 512 * 1024 : 32 * 1024 * 1024);
        if (raw.length != V49_SIZES[index] || !V49_HASHES[index].equals(
                hex(MessageDigest.getInstance("SHA-256").digest(raw))))
            throw new SecurityException("V49 pinned asset mismatch: " + V49_NAMES[index]);
        return raw;
    }

    private static void stageDirectDrawV49(Context context, File scratch, File prefix, File host)
            throws Exception {
        File expected = child(context.getNoBackupFilesDir().getCanonicalFile(), V49_SCRATCH);
        if (!scratch.equals(expected) || !prefix.equals(child(scratch, "prefix"))
                || !host.equals(child(scratch, "display-host/lib/wine")))
            throw new SecurityException("V49 stage must be inside its new private scratch");
        File system32 = child(prefix, "drive_c/windows/system32");
        if (!system32.isDirectory() || !system32.getCanonicalFile().equals(system32.getAbsoluteFile()))
            throw new SecurityException("V49 System32 unsafe");
        for (int i = 0; i < V49_NAMES.length; i++) {
            byte[] raw = readDirectDrawV49(context, i);
            String name = V49_NAMES[i];
            String destination = i < 3 ? "aarch64-windows/" + name
                    : i == 3 ? "aarch64-unix/" + name : name;
            stageV28SetupModule(raw, child(host, destination), V49_HASHES[i]);
            if (i < 3) stageV28SetupModule(raw, child(system32, name), V49_HASHES[i]);
        }
    }

    private static final String V50_SCRATCH = "charoite-next-wine29-directdraw-v50";
    private static final String V50_FIXTURE = "x64-ddraw-primary-v50.exe";
    private static final String V50_FIXTURE_SHA = "1fe4dff0c5ebf6e2ede282dad2c78b59e9aaa70a71e9354f7dc3f91afebc68cd";
    private static final int V50_FIXTURE_SIZE = 71680;

    private static byte[] readDirectDrawV50(Context context) throws Exception {
        byte[] raw = readStandaloneAsset(context, "wine29-v50-directdraw/" + V50_FIXTURE, 512 * 1024);
        if (raw.length != V50_FIXTURE_SIZE || !V50_FIXTURE_SHA.equals(
                hex(MessageDigest.getInstance("SHA-256").digest(raw))))
            throw new SecurityException("V50 pinned fixture mismatch");
        return raw;
    }

    private static void stageDirectDrawV50(Context context, File scratch, File prefix, File host)
            throws Exception {
        File expected = child(context.getNoBackupFilesDir().getCanonicalFile(), V50_SCRATCH);
        if (!scratch.equals(expected) || !prefix.equals(child(scratch, "prefix"))
                || !host.equals(child(scratch, "display-host/lib/wine")))
            throw new SecurityException("V50 stage must be inside its new private scratch");
        File system32 = child(prefix, "drive_c/windows/system32");
        if (!system32.isDirectory() || !system32.getCanonicalFile().equals(system32.getAbsoluteFile()))
            throw new SecurityException("V50 System32 unsafe");
        // Use exact verified v49 provider BYTES from the signed APK, never the consumed device scratch.
        for (int i = 0; i < 4; i++) {
            byte[] raw = readDirectDrawV49(context, i);
            String name = V49_NAMES[i];
            stageV28SetupModule(raw, child(host, (i < 3 ? "aarch64-windows/" : "aarch64-unix/") + name), V49_HASHES[i]);
            if (i < 3) stageV28SetupModule(raw, child(system32, name), V49_HASHES[i]);
        }
        stageV28SetupModule(readDirectDrawV50(context), child(host, V50_FIXTURE), V50_FIXTURE_SHA);
    }

    private static final String V67_SCRATCH = "charoite-next-wine29-directdraw-v67r";
    private static final String V67_FIXTURE = "x64-ddraw-drift-v67.exe";
    private static final String V67_FIXTURE_SHA = "af66376affcffb36df4aed2ff6eda59e3239468e7c01865f80539a4efea05c74";
    private static final int V67_FIXTURE_SIZE = 78848;

    private static byte[] readDirectDrawV67(Context context) throws Exception {
        byte[] raw = readStandaloneAsset(context, "wine29-v67-directdraw/" + V67_FIXTURE, 512 * 1024);
        if (raw.length != V67_FIXTURE_SIZE || !V67_FIXTURE_SHA.equals(
                hex(MessageDigest.getInstance("SHA-256").digest(raw))))
            throw new SecurityException("V67 pinned fixture mismatch");
        return raw;
    }

    private static final String V66_SCRATCH = "charoite-next-wine29-directdraw-v66";
    private static final String V66_FIXTURE = "x64-ddraw-drift-v66.exe";
    private static final String V66_FIXTURE_SHA = "1fdd52bdc3b25f9658035b3ec7ae5c7a0e83295d538d6fe1e2fbca889a4a41a8";
    private static final int V66_FIXTURE_SIZE = 77312;

    private static byte[] readDirectDrawV66(Context context) throws Exception {
        byte[] raw = readStandaloneAsset(context, "wine29-v66-directdraw/" + V66_FIXTURE, 512 * 1024);
        if (raw.length != V66_FIXTURE_SIZE || !V66_FIXTURE_SHA.equals(
                hex(MessageDigest.getInstance("SHA-256").digest(raw))))
            throw new SecurityException("V66 pinned fixture mismatch");
        return raw;
    }

    private static final String V65_SCRATCH = "charoite-next-wine29-directdraw-v65";
    private static final String V65_FIXTURE = "x64-ddraw-drift-v65.exe";
    private static final String V65_FIXTURE_SHA = "c7471830efdacfaf8450d150d6297b6269c1c6a0d7163444c683e1b96fcc9ac2";
    private static final int V65_FIXTURE_SIZE = 76288;

    private static byte[] readDirectDrawV65(Context context) throws Exception {
        byte[] raw = readStandaloneAsset(context, "wine29-v65-directdraw/" + V65_FIXTURE, 512 * 1024);
        if (raw.length != V65_FIXTURE_SIZE || !V65_FIXTURE_SHA.equals(
                hex(MessageDigest.getInstance("SHA-256").digest(raw))))
            throw new SecurityException("V65 pinned fixture mismatch");
        return raw;
    }

    private static final String V64_SCRATCH = "charoite-next-wine29-directdraw-v64";
    private static final String V64_FIXTURE = "x64-ddraw-keys-v64.exe";
    private static final String V64_FIXTURE_SHA = "ce20f57e82411122959bbbd1b2d0b19736c9e993bd6ac9fe6d119b8753af4008";
    private static final int V64_FIXTURE_SIZE = 73728;

    private static byte[] readDirectDrawV64(Context context) throws Exception {
        byte[] raw = readStandaloneAsset(context, "wine29-v64-directdraw/" + V64_FIXTURE, 512 * 1024);
        if (raw.length != V64_FIXTURE_SIZE || !V64_FIXTURE_SHA.equals(
                hex(MessageDigest.getInstance("SHA-256").digest(raw))))
            throw new SecurityException("V64 pinned fixture mismatch");
        return raw;
    }

    private static final String V63_SCRATCH = "charoite-next-wine29-directdraw-v63";
    private static final String V63_FIXTURE = "x64-ddraw-keys-v63.exe";
    private static final String V63_FIXTURE_SHA = "118638e92da98c4355fc4d5ce7b2b6e448a371633a8f0b87f915c05509374ab3";
    private static final int V63_FIXTURE_SIZE = 73728;

    private static byte[] readDirectDrawV63(Context context) throws Exception {
        byte[] raw = readStandaloneAsset(context, "wine29-v63-directdraw/" + V63_FIXTURE, 512 * 1024);
        if (raw.length != V63_FIXTURE_SIZE || !V63_FIXTURE_SHA.equals(
                hex(MessageDigest.getInstance("SHA-256").digest(raw))))
            throw new SecurityException("V63 pinned fixture mismatch");
        return raw;
    }

    private static final String V62_SCRATCH = "charoite-next-wine29-directdraw-v62";
    private static final String V59_FIXTURE = "x64-ddraw-drag-v59.exe";
    private static final String V59_FIXTURE_SHA = "add69895cf1062f57ae19959ef36d4c3f7ddd59e5516c6d1edf8b4fcc42bed81";
    private static final int V59_FIXTURE_SIZE = 74240;

    private static byte[] readDirectDrawV59(Context context) throws Exception {
        byte[] raw = readStandaloneAsset(context, "wine29-v59-directdraw/" + V59_FIXTURE, 512 * 1024);
        if (raw.length != V59_FIXTURE_SIZE || !V59_FIXTURE_SHA.equals(
                hex(MessageDigest.getInstance("SHA-256").digest(raw))))
            throw new SecurityException("V59 pinned fixture mismatch");
        return raw;
    }

    private static final String V58_SCRATCH = "charoite-next-wine29-directdraw-v58";
    private static final String V58_FIXTURE = "x64-ddraw-touch-v58.exe";
    private static final String V58_FIXTURE_SHA = "45134028d50f60dfaed5b3fb0de1538bb1939da4426b768a9533ffcb7730d983";
    private static final int V58_FIXTURE_SIZE = 74240;

    private static byte[] readDirectDrawV58(Context context) throws Exception {
        byte[] raw = readStandaloneAsset(context, "wine29-v58-directdraw/" + V58_FIXTURE, 512 * 1024);
        if (raw.length != V58_FIXTURE_SIZE || !V58_FIXTURE_SHA.equals(
                hex(MessageDigest.getInstance("SHA-256").digest(raw))))
            throw new SecurityException("V58 pinned fixture mismatch");
        return raw;
    }

    private static final String V56_SCRATCH = "charoite-next-wine29-directdraw-v56";
    private static final String V56_FIXTURE = "x64-ddraw-motion-v56.exe";
    private static final String V56_FIXTURE_SHA = "aa34d032f0cc63363e13b20b183c1fc76c6ef546a248625a1e73f0c56a5b1ae6";
    private static final int V56_FIXTURE_SIZE = 72192;

    private static byte[] readDirectDrawV56(Context context) throws Exception {
        byte[] raw = readStandaloneAsset(context, "wine29-v56-directdraw/" + V56_FIXTURE, 512 * 1024);
        if (raw.length != V56_FIXTURE_SIZE || !V56_FIXTURE_SHA.equals(
                hex(MessageDigest.getInstance("SHA-256").digest(raw))))
            throw new SecurityException("V56 pinned fixture mismatch");
        return raw;
    }

    private static final String V55_SCRATCH = "charoite-next-wine29-directdraw-v55";
    private static final String V55_FIXTURE = "x64-ddraw-presentation-v55.exe";
    private static final String V55_FIXTURE_SHA = "2bb67d98bbba459b67836f840d4a047ea26a292f7b345541753df89089a01269";
    private static final int V55_FIXTURE_SIZE = 72192;

    private static byte[] readDirectDrawV55(Context context) throws Exception {
        byte[] raw = readStandaloneAsset(context, "wine29-v55-directdraw/" + V55_FIXTURE, 512 * 1024);
        if (raw.length != V55_FIXTURE_SIZE || !V55_FIXTURE_SHA.equals(
                hex(MessageDigest.getInstance("SHA-256").digest(raw))))
            throw new SecurityException("V55 pinned fixture mismatch");
        return raw;
    }

    private static final String V51_SCRATCH = "charoite-next-wine29-directdraw-v51";
    private static final String V51_FIXTURE = "x64-ddraw-sprite-v51.exe";
    private static final String V51_FIXTURE_SHA = "a356b4bedf8f9b0b4c18fa63f0bf2c78af9244f645f011359be8999f9ebdd5eb";
    private static final int V51_FIXTURE_SIZE = 74240;

    private static byte[] readDirectDrawV51(Context context) throws Exception {
        byte[] raw = readStandaloneAsset(context, "wine29-v51-directdraw/" + V51_FIXTURE, 512 * 1024);
        if (raw.length != V51_FIXTURE_SIZE || !V51_FIXTURE_SHA.equals(
                hex(MessageDigest.getInstance("SHA-256").digest(raw))))
            throw new SecurityException("V51 pinned fixture mismatch");
        return raw;
    }

    private static void stageDirectDrawV51(Context context, File scratch, File prefix, File host)
            throws Exception {
        File expected = child(context.getNoBackupFilesDir().getCanonicalFile(), V51_SCRATCH);
        if (!scratch.equals(expected) || !prefix.equals(child(scratch, "prefix"))
                || !host.equals(child(scratch, "display-host/lib/wine")))
            throw new SecurityException("V51 stage must be inside its new private scratch");
        File system32 = child(prefix, "drive_c/windows/system32");
        if (!system32.isDirectory() || !system32.getCanonicalFile().equals(system32.getAbsoluteFile()))
            throw new SecurityException("V51 System32 unsafe");
        // Use exact verified v49 provider BYTES from the signed APK, never the consumed device scratch.
        for (int i = 0; i < 4; i++) {
            byte[] raw = readDirectDrawV49(context, i);
            String name = V49_NAMES[i];
            stageV28SetupModule(raw, child(host, (i < 3 ? "aarch64-windows/" : "aarch64-unix/") + name), V49_HASHES[i]);
            if (i < 3) stageV28SetupModule(raw, child(system32, name), V49_HASHES[i]);
        }
        stageV28SetupModule(readDirectDrawV51(context), child(host, V51_FIXTURE), V51_FIXTURE_SHA);
    }

    private static final String V52_SCRATCH = "charoite-next-wine29-directdraw-v52";
    private static final String V52_FIXTURE = "x64-ddraw-palette-v52.exe";
    private static final String V52_FIXTURE_SHA = "085d10ed00508a78e5730b35045a862c52e7b527426cd218da2c3dd5d9813acf";
    private static final int V52_FIXTURE_SIZE = 68608;

    private static byte[] readDirectDrawV52(Context context) throws Exception {
        byte[] raw = readStandaloneAsset(context, "wine29-v52-directdraw/" + V52_FIXTURE, 512 * 1024);
        if (raw.length != V52_FIXTURE_SIZE || !V52_FIXTURE_SHA.equals(
                hex(MessageDigest.getInstance("SHA-256").digest(raw))))
            throw new SecurityException("V52 pinned fixture mismatch");
        return raw;
    }

    private static void stageDirectDrawV52(Context context, File scratch, File prefix, File host)
            throws Exception {
        File expected = child(context.getNoBackupFilesDir().getCanonicalFile(), V52_SCRATCH);
        if (!scratch.equals(expected) || !prefix.equals(child(scratch, "prefix"))
                || !host.equals(child(scratch, "display-host/lib/wine")))
            throw new SecurityException("V52 stage must be inside its new private scratch");
        File system32 = child(prefix, "drive_c/windows/system32");
        if (!system32.isDirectory() || !system32.getCanonicalFile().equals(system32.getAbsoluteFile()))
            throw new SecurityException("V52 System32 unsafe");
        // Use exact verified v49 provider BYTES from the signed APK, never the consumed device scratch.
        for (int i = 0; i < 4; i++) {
            byte[] raw = readDirectDrawV49(context, i);
            String name = V49_NAMES[i];
            stageV28SetupModule(raw, child(host, (i < 3 ? "aarch64-windows/" : "aarch64-unix/") + name), V49_HASHES[i]);
            if (i < 3) stageV28SetupModule(raw, child(system32, name), V49_HASHES[i]);
        }
        stageV28SetupModule(readDirectDrawV52(context), child(host, V52_FIXTURE), V52_FIXTURE_SHA);
    }

    private static final String V53_SCRATCH = "charoite-next-wine29-directdraw-v53";
    private static final String V53_FIXTURE = "x64-ddraw-conversion-v53.exe";
    private static final String V53_FIXTURE_SHA = "6b687508cf5cb4c6ab9f92f58377f87347a5a59616c588ae01111b3c10157e5e";
    private static final int V53_FIXTURE_SIZE = 69120;

    private static byte[] readDirectDrawV53(Context context) throws Exception {
        byte[] raw = readStandaloneAsset(context, "wine29-v53-directdraw/" + V53_FIXTURE, 512 * 1024);
        if (raw.length != V53_FIXTURE_SIZE || !V53_FIXTURE_SHA.equals(
                hex(MessageDigest.getInstance("SHA-256").digest(raw))))
            throw new SecurityException("V53 pinned fixture mismatch");
        return raw;
    }

    private static void stageDirectDrawV53(Context context, File scratch, File prefix, File host)
            throws Exception {
        File expected = child(context.getNoBackupFilesDir().getCanonicalFile(), V53_SCRATCH);
        if (!scratch.equals(expected) || !prefix.equals(child(scratch, "prefix"))
                || !host.equals(child(scratch, "display-host/lib/wine")))
            throw new SecurityException("V53 stage must be inside its new private scratch");
        File system32 = child(prefix, "drive_c/windows/system32");
        if (!system32.isDirectory() || !system32.getCanonicalFile().equals(system32.getAbsoluteFile()))
            throw new SecurityException("V53 System32 unsafe");
        // Use exact verified v49 provider BYTES from the signed APK, never the consumed device scratch.
        for (int i = 0; i < 4; i++) {
            byte[] raw = readDirectDrawV49(context, i);
            String name = V49_NAMES[i];
            stageV28SetupModule(raw, child(host, (i < 3 ? "aarch64-windows/" : "aarch64-unix/") + name), V49_HASHES[i]);
            if (i < 3) stageV28SetupModule(raw, child(system32, name), V49_HASHES[i]);
        }
        stageV28SetupModule(readDirectDrawV53(context), child(host, V53_FIXTURE), V53_FIXTURE_SHA);
    }

    private static final String V54_SCRATCH = "charoite-next-wine29-directdraw-v54";
    private static final String V54_DLL_SHA = "22dd05b0807a3abd22b86db7bf455002e1917a075fb6f874a15da71efa1acfa6";

    private static byte[] readDirectDrawV54(Context context) throws Exception {
        byte[] dll = readStandaloneAsset(context, "wine29-v54-directdraw/ddraw.dll", 1098752);
        if (dll.length != 1098752 || !V54_DLL_SHA.equals(hex(MessageDigest.getInstance("SHA-256").digest(dll))))
            throw new SecurityException("V54 pinned DirectDraw mismatch");
        return dll;
    }

    private static void stageDirectDrawV54(Context context, File scratch, File prefix, File host, boolean presentation, boolean motion, boolean touch, boolean drag, boolean keys, boolean switching, boolean drift, boolean endurance, boolean audio)
            throws Exception {
        boolean recovery = audio && V76_SCRATCH.equals(scratch.getName());
        boolean stream = audio && V69_SCRATCH.equals(scratch.getName());
        File expected = child(context.getNoBackupFilesDir().getCanonicalFile(), session86(scratch) ? scratch.getName() : recovery ? V76_SCRATCH : stream ? V69_SCRATCH : audio ? V67_SCRATCH : endurance ? V66_SCRATCH : drift ? V65_SCRATCH : switching ? V64_SCRATCH : keys ? V63_SCRATCH : drag ? V62_SCRATCH : touch ? V58_SCRATCH : motion ? V56_SCRATCH : presentation ? V55_SCRATCH : V54_SCRATCH);
        if (!scratch.equals(expected) || !prefix.equals(child(scratch, "prefix"))
                || !host.equals(child(scratch, "display-host/lib/wine")))
            throw new SecurityException("V54 stage must be inside its new private scratch");
        File system32 = child(prefix, "drive_c/windows/system32");
        if (!system32.isDirectory() || !system32.getCanonicalFile().equals(system32.getAbsoluteFile()))
            throw new SecurityException("V54 System32 unsafe");
        // Both tests use the verified v54 DLL and three original v49 companions.
        for (int i = 0; i < 4; i++) {
            byte[] raw = i == 0 ? readDirectDrawV54(context) : readDirectDrawV49(context, i);
            String digest = i == 0 ? V54_DLL_SHA : V49_HASHES[i];
            String name = V49_NAMES[i];
            stageV28SetupModule(raw, child(host, (i < 3 ? "aarch64-windows/" : "aarch64-unix/") + name), digest);
            if (i < 3) stageV28SetupModule(raw, child(system32, name), digest);
        }
        if (audio && session86(scratch)) return; // Installed game is checked just before JNI launch.
        if (recovery)
            stageV28SetupModule(readV76Fixture(context), child(host,V76_FIXTURE), V76_SHA);
        else if (stream)
            stageV28SetupModule(readV69Fixture(context), child(host,V69_FIXTURE), V69_SHA);
        else if (audio)
            stageV28SetupModule(readDirectDrawV67(context), child(host, V67_FIXTURE), V67_FIXTURE_SHA);
        else if (endurance)
            stageV28SetupModule(readDirectDrawV66(context), child(host, V66_FIXTURE), V66_FIXTURE_SHA);
        else if (drift)
            stageV28SetupModule(readDirectDrawV65(context), child(host, V65_FIXTURE), V65_FIXTURE_SHA);
        else if (switching)
            stageV28SetupModule(readDirectDrawV64(context), child(host, V64_FIXTURE), V64_FIXTURE_SHA);
        else if (keys)
            stageV28SetupModule(readDirectDrawV63(context), child(host, V63_FIXTURE), V63_FIXTURE_SHA);
        else if (drag)
            stageV28SetupModule(readDirectDrawV59(context), child(host, V59_FIXTURE), V59_FIXTURE_SHA);
        else if (touch)
            stageV28SetupModule(readDirectDrawV58(context), child(host, V58_FIXTURE), V58_FIXTURE_SHA);
        else if (motion)
            stageV28SetupModule(readDirectDrawV56(context), child(host, V56_FIXTURE), V56_FIXTURE_SHA);
        else if (presentation)
            stageV28SetupModule(readDirectDrawV55(context), child(host, V55_FIXTURE), V55_FIXTURE_SHA);
        else
            stageV28SetupModule(readDirectDrawV53(context), child(host, V53_FIXTURE), V53_FIXTURE_SHA);
    }

    private static void stageX64Emulator(Context context, File prefix) throws Exception {
        String manifest = new String(readStandaloneAsset(context, "wine29-x64/SHA256SUMS", 512),
                                     java.nio.charset.StandardCharsets.US_ASCII);
        byte[] emulator = readStandaloneAsset(context, "wine29-x64/libarm64ecfex.dll", 32 * 1024 * 1024);
        String digest = verifyX64Asset(manifest, "libarm64ecfex.dll", emulator);
        File system32 = child(prefix, "drive_c/windows/system32");
        if (!system32.isDirectory() || !system32.getCanonicalFile().equals(system32.getAbsoluteFile()))
            throw new SecurityException("Unexpected x64 system32 path");
        // Support both the default AMD64 loader name and the explicitly configured FEX name.
        stageV28SetupModule(emulator, child(system32, "xtajit64.dll"), digest);
        stageV28SetupModule(emulator, child(system32, "libarm64ecfex.dll"), digest);
    }

    private static String runX64Smoke(Context context, File nativeDir, File loader, File server,
                                      Process privateServer, File scratch, File prefix, File lib)
            throws Exception {
        String manifest = new String(readStandaloneAsset(context, "wine29-x64/SHA256SUMS", 512),
                                     java.nio.charset.StandardCharsets.US_ASCII);
        byte[] executable = readStandaloneAsset(context, "wine29-x64/standalone-x64.exe", 65536);
        String executableHash = verifyX64Asset(manifest, "standalone-x64.exe", executable);
        stageX64Emulator(context, prefix);
        File smoke = child(lib, "standalone-x64.exe");
        stageV28SetupModule(executable, smoke, executableHash);
        File log = child(scratch, "x64-smoke.log");
        if (!privateServer.isAlive()) return "X64 SMOKE: skipped because the private Wine server stopped\n";
        int exit = runBoundedPe(nativeDir, loader, server, scratch, prefix, lib, smoke, log);
        boolean marker = exit == 42 && java.nio.file.Files.readAllLines(
            log.toPath(), java.nio.charset.StandardCharsets.UTF_8).contains("CHAROITE_WINDOWS_X64_SMOKE_OK");
        boolean alive = privateServer.isAlive();
        return "X64 SMOKE: " + (marker && alive ? "PASS" : "FAIL")
            + ", exit=" + exit + ", exact output=" + marker + ", private server alive=" + alive + "\n";
    }

    private static String verifyX64Asset(String manifest, String name, byte[] content)
            throws Exception {
        String digest = hex(MessageDigest.getInstance("SHA-256").digest(content));
        if (!java.util.Arrays.asList(manifest.split("\\r?\\n")).contains(digest + "  " + name))
            throw new SecurityException("x64 smoke asset digest mismatch");
        return digest;
    }

    public static String inspectX64Smoke(Context context) {
        String header = "Handoff: https://github.com/rgarn023/CharoitePortal/blob/main/docs/CURRENT_HANDOFF.md\n"
            + "Preserved Wine29 x64 smoke log\n";
        try {
            File base = context.getNoBackupFilesDir().getCanonicalFile();
            File file = child(base, "charoite-next-wine29-x64-smoke-v2/x64-smoke.log");
            if (!java.nio.file.Files.exists(file.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS))
                file = child(base, "charoite-next-wine29-x64-smoke/x64-smoke.log");
            java.nio.file.Path path = file.toPath();
            if (!file.getCanonicalFile().equals(file.getAbsoluteFile())
                    || !java.nio.file.Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                return header + "No preserved x64 smoke log available.";
            byte[] bytes;
            try (InputStream input = java.nio.file.Files.newInputStream(
                    path, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int count;
                while ((count = input.read(chunk)) != -1) {
                    if (buffer.size() + count > 65536) return header + "Log exceeds 64 KiB.";
                    buffer.write(chunk, 0, count);
                }
                bytes = buffer.toByteArray();
            }
            String log = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
            String lower = log.toLowerCase(Locale.ROOT);
            java.util.regex.Matcher missing = java.util.regex.Pattern.compile(
                "(?im)err:module:import_dll\\s+Library ([a-z0-9_.-]{1,80}\\.dll)\\b[^\\r\\n]*not found"
            ).matcher(log);
            java.util.Set<String> modules = new java.util.LinkedHashSet<>();
            while (modules.size() < 12 && missing.find()) modules.add(missing.group(1));
            return header + "Log bytes: " + bytes.length
                + "\nMissing imports named by Wine: " + (modules.isEmpty() ? "none reported" : modules)
                + "\nWindows status c0000135: " + lower.contains("c0000135")
                + "\nkernel32.dll mentioned: " + lower.contains("kernel32.dll")
                + "\nxtajit64.dll mentioned: " + lower.contains("xtajit64.dll")
                + "\nFEX DLL mentioned: " + lower.contains("libarm64ecfex.dll");
        } catch (Exception e) {
            return header + "Could not inspect the preserved log (" + e.getClass().getSimpleName() + ").";
        }
    }

    public static String verifyX64Smoke(Context context) {
        return run(context, true, true, null);
    }

    public interface WindowLauncher {
        void launch(File host, String[] command, String[] environment) throws Exception;
    }

    private static final class Gui93 implements WindowLauncher {
        final int attempt;
        final Context context;
        final WindowLauncher target;
        Gui93(Context c,int n,WindowLauncher t){context=c;attempt=n;target=t;}
        public void launch(File host,String[] command,String[] environment) throws Exception {
            String name="Win32App.exe";
            byte[] image=readStandaloneAsset(context,"wine29-v93/"+name,2097152);
            String sums=new String(readStandaloneAsset(context,"wine29-v93/SHA256SUMS",256),java.nio.charset.StandardCharsets.US_ASCII);
            File exe=child(host,name);
            stageV28SetupModule(image,exe,verifyX64Asset(sums,name,image));
            command[1]=exe.getCanonicalPath();
            target.launch(host,command,environment);
        }
    }
    public static String runGui93(Context c,int n,WindowLauncher target) {
        if(n!=11 && n!=12) throw new IllegalArgumentException();
        return runX64Window(c,new Gui93(c,n,target));
    }

    public static String runX64Window(Context context, WindowLauncher launcher) {
        return run(context, true, false, java.util.Objects.requireNonNull(launcher));
    }

    private static String run(Context context, boolean verifyRunning, boolean testX64,
                              WindowLauncher launcher) {
        return run(context, verifyRunning, testX64, launcher, false);
    }

    public static String runDirectDrawV49(Context context, WindowLauncher launcher) {
        return run(context, true, false, java.util.Objects.requireNonNull(launcher), true);
    }

    public static String runDirectDrawV50(Context context, WindowLauncher launcher) {
        return run(context, true, false, java.util.Objects.requireNonNull(launcher), true, true);
    }

    private static String run(Context context, boolean verifyRunning, boolean testX64,
                              WindowLauncher launcher, boolean directDraw) {
        return run(context, verifyRunning, testX64, launcher, directDraw, false);
    }

    public static String runDirectDrawV51(Context context, WindowLauncher launcher) {
        return run(context, true, false, java.util.Objects.requireNonNull(launcher), true, true, true);
    }

    private static String run(Context context, boolean verifyRunning, boolean testX64,
                              WindowLauncher launcher, boolean directDraw, boolean primary) {
        return run(context, verifyRunning, testX64, launcher, directDraw, primary, false);
    }

    public static String runDirectDrawV52(Context context, WindowLauncher launcher) {
        return run(context, true, false, java.util.Objects.requireNonNull(launcher), true, false, false, true);
    }

    private static String run(Context context, boolean verifyRunning, boolean testX64,
                              WindowLauncher launcher, boolean directDraw, boolean primary, boolean sprite) {
        return run(context, verifyRunning, testX64, launcher, directDraw, primary, sprite, false);
    }

    public static String runDirectDrawV53(Context context, WindowLauncher launcher) {
        return run(context, true, false, java.util.Objects.requireNonNull(launcher), true, false, false, false, true, Provider.ORIGINAL);
    }

    private static final String V76_SCRATCH = "charoite-next-wine29-directdraw-v76";
    private static final String V76_FIXTURE = "x64-ddraw-drift-v76.exe";
    private static final String V76_SHA = "83e83789289749b70205004d00d5b9d8e9859494de6d0614c65bd26f1d6a0b23";
    private static byte[] readV76Fixture(Context context) throws Exception {
        byte[] raw = readStandaloneAsset(context,"wine29-v76-stream/" + V76_FIXTURE,512*1024);
        if (!V76_SHA.equals(hex(MessageDigest.getInstance("SHA-256").digest(raw))))
            throw new SecurityException("v76 stream digest mismatch");
        return raw;
    }

    private static final String V69_SCRATCH = "charoite-next-wine29-directdraw-v69";
    private static final String V69_FIXTURE = "x64-ddraw-drift-v69.exe";
    private static final String V69_SHA = "b59bb893715e09e1c913b43372c203a8bf2b36f9574ade4848086e9e197414a9";
    private static byte[] readV69Fixture(Context context) throws Exception {
        byte[] raw = readStandaloneAsset(context,"wine29-v69-stream/" + V69_FIXTURE,512*1024);
        if (!V69_SHA.equals(hex(MessageDigest.getInstance("SHA-256").digest(raw))))
            throw new SecurityException("v69 stream digest mismatch");
        return raw;
    }

    private static final String WAVE_ROOT = "charoite-next-wine29-waveout-v68";
    private static final String WAVE_EXE = "x64-waveout-v68.exe";
    private static final String[][] WAVE_FILES = {
        {"mmdevapi.dll", "5ebac5fee736adbc26dc9c8157171389f1d1ee42afc924235fbc57b59d34fefa"},
        {"msacm32.dll", "e0398bf6078684489788df705e8f0f9166f606060f801902737afc57adac5732"},
        {"winedirectaudio.drv", "27e9e1a8b2ecc22e54c25d24140c940530f467e9200eee81b9a527f757f3c13c"},
        {"winedirectaudio.so", "9b62703eb8cba22bc87ecd32035bfa08b1805565b246128a77d5b59c97365bd1"},
        {"winmm.dll", "1c330a439e25480270d8c1c35f919bae268a70a96f722ad032356f3428ca7499"},
        {"x64-waveout-v68.exe", "9fdffb362569dc4d1d091160a48e2d73aa09762046b407884d73337d4e368774"},
    };

    public static String runWaveOutV68(Context context, WindowLauncher launcher) {
        return run(context, true, false, java.util.Objects.requireNonNull(launcher),
                false, false, false, false, false, Provider.WAVE);
    }

    private static void stageWaveOut(Context context, File scratch, File prefix, File host,
            File nativeDir, File loader, File server, File lib, boolean stream, boolean recovery) throws Exception {
        File expected = child(context.getNoBackupFilesDir().getCanonicalFile(), session86(scratch) ? scratch.getName() : recovery ? V76_SCRATCH : stream ? V69_SCRATCH : WAVE_ROOT);
        if (!scratch.getCanonicalFile().equals(expected) || !prefix.equals(child(expected,"prefix"))
                || !host.equals(child(expected,"display-host/lib/wine")))
            throw new SecurityException("Unexpected v68 private prefix");
        File system32 = child(prefix,"drive_c/windows/system32");
        for (String[] asset : WAVE_FILES) {
            String name = asset[0];
            if (stream && name.equals(WAVE_EXE)) continue;
            byte[] bytes = readStandaloneAsset(context,"wine29-v68-audio/" + name,16*1024*1024);
            String relative = name.equals(WAVE_EXE) ? name :
                    (name.endsWith(".so") ? "aarch64-unix/" : "aarch64-windows/") + name;
            stageV28SetupModule(bytes,child(host,relative),asset[1]);
            if (relative.startsWith("aarch64-windows/")) {
                File dst = child(system32,name);
                if (!dst.getCanonicalFile().equals(dst.getAbsoluteFile()))
                    throw new SecurityException("Unsafe v68 System32 target");
                java.nio.file.Files.copy(child(host,relative).toPath(),dst.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        }
        // SetupAPI uses the same private server after Wineboot and the RPCSS check.
        registerWave89(nativeDir,loader,server,scratch,prefix,lib,false);
    }

    private static void registerWave89(File nativeDir,File loader,File server,File scratch,
            File prefix,File lib,boolean reuse) throws Exception {
        String key = "Software\\Classes\\CLSID\\{BCDE0395-E52F-467C-8E3D-C4579291692E}\\InprocServer32";
        String inf = "[Version]\r\nSignature=\"$Chicago$\"\r\n[DefaultInstall]\r\nAddReg=AudioSettings\r\n"
                + "[AudioSettings]\r\nHKCU,Software\\Wine\\Drivers,Audio,0,directaudio\r\n"
                + "HKLM," + key + ",,0,mmdevapi.dll\r\n"
                + "HKLM," + key + ",ThreadingModel,0,Both\r\n";
        File settings=child(prefix,"drive_c/v68.inf");
        byte[] expected=inf.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        if (reuse) {
            if (!exact84(settings,expected)) throw new SecurityException("Library audio settings changed");
        } else java.nio.file.Files.write(settings.toPath(),expected,java.nio.file.StandardOpenOption.CREATE_NEW);
        File log=child(scratch,"v68-setup.log");
        if (!log.equals(log.getCanonicalFile())) throw new SecurityException("Unsafe audio log");
        int status = runBoundedPe(nativeDir,loader,server,scratch,prefix,lib,child(lib,"rundll32.exe"),
                log,"setupapi,InstallHinfSection","DefaultInstall","128","C:\\v68.inf");
        if (status != 0) throw new java.io.IOException("v68 audio registration helper exit " + status);
    }

    private static final String V78_ROOT="charoite-next-wine29-restart-v78";
    private static final String V78_PENDING="Stage 1 saved";
    private static android.content.SharedPreferences state78(Context c) {
        return c.getSharedPreferences("wine29-v78-restart",Context.MODE_PRIVATE);
    }
    public static boolean hasV78(Context c) {
        return state78(c).contains("phase") || new File(c.getNoBackupFilesDir(),V78_ROOT).exists();
    }
    private static boolean changedProcess(int pid,long started,int nowPid,long nowStarted) {
        return pid>0 && nowPid>0 && pid!=nowPid && started>0 && nowStarted>started;
    }
    private static boolean restarted78(Context c) {
        android.content.SharedPreferences s=state78(c);
        return changedProcess(s.getInt("pid",-1),s.getLong("started",-1),
                android.os.Process.myPid(),android.os.Process.getStartElapsedRealtime());
    }
    public static String label78(Context c) {
        if (!hasV78(c)) return "Run v78 · Save before restart";
        if ("saved".equals(state78(c).getString("phase","")))
            return restarted78(c) ? "Verify v78 · After restart" : "v78 · Restart instructions";
        return "View v78 report";
    }
    public static void showV78(android.app.Activity a) {
        if (a.isFinishing() || a.isDestroyed()) return;
        android.content.SharedPreferences s=state78(a);
        String report=s.getString("report","v78 incomplete. Private environment already exists.");
        boolean saved="saved".equals(s.getString("phase",""));
        boolean restart=saved && !restarted78(a);
        String guide=restart ? "\n\nOpen App info for Meteorite Alpha. Tap Force stop and confirm, then reopen the app from Apps. Go to System → Verify v78 · After restart. Keep app data intact."
                : saved ? "\n\nGo to System → Verify v78 · After restart." : "";
        android.app.AlertDialog.Builder b=new android.app.AlertDialog.Builder(a)
            .setTitle("v78 · Portal restart").setMessage(report+guide)
            .setPositiveButton("Copy report",(d,i)->{
                android.content.ClipboardManager clip=a.getSystemService(android.content.ClipboardManager.class);
                if (clip!=null) clip.setPrimaryClip(android.content.ClipData.newPlainText("v78",report));
            }).setNegativeButton("Close",null);
        if (restart && PACKAGE.equals(a.getPackageName())) b.setNeutralButton("App info",(d,i)->{
            try { a.startActivity(new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:"+PACKAGE))); }
            catch(android.content.ActivityNotFoundException e) { showV78(a); }
        });
        b.show();
    }
    private static final String V85_ROOT="charoite-next-wine29-relative-v85";
    private static final String SHA85="31c21e89755a791c0d9e11375b5006b2bbe45a007699a0a058ee933b387e9597";
    private static final String READY85="Relative settings saved";
    private static android.content.SharedPreferences state85(Context c) {
        return c.getSharedPreferences("wine29-v85-relative",Context.MODE_PRIVATE);
    }
    private static boolean started85(Context c) {
        return state85(c).contains("phase") || new File(c.getNoBackupFilesDir(),V85_ROOT).exists();
    }
    private static boolean restarted85(Context c) {
        android.content.SharedPreferences s=state85(c);
        return changedProcess(s.getInt("pid",-1),s.getLong("started",-1),
                android.os.Process.myPid(),android.os.Process.getStartElapsedRealtime());
    }
    private static boolean ready85(Context c) {
        return "saved".equals(state85(c).getString("phase","")) && restarted85(c);
    }
    public static String label85(Context c) {
        if (!started85(c)) return "Run v85 · Relative paths";
        if (ready85(c)) return "Run v85 · Reopen Orbit";
        return "saved".equals(state85(c).getString("phase","")) ? "v85 · Restart instructions" : "View v85 report";
    }
    private static void show85(android.app.Activity a) {
        if (a.isFinishing() || a.isDestroyed()) return;
        android.content.SharedPreferences s=state85(a);
        String report=s.getString("report","The private v85 drive already exists. No changes made.");
        boolean wait="saved".equals(s.getString("phase","")) && !restarted85(a);
        String guide=wait ? "\n\nTap App info → Force stop for Meteorite Alpha only. Reopen from Apps on the same build. Select System → Run v85 · Reopen Orbit. Keep storage intact." : "";
        android.app.AlertDialog.Builder dialog=new android.app.AlertDialog.Builder(a)
                .setTitle("v85 · Relative paths").setMessage(report+guide)
                .setNegativeButton("Close",null).setPositiveButton("Copy report",(d,i)->{
                    android.content.ClipboardManager clip=a.getSystemService(android.content.ClipboardManager.class);
                    if (clip!=null) clip.setPrimaryClip(android.content.ClipData.newPlainText("v85",report));
                });
        if (wait) dialog.setNeutralButton("App info",(d,i)->{
            try { a.startActivity(new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:"+PACKAGE))); }
            catch(android.content.ActivityNotFoundException e) { show85(a); }
        });
        dialog.show();
    }
    public static void offerV85(android.app.Activity a,android.widget.Button button) {
        if (!PACKAGE.equals(a.getPackageName())) return;
        boolean verify=ready85(a);
        if (!verify && started85(a)) { show85(a); return; }
        new android.app.AlertDialog.Builder(a).setTitle(label85(a))
            .setMessage(verify ? "Reopen installed Orbit from its own folder and read saved settings without reinstalling."
                    : "Install in a fresh private drive. Compare an empty working folder with the Orbit folder. Wait for Relative settings saved before restarting Meteorite Alpha once. One attempt.")
            .setNegativeButton("Cancel",null).setPositiveButton(verify ? "Reopen" : "Install once",(d,i)->{
                Context c=a.getApplicationContext();
                if (verify ? !ready85(c) : started85(c)) { show85(a); return; }
                android.content.SharedPreferences s=state85(c);
                String prior=verify ? s.getString("report","")+"\n" : "";
                if (!s.edit().putString("phase",verify ? "reading" : "writing")
                        .putString("report",prior+"V85 in progress. An interrupted run is incomplete.").commit()) {
                    android.widget.Toast.makeText(a,"Cannot reserve v85",1).show(); return;
                }
                button.setEnabled(false);
                button.setText(verify ? "Reopening Orbit…" : "Testing relative paths…");
                new Thread(()->{
                    String result;
                    try {
                        result=verify ? reopen85(c) : run(c,true,true,null,false,false,false,false,false,Provider.RELATIVE85);
                        if (!verify && !result.startsWith("V85 Orbit")) result="RESULT: INCOMPLETE — private runtime setup failed";
                    } catch(Exception e) { result="V85 incomplete — "+e.getClass().getSimpleName(); }
                    boolean saved=!verify && result.endsWith(READY85);
                    if (!s.edit().putString("phase",saved ? "saved" : "done").putString("report",prior+result).commit())
                        s.edit().putString("phase","done").putString("report",prior+"V85 report storage failed").apply();
                    a.runOnUiThread(()->{
                        if (a.isFinishing() || a.isDestroyed()) return;
                        button.setText(label85(a)); button.setEnabled(true); show85(a);
                    });
                },"Wine29Relative85").start();
            }).show();
    }

    // Only the installed V85 client gets a new cwd. Keep the server, env and other clients unchanged.
    private static File clientDirectory(File scratch,File prefix,File exe,String[] args) throws Exception {
        if (!V85_ROOT.equals(scratch.getName()) || !exe.equals(new File(prefix,ORBIT_PATH))) return scratch;
        if (!prefix.equals(new File(scratch,"prefix")) || !exe.isFile() || !exe.equals(exe.getCanonicalFile())
                || args.length!=1) throw new SecurityException();
        File dir;
        if ("N".equals(args[0])) dir=new File(prefix,"drive_c/Orbit Check");
        else if ("R".equals(args[0]) || args[0].matches("W[0-9a-f]{32}")) dir=exe.getParentFile();
        else throw new SecurityException();
        if (!dir.isDirectory() || !dir.equals(dir.getCanonicalFile())) throw new SecurityException();
        return dir;
    }
    private static String cwdResult85(int code) {
        switch(code) {
            case 122: return " · GetCurrentDirectoryW unavailable";
            case 123: return " · empty working directory mismatch";
            case 124: return " · relative files unexpectedly accessible or lookup error";
            case 125: return " · expected Orbit working directory missing";
            case 117: return " · level read failed";
            case 118: return " · audio defaults read failed";
            case 121: return " · saved volume read failed";
            default: return "";
        }
    }
    private static String reopen85(Context c) throws Exception {
        android.content.SharedPreferences s=state85(c);
        if (!PACKAGE.equals(c.getPackageName()) || !"reading".equals(s.getString("phase","")) || !restarted85(c)
                || c.getPackageManager().getPackageInfo(PACKAGE,0).versionCode!=s.getInt("build",-1))
            return "RESULT: BLOCKED — new process on original build required";
        File root=new File(c.getNoBackupFilesDir().getCanonicalFile(),V85_ROOT);
        File prefix=new File(root,"prefix"), drive=new File(prefix,"drive_c"), link=new File(prefix,"dosdevices/c:");
        if (!drive.isDirectory() || !drive.equals(drive.getCanonicalFile()) || !link.getCanonicalFile().equals(drive)
                || !"../drive_c".equals(Os.readlink(link.getAbsolutePath()))) return "RESULT: BLOCKED — original private drive changed";
        StringBuilder trace=new StringBuilder("New Android process: true · PID ").append(android.os.Process.myPid()).append('\n');
        String token=s.getString("token","");
        if (!token.matches("[0-9a-f]{32}") || !treeMatches(drive,true,SHA85) || !progress81(prefix,token)
                || !orbitProfile(prefix,token) || !orbitSettings(prefix,token)) return trace+"RESULT: BLOCKED — saved installation or data changed";
        if (!fingerprint78(root).equals(s.getString("runtime",""))) return trace+"RESULT: BLOCKED — runtime changed";
        verifyV6Native(c);
        File nativeDir=new File(c.getApplicationInfo().nativeLibraryDir).getCanonicalFile();
        File loader=child(nativeDir,NATIVE_LOADER), server=child(nativeDir,NATIVE_SERVER);
        File lib=child(root,"runtime/lib/wine/aarch64-windows"), exe=child(prefix,ORBIT_PATH);
        trace.append("Original runtime, executable, resources, profile, HKCU and save matched before launch\n");
        return readPersistence(trace,serverBuilder(server,false),nativeDir,loader,server,root,prefix,lib,exe,
                token,s.getInt("writer",-1),true,true,true,true,true,null,s,false);
    }

    private static final String V84_ROOT="charoite-next-wine29-orbit-v84";
    private static final String SHA84="c3a1d1198373c6a0df2d3828ddd543ed4d7c8d4041420426fff1bd123f2cecda";
    private static final byte[] LEVEL84={'L','V','L','1',7,0,42,0};
    private static final byte[] DEFAULTS84="Volume=65\r\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    private static final byte[] USER84="Volume=35\r\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

    private static boolean exact84(File file,byte[] expected) throws Exception {
        return file.isFile() && file.getCanonicalFile().equals(file.getAbsoluteFile())
                && file.length()==expected.length
                && java.util.Arrays.equals(expected,java.nio.file.Files.readAllBytes(file.toPath()));
    }
    private static boolean resource84(File source,File installed,byte[] expected) throws Exception {
        return exact84(source,expected) && exact84(installed,expected)
                && !java.nio.file.Files.isSameFile(source.toPath(),installed.toPath());
    }
    private static boolean tree84(File drive,boolean configured) throws Exception {
        return treeMatches(drive,configured,SHA84);
    }
    private static boolean treeMatches(File drive,boolean configured,String hash) throws Exception {
        File media=new File(drive,"Orbit Media");
        File root=new File(drive,"CharoiteOrbit");
        File setup=new File(drive,"setup.exe"), app=new File(root,"Orbit.exe");
        File config=new File(root,"User/Audio.ini");
        return setup.isFile() && app.isFile() && !java.nio.file.Files.isSameFile(setup.toPath(),app.toPath())
                && hash.equals(digest78(setup)) && hash.equals(digest78(app))
                && resource84(new File(media,"first.dat"),new File(root,"Data/Levels/first.dat"),LEVEL84)
                && resource84(new File(media,"Audio Defaults.ini"),new File(root,"Data/Audio Defaults.ini"),DEFAULTS84)
                && (configured ? exact84(config,USER84) : !config.exists());
    }
    private static void resourceInput84(Context c,File media,String bundle,String asset,String name,byte[] expected) throws Exception {
        byte[] bytes=readStandaloneAsset(c,bundle+asset,expected.length);
        if (!java.util.Arrays.equals(bytes,expected)) throw new SecurityException();
        File dst=child(media,name);
        java.nio.file.Files.write(dst.toPath(),bytes,java.nio.file.StandardOpenOption.CREATE_NEW,
                java.nio.file.StandardOpenOption.WRITE);
        if (!exact84(dst,expected)) throw new SecurityException();
    }
    private static String check84(Context c,File nativeDir,File loader,File server,Process live,
                                  File scratch,File prefix,File lib,boolean relative) {
        StringBuilder trace=new StringBuilder(relative ? "V85 Orbit · relative paths · x64 / FEX\n" : "V84 Orbit · multi-file install · x64 / FEX\n");
        try {
            if (!scratch.equals(child(c.getNoBackupFilesDir(),relative ? V85_ROOT : V84_ROOT)) || !scratch.equals(scratch.getCanonicalFile())
                    || !prefix.equals(child(scratch,"prefix")) || !prefix.equals(prefix.getCanonicalFile())
                    || !live.isAlive()) throw new SecurityException();
            File drive=child(prefix,"drive_c"), mapping=child(prefix,"dosdevices/c:");
            File media=child(drive,"Orbit Media");
            if (!drive.isDirectory() || !drive.equals(drive.getCanonicalFile()) || !mapping.getCanonicalFile().equals(drive)
                    || !"../drive_c".equals(Os.readlink(mapping.getAbsolutePath()))
                    || child(drive,"CharoiteOrbit").exists() || child(drive,"orbit-package.bin").exists()
                    || !media.mkdir()) return trace+"RESULT: BLOCKED — require clean private drive";
            stageX64Emulator(c,prefix);
            File installer=child(drive,"setup.exe"), exe=child(prefix,ORBIT_PATH);
            String bundle=relative ? "wine29-v85/" : "wine29-v84/";
            String asset=relative ? "x64-orbit-v85.exe" : "x64-orbit-v84.exe";
            stageV28SetupModule(readStandaloneAsset(c,bundle+asset,65536),installer,relative ? SHA85 : SHA84);
            resourceInput84(c,media,bundle,"first.dat","first.dat",LEVEL84);
            resourceInput84(c,media,bundle,"defaults.ini","Audio Defaults.ini",DEFAULTS84);
            trace.append("Verified setup, level and audio defaults on private C: drive\n");
            int setup=runBoundedPe(nativeDir,loader,server,scratch,prefix,lib,installer,child(scratch,"install.log"),"I");
            trace.append(relative ? "Setup exit (85 expected): " : "Setup exit (84 expected): ").append(setup).append('\n');
            if (setup!=(relative ? 85 : 84) || !live.isAlive() || !(relative ? treeMatches(drive,false,SHA85) : tree84(drive,false))) return trace+"RESULT: install incomplete";
            trace.append("Three independent installed copies verified\n");
            boolean controlOK=true;
            if (relative) {
                if (!child(drive,"Orbit Check").mkdir()) return trace+"RESULT: empty folder unavailable";
                int control=runBoundedPe(nativeDir,loader,server,scratch,prefix,lib,exe,child(scratch,"control85.log"),"N");
                trace.append("Empty folder exit (86 expected): ").append(control).append(cwdResult85(control)).append('\n');
                controlOK=control==86;
                if (!live.isAlive() || !treeMatches(drive,false,SHA85)) return trace+"RESULT: control changed installation";
            }
            String token=java.util.UUID.randomUUID().toString().replace("-","");
            int writer=runBoundedPe(nativeDir,loader,server,scratch,prefix,lib,exe,child(scratch,"writer.log"),"W"+token);
            trace.append("Installed writer exit (77 expected): ").append(writer).append(relative ? cwdResult85(writer) : "").append('\n');
            if (writer!=77 || !live.isAlive()) return trace+"RESULT: installed writer incomplete";
            for (int i=0;i<35 && !orbitSettings(prefix,token);i++) Thread.sleep(1000);
            live.destroy();
            boolean stopped=live.waitFor(6,TimeUnit.SECONDS);
            boolean disk=orbitProfile(prefix,token), reg=orbitSettings(prefix,token), save=progress81(prefix,token);
            boolean configured=relative ? treeMatches(drive,true,SHA85) : tree84(drive,true);
            trace.append("Server stopped / profile / HKCU / progress / resources and config: ").append(stopped)
                    .append(" / ").append(disk).append(" / ").append(reg).append(" / ").append(save)
                    .append(" / ").append(configured).append('\n');
            if (!stopped || !disk || !reg || !save || !configured) return trace+"RESULT: persistence incomplete";
            if (relative) {
                if (!controlOK) return trace+"RESULT: relative writer succeeded but empty-folder control was inconclusive";
                int pid=android.os.Process.myPid(), build=c.getPackageManager().getPackageInfo(PACKAGE,0).versionCode;
                if (!state85(c).edit().putInt("pid",pid).putLong("started",android.os.Process.getStartElapsedRealtime())
                        .putInt("build",build).putInt("writer",writer).putString("token",token)
                        .putString("runtime",fingerprint78(scratch)).commit()) return trace+"RESULT: checkpoint unavailable";
                trace.append("Build ").append(build).append(" · API ").append(Build.VERSION.SDK_INT)
                     .append(" · Writer PID ").append(pid).append('\n');
                return trace+READY85;
            }
            return readPersistence(trace,serverBuilder(server,false),nativeDir,loader,server,scratch,prefix,lib,exe,
                    token,writer,stopped,disk,reg,false,true,null,null,false);
        } catch(Exception e) { return trace+"RESULT: BLOCKED — "+e.getClass().getSimpleName(); }
    }

    private static final String V83_ROOT="charoite-next-wine29-direct-v83";
    private static android.content.SharedPreferences installState(Context c,boolean multi) {
        return c.getSharedPreferences(multi ? "wine29-v84-multi" : "wine29-v83-direct",Context.MODE_PRIVATE);
    }
    private static boolean installUsed(Context c,boolean multi) {
        return installState(c,multi).contains("report") || new File(c.getNoBackupFilesDir(),multi ? V84_ROOT : V83_ROOT).exists();
    }
    public static String label83(Context c) {
        return installUsed(c,false) ? "View v83 report" : "Run v83 · Direct Orbit install";
    }
    public static String label84(Context c) {
        return installUsed(c,true) ? "View v84 report" : "Run v84 · Multi-file Orbit";
    }
    private static void showInstall(android.app.Activity a,boolean multi) {
        if (a.isFinishing() || a.isDestroyed()) return;
        String report=installState(a,multi).getString("report","Incomplete. Private test drive already exists.");
        new android.app.AlertDialog.Builder(a).setTitle(multi ? "v84 · Multi-file Orbit" : "v83 · Direct Orbit install").setMessage(report)
                .setNegativeButton("Close",null).setPositiveButton("Copy report",(d,i)->{
                    android.content.ClipboardManager clip=a.getSystemService(android.content.ClipboardManager.class);
                    if (clip!=null) clip.setPrimaryClip(android.content.ClipData.newPlainText(multi ? "v84" : "v83",report));
                }).show();
    }
    public static void offerV83(android.app.Activity a,android.widget.Button button) {
        offerInstall(a,button,false);
    }
    public static void offerV84(android.app.Activity a,android.widget.Button button) {
        offerInstall(a,button,true);
    }
    private static void offerInstall(android.app.Activity a,android.widget.Button button,boolean multi) {
        if (!PACKAGE.equals(a.getPackageName())) return;
        String version=multi ? "V84" : "V83";
        if (installUsed(a,multi)) { showInstall(a,multi); return; }
        new android.app.AlertDialog.Builder(a).setTitle(multi ? "Multi-file Orbit" : "Direct Orbit install")
            .setMessage(multi ? "Install Orbit, a level file and audio defaults in a fresh private drive. Orbit will save a separate volume setting and reopen after a private Wine server restart. Stay here until the report opens. One attempt."
                    : "Run Orbit 1 from a new private C: drive without a fallback package. The installed program will save progress and reopen after a private Wine server restart. Stay here until the report opens. One attempt.")
            .setNegativeButton("Cancel",null).setPositiveButton("Run once",(d,i)->{
                Context c=a.getApplicationContext();
                if (installUsed(c,multi)) { showInstall(a,multi); return; }
                if (!installState(c,multi).edit().putString("report",version+" started. An interrupted run is incomplete.").commit()) {
                    android.widget.Toast.makeText(a,"Cannot reserve "+version,1).show();
                    return;
                }
                button.setEnabled(false);
                button.setText(multi ? "Testing multi-file install…" : "Testing direct install…");
                new Thread(()->{
                    String result;
                    try {
                        result=run(c,true,true,null,false,false,false,false,false,multi ? Provider.MULTI84 : Provider.DIRECT83);
                        if (!result.startsWith(version+" Orbit")) result="RESULT: INCOMPLETE — private runtime setup failed";
                        result="Build "+c.getPackageManager().getPackageInfo(PACKAGE,0).versionCode+
                                " · API "+Build.VERSION.SDK_INT+"\n"+result;
                    } catch(Exception e) { result=version+" incomplete — "+e.getClass().getSimpleName(); }
                    if (!installState(c,multi).edit().putString("report",result).commit())
                        installState(c,multi).edit().putString("report",version+" report storage failed").apply();
                    a.runOnUiThread(()->{
                        if (a.isFinishing() || a.isDestroyed()) return;
                        button.setText(multi ? label84(a) : label83(a)); button.setEnabled(true); showInstall(a,multi);
                    });
                },"Wine29Install"+version).start();
            }).show();
    }

    // The unchanged Orbit 1 emits M only on direct CopyFileW success.
    private static boolean directEvent83(File log) throws Exception {
        if (!log.isFile() || log.length()>65536 || !log.getCanonicalFile().equals(log.getAbsoluteFile())) return false;
        boolean found=false;
        for (String line:java.nio.file.Files.readAllLines(log.toPath(),java.nio.charset.StandardCharsets.ISO_8859_1)) {
            if (!line.startsWith("ORBIT79")) continue;
            if (found || !line.equals("ORBIT79 M 0000000000")) return false;
            found=true;
        }
        return found;
    }
    private static boolean validInstall83(File prefix,File installer,File exe) throws Exception {
        return !new File(prefix,"drive_c/orbit-package.bin").exists()
                && installer.isFile() && exe.isFile() && !java.nio.file.Files.isSameFile(installer.toPath(),exe.toPath())
                && FIRST81.equals(digest78(installer)) && FIRST81.equals(digest78(exe));
    }
    private static String check83(Context c,File nativeDir,File loader,File server,Process live,
                                  File scratch,File prefix,File lib) {
        StringBuilder trace=new StringBuilder("V83 Orbit 1 · direct C: install · x64 / FEX\n");
        try {
            if (!scratch.equals(child(c.getNoBackupFilesDir(),V83_ROOT)) || !scratch.equals(scratch.getCanonicalFile())
                    || !prefix.equals(child(scratch,"prefix")) || !prefix.equals(prefix.getCanonicalFile())
                    || !live.isAlive()) throw new SecurityException();
            File drive=child(prefix,"drive_c"), mapping=child(prefix,"dosdevices/c:");
            if (!drive.isDirectory() || !drive.equals(drive.getCanonicalFile()) || !mapping.getCanonicalFile().equals(drive)
                    || !"../drive_c".equals(Os.readlink(mapping.getAbsolutePath()))
                    || child(drive,"CharoiteOrbit").exists() || child(drive,"orbit-package.bin").exists())
                return trace+"RESULT: BLOCKED — private drive not clean or mapped";
            stageX64Emulator(c,prefix);
            File installer=child(drive,"setup.exe"), exe=child(prefix,ORBIT_PATH), log=child(scratch,"install.log");
            byte[] payload=readStandaloneAsset(c,"wine29-v81/orbit-1.exe",65536);
            stageV28SetupModule(payload,installer,FIRST81);
            trace.append("C:\\setup.exe hash matched · ").append(payload.length).append(" bytes · no fallback package\n");
            int setup=runBoundedPe(nativeDir,loader,server,scratch,prefix,lib,installer,log,"I");
            boolean direct=directEvent83(log), hashes=validInstall83(prefix,installer,exe);
            trace.append("Setup exit (79 expected) / direct CopyFileW / distinct matching files: ")
                    .append(setup).append(" / ").append(direct).append(" / ").append(hashes).append('\n');
            if (!direct) trace.append(orbitEvents(log));
            if (setup!=79 || !direct || !hashes || !live.isAlive()) return trace+"RESULT: direct installation not verified";
            String token=java.util.UUID.randomUUID().toString().replace("-","");
            int writer=runBoundedPe(nativeDir,loader,server,scratch,prefix,lib,exe,child(scratch,"writer.log"),"W"+token);
            trace.append("Installed Orbit writer exit (77 expected): ").append(writer).append('\n');
            if (writer!=77 || !live.isAlive()) return trace+"RESULT: installed writer incomplete";
            for (int i=0;i<35 && !orbitSettings(prefix,token);i++) Thread.sleep(1000);
            live.destroy();
            boolean stopped=live.waitFor(6,TimeUnit.SECONDS);
            boolean disk=orbitProfile(prefix,token), reg=orbitSettings(prefix,token), save=progress81(prefix,token);
            trace.append("Server stopped / profile / HKCU / progress: ").append(stopped).append(" / ")
                 .append(disk).append(" / ").append(reg).append(" / ").append(save).append('\n');
            if (!stopped || !disk || !reg || !save || !validInstall83(prefix,installer,exe))
                return trace+"RESULT: installed data or hashes incomplete";
            return readPersistence(trace,serverBuilder(server,false),nativeDir,loader,server,scratch,prefix,lib,exe,
                    token,writer,stopped,disk,reg,false,true,null,null,false);
        } catch(Exception e) { return trace+"RESULT: BLOCKED — "+e.getClass().getSimpleName(); }
    }

    private static final String V82_ROOT="charoite-next-wine29-copy-v82";
    private static final String SHA82="f790ba845a5b91671206bc3283d9849245bb0e32f3ef8d298ea8e0c340451a12";

    private static long[][] rows82(String log,char mode) {
        long[][] rows=new long[3][];
        for (String line:log.split("\\r?\\n")) {
            if (!line.startsWith("COPY82 ")) continue;
            if (!line.matches("COPY82 [LD] [MCP]( [0-9]{10}){8}") || line.charAt(7)!=mode) return null;
            int index="MCP".indexOf(line.charAt(9));
            if (rows[index]!=null) return null;
            long[] row=new long[8];
            String[] fields=line.substring(11).split(" ");
            for (int j=0;j<8;j++) {
                row[j]=Long.parseLong(fields[j]);
                if (row[j]>4294967295L) return null;
            }
            if (row[0]>4 || row[1]==0 || row[1]>=1024 || row[6]>65537 || row[7]>1
                    || (row[4]!=0 && (row[5]!=0 || row[6]!=0))
                    || (row[7]==1 && (row[5]!=0 || row[6]==0))) return null;
            rows[index]=row;
        }
        for (long[] row:rows)
            if (row==null || row[0]!=rows[0][0] || row[1]!=rows[0][1]) return null;
        return rows;
    }
    private static boolean verified82(long[] row,int size,boolean matched) {
        return row[2]==0 && row[3]==0 && row[4]==0 && row[5]==0 && row[6]==size && row[7]==1 && matched;
    }
    private static String conclusion82(boolean[] ok) {
        if (!ok[2] || !ok[5]) return "INCONCLUSIVE — idle copy control failed. Check the source and destination results.";
        if (!ok[1]) return "INCONCLUSIVE — explicit C: source failed even while idle.";
        if (!ok[4]) return "DIAGNOSTIC — explicit C: source passed idle but failed when running.";
        if (!ok[0] || !ok[3]) return "DIAGNOSTIC — module path check failed while both explicit C: checks passed.";
        return "PASS — all six sources read and copied correctly. Earlier failure not reproduced.";
    }

    private static String check82(Context c,File nativeDir,File loader,File server,Process live,
                                  File scratch,File prefix,File lib) {
        StringBuilder out=new StringBuilder("V82 CopyFileW · x64 / FEX\n");
        try {
            if (!scratch.equals(child(c.getNoBackupFilesDir(),V82_ROOT)) || !scratch.equals(scratch.getCanonicalFile())
                    || !prefix.equals(child(scratch,"prefix")) || !prefix.equals(prefix.getCanonicalFile())
                    || new File(prefix,"drive_c/CharoiteOrbit").exists() || !live.isAlive()) throw new SecurityException();
            stageX64Emulator(c,prefix);
            byte[] payload=readStandaloneAsset(c,"wine29-v82/x64-copy-v82.exe",65536);
            File outside=child(lib,"x64-copy-v82.exe"), drive=child(prefix,"drive_c/probe.exe"),
                    peer=child(prefix,"drive_c/peer.exe");
            File[] inputs={outside,drive,peer};
            for (File input:inputs) stageV28SetupModule(payload,input,SHA82);
            out.append("Three source hashes verified · ").append(payload.length).append(" bytes\n")
                    .append("Win32 codes (0 = success): copy / attributes / open / read · bytes · peer match · copy hash\n");
            boolean[] ok=new boolean[6];
            String[] shapes={"other","extended Unix","C:","extended C:","Z:"};
            String[] sources={"Module","Explicit C:","Idle peer"};
            for (int pass=0;pass<2;pass++) {
                char mode="LD".charAt(pass);
                File log=child(scratch,"copy-"+mode+".log");
                if (log.exists() || !live.isAlive()) return out+"RESULT: INCOMPLETE — server or log state";
                int exit=runBoundedPe(nativeDir,loader,server,scratch,prefix,lib,inputs[pass],log,String.valueOf(mode));
                out.append(pass==0 ? "Runtime folder" : "Private drive").append(" launch · exit ").append(exit).append('\n');
                if (exit!=84 || !live.isAlive() || !log.isFile() || log.length()>65536)
                    return out+"RESULT: INCOMPLETE — expected exit 84 and live server";
                long[][] rows=rows82(new String(java.nio.file.Files.readAllBytes(log.toPath()),
                        java.nio.charset.StandardCharsets.UTF_8),mode);
                if (rows==null) return out+"RESULT: INCOMPLETE — missing or inconsistent probe events";
                out.append("Module form: ").append(shapes[(int)rows[0][0]]).append(" · length ").append(rows[0][1]).append('\n');
                for (int i=0;i<3;i++) {
                    long[] row=rows[i];
                    File dst=child(prefix,"drive_c/CharoiteOrbit/"+mode+"MCP".charAt(i)+".exe");
                    boolean matched=dst.isFile() && SHA82.equals(digest78(dst));
                    ok[pass*3+i]=verified82(row,payload.length,matched);
                    out.append(sources[i]).append(": ").append(row[2]).append(" / ").append(row[3])
                            .append(" / ").append(row[4]).append(" / ").append(row[4]==0 ? Long.toString(row[5]) : "skipped")
                            .append(" · ").append(row[6]).append(" · ").append(row[7]==1)
                            .append(" · ").append(matched ? "matched" : dst.exists() ? "mismatch" : "absent").append('\n');
                }
                for (File input:inputs) if (!SHA82.equals(digest78(input)))
                    return out+"RESULT: INCOMPLETE — source changed";
            }
            return out+"RESULT: "+conclusion82(ok);
        } catch(Exception e) { return out+"RESULT: INCOMPLETE — "+e.getClass().getSimpleName(); }
    }

    private static final String V82_REPORT="wine29-v82-report";
    private static android.content.SharedPreferences v82State(Context c) {
        return c.getSharedPreferences(V82_REPORT,Context.MODE_PRIVATE);
    }
    public static boolean hasV82(Context c) {
        return v82State(c).contains("report") || new File(c.getNoBackupFilesDir(),V82_ROOT).exists();
    }
    private static void saveV82(Context c,String text) {
        if (!v82State(c).edit().putString("report",text).commit())
            throw new IllegalStateException("Report unavailable");
    }
    public static void showV82(android.app.Activity a) {
        if (a.isFinishing() || a.isDestroyed()) return;
        String report=v82State(a).getString("report","V82 incomplete. Private prefix already exists.");
        new android.app.AlertDialog.Builder(a).setTitle("v82 · CopyFileW")
            .setMessage(report).setPositiveButton("Copy report",(d,i)->{
                android.content.ClipboardManager clipboard=a.getSystemService(android.content.ClipboardManager.class);
                if (clipboard!=null) clipboard.setPrimaryClip(android.content.ClipData.newPlainText("CopyFileW",report));
            }).setNegativeButton("Close",null).show();
    }

    public static void offerV82(android.app.Activity a,android.widget.Button button) {
        if (!PACKAGE.equals(a.getPackageName())) return;
        if (hasV82(a)) { showV82(a); return; }
        new android.app.AlertDialog.Builder(a).setTitle("Run v82 CopyFileW test?")
            .setMessage("Compare the running program path, a private C: path and an idle file from two launch locations. Six copies in a fresh test drive. Stay here until the report opens. No restart needed. One attempt.")
            .setNegativeButton("Cancel",null).setPositiveButton("Run once",(d,i)->{
                if (hasV82(a)) { showV82(a); return; }
                Context c=a.getApplicationContext();
                String title="Meteorite Alpha · v82 CopyFileW · API "+Build.VERSION.SDK_INT+"\n";
                try { saveV82(c,title+"Preparing private prefix. If interrupted, this attempt is incomplete."); }
                catch(RuntimeException e) { android.widget.Toast.makeText(a,"Could not reserve test",1).show(); return; }
                button.setEnabled(false);
                button.setText("Testing CopyFileW…");
                new Thread(()->{
                    try {
                        String result=run(c,true,true,null,false,false,false,false,false,Provider.COPY82);
                        if (!result.startsWith("V82 CopyFileW")) {
                            StringBuilder setup=new StringBuilder("V82 CopyFileW — SETUP INCOMPLETE\n");
                            setup.append("RESULT: INCOMPLETE — private runtime did not reach the copy probe.");
                            result=setup.toString();
                        }
                        saveV82(c,title+"Build "+c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionCode+"\n"+result);
                    } catch(Exception e) {
                        v82State(c).edit().putString("report",title+"INCOMPLETE — "+e.getClass().getSimpleName()).apply();
                    }
                    a.runOnUiThread(()->{
                        if (a.isFinishing() || a.isDestroyed()) return;
                        button.setText("View v82 report");
                        button.setEnabled(true);
                        showV82(a);
                    });
                },"Wine29Copy82").start();
            }).show();
    }

    public static String label82(Context c) {
        return hasV82(c) ? "View v82 report" : "Run v82 · CopyFileW";
    }

    private static final String V92_ROOT="charoite-next-wine29-sqlite-v92";
    private static final String SHA92="12fcfacba589ec810d824688074c7b5065e0f117378fc5a50a3816a9dc158b18";

    static String write92(String token) {
        if (!token.matches("[0-9a-f]{32}")) throw new IllegalArgumentException();
        return "BEGIN; CREATE TABLE sample(tag TEXT, points INTEGER); INSERT INTO sample VALUES('"
                +token+"',17),('"+token+"',25); COMMIT;";
    }
    // This second invocation receives neither the token nor the expected result.
    static String reopen92() {
        return "BEGIN; CREATE TABLE receipt AS SELECT tag,count(*) AS n,sum(points) AS total,"
                +"sqlite_version() AS engine FROM sample GROUP BY tag; COMMIT;";
    }

    private static boolean verify92(File file,String token,boolean reopened) throws Exception {
        if (!file.isFile() || !file.equals(file.getCanonicalFile()) || file.length()<512 || file.length()>1048576)
            return false;
        try (android.database.sqlite.SQLiteDatabase db=android.database.sqlite.SQLiteDatabase.openDatabase(
                file.getPath(),null,android.database.sqlite.SQLiteDatabase.OPEN_READONLY
                        | android.database.sqlite.SQLiteDatabase.NO_LOCALIZED_COLLATORS);
             android.database.Cursor integrity=db.rawQuery("PRAGMA quick_check",null);
             android.database.Cursor rows=db.rawQuery(reopened
                     ? "SELECT tag,n,total,engine FROM receipt"
                     : "SELECT tag,count(*),sum(points),0 FROM sample GROUP BY tag",null)) {
            return integrity.moveToFirst() && "ok".equals(integrity.getString(0)) && !integrity.moveToNext()
                    && rows.moveToFirst() && token.equals(rows.getString(0)) && rows.getInt(1)==2
                    && rows.getInt(2)==42 && (!reopened || "3.55.0".equals(rows.getString(3))) && !rows.moveToNext();
        }
    }

    private static String check92(Context c,File nativeDir,File loader,File server,Process live,
                                  File scratch,File prefix,File lib) {
        StringBuilder out=new StringBuilder("V92 SQLite · official Windows x64 CLI · FEX\n");
        String step="private drive";
        try {
            if (!scratch.equals(child(c.getNoBackupFilesDir(),V92_ROOT)) || !scratch.equals(scratch.getCanonicalFile())
                    || !prefix.equals(child(scratch,"prefix")) || !prefix.equals(prefix.getCanonicalFile())
                    || !live.isAlive()) throw new SecurityException();
            File drive=child(prefix,"drive_c");
            File db=child(drive,"test92.db"),exe=child(drive,"sqlite3.exe");
            if (!drive.equals(drive.getCanonicalFile()) || db.exists() || !db.equals(db.getCanonicalFile()))
                throw new SecurityException();
            step="x64 setup";
            stageX64Emulator(c,prefix);
            step="shell verification";
            stageV28SetupModule(readStandaloneAsset(c,"wine29-v92/sqlite3.exe",8388608),exe,SHA92);
            out.append("SQLite 3.55.0 · EXE hash matched · ").append(exe.length()).append(" bytes\n");
            String token=java.util.UUID.randomUUID().toString().replace("-","");
            for (int n=0;n<2;n++) {
                step=n==0 ? "Create" : "Reopen";
                File log=child(scratch,"cli92-"+n+".log");
                if (!live.isAlive() || log.exists() || !log.equals(log.getCanonicalFile())
                        || !SHA92.equals(digest78(exe))) throw new SecurityException();
                int exit=runBoundedPe(nativeDir,loader,server,scratch,prefix,lib,exe,log,
                        "-batch","-bail","C:/test92.db",n==0 ? write92(token) : reopen92());
                out.append(step).append(" exit / database bytes / server live: ").append(exit).append(" / ")
                        .append(db.length()).append(" / ").append(live.isAlive()).append('\n');
                if (exit!=0 || !live.isAlive()) {
                    String logText=boundedLog(log).toLowerCase(java.util.Locale.ROOT);
                    for (String cue:new String[]{"c0000135","c0000005","unhandled exception","unknown option",
                            "unable to open","disk i/o error","syntax error","database is locked","readonly database",
                            "no such table","out of memory","not implemented"})
                        if (logText.contains(cue)) out.append("Diagnostic: ").append(cue).append('\n');
                    return out+"RESULT: INCOMPLETE — "+step+(exit==-1 ? " time or output limit" : " failed");
                }
                step+=" readback";
                if (!verify92(db,token,n==1)) return out+"RESULT: INCOMPLETE — "+step+" mismatch";
                out.append(step).append(" · integrity, random tag and sum verified\n");
            }
            return out+"RESULT: PASS — two SQLite 3.55.0 Windows processes, two rows and total 42 verified.";
        } catch (Exception e) {
            return out+"RESULT: INCOMPLETE — "+step+" · "+e.getClass().getSimpleName();
        }
    }

    private static final String V92_REPORT="wine29-v92-report";
    private static android.content.SharedPreferences v92State(Context c) {
        return c.getSharedPreferences(V92_REPORT,Context.MODE_PRIVATE);
    }
    public static boolean hasV92(Context c) {
        return v92State(c).contains("report") || new File(c.getNoBackupFilesDir(),V92_ROOT).exists();
    }
    private static void saveV92(Context c,String text) {
        if (!v92State(c).edit().putString("report",text).commit())
            throw new IllegalStateException("Report unavailable");
    }
    public static void showV92(android.app.Activity a) {
        if (a.isFinishing() || a.isDestroyed()) return;
        String report=v92State(a).getString("report","V92 incomplete. Private prefix already exists.");
        new android.app.AlertDialog.Builder(a).setTitle("v92 · SQLite")
            .setMessage(report).setPositiveButton("Copy report",(d,i)->{
                android.content.ClipboardManager clipboard=a.getSystemService(android.content.ClipboardManager.class);
                if (clipboard!=null) clipboard.setPrimaryClip(android.content.ClipData.newPlainText("SQLite",report));
            }).setNegativeButton("Close",null).show();
    }

    public static void offerV92(android.app.Activity a,android.widget.Button button) {
        if (!PACKAGE.equals(a.getPackageName())) return;
        if (hasV92(a)) { showV92(a); return; }
        new android.app.AlertDialog.Builder(a).setTitle("Run v92 SQLite test?")
            .setMessage("Run the official SQLite Windows x64 program twice in a fresh private drive. Create two test rows, reopen the database and check their sum. Stay here until the report opens. One attempt.")
            .setNegativeButton("Cancel",null).setPositiveButton("Run once",(d,i)->{
                if (hasV92(a)) { showV92(a); return; }
                Context c=a.getApplicationContext();
                String title="Meteorite Alpha · v92 SQLite · API "+Build.VERSION.SDK_INT+"\n";
                try { saveV92(c,title+"Preparing private prefix. If interrupted, this attempt is incomplete."); }
                catch(RuntimeException e) { android.widget.Toast.makeText(a,"Could not reserve test",1).show(); return; }
                button.setEnabled(false);
                button.setText("Testing SQLite…");
                new Thread(()->{
                    try {
                        String result=run(c,true,true,null,false,false,false,false,false,Provider.SQLITE92);
                        if (!result.startsWith("V92 SQLite")) {
                            StringBuilder setup=new StringBuilder("V92 SQLite — SETUP INCOMPLETE\n");
                            setup.append("RESULT: INCOMPLETE — private runtime did not reach the SQLite program.");
                            result=setup.toString();
                        }
                        saveV92(c,title+"Build "+c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionCode+"\n"+result);
                    } catch(Exception e) {
                        v92State(c).edit().putString("report",title+"INCOMPLETE — "+e.getClass().getSimpleName()).apply();
                    }
                    a.runOnUiThread(()->{
                        if (a.isFinishing() || a.isDestroyed()) return;
                        button.setVisibility(android.view.View.GONE);
                        button.setEnabled(true);
                        showV92(a);
                    });
                },"Wine29SQLite92").start();
            }).show();
    }

    public static void savedDiagnostics(android.app.Activity a,java.util.Map<String,Runnable> reports) {
        if (hasV92(a)) reports.put("SQLite · Windows x64 (v92)",()->showV92(a));
        if (started85(a)) reports.put("Orbit · Relative paths (v85)",()->show85(a));
        if (installUsed(a,true)) reports.put("Orbit · Multi-file install (v84)",()->showInstall(a,true));
        if (installUsed(a,false)) reports.put("Orbit · Direct install (v83)",()->showInstall(a,false));
        if (hasV82(a)) reports.put("CopyFileW (v82)",()->showV82(a));
        if (state81(a).contains("report")) reports.put("Orbit · Upgrade (v81)",()->showOrbit(a,true));
        if (state80(a).contains("report")) reports.put("Orbit · Settings (v80)",()->showOrbit(a,false));
    }

    public static String label92(Context c) {
        return hasV92(c) ? "View v92 SQLite report" : "Run v92 · SQLite for Windows";
    }

    private static final String V81_ROOT="charoite-next-wine29-orbit-v81";
    private static final String INITIAL81="Orbit 1 progress saved";
    private static final String UPDATED81="Orbit 2 installed";
    private static android.content.SharedPreferences state81(Context c) {
        return c.getSharedPreferences("wine29-v81-upgrade",Context.MODE_PRIVATE);
    }
    private static boolean restarted81(Context c) {
        android.content.SharedPreferences s=state81(c);
        return changedProcess(s.getInt("pid",-1),s.getLong("started",-1),
                android.os.Process.myPid(),android.os.Process.getStartElapsedRealtime());
    }
    private static final String V80_ROOT="charoite-next-wine29-orbit-v80";
    private static final String INITIAL80="Original settings saved";
    private static final String UPDATED80="Changed settings saved";
    private static android.content.SharedPreferences state80(Context c) {
        return c.getSharedPreferences("wine29-v80-settings",Context.MODE_PRIVATE);
    }
    private static boolean restarted80(Context c) {
        android.content.SharedPreferences s=state80(c);
        return changedProcess(s.getInt("pid",-1),s.getLong("started",-1),
                android.os.Process.myPid(),android.os.Process.getStartElapsedRealtime());
    }

    private enum Step80 { INSTALL, EDIT, VERIFY, WAIT, REPORT }
    private static Step80 next80(String phase,boolean present,boolean fresh) {
        if (phase.isEmpty() && !present) return Step80.INSTALL;
        if ("initial".equals(phase)) return fresh ? Step80.EDIT : Step80.WAIT;
        if ("updated".equals(phase)) return fresh ? Step80.VERIFY : Step80.WAIT;
        return Step80.REPORT;
    }
    private static String updated80(String original) {
        if (!original.matches("0[0-9a-f]{31}")) throw new IllegalArgumentException("Missing original");
        return "1"+original.substring(1);
    }
    private static Step80 step80(Context c) {
        return next80(state80(c).getString("phase",""),new File(c.getNoBackupFilesDir(),V80_ROOT).exists(),restarted80(c));
    }
    public static String label80(Context c) {
        switch(step80(c)) {
            case INSTALL: return "Run v80 · Orbit settings";
            case EDIT: return "Run v80 · Change settings";
            case VERIFY: return "Run v80 · Verify changes";
            case WAIT: return "v80 · Restart instructions";
            default: return "View v80 report";
        }
    }
    private static Step80 step81(Context c) {
        return next80(state81(c).getString("phase",""),new File(c.getNoBackupFilesDir(),V81_ROOT).exists(),restarted81(c));
    }
    public static String label81(Context c) {
        switch(step81(c)) {
            case INSTALL: return "Run v81 · Orbit upgrade";
            case EDIT: return "Run v81 · Upgrade Orbit";
            case VERIFY: return "Run v81 · Verify Orbit 2";
            case WAIT: return "v81 · Restart instructions";
            default: return "View v81 report";
        }
    }
    private static void showOrbit(android.app.Activity a,boolean upgrade) {
        if (a.isFinishing() || a.isDestroyed()) return;
        android.content.SharedPreferences s=upgrade ? state81(a) : state80(a);
        String report=s.getString("report","Private Orbit environment already exists. No changes made.");
        boolean waiting=(upgrade ? step81(a) : step80(a))==Step80.WAIT;
        String next="initial".equals(s.getString("phase","")) ? (upgrade ? "Upgrade Orbit" : "Change settings") : (upgrade ? "Verify Orbit 2" : "Verify changes");
        String guide=waiting ? "\n\nTap App info → Force stop for Meteorite Alpha only. Reopen from Apps on this build. Select System → Run "+(upgrade ? "v81" : "v80")+" · "+next+". Keep storage intact." : "";
        android.app.AlertDialog.Builder dialog=new android.app.AlertDialog.Builder(a)
                .setTitle(upgrade ? "v81 · Orbit upgrade" : "v80 · Orbit settings").setMessage(report+guide)
                .setNegativeButton("Close",null).setPositiveButton("Copy report",(d,i)->{
                    android.content.ClipboardManager clip=a.getSystemService(android.content.ClipboardManager.class);
                    if (clip!=null) clip.setPrimaryClip(android.content.ClipData.newPlainText(upgrade ? "v81" : "v80",report));
                });
        if (waiting) dialog.setNeutralButton("App info",(d,i)->{
            try { a.startActivity(new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:"+PACKAGE))); }
            catch(android.content.ActivityNotFoundException e) { showOrbit(a,upgrade); }
        });
        dialog.show();
    }
    public static void offerV80(android.app.Activity a,android.widget.Button button) {
        offerOrbit(a,button,false);
    }
    public static void offerV81(android.app.Activity a,android.widget.Button button) {
        offerOrbit(a,button,true);
    }
    private static void offerOrbit(android.app.Activity a,android.widget.Button button,boolean upgrade) {
        if (!PACKAGE.equals(a.getPackageName())) return;
        String version=upgrade ? "v81" : "v80";
        Step80 step=upgrade ? step81(a) : step80(a);
        if (step==Step80.WAIT || step==Step80.REPORT) { showOrbit(a,upgrade); return; }
        boolean install=step==Step80.INSTALL, edit=step==Step80.EDIT;
        new android.app.AlertDialog.Builder(a).setTitle(upgrade ? label81(a) : label80(a))
            .setMessage(upgrade ? (install ? "1 of 3 · Install Orbit 1 in a new private test drive and save level 7, score 42. Follow two restart prompts on this build. One attempt."
                    : edit ? "2 of 3 · Read Orbit 1 progress and upgrade only the private test executable to Orbit 2."
                    : "3 of 3 · Open Orbit 2 and verify the original profile, accent, level and score.")
                    : install ? "1 of 3 · Install a fresh, separate x64 Orbit test and save a teal profile. Requires two manual restarts of Meteorite Alpha. Wait for the instructions after each step. One attempt."
                    : edit ? "2 of 3 · Reopen the installed test, check the original settings and change the profile and accent to violet."
                    : "3 of 3 · Read the changed profile and violet accent from the installed test without writing settings.")
            .setNegativeButton("Cancel",null).setPositiveButton(install ? "Install once" : edit ? (upgrade ? "Upgrade" : "Change") : "Verify",(d,i)->{
                Context c=a.getApplicationContext();
                if ((upgrade ? step81(c) : step80(c))!=step) { showOrbit(a,upgrade); return; }
                android.content.SharedPreferences s=upgrade ? state81(c) : state80(c);
                if (!install && android.os.Build.VERSION.SDK_INT>=28) {
                    try {
                        if (c.getPackageManager().getPackageInfo(PACKAGE,0).versionCode!=s.getInt("build",-1)) {
                            android.widget.Toast.makeText(a,"This test requires the original build.",1).show(); return;
                        }
                    } catch(Exception e) { return; }
                }
                String prior=install ? "" : s.getString("report","")+"\n";
                if (!s.edit().putString("phase",install ? "writing" : "reading")
                        .putString("report",prior+version+" in progress. An interrupted step is incomplete.").commit()) {
                    android.widget.Toast.makeText(a,"Cannot reserve "+version,1).show(); return;
                }
                button.setEnabled(false);
                button.setText(upgrade ? "Testing Orbit upgrade…" : "Testing Orbit settings…");
                new Thread(()->{
                    String result;
                    try {
                        result=install ? run(c,true,true,null,false,false,false,false,false,upgrade ? Provider.UPGRADE : Provider.SETTINGS)
                                : readAfterRestart(c,true,step,upgrade);
                        if (install && !result.startsWith(upgrade ? "V81 Orbit" : "V80 Orbit")) {
                            StringBuilder failure=new StringBuilder(version+" setup incomplete\n");
                            for (String line:result.split("\n"))
                                if (line.startsWith("RESULT:") || line.contains("BLOCKED") || line.contains("FAIL"))
                                    failure.append(line).append('\n');
                            result=failure.toString();
                        }
                    } catch(Exception e) { result=version+" blocked — "+e.getClass().getSimpleName(); }
                    String phase=install && result.endsWith(upgrade ? INITIAL81 : INITIAL80) ? "initial"
                            : edit && result.endsWith(upgrade ? UPDATED81 : UPDATED80) ? "updated" : "done";
                    if (!s.edit().putString("phase",phase).putString("report",prior+result).commit())
                        s.edit().putString("phase","done").putString("report",prior+version+" report storage failed").apply();
                    a.runOnUiThread(()->{
                        if (a.isFinishing() || a.isDestroyed()) return;
                        button.setText(upgrade ? label81(a) : label80(a)); button.setEnabled(true); showOrbit(a,upgrade);
                    });
                },"Wine29Settings").start();
            }).show();
    }

    private static final String V79_ROOT="charoite-next-wine29-orbit-v79r";
    private static final String V79_PENDING="Orbit installed";
    private static android.content.SharedPreferences state79(Context c) {
        return c.getSharedPreferences("wine29-v79-orbit-retry",Context.MODE_PRIVATE);
    }
    public static boolean hasOriginalOrbit(Context c) {
        return c.getSharedPreferences("wine29-v79-orbit",Context.MODE_PRIVATE).contains("report");
    }
    public static void originalOrbit(android.app.Activity a) {
        String report=a.getSharedPreferences("wine29-v79-orbit",Context.MODE_PRIVATE).getString("report","No prior report");
        new android.app.AlertDialog.Builder(a).setTitle("v79 · Original Orbit attempt")
            .setMessage(report).setPositiveButton("Copy report",(d,i)->{
                android.content.ClipboardManager clip=a.getSystemService(android.content.ClipboardManager.class);
                if (clip!=null) clip.setPrimaryClip(android.content.ClipData.newPlainText("Original v79",report));
            }).setNegativeButton("Close",null).show();
    }
    public static boolean hasV79(Context c) {
        return state79(c).contains("phase") || new File(c.getNoBackupFilesDir(),V79_ROOT).exists();
    }
    private static boolean restarted79(Context c) {
        android.content.SharedPreferences s=state79(c);
        return changedProcess(s.getInt("pid",-1),s.getLong("started",-1),
                android.os.Process.myPid(),android.os.Process.getStartElapsedRealtime());
    }
    public static String label79(Context c) {
        if (!hasV79(c)) return "Run v79 · Orbit retry";
        if ("saved".equals(state79(c).getString("phase","")))
            return restarted79(c) ? "Run v79 · Reopen Orbit" : "v79 · Restart instructions";
        return "View v79 report";
    }
    public static void showV79(android.app.Activity a) {
        if (a.isFinishing() || a.isDestroyed()) return;
        android.content.SharedPreferences s=state79(a);
        String report=s.getString("report","v79 incomplete. Private environment already exists.");
        boolean saved="saved".equals(s.getString("phase",""));
        boolean restart=saved && !restarted79(a);
        String guide=restart ? "\n\nOpen App info for Meteorite Alpha. Tap Force stop and confirm, then reopen the app from Apps. Go to System → Run v79 · Reopen Orbit. Keep app data intact."
                : saved ? "\n\nGo to System → Run v79 · Reopen Orbit." : "";
        android.app.AlertDialog.Builder b=new android.app.AlertDialog.Builder(a)
            .setTitle("v79 · Orbit relaunch").setMessage(report+guide)
            .setPositiveButton("Copy report",(d,i)->{
                android.content.ClipboardManager clip=a.getSystemService(android.content.ClipboardManager.class);
                if (clip!=null) clip.setPrimaryClip(android.content.ClipData.newPlainText("v79",report));
            }).setNegativeButton("Close",null);
        if (restart && PACKAGE.equals(a.getPackageName())) b.setNeutralButton("App info",(d,i)->{
            try { a.startActivity(new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:"+PACKAGE))); }
            catch(android.content.ActivityNotFoundException e) { showV79(a); }
        });
        b.show();
    }
    public static void offerV79(android.app.Activity a,android.widget.Button button) {
        if (!PACKAGE.equals(a.getPackageName())) return;
        boolean verify="saved".equals(state79(a).getString("phase","")) && restarted79(a);
        if (!verify && hasV79(a)) { showV79(a); return; }
        new android.app.AlertDialog.Builder(a).setTitle(verify ? "Reopen installed Orbit?" : "Install Orbit in a private Wine environment?")
            .setMessage(verify ? "Launch the saved Orbit.exe and check its profile and accent color. No reinstall. Orbit runs without a game window."
                    : "This small x64 test app installs itself on a new private C: drive and saves its settings. Wait for Orbit installed before following the restart instructions. One attempt.")
            .setNegativeButton("Cancel",null).setPositiveButton(verify ? "Reopen" : "Install once",(d,i)->{
                Context c=a.getApplicationContext();
                android.content.SharedPreferences s=state79(c);
                if (verify ? (!"saved".equals(s.getString("phase","")) || !restarted79(c)) : hasV79(c)) {
                    showV79(a); return;
                }
                String prior=verify ? s.getString("report","")+"\n" : "";
                if (!s.edit().putString("phase",verify ? "reading" : "writing")
                        .putString("report",prior+"v79 in progress. If interrupted, this attempt is incomplete.").commit()) {
                    android.widget.Toast.makeText(a,"Cannot reserve v79",1).show(); return;
                }
                button.setEnabled(false);
                button.setText(verify ? "Opening Orbit…" : "Installing Orbit…");
                new Thread(()->{
                    String result;
                    try {
                        result=verify ? readAfterRestart(c,true) : run(c,true,true,null,false,false,false,false,false,Provider.ORBIT);
                        if (!verify && !result.startsWith("V79 Orbit")) {
                            StringBuilder failure=new StringBuilder("V79 setup incomplete\n");
                            for (String line:result.split("\n"))
                                if (line.startsWith("RESULT:") || line.contains("BLOCKED") || line.contains("FAIL"))
                                    failure.append(line).append('\n');
                            result=failure.toString();
                        }
                    } catch(Exception e) { result="v79 blocked — "+e.getClass().getSimpleName(); }
                    boolean saved=!verify && result.startsWith("V79 Orbit") && result.endsWith(V79_PENDING);
                    String report=prior+result;
                    if (!s.edit().putString("phase",saved ? "saved" : "done").putString("report",report).commit()) {
                        s.edit().putString("phase","done").putString("report","v79 report storage failed").apply();
                    }
                    a.runOnUiThread(()->{
                        if (a.isFinishing() || a.isDestroyed()) return;
                        button.setText(label79(a)); button.setEnabled(true); showV79(a);
                    });
                },"Wine29Orbit").start();
            }).show();
    }


    private static String digest78(File file) throws Exception {
        if (!file.isFile() || !file.getCanonicalFile().equals(file.getAbsoluteFile()) || file.length()>67108864L)
            throw new SecurityException("Invalid runtime file");
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        try (InputStream input=new FileInputStream(file)) {
            byte[] buffer=new byte[32768]; int n;
            while ((n=input.read(buffer))!=-1) digest.update(buffer,0,n);
        }
        return hex(digest.digest());
    }
    private static String fingerprint78(File root) throws Exception {
        if (!root.getCanonicalFile().equals(root.getAbsoluteFile())) throw new SecurityException();
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        for (String name:new String[]{"runtime/lib/wine/aarch64-windows","runtime/lib/wine/arm64-windows",
                "runtime/share/wine/nls"}) {
            File dir=new File(root,name);
            if (!dir.getCanonicalFile().equals(dir.getAbsoluteFile())) throw new SecurityException();
            File[] list=dir.listFiles();
            if (list==null || list.length==0 || list.length>256) throw new SecurityException();
            java.util.Arrays.sort(list);
            for (File f:list) digest.update((name+"/"+f.getName()+"\n"+digest78(f)).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        for (String name:new String[]{"runtime/share/wine/wine.inf","prefix/drive_c/windows/system32/xtajit64.dll",
                "prefix/drive_c/windows/system32/libarm64ecfex.dll"})
            digest.update(digest78(new File(root,name)).getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        return hex(digest.digest());
    }
    private static ProcessBuilder serverBuilder(File server,boolean window) {
        return new ProcessBuilder(server.getAbsolutePath(),"-f","-d",window ? "-p30" : "-p");
    }

    private static final String ORBIT_SHA="43152de8743d88075aed68b1f0196015a88edfe6ce62b40f9a1dba4f89295c52";
    private static final String SETTINGS_SHA="dffdf42426627e22451725054ab95683fbd69a37c0ad904915c9ec29faf7761a";
    private static final String ORBIT_PATH="drive_c/CharoiteOrbit/Orbit.exe";
    private static boolean orbitProfile(File prefix,String token) throws Exception {
        File f=new File(prefix,"drive_c/CharoiteOrbit/profile.dat");
        return f.isFile() && f.length()==64 && f.getAbsoluteFile().equals(f.getCanonicalFile())
                && java.util.Arrays.equals(java.nio.file.Files.readAllBytes(f.toPath()),
                        token.getBytes(java.nio.charset.StandardCharsets.UTF_16LE));
    }
    private static boolean orbitSettings(File prefix,String token) throws Exception {
        File f=new File(prefix,"user.reg");
        if (!f.isFile() || f.length()>4194304 || !f.getAbsoluteFile().equals(f.getCanonicalFile())) return false;
        String reg=new String(java.nio.file.Files.readAllBytes(f.toPath()),java.nio.charset.StandardCharsets.UTF_8);
        String accent=(token.charAt(0)&1)==1 ? "00734ad8" : "00239cbe";
        return reg.contains("\"Profile\"=\""+token+"\"")
                && reg.toLowerCase(Locale.ROOT).contains("\"accent\"=dword:"+accent);
    }
    private static boolean orbitInstalled(File prefix) throws Exception {
        File app=new File(prefix,ORBIT_PATH);
        return app.isFile() && ORBIT_SHA.equals(digest78(app));
    }
    private static boolean installed80(File prefix) throws Exception {
        File app=new File(prefix,ORBIT_PATH);
        return app.isFile() && SETTINGS_SHA.equals(digest78(app));
    }

    private static final String FIRST81="fa11e1162b1730ec0420649c0f57e8397a33d92f108e9d1cc256d073de4925c3";
    private static final String SECOND81="0a6e282cab079f067e657c7679fbcb3a59d533cfc13554498836071870491148";
    private static final String NEXT81="drive_c/CharoiteOrbit/Orbit.next";
    private static boolean progress81(File prefix,String token) throws Exception {
        File f=new File(prefix,"drive_c/CharoiteOrbit/progress.sav");
        if (!token.matches("[0-9a-f]{32}") || !f.isFile() || f.length()!=40 ||
                !f.getAbsoluteFile().equals(f.getCanonicalFile())) return false;
        byte[] expected=java.nio.ByteBuffer.allocate(40).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                .putInt(0x3142524f).putShort((short)7).putShort((short)42)
                .put(token.getBytes(java.nio.charset.StandardCharsets.US_ASCII)).array();
        return java.util.Arrays.equals(expected,java.nio.file.Files.readAllBytes(f.toPath()));
    }

    private static String readAfterRestart(Context c,boolean orbit) throws Exception {
        return readAfterRestart(c,orbit,null,false);
    }
    private static String readAfterRestart(Context c,boolean orbit,Step80 step,boolean upgrade) throws Exception {
        boolean settings=step!=null;
        if (settings && (!orbit || (step!=Step80.EDIT && step!=Step80.VERIFY))) throw new SecurityException();
        android.content.SharedPreferences s=upgrade ? state81(c) : settings ? state80(c) : orbit ? state79(c) : state78(c);
        if (!PACKAGE.equals(c.getPackageName()) || !"reading".equals(s.getString("phase","")) || (upgrade ? !restarted81(c) : settings ? !restarted80(c) : orbit ? !restarted79(c) : !restarted78(c))
                || c.getPackageManager().getPackageInfo(PACKAGE,0).versionCode!=s.getInt("build",-1))
            return "RESULT: BLOCKED — require a new process on the same build";
        File root=upgrade ? new File(c.getNoBackupFilesDir().getCanonicalFile(),V81_ROOT) : settings ? new File(c.getNoBackupFilesDir().getCanonicalFile(),V80_ROOT) : orbit ? new File(c.getNoBackupFilesDir().getCanonicalFile(),V79_ROOT) : new File(c.getNoBackupFilesDir().getCanonicalFile(),V78_ROOT);
        File prefix=new File(root,"prefix"), drive=new File(prefix,"drive_c");
        File link=new File(prefix,"dosdevices/c:");
        if (!root.isDirectory() || !drive.isDirectory() || !drive.getAbsoluteFile().equals(drive.getCanonicalFile())
                || !"../drive_c".equals(Os.readlink(link.getAbsolutePath())) || !link.getCanonicalFile().equals(drive))
            return "RESULT: BLOCKED — original private drive missing or changed";
        StringBuilder trace=new StringBuilder("New Android process: true · PID ").append(android.os.Process.myPid()).append('\n');
        String token=s.getString("token","");
        if (!token.matches("[0-9a-f]{32}")) return trace+"RESULT: missing checkpoint";
        if (upgrade) {
            if (!progress81(prefix,token)) return trace+"RESULT: progress changed before Wine launch";
            trace.append(step==Step80.EDIT ? "Session 2 · Orbit 1 save matched\n" : "Session 3 · Orbit 2 inherited save matched\n");
        } else if (settings) {
            String updated=updated80(token);
            if (step==Step80.VERIFY) token=updated;
            trace.append(step==Step80.EDIT ? "Session 2 · original teal profile\n" : "Session 3 · changed violet profile\n");
        }
        boolean disk=orbit ? orbitProfile(prefix,token) : v77DiskFile(prefix,token);
        boolean registry=orbit ? orbitSettings(prefix,token) : v77Registry(prefix,token);
        if (!upgrade && (settings ? !installed80(prefix) : orbit && !orbitInstalled(prefix))) return trace+"RESULT: BLOCKED — Orbit.exe missing or changed";
        trace.append("Before Wine launch — file / HKCU: ").append(disk).append(" / ").append(registry).append('\n');
        if (!disk || !registry) return trace+"RESULT: NOT VERIFIED — stopped before launching Wine";
        verifyV6Native(c);
        File nativeDir=new File(c.getApplicationInfo().nativeLibraryDir).getCanonicalFile();
        File loader=child(nativeDir,NATIVE_LOADER), server=child(nativeDir,NATIVE_SERVER);
        File lib=new File(root,"runtime/lib/wine/aarch64-windows"), exe=orbit ? new File(prefix,ORBIT_PATH) : new File(lib,V77_EXE);
        if (!fingerprint78(root).equals(s.getString("runtime","")) || !(upgrade ? (step==Step80.EDIT ? FIRST81 : SECOND81) : settings ? SETTINGS_SHA : orbit ? ORBIT_SHA : V77_HASH).equals(digest78(exe)))
            return trace+"RESULT: BLOCKED — saved runtime changed";
        trace.append(orbit ? "Runtime and installed Orbit.exe matched. Reopening C:\\CharoiteOrbit\\Orbit.exe\n" : "Runtime and reader hashes matched\n");
        return readPersistence(trace,serverBuilder(server,false),nativeDir,loader,server,root,prefix,lib,exe,
                token,s.getInt("writer",-1),true,disk,registry,true,orbit,step,s,upgrade);
    }

    private static final String V77_ROOT="charoite-next-wine29-persistence-v77";
    private static final String V77_EXE="x64-persistence-v77.exe";
    private static final String V77_HASH="351ed9ccb3b3c4a7618751ba06e36b4bea1b2299351be8bcdc41e369b7838607";
    private static final String V77_REPORT="wine29-v77-report";
    private static android.content.SharedPreferences v77State(Context c) {
        return c.getSharedPreferences(V77_REPORT,Context.MODE_PRIVATE);
    }
    public static boolean hasV77(Context c) {
        return v77State(c).contains("report") || new File(c.getNoBackupFilesDir(),V77_ROOT).exists();
    }
    private static void saveV77(Context c,String text) {
        if (!v77State(c).edit().putString("report",text).commit())
            throw new IllegalStateException("Report unavailable");
    }
    public static void showV77(android.app.Activity a) {
        if (a.isFinishing() || a.isDestroyed()) return;
        String report=v77State(a).getString("report","V77 incomplete. Private prefix already exists.");
        new android.app.AlertDialog.Builder(a).setTitle("v77 · Wine persistence")
            .setMessage(report).setPositiveButton("Copy report",(d,i)->{
                android.content.ClipboardManager clipboard=a.getSystemService(android.content.ClipboardManager.class);
                if (clipboard!=null) clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Wine persistence",report));
            }).setNegativeButton("Close",null).show();
    }

    public static void offerV77(android.app.Activity a,android.widget.Button button) {
        if (!PACKAGE.equals(a.getPackageName())) return;
        if (hasV77(a)) { showV77(a); return; }
        new android.app.AlertDialog.Builder(a).setTitle("Run v77 persistence test?")
            .setMessage("Two x64 launches in a new private Wine environment. The first saves a test file and registry value. The second checks them after a private Wine server restart. Stay in Portal until the report opens. No game input required. One attempt.")
            .setNegativeButton("Cancel",null).setPositiveButton("Run once",(d,i)->{
                if (hasV77(a)) { showV77(a); return; }
                Context c=a.getApplicationContext();
                String title="Meteorite Alpha · v77 persistence · API "+Build.VERSION.SDK_INT+"\n";
                try { saveV77(c,title+"Preparing private prefix. If interrupted, this attempt is incomplete."); }
                catch(RuntimeException e) { android.widget.Toast.makeText(a,"Could not reserve test",1).show(); return; }
                button.setEnabled(false);
                button.setText("Testing Wine persistence…");
                new Thread(()->{
                    try {
                        String result=run(c,true,true,null,false,false,false,false,false,Provider.PERSISTENCE);
                        if (!result.startsWith("V77 persistence")) {
                            StringBuilder setup=new StringBuilder("V77 persistence — SETUP INCOMPLETE\n");
                            for (String line:result.split("\n"))
                                if (line.startsWith("RESULT:") || line.contains("BLOCKED") || line.contains("FAIL"))
                                    setup.append(line).append('\n');
                            result=setup.toString();
                        }
                        saveV77(c,title+"Build "+c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionCode+"\n"+result);
                    } catch(Exception e) {
                        v77State(c).edit().putString("report",title+"INCOMPLETE — "+e.getClass().getSimpleName()).apply();
                    }
                    a.runOnUiThread(()->{
                        if (a.isFinishing() || a.isDestroyed()) return;
                        button.setText("View v77 report");
                        button.setEnabled(true);
                        showV77(a);
                    });
                },"Wine29Persistence").start();
            }).show();
    }

    private static boolean v77Matches(int writer,boolean stopped,boolean diskFile,boolean diskRegistry,
                                      int reader,boolean echo,boolean serverLive) {
        return (writer==77 || writer==68) && stopped && diskFile && diskRegistry
                && reader==78 && echo && serverLive;
    }

    private static boolean v77DiskFile(File prefix,String token) throws Exception {
        File f=child(prefix,"drive_c/charoite-v77.txt");
        return f.isFile() && f.length()==64 && f.getAbsoluteFile().equals(f.getCanonicalFile())
                && java.util.Arrays.equals(java.nio.file.Files.readAllBytes(f.toPath()),
                        token.getBytes(java.nio.charset.StandardCharsets.UTF_16LE));
    }

    private static boolean v77Registry(File prefix,String token) throws Exception {
        File f=child(prefix,"user.reg");
        if (!f.isFile() || f.length()>4194304 || !f.getAbsoluteFile().equals(f.getCanonicalFile())) return false;
        String value=new String(java.nio.file.Files.readAllBytes(f.toPath()),java.nio.charset.StandardCharsets.UTF_8);
        return value.contains("\"Launch\"=\""+token+"\"");
    }

    private static String orbitEvents(File log) throws Exception {
        if (!log.isFile() || log.length()>65536 || !log.getAbsoluteFile().equals(log.getCanonicalFile()))
            return "Installer diagnostics unavailable\n";
        StringBuilder result=new StringBuilder();
        String output=new String(java.nio.file.Files.readAllBytes(log.toPath()),java.nio.charset.StandardCharsets.US_ASCII);
        for (String line:output.split("\\r?\\n")) {
            if (!line.matches("ORBIT79 [CMSRNDWP] [0-9]{10}")) continue;
            long number=Long.parseLong(line.substring(10));
            String label;
            switch(line.charAt(8)) {
                case 'C': label="CopyFileW error"; break;
                case 'M': label="Module copy succeeded"; break;
                case 'P': label="Package bytes written"; break;
                case 'S': label="Package open error"; break;
                case 'R': label="Package read error"; break;
                case 'N': label="Invalid package size or header, bytes"; break;
                case 'D': label="Destination create error"; break;
                default: label="Destination write or flush error";
            }
            result.append(label).append(": ").append(number).append('\n');
            if (result.length()>300) break;
        }
        return result.length()==0 ? "No installer event recorded\n" : result.toString();
    }

    private static String checkV77(Context context,File nativeDir,File loader,File server,Process original,ProcessBuilder pb,
                                   File scratch,File prefix,File lib,boolean restart,boolean orbit,boolean settings,boolean upgrade) {
        StringBuilder trace=new StringBuilder(upgrade ? "V81 Orbit upgrade · x64 / FEX\n" : settings ? "V80 Orbit settings · x64 / FEX\n" : orbit ? "V79 Orbit retry · x64 / FEX\n" : restart ? "V78 writer · x64 / FEX\n" : "V77 persistence · x64 / FEX\n");
        try {
            File expected=child(context.getNoBackupFilesDir(),upgrade ? V81_ROOT : settings ? V80_ROOT : orbit ? V79_ROOT : restart ? V78_ROOT : V77_ROOT);
            if (!scratch.equals(expected) || !expected.equals(expected.getCanonicalFile())
                    || !prefix.equals(child(scratch,"prefix")) || !prefix.equals(prefix.getCanonicalFile())
                    || !original.isAlive()) throw new SecurityException();
            stageX64Emulator(context,prefix);
            File exe;
            if (orbit) {
                File installer=child(lib,upgrade ? "orbit-1.exe" : settings ? "x64-orbit-v80.exe" : "x64-orbit-v79.exe");
                byte[] payload=readStandaloneAsset(context,upgrade ? "wine29-v81/orbit-1.exe" : settings ? "wine29-v80/x64-orbit-v80.exe" : "wine29-v79/x64-orbit-v79.exe",65536);
                stageV28SetupModule(payload,installer,upgrade ? FIRST81 : settings ? SETTINGS_SHA : ORBIT_SHA);
                if (settings) stageV28SetupModule(payload,child(prefix,"drive_c/orbit-package.bin"),upgrade ? FIRST81 : SETTINGS_SHA);
                else stageV28SetupModule(payload,child(prefix,"drive_c/orbit-package.bin"),ORBIT_SHA);
                trace.append("Build ").append(context.getPackageManager().getPackageInfo(PACKAGE,0).versionCode)
                     .append(" · Both source hashes matched\n");
                if (new File(prefix,"drive_c/CharoiteOrbit").exists()) return trace+"RESULT: destination already exists";
                int setup=runBoundedPe(nativeDir,loader,server,scratch,prefix,lib,installer,child(scratch,"install.log"),"I");
                trace.append("Self-install exit (79 expected): ").append(setup).append('\n');
                trace.append(orbitEvents(child(scratch,"install.log")));
                if (setup!=79 || !original.isAlive()) return trace+"RESULT: install incomplete";
                if (upgrade) {
                    if (!FIRST81.equals(digest78(new File(prefix,ORBIT_PATH)))) return trace+"RESULT: Orbit 1 hash mismatch";
                    byte[] second=readStandaloneAsset(context,"wine29-v81/orbit-2.exe",65536);
                    stageV28SetupModule(second,child(lib,"orbit-updater.exe"),SECOND81);
                    stageV28SetupModule(second,child(prefix,NEXT81),SECOND81);
                } else if (settings) {
                    if (!installed80(prefix)) return trace+"RESULT: v80 executable missing or hash mismatch";
                } else if (!orbitInstalled(prefix)) return trace+"RESULT: installed executable missing or hash mismatch";
                exe=new File(prefix,ORBIT_PATH);
                trace.append("Installed executable hash matched\n");
            } else {
                exe=child(lib,V77_EXE);
                stageV28SetupModule(readStandaloneAsset(context,"wine29-v77/"+V77_EXE,65536),exe,V77_HASH);
            }
            String token=java.util.UUID.randomUUID().toString().replace("-","");
            if (settings) token="0"+token.substring(1);
            int writer=runBoundedPe(nativeDir,loader,server,scratch,prefix,lib,exe,child(scratch,"writer.log"),"W"+token);
            trace.append("Writer exit (77 expected, 68 flush unavailable): ").append(writer).append('\n');
            if ((writer!=77 && writer!=68) || !original.isAlive()) return trace+"RESULT: writer incomplete";
            if (!restart) saveV77(context,trace+"Waiting for registry and server shutdown");
            for (int i=0;i<35 && !(orbit ? orbitSettings(prefix,token) : v77Registry(prefix,token));i++) Thread.sleep(1000);
            original.destroy();
            boolean stopped=original.waitFor(6,TimeUnit.SECONDS);
            boolean disk=orbit ? orbitProfile(prefix,token) : v77DiskFile(prefix,token);
            boolean reg=orbit ? orbitSettings(prefix,token) : v77Registry(prefix,token);
            trace.append("First server exited / file on disk / HKCU on disk: ")
                    .append(stopped).append(" / ").append(disk).append(" / ").append(reg).append('\n');
            if (!stopped || !disk) return trace+"RESULT: first session incomplete";
            if (restart) {
                if (!reg) return trace+"RESULT: registry not saved";
                int build=context.getPackageManager().getPackageInfo(PACKAGE,0).versionCode;
                int pid=android.os.Process.myPid();
                trace.append("Build ").append(build).append(" · API ").append(Build.VERSION.SDK_INT)
                     .append(" · Writer PID ").append(pid).append('\n');
                if (upgrade) {
                    if (writer!=77 || !progress81(prefix,token)) return trace+"RESULT: progress missing or invalid";
                    trace.append("Orbit 1 save verified · level 7 · score 42\n");
                }
                if (!(upgrade ? state81(context) : settings ? state80(context) : orbit ? state79(context) : state78(context)).edit().putInt("pid",pid).putInt("writer",writer).putInt("build",build)
                        .putLong("started",android.os.Process.getStartElapsedRealtime()).putString("token",token)
                        .putString("runtime",fingerprint78(scratch)).commit())
                    return trace+"RESULT: cannot save checkpoint";
                return trace+(upgrade ? INITIAL81 : settings ? INITIAL80 : orbit ? V79_PENDING : V78_PENDING);
            }
            saveV77(context,trace+"Starting independent reader");
            return readPersistence(trace,pb,nativeDir,loader,server,scratch,prefix,lib,exe,
                    token,writer,stopped,disk,reg,false,false,null,null,false);
        } catch(Exception e) {
            return trace+"RESULT: BLOCKED — "+e.getClass().getSimpleName();
        }
    }

    private static String readPersistence(StringBuilder trace,ProcessBuilder pb,File nativeDir,File loader,File server,
            File scratch,File prefix,File lib,File exe,String token,int writer,boolean stopped,boolean disk,boolean reg,boolean restart,boolean orbit,
            Step80 step,android.content.SharedPreferences checkpoint,boolean upgrade) {
        Process fresh=null;
        try {
            boolean editing=step==Step80.EDIT;
            String serverLog=editing ? "edit-server.log" : "reader-server.log";
            if (editing && (new File(scratch,"edit.log").exists() || new File(scratch,serverLog).exists()))
                return trace+"RESULT: edit already used";
            if (new File(scratch,"reader.log").exists() || new File(scratch,"reader-server.log").exists())
                return trace+"RESULT: reader already used";
            pb.command(server.getAbsolutePath(),"-f","-p20");
            pb.directory(scratch).redirectErrorStream(true).redirectOutput(child(scratch,serverLog));
            cleanEnv(pb,nativeDir,server,scratch,prefix,lib).put("WINEDEBUG","-all,err+all");
            fresh=pb.start();
            boolean listening=false;
            for(int i=0;i<50 && !fresh.waitFor(100,TimeUnit.MILLISECONDS);i++) {
                boolean[] state=socketAndLock(prefix);
                if (state[0] && state[1]) { listening=true; break; }
            }
            if (!listening) return trace+"RESULT: second server unavailable";
            File log=child(scratch,editing ? "edit.log" : "reader.log");
            int reader=editing && !upgrade ? runBoundedPe(nativeDir,loader,server,scratch,prefix,lib,exe,log,"U")
                    : runBoundedPe(nativeDir,loader,server,scratch,prefix,lib,exe,log,"R");
            boolean echo=log.length()<=65536 && java.util.Arrays.asList(new String(
                    java.nio.file.Files.readAllBytes(log.toPath()),java.nio.charset.StandardCharsets.UTF_8)
                    .split("\\r?\\n")).contains(token);
            boolean alive=fresh.isAlive();
            if (upgrade) return finish81(trace,editing,reader,echo,alive,nativeDir,loader,server,
                    scratch,prefix,lib,exe,token,fresh,checkpoint);
            if (editing) {
                trace.append("Edit exit (80 expected) / original profile recovered / server live: ")
                        .append(reader).append(" / ").append(echo).append(" / ").append(alive).append('\n');
                if (reader!=80 || !echo || !alive) return trace+"RESULT: edit incomplete";
                String changed=updated80(token);
                for (int i=0;i<35 && !orbitSettings(prefix,changed);i++) Thread.sleep(1000);
                fresh.destroy();
                boolean exited=fresh.waitFor(6,TimeUnit.SECONDS);
                boolean fileChanged=orbitProfile(prefix,changed);
                boolean regChanged=orbitSettings(prefix,changed);
                trace.append("Server exited / changed profile / violet HKCU: ").append(exited)
                        .append(" / ").append(fileChanged).append(" / ").append(regChanged).append('\n');
                if (!exited || !fileChanged || !regChanged || !installed80(prefix))
                    return trace+"RESULT: edited state incomplete";
                if (!checkpoint.edit().putInt("pid",android.os.Process.myPid())
                        .putLong("started",android.os.Process.getStartElapsedRealtime()).commit())
                    return trace+"RESULT: cannot save edit checkpoint";
                return trace+UPDATED80;
            }
            trace.append(step==Step80.VERIFY ? "Reader exit (78 expected) / changed profile recovered / third server live: "
                    : "Reader exit (78 expected) / original value recovered / second server live: ")
                .append(reader).append(" / ").append(echo).append(" / ").append(alive).append('\n');
            boolean pass=v77Matches(writer,stopped,disk,reg,reader,echo,alive);
            if (V85_ROOT.equals(scratch.getName())) {
                boolean intact=treeMatches(child(prefix,"drive_c"),true,SHA85) && orbitProfile(prefix,token)
                        && orbitSettings(prefix,token) && progress81(prefix,token);
                return trace+(pass && intact && writer==77
                        ? "RESULT: PASS — Orbit inherited its working directory after Portal restart. Relative resources, level 7, score 42, defaults 65 and user volume 35 verified."
                        : "RESULT: NOT VERIFIED — relative readback or integrity failure"+cwdResult85(reader));
            }
            if (V84_ROOT.equals(scratch.getName())) {
                boolean intact=tree84(child(prefix,"drive_c"),true) && orbitProfile(prefix,token)
                        && orbitSettings(prefix,token) && progress81(prefix,token);
                return trace+(pass && intact
                        ? "RESULT: PASS — installed resources, profile, level 7, score 42, default volume 65 and user volume 35 verified after Wine server restart."
                        : "RESULT: NOT VERIFIED — multi-file readback or final integrity check failed.");
            }
            if (V83_ROOT.equals(scratch.getName())) {
                boolean intact=validInstall83(prefix,child(prefix,"drive_c/setup.exe"),exe)
                        && orbitProfile(prefix,token) && orbitSettings(prefix,token) && progress81(prefix,token);
                return trace+(pass && intact
                        ? "RESULT: PASS — direct CopyFileW from C: and installed Orbit readback after Wine server restart verified. Level 7, score 42."
                        : "RESULT: NOT VERIFIED — installed Orbit readback or final integrity check failed.");
            }
            if (step==Step80.VERIFY) return trace+(pass && installed80(prefix)
                    ? "RESULT: PASS — installed Orbit recovered the changed profile and violet accent after two Portal restarts."
                    : "RESULT: NOT VERIFIED — changed settings readback incomplete.");
            if (pass && orbit) return trace+"RESULT: PASS — installed Orbit reopened after Portal restart with the original profile and accent color.";
            if (pass && restart) return trace+"RESULT: PASS — file and HKCU value recovered across a Portal process restart.";
            return trace+(pass ? "RESULT: PASS — file and HKCU value survived a private Wine server restart."
                    : "RESULT: NOT VERIFIED — require disk evidence and independent Windows readback.");
        } catch(Exception e) {
            return trace+"RESULT: BLOCKED — "+e.getClass().getSimpleName();
        } finally {
            if (fresh!=null && fresh.isAlive()) {
                fresh.destroy();
                try { if (!fresh.waitFor(3,TimeUnit.SECONDS)) fresh.destroyForcibly(); }
                catch(InterruptedException e) { fresh.destroyForcibly(); Thread.currentThread().interrupt(); }
            }
        }
    }

    private static String finish81(StringBuilder trace,boolean upgrading,int reader,boolean echo,boolean alive,
            File nativeDir,File loader,File server,File scratch,File prefix,File lib,File exe,String token,
            Process fresh,android.content.SharedPreferences checkpoint) throws Exception {
        int expected=upgrading ? 78 : 82;
        trace.append(upgrading ? "Orbit 1" : "Orbit 2").append(" exit (").append(expected)
                .append(" expected) / profile echo / server live: ").append(reader).append(" / ")
                .append(echo).append(" / ").append(alive).append('\n');
        if (reader!=expected || !echo || !alive || !progress81(prefix,token)
                || !orbitProfile(prefix,token) || !orbitSettings(prefix,token))
            return trace+"RESULT: Windows profile or progress verification incomplete";
        File next=child(prefix,NEXT81);
        if (!upgrading) {
            if (next.exists() || !SECOND81.equals(digest78(exe))) return trace+"RESULT: Orbit 2 identity changed";
            return trace+"RESULT: PASS — Orbit 2 read the original profile, accent, level 7 and score 42 after an in-place upgrade and two Portal restarts.";
        }
        File updater=child(lib,"orbit-updater.exe"), log=child(scratch,"upgrade.log");
        if (log.exists() || !FIRST81.equals(digest78(exe)) || !SECOND81.equals(digest78(next))
                || !SECOND81.equals(digest78(updater))) return trace+"RESULT: version check failed before upgrade";
        int exit=runBoundedPe(nativeDir,loader,server,scratch,prefix,lib,updater,log,"A");
        trace.append("Windows upgrade exit (81 expected): ").append(exit).append('\n');
        if (exit>120 && exit<240) trace.append("MoveFileExW error: ").append(exit-120).append('\n');
        if (exit!=81 || !fresh.isAlive()) return trace+"RESULT: upgrade incomplete";
        fresh.destroy();
        boolean stopped=fresh.waitFor(6,TimeUnit.SECONDS);
        boolean replaced=!next.exists() && SECOND81.equals(digest78(exe));
        boolean profile=orbitProfile(prefix,token), registry=orbitSettings(prefix,token), save=progress81(prefix,token);
        trace.append("Server stopped / Orbit 2 hash / profile / HKCU / progress: ")
                .append(stopped).append(" / ").append(replaced).append(" / ").append(profile)
                .append(" / ").append(registry).append(" / ").append(save).append('\n');
        if (!stopped || !replaced || !profile || !registry || !save) return trace+"RESULT: upgrade evidence incomplete";
        if (!checkpoint.edit().putInt("pid",android.os.Process.myPid())
                .putLong("started",android.os.Process.getStartElapsedRealtime()).commit())
            return trace+"RESULT: cannot save upgrade checkpoint";
        return trace+UPDATED81;
    }

    public static final String ROOT86="charoite-next-wine29-drift-v86-";
    private static final String GAME86="656de838b6d4ed33864523a042d0d9b47d9de8f3945329e804f3e4cca203b48a", SETUP86="831815ce46481004407881df0866f62f4e6cb323e453d418460d65d4d000388f", STARS86="7902699be42c8a8e46fbbb4501726517e86b22c56a189f7625a6da49081b2451";
    private static boolean session86(File scratch) {
        return ROOT89.equals(scratch.getName()) || (ROOT88+7).equals(scratch.getName()) || (ROOT88+8).equals(scratch.getName()) || CONTROLS87.equals(scratch.getName()) || ALIGN87.equals(scratch.getName()) || RETRY87.equals(scratch.getName()) || ROOT87.equals(scratch.getName()) || (ROOT86+"1").equals(scratch.getName()) || (ROOT86+"2").equals(scratch.getName());
    }
    public static String runInstalled86(Context c,WindowLauncher launcher,boolean reopen) {
        return run(c,true,false,java.util.Objects.requireNonNull(launcher),true,true,true,false,false,
                reopen ? Provider.REOPEN86 : Provider.INSTALL86);
    }
    private static File disk86(Context c) throws Exception {
        File disk=child(c.getNoBackupFilesDir(),ROOT86+"game");
        if (!disk.equals(disk.getCanonicalFile())) throw new SecurityException("Invalid game drive");
        return disk;
    }
    private static void map86(Context c,File prefix,boolean reopen) throws Exception {
        File disk=disk86(c);
        if (reopen ? !disk.isDirectory() : !disk.mkdir()) throw new java.io.IOException("Private game drive unavailable");
        File link=child(prefix,"dosdevices/d:");
        Os.symlink(disk.getAbsolutePath(),link.getAbsolutePath());
        if (!link.getCanonicalFile().equals(disk)) throw new SecurityException("Game mapping mismatch");
    }
    private static File installed86(Context c,String name,String digest) throws Exception {
        File file=child(disk86(c),"CrystalDrift/"+name);
        if (!file.isFile() || !file.equals(file.getCanonicalFile()) || file.length()>524288
                || !digest.equals(hex(MessageDigest.getInstance("SHA-256").digest(java.nio.file.Files.readAllBytes(file.toPath())))))
            throw new java.io.IOException("Installed bytes mismatch: "+name);
        return file;
    }
    public static int score86(Context c,int session,int prior,int hits) throws Exception {
        File file=child(disk86(c),"CrystalDrift/"+(session==1 ? "first.sav" : "second.sav"));
        if (!file.equals(file.getCanonicalFile()) || !file.isFile() || file.length()!=16)
            throw new java.io.IOException("Missing or invalid save");
        return parse86(java.nio.file.Files.readAllBytes(file.toPath()),session,prior,hits);
    }
    static int parse86(byte[] bytes,int session,int prior,int hits) throws java.io.IOException {
        java.nio.ByteBuffer data=java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        if (bytes.length!=16 || data.getInt()!=86 || session<1 || session>2 || prior<0 || prior>255
                || (session==1)!=(prior==0) || hits<1 || hits>255 || data.getInt()!=prior
                || data.getInt()!=hits || data.getInt()!=prior+hits) throw new java.io.IOException("Score mismatch");
        return prior+hits;
    }
    private static File game86(Context c,File scratch,File prefix,File nativeDir,File loader,File server,File lib,
                               boolean reopen) throws Exception {
        if (!new File(prefix,"dosdevices/d:").getCanonicalFile().equals(disk86(c)))
            throw new SecurityException("Private game drive changed");
        File drive=child(prefix,"drive_c");
        if (!reopen) {
            File setup=child(drive,"setup.exe");
            stageV28SetupModule(readStandaloneAsset(c,"wine29-v86/setup-v86.exe",65536),setup,SETUP86);
            stageV28SetupModule(readStandaloneAsset(c,"wine29-v86/x64-ddraw-drift-v86.exe",524288),child(drive,"payload.exe"),GAME86);
            resourceInput84(c,drive,"wine29-v86/","stars.dat","stars.dat",new byte[]{'7'});
            int status=runBoundedPe(nativeDir,loader,server,scratch,prefix,lib,setup,child(scratch,"setup86.log"));
            if (status!=86) throw new java.io.IOException("Drift setup exit "+status);
        }
        installed86(c,"stars.dat",STARS86);
        return installed86(c,"Drift.exe",GAME86);
    }

    public static final String ROOT87="charoite-next-wine29-drift-v87";
    private static final String GAME87="0424e8665075edc8c128f776e353a2f215a64c40bba2559558289b85636156d9", SETUP87="bb4c1ec75c3c8b6e0fdfefbaf8430b14179700b94dfabcb15e6d5e8c4dd97001", CONFIG87="35ea02272bddd906c923ebef6e55722c5641b553629656ab67a813b982dc8304";
    public static String runUpgrade87(Context c,WindowLauncher launcher) {
        return run(c,true,false,java.util.Objects.requireNonNull(launcher),true,true,true,false,false,Provider.DRIFT87);
    }
    // A package update may evict historical Android exits. Recheck the original
    // frame checkpoints and both binary saves without starting either old prefix.
    public static int prior87(Context c) throws Exception {
        installed86(c,"Drift.exe",GAME86);
        installed86(c,"stars.dat",STARS86);
        long build=-1;
        int pid=-1,total=0;
        for (int n=1;n<=2;n++) {
            File f=child(c.getFilesDir(),"wine29-installed-v86-"+n+".json");
            if (!f.equals(f.getCanonicalFile()) || !f.isFile() || f.length()>32768)
                throw new java.io.IOException("V86 session report missing");
            JSONObject row=new JSONObject(new String(java.nio.file.Files.readAllBytes(f.toPath()),java.nio.charset.StandardCharsets.UTF_8));
            if (!"fixture".equals(row.getString("phase")) || !row.getBoolean("complete")
                    || row.getBoolean("cancelled") || row.getInt("seconds")!=40 || !row.getBoolean("released")
                    || (n==2 && (row.getLong("build")!=build || row.getInt("portal")==pid)))
                throw new java.io.IOException("Incomplete V86 sessions");
            build=row.getLong("build");
            pid=row.getInt("portal");
            total=score86(c,n,total,row.getInt("hits"));
        }
        return total;
    }
    private static File selected87(Context c) throws Exception {
        File config=installed86(c,"active.dat",CONFIG87);
        String selector=new String(java.nio.file.Files.readAllBytes(config.toPath()),java.nio.charset.StandardCharsets.US_ASCII);
        if (!"Drift87.exe:4".equals(selector)) throw new SecurityException("Invalid upgrade selector");
        return installed86(c,selector.substring(0,selector.indexOf(':')),GAME87);
    }
    private static File upgrade87(Context c,File scratch,File prefix,File nativeDir,File loader,File server,File lib)
            throws Exception {
        if (!scratch.equals(child(c.getNoBackupFilesDir(),ROOT87))
                || !new File(prefix,"dosdevices/d:").getCanonicalFile().equals(disk86(c)))
            throw new SecurityException("V87 drive mismatch");
        int prior=prior87(c);
        for (String name:new String[]{"Drift87.exe","active.dat","upgrade.sav"})
            if (child(disk86(c),"CrystalDrift/"+name).exists())
                throw new java.io.IOException("Upgrade destination occupied");
        File drive=child(prefix,"drive_c"), setup=child(drive,"setup.exe");
        stageV28SetupModule(readStandaloneAsset(c,"wine29-v87/setup-v87.exe",65536),setup,SETUP87);
        stageV28SetupModule(readStandaloneAsset(c,"wine29-v87/x64-ddraw-drift-v87.exe",524288),child(drive,"payload.exe"),GAME87);
        resourceInput84(c,drive,"wine29-v87/","active.dat","active.dat",
                "Drift87.exe:4".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        int status=runBoundedPe(nativeDir,loader,server,scratch,prefix,lib,setup,child(scratch,"upgrade87.log"));
        if (status!=87) throw new java.io.IOException("Drift setup exit "+status);
        if (prior!=prior87(c)) throw new SecurityException("V86 score changed");
        return selected87(c);
    }
    public static int score87(Context c,int prior,int hits) throws Exception {
        selected87(c);
        File f=child(disk86(c),"CrystalDrift/upgrade.sav");
        if (!f.isFile() || !f.equals(f.getCanonicalFile()) || f.length()!=16 || prior!=prior87(c))
            throw new java.io.IOException("Upgrade save or original state invalid");
        return parse87(java.nio.file.Files.readAllBytes(f.toPath()),prior,hits);
    }
    public static final String RETRY87="charoite-next-wine29-drift-v87r";
    private static final String GAME87R="62f509d8d546ba283e70182d6945b7fb2e67db6ea59729462cdd08caa2dc3fbd", SETUP87R="4f5de7c75bab6f924c4165bf9e9c9d261926dc69f8eb4bb11b8ac12d8484ab1c", CONFIG87R="a673b7ec35e3939f63ff44055c6fa4cef91a0f63708270d06d65e0e2ef84cbe7";
    public static String runRetry87(Context c,WindowLauncher launcher) {
        return run(c,true,false,java.util.Objects.requireNonNull(launcher),true,true,true,false,false,Provider.RETRY87);
    }
    public static void requireRetry87(Context c) throws Exception {
        selected87(c);
        for (String name:new String[]{"Retry87.exe","retry.dat","upgrade.sav"})
            if (child(disk86(c),"CrystalDrift/"+name).exists())
                throw new java.io.IOException("Retry or completed save already present");
    }
    public static int retryScore87(Context c,int prior,int hits) throws Exception {
        selectedRetry87(c);
        return score87(c,prior,hits);
    }
    private static File selectedRetry87(Context c) throws Exception {
        File config=installed86(c,"retry.dat",CONFIG87R);
        String selector=new String(java.nio.file.Files.readAllBytes(config.toPath()),java.nio.charset.StandardCharsets.US_ASCII);
        if (!"Retry87.exe:4".equals(selector)) throw new SecurityException("Invalid upgrade selector");
        return installed86(c,selector.substring(0,selector.indexOf(':')),GAME87R);
    }
    public static final String ROOT89="charoite-next-wine29-library-v89";
    private static final String GAME89="133189f27de5ae3d99ad8ab6694aa4f99dc616d7e0ec62706bcf03d13fada985";
    private static final String EXE89="CrystalDrift89.exe";
    public static String runLibrary89(Context c,WindowLauncher launcher) {
        return run(c,true,false,java.util.Objects.requireNonNull(launcher),true,true,true,false,false,Provider.LIBRARY89);
    }
    static int advance89(byte[] bytes,int prior) throws java.io.IOException {
        java.nio.ByteBuffer data=java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        if (bytes.length!=16 || data.getInt()!=89 || data.getInt()!=prior)
            throw new java.io.IOException("Library save sequence mismatch");
        int hits=data.getInt();
        if (hits<1 || hits>255 || data.getInt()!=prior+hits)
            throw new java.io.IOException("Library score mismatch");
        return prior+hits;
    }
    // Return the number of Library saves and cumulative score, never a caller-supplied path.
    public static int[] libraryState89(Context c) throws Exception {
        if (!PACKAGE.equals(c.getPackageName())) throw new SecurityException();
        int initial=imported88(c);
        int first=score88(c,false,initial,checkpointHits88(c,"wine29-resume-v88-7.json"));
        int total=score88(c,true,first,checkpointHits88(c,"wine29-resume-v88-8.json"));
        File folder=child(disk86(c),"CrystalDrift");
        String[] entries=folder.list((d,name)->name.matches("lib[0-9]{6}\\.sav"));
        if (entries==null) throw new java.io.IOException("Library saves unavailable");
        java.util.Arrays.sort(entries);
        int index=0;
        for (String name:entries) {
            if (!name.equals(String.format(Locale.ROOT,"lib%06d.sav",++index))) throw new java.io.IOException("Library save missing");
            File f=child(folder,name);
            if (!f.isFile() || !f.equals(f.getCanonicalFile()) || f.length()!=16)
                throw new java.io.IOException("Invalid Library save");
            total=advance89(java.nio.file.Files.readAllBytes(f.toPath()),total);
        }
        if (index!=0 || child(folder,EXE89).exists()) installed86(c,EXE89,GAME89);
        return new int[]{index,total};
    }
    public static void addLibrary89(Context c) throws Exception {
        libraryState89(c);
        File exe=child(disk86(c),"CrystalDrift/"+EXE89);
        if (!exe.exists()) stageV28SetupModule(readStandaloneAsset(c,"wine29-v89/x64-ddraw-drift-v89.exe",524288),exe,GAME89);
        installed86(c,EXE89,GAME89);
    }
    private static File launchFile89(Context c,File root,File prefix) throws Exception {
        if (!root.equals(child(c.getNoBackupFilesDir(),ROOT89)) || !root.equals(root.getCanonicalFile())
                || !prefix.equals(child(root,"prefix")) || !prefix.equals(prefix.getCanonicalFile())
                || !new File(prefix,"dosdevices/d:").getCanonicalFile().equals(disk86(c))
                || !new File(prefix,"dosdevices/c:").getCanonicalFile().equals(child(prefix,"drive_c")))
            throw new SecurityException("Library drive changed");
        libraryState89(c);
        return installed86(c,EXE89,GAME89);
    }
    private static String identity89(File root) throws Exception {
        StringBuilder value=new StringBuilder(fingerprint78(root));
        for (String abi:new String[]{"aarch64-unix","aarch64-windows"}) {
            File dir=child(root,"display-host/lib/wine/"+abi);
            File[] modules=dir.listFiles();
            if (!dir.equals(dir.getCanonicalFile()) || modules==null || modules.length==0 || modules.length>256)
                throw new SecurityException("Library display modules unavailable");
            java.util.Arrays.sort(modules);
            for (File m:modules) value.append(abi).append('/').append(m.getName()).append(':').append(digest78(m));
        }
        return hex(MessageDigest.getInstance("SHA-256").digest(value.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }
    private static File audioGame89(Context c) throws Exception {
        String name="CrystalDrift91.exe";
        String hash="cb43305978eeaee58a7f5caaea51a9edb769dae3195c90d6b24609e4d1c8ce46";
        File game=child(disk86(c),"CrystalDrift/"+name);
        if (!game.exists()) stageV28SetupModule(readStandaloneAsset(c,"wine29-v89/retry.exe",524288),game,hash);
        return installed86(c,name,hash);
    }
    private static File firstLibrary89(Context c,File root,File prefix) throws Exception {
        launchFile89(c,root,prefix);
        File exe=audioGame89(c);
        java.nio.file.Files.write(child(root,"runtime89.sha256").toPath(),
                identity89(root).getBytes(java.nio.charset.StandardCharsets.US_ASCII),java.nio.file.StandardOpenOption.CREATE_NEW);
        return exe;
    }
    private static String reopenLibrary89(Context c,File root,WindowLauncher launcher) throws Exception {
        File prefix=child(root,"prefix");
        launchFile89(c,root,prefix);
        if (!exact84(child(root,"runtime89.sha256"),identity89(root).getBytes(java.nio.charset.StandardCharsets.US_ASCII)))
            return "Library runtime verification failed. Game saves retained.";
        File exe=audioGame89(c);
        File nativeDir=new File(c.getApplicationInfo().nativeLibraryDir).getCanonicalFile();
        File loader=child(nativeDir,NATIVE_LOADER),server=child(nativeDir,NATIVE_SERVER);
        File lib=child(root,"runtime/lib/wine/aarch64-windows"),host=child(root,"display-host/lib/wine");
        if (!loader.isFile() || !server.isFile() || !host.equals(host.getCanonicalFile())) throw new SecurityException();
        File log=child(root,"directdraw-v69-native.log");
        // Rotate only this entry's transient evidence, never its saves or another prefix.
        for (File f:new File[]{log,child(prefix,"drive_c/surface.ready"),child(prefix,"drive_c/primary.bin"),child(prefix,"drive_c/present.bin"),child(prefix,"drive_c/exit91.req")}) {
            if (!f.exists()) continue;
            if (!f.isFile() || !f.equals(f.getCanonicalFile())) throw new SecurityException();
            java.nio.file.Files.move(f.toPath(),child(root,"previous-"+f.getName()).toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        Map<String,String> env=privateEnvironment(nativeDir,server,root,prefix,lib);
        env.put("WINEDLLPATH",host.getCanonicalPath()+":"+env.get("WINEDLLPATH"));
        env.put("WINE_D3D_CONFIG","renderer=no3d");
        env.put("WINEDLLOVERRIDES","ddraw,wined3d,opengl32=b");
        env.put("CHAROITE_WINE29_ISOLATED_JNI_EXIT","1");
        env.put("WINEDEBUG","-all,err+all,warn+mmdevapi,warn+winmm,warn+directaudio");
        env.put("WINEDEBUGLOG",log.getCanonicalPath());
        String[] environment=new String[2*env.size()];
        int slot=0;
        for (Map.Entry<String,String> entry:env.entrySet()) {
            environment[slot++]=entry.getKey();
            environment[slot++]=entry.getValue();
        }
        // A previous foreground server may still be in its short idle period.
        long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(12);
        while (System.nanoTime()<until) {
            ProcessBuilder pb=serverBuilder(server,true);
            pb.command().set(3,"-p5");
            pb.directory(root).redirectErrorStream(true).redirectOutput(child(root,"library-server.log"));
            cleanEnv(pb,nativeDir,server,root,prefix,lib);
            Process live=pb.start();
            try {
                while (!live.waitFor(120,TimeUnit.MILLISECONDS) && System.nanoTime()<until) {
                    boolean[] ready=socketAndLock(prefix);
                    if (ready[0] && ready[1] && live.isAlive()) {
                        registerWave89(nativeDir,loader,server,root,prefix,lib,true);
                        if (!live.isAlive()) return "Library server exited during audio registration";
                        launcher.launch(host,new String[]{loader.getCanonicalPath(),exe.getCanonicalPath()},environment);
                        return "Library game returned without isolated exit";
                    }
                }
            } finally { if (live.isAlive()) live.destroyForcibly(); }
            Thread.sleep(400);
        }
        return "Private game server unavailable. Wait a moment and select Play again.";
    }

    public static final String ROOT88="charoite-next-wine29-resume-v88-";
    private static final String GAME88="bd64261910cd2e4574acd8f99f49c4cd8941dcd99a61b3482b88608dfa331473";
    public static String runResume88(Context c,WindowLauncher launcher,boolean again) {
        return run(c,true,false,java.util.Objects.requireNonNull(launcher),true,true,true,false,false,
                again ? Provider.RETURN88 : Provider.RESUME88);
    }
    private static int checkpointHits88(Context c,String name) throws Exception {
        File f=child(c.getFilesDir(),name);
        if (!f.equals(f.getCanonicalFile()) || !f.isFile() || f.length()>32768)
            throw new java.io.IOException("Missing previous gameplay report");
        JSONObject r=new JSONObject(new String(java.nio.file.Files.readAllBytes(f.toPath()),java.nio.charset.StandardCharsets.UTF_8));
        if (!"fixture".equals(r.getString("phase")) || r.getBoolean("cancelled") || !r.getBoolean("complete")
                || !r.getBoolean("pad87") || !r.getBoolean("released") || r.getInt("seconds")!=40)
            throw new java.io.IOException("Previous gameplay incomplete");
        return r.getInt("hits");
    }
    public static int imported88(Context c) throws Exception {
        return alignScore87(c,prior87(c),checkpointHits88(c,"wine29-controls-v87.json"));
    }
    static int parse88(byte[] bytes,int prior,int hits) throws java.io.IOException {
        java.nio.ByteBuffer data=java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        if (bytes.length!=16 || data.getInt()!=88 || prior<3 || prior>1020 || hits<1 || hits>255
                || data.getInt()!=prior || data.getInt()!=hits || data.getInt()!=prior+hits)
            throw new java.io.IOException("V88 score mismatch");
        return prior+hits;
    }
    public static int score88(Context c,boolean again,int prior,int hits) throws Exception {
        installed86(c,"Resume88.exe",GAME88);
        int expected=imported88(c);
        if (again) expected=score88(c,false,expected,checkpointHits88(c,"wine29-resume-v88-7.json"));
        File f=child(disk86(c),again ? "CrystalDrift/return.sav" : "CrystalDrift/resume.sav");
        if (prior!=expected || !f.isFile() || !f.equals(f.getCanonicalFile()) || f.length()!=16)
            throw new java.io.IOException("Invalid V88 save chain");
        return parse88(java.nio.file.Files.readAllBytes(f.toPath()),prior,hits);
    }
    private static void preflight88(Context c,boolean again) throws Exception {
        int prior=imported88(c);
        if (again) score88(c,false,prior,checkpointHits88(c,"wine29-resume-v88-7.json"));
        else if (child(disk86(c),"CrystalDrift/Resume88.exe").exists() || child(disk86(c),"CrystalDrift/resume.sav").exists())
            throw new java.io.IOException("V88 first session already used");
        if (child(disk86(c),"CrystalDrift/return.sav").exists()) throw new java.io.IOException("V88 return save exists");
    }
    private static File resumeGame88(Context c,File scratch,File prefix,boolean again) throws Exception {
        if (!scratch.equals(child(c.getNoBackupFilesDir(),ROOT88+(again ? 8 : 7)))
                || !new File(prefix,"dosdevices/d:").getCanonicalFile().equals(disk86(c)))
            throw new SecurityException("V88 drive mismatch");
        preflight88(c,again);
        if (!again) stageV28SetupModule(readStandaloneAsset(c,"wine29-v88/x64-ddraw-drift-v88.exe",524288),
                child(disk86(c),"CrystalDrift/Resume88.exe"),GAME88);
        return installed86(c,"Resume88.exe",GAME88);
    }

    public static final String CONTROLS87="charoite-next-wine29-drift-v87-controls";
    public static String runControls87(Context c,WindowLauncher launcher) {
        return run(c,true,false,java.util.Objects.requireNonNull(launcher),true,true,true,false,false,Provider.CONTROLS87);
    }
    // Android decoder correction only. Run the exact installed alignment binary.
    public static File controlsGame87(Context c) throws Exception {
        selected87(c);
        selectedRetry87(c);
        if (child(disk86(c),"CrystalDrift/upgrade.sav").exists())
            throw new java.io.IOException("Completed upgrade save already present");
        return selectedAlign87(c);
    }
    private static File reopenControls87(Context c,File scratch,File prefix) throws Exception {
        if (!scratch.equals(child(c.getNoBackupFilesDir(),CONTROLS87))
                || !new File(prefix,"dosdevices/d:").getCanonicalFile().equals(disk86(c)))
            throw new SecurityException("V87 controls drive mismatch");
        prior87(c);
        return controlsGame87(c);
    }
    public static final String ALIGN87="charoite-next-wine29-drift-v87s";
    private static final String GAME87S="71a01aabb7added45fd878f2110a29467c6c754b0f8c466f962527d6702b2b3f", SETUP87S="c68dfa51120ec1cf0c042549294ff40f3c5f83f2623b511aba5d2df11168c154", CONFIG87S="aec0f73fac20207b49d1b8f385246f7fd3805d1215e0f7e79744aab9df16dbbf";
    public static String runAlign87(Context c,WindowLauncher launcher) {
        return run(c,true,false,java.util.Objects.requireNonNull(launcher),true,true,true,false,false,Provider.ALIGN87);
    }
    public static void requireAlign87(Context c) throws Exception {
        selected87(c);
        selectedRetry87(c);
        for (String name:new String[]{"Align87.exe","align.dat","upgrade.sav"})
            if (child(disk86(c),"CrystalDrift/"+name).exists())
                throw new java.io.IOException("Retry or completed save already present");
    }
    public static int alignScore87(Context c,int prior,int hits) throws Exception {
        selectedAlign87(c);
        return retryScore87(c,prior,hits);
    }
    private static File selectedAlign87(Context c) throws Exception {
        File config=installed86(c,"align.dat",CONFIG87S);
        String selector=new String(java.nio.file.Files.readAllBytes(config.toPath()),java.nio.charset.StandardCharsets.US_ASCII);
        if (!"Align87.exe:4".equals(selector)) throw new SecurityException("Invalid upgrade selector");
        return installed86(c,selector.substring(0,selector.indexOf(':')),GAME87S);
    }
    private static File patch87(Context c,File scratch,File prefix,File nativeDir,File loader,File server,File lib,
                                boolean align) throws Exception {
        if (!scratch.equals(child(c.getNoBackupFilesDir(),align ? ALIGN87 : RETRY87))
                || !new File(prefix,"dosdevices/d:").getCanonicalFile().equals(disk86(c)))
            throw new SecurityException("V87 patch drive mismatch");
        int prior=prior87(c);
        if (align) requireAlign87(c); else requireRetry87(c);
        String version=align ? "v87s" : "v87r";
        String assets="wine29-"+version+"/";
        String config=align ? "align.dat" : "retry.dat";
        String target=align ? "Align87.exe:4" : "Retry87.exe:4";
        File drive=child(prefix,"drive_c"), setup=child(drive,"setup.exe");
        stageV28SetupModule(readStandaloneAsset(c,assets+"setup-"+version+".exe",65536),setup,align ? SETUP87S : SETUP87R);
        stageV28SetupModule(readStandaloneAsset(c,assets+"x64-ddraw-drift-"+version+".exe",524288),
                child(drive,"payload.exe"),align ? GAME87S : GAME87R);
        resourceInput84(c,drive,assets,config,config,target.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        int status=runBoundedPe(nativeDir,loader,server,scratch,prefix,lib,setup,child(scratch,"patch87.log"));
        if (status!=(align ? 89 : 88)) throw new java.io.IOException("Drift setup exit "+status);
        if (prior!=prior87(c)) throw new SecurityException("V86 score changed");
        return align ? selectedAlign87(c) : selectedRetry87(c);
    }
    static int parse87(byte[] bytes,int prior,int hits) throws java.io.IOException {
        java.nio.ByteBuffer data=java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        if (bytes.length!=16 || data.getInt()!=87 || prior<2 || prior>510 || hits<1 || hits>255
                || data.getInt()!=prior || data.getInt()!=hits || data.getInt()!=prior+hits)
            throw new java.io.IOException("Upgrade score mismatch");
        return prior+hits;
    }

    private enum Provider { SQLITE92, LIBRARY89, RESUME88, RETURN88, CONTROLS87, ALIGN87, RETRY87, DRIFT87, INSTALL86, REOPEN86, RELATIVE85, MULTI84, DIRECT83, COPY82, UPGRADE, SETTINGS, ORBIT, RESTART, PERSISTENCE, ORIGINAL, PATCHED, TOUCH, DRAG, KEYS, SWITCH, DRIFT, ENDURANCE, AUDIO, WAVE, STREAM, RECOVERY }

    public static String runDirectDrawV76(Context context, WindowLauncher launcher) {
        return run(context, true, false, java.util.Objects.requireNonNull(launcher), true, true, true, false, false, Provider.RECOVERY);
    }

    public static String runDirectDrawV69(Context context, WindowLauncher launcher) {
        return run(context, true, false, java.util.Objects.requireNonNull(launcher), true, true, true, false, false, Provider.STREAM);
    }

    public static String runDirectDrawV67(Context context, WindowLauncher launcher) {
        return run(context, true, false, java.util.Objects.requireNonNull(launcher), true, true, true, false, false, Provider.AUDIO);
    }

    public static String runDirectDrawV66(Context context, WindowLauncher launcher) {
        return run(context, true, false, java.util.Objects.requireNonNull(launcher), true, true, true, false, false, Provider.ENDURANCE);
    }

    public static String runDirectDrawV65(Context context, WindowLauncher launcher) {
        return run(context, true, false, java.util.Objects.requireNonNull(launcher), true, true, true, false, false, Provider.DRIFT);
    }

    public static String runDirectDrawV64(Context context, WindowLauncher launcher) {
        return run(context, true, false, java.util.Objects.requireNonNull(launcher), true, true, true, false, false, Provider.SWITCH);
    }

    public static String runDirectDrawV63(Context context, WindowLauncher launcher) {
        return run(context, true, false, java.util.Objects.requireNonNull(launcher), true, true, true, false, false, Provider.KEYS);
    }

    public static String runDirectDrawV62(Context context, WindowLauncher launcher) {
        return run(context, true, false, java.util.Objects.requireNonNull(launcher), true, true, true, false, false, Provider.DRAG);
    }

    public static String runDirectDrawV58(Context context, WindowLauncher launcher) {
        return run(context, true, false, java.util.Objects.requireNonNull(launcher), true, true, true, false, false, Provider.TOUCH);
    }

    public static String runDirectDrawV56(Context context, WindowLauncher launcher) {
        // The patched primary sprite path selects indexed motion.
        return run(context, true, false, java.util.Objects.requireNonNull(launcher), true, true, true, false, false, Provider.PATCHED);
    }

    public static String runDirectDrawV55(Context context, WindowLauncher launcher) {
        // Primary presentation with the patched provider, separate from the offscreen conversion test.
        return run(context, true, false, java.util.Objects.requireNonNull(launcher), true, true, false, false, false, Provider.PATCHED);
    }

    public static String runDirectDrawV54(Context context, WindowLauncher launcher) {
        return run(context, true, false, java.util.Objects.requireNonNull(launcher), true, false, false, false, true, Provider.PATCHED);
    }

    private static String run(Context context, boolean verifyRunning, boolean testX64,
                              WindowLauncher launcher, boolean directDraw, boolean primary, boolean sprite, boolean palette) {
        return run(context, verifyRunning, testX64, launcher, directDraw, primary, sprite, palette, false, Provider.ORIGINAL);
    }

    private static String run(Context context, boolean verifyRunning, boolean testX64,
                              WindowLauncher launcher, boolean directDraw, boolean primary, boolean sprite, boolean palette, boolean conversion, Provider provider) {
        final boolean recovery = provider == Provider.RECOVERY;
        final boolean library89=provider==Provider.LIBRARY89;
        final boolean again88=provider==Provider.RETURN88;
        final boolean resume88=again88 || provider==Provider.RESUME88;
        final boolean controlsGame=provider==Provider.CONTROLS87;
        final boolean alignGame=controlsGame || provider==Provider.ALIGN87;
        final boolean retryGame=alignGame || provider==Provider.RETRY87;
        final boolean driftUpgrade=retryGame || provider==Provider.DRIFT87;
        final boolean installedGame=library89 || resume88 || driftUpgrade || provider==Provider.INSTALL86 || provider==Provider.REOPEN86;
        final boolean reopenGame=library89 || resume88 || driftUpgrade || provider==Provider.REOPEN86;
        final boolean stream = installedGame || recovery || provider == Provider.STREAM;
        final boolean audio = provider == Provider.AUDIO || stream;
        final boolean endurance = provider == Provider.ENDURANCE;
        final boolean drift = provider == Provider.DRIFT;
        final boolean switching = provider == Provider.SWITCH;
        final boolean keys = provider == Provider.KEYS;
        final boolean drag = provider == Provider.DRAG;
        final boolean touch = provider == Provider.TOUCH;
        final boolean wave = provider == Provider.WAVE;
        final boolean upgrade=provider==Provider.UPGRADE;
        final boolean settings=provider==Provider.SETTINGS || upgrade;
        final boolean orbit=provider==Provider.ORBIT || settings;
        final boolean restart=provider==Provider.RESTART || orbit;
        final boolean sqlite92=provider==Provider.SQLITE92;
        final boolean copy82=provider==Provider.COPY82;
        final boolean direct83=provider==Provider.DIRECT83;
        final boolean relative85=provider==Provider.RELATIVE85;
        final boolean multi84=provider==Provider.MULTI84 || relative85;
        final boolean persistence=provider==Provider.PERSISTENCE || restart || sqlite92 || copy82 || direct83 || multi84;
        if (persistence && (!verifyRunning || !testX64 || directDraw || launcher!=null))
            throw new IllegalArgumentException("Persistence requires independent x64 clients");
        final boolean patched = provider != Provider.ORIGINAL && !wave && !persistence;
        if ((audio || endurance || drift || switching || keys || drag || touch) && (!primary || !sprite || conversion || palette))
            throw new IllegalArgumentException("Pointer fixture requires isolated primary mode");
        final boolean presentation = patched && primary;
        final boolean motion = presentation && sprite;
        if (patched && !conversion && (!presentation || palette))
            throw new IllegalArgumentException("Patched provider requires conversion or primary presentation");
        if (conversion && (!directDraw || primary || sprite || palette)) throw new IllegalArgumentException("V53 requires offscreen DirectDraw");
        if (palette && (!directDraw || primary || sprite)) throw new IllegalArgumentException("V52 requires offscreen DirectDraw");
        if (sprite && !primary) throw new IllegalArgumentException("V51 requires DirectDraw primary");
        if (primary && !directDraw) throw new IllegalArgumentException("V50 requires DirectDraw");
        boolean prepareWindow = launcher != null;
        if (directDraw && (!verifyRunning || testX64 || !prepareWindow))
            throw new IllegalArgumentException("V49 requires isolated display launcher");
        StringBuilder out = new StringBuilder("Handoff: https://github.com/rgarn023/CharoitePortal/blob/main/docs/CURRENT_HANDOFF.md\n");
        if (testX64) out.append("Wine29 x64 smoke — separate private prefix\n");
        if (verifyRunning) {
            out.append("CHAROITE NEXT — FRESH WINE29 V35 BASELINE SETUP AND SCM\n");
        } else {
            out.append("CHAROITE NEXT — ISOLATED WINE29 V28 SOURCE-PINNED PREFIX SETUP AND RPCSS SCM QUERY\n");
            out.append("EXPLICIT ONE-SHOT OPT-IN; NEW private v28 prefix ONLY; Wineboot -i MAY install source-pinned Wine INF internally; ONE independent sc.exe query RpcSs permitted; NO other SCM commands/games\n");
            out.append("Source-verified v9 sc.exe, v8 userenv.dll, v7 services.exe and original native/sealed modules, NEW v28 scratch ONLY\n");
            out.append("Wine28, prior Wine29 v1-v27 scratch, stable Portal, games/saves/user prefixes/rootfs: NOT ACCESSED\n");
        }
        final int reportHeaderEnd = out.length();
        if (!PACKAGE.equals(context.getPackageName()) || Build.VERSION.SDK_INT < 26)
            return shortReport(out.append("RESULT: BLOCKED — unsupported package/device\n"), verifyRunning);
        if (directDraw) {
            try {
                if (patched) {
                    readDirectDrawV54(context);
                    for (int i = 1; i < 4; i++) readDirectDrawV49(context, i);
                    if (recovery) readV76Fixture(context);
                    else if (library89) { libraryState89(context); installed86(context,EXE89,GAME89); }
                    else if (resume88) preflight88(context,again88);
                    else if (driftUpgrade) { prior87(context); if (controlsGame) controlsGame87(context); else if (alignGame) requireAlign87(context); else if (retryGame) requireRetry87(context); }
                    else if (installedGame) {
                        if (reopenGame) {
                            installed86(context,"Drift.exe",GAME86);
                            installed86(context,"stars.dat",STARS86);
                        } else {
                            String[][] sources={{"setup-v86.exe",SETUP86},{"x64-ddraw-drift-v86.exe",GAME86},{"stars.dat",STARS86}};
                            for (String[] item:sources) {
                                byte[] data=readStandaloneAsset(context,"wine29-v86/"+item[0],524288);
                                if (!item[1].equals(hex(MessageDigest.getInstance("SHA-256").digest(data))))
                                    throw new SecurityException("V86 package mismatch");
                            }
                        }
                    }
                    else if (stream) readV69Fixture(context);
                    else if (audio) readDirectDrawV67(context);
                    else if (endurance) readDirectDrawV66(context);
                    else if (drift) readDirectDrawV65(context);
                    else if (switching) readDirectDrawV64(context);
                    else if (keys) readDirectDrawV63(context);
                    else if (drag) readDirectDrawV59(context);
                    else if (touch) readDirectDrawV58(context);
                    else if (motion) readDirectDrawV56(context);
                    else if (presentation) readDirectDrawV55(context);
                    else readDirectDrawV53(context);
                    out.append(library89 ? "Library game and saves verified\n" : resume88 ? "V88 save chain verified\n" : driftUpgrade ? "V87 installed game and both V86 saves verified\n" : installedGame ? "V86 installed Drift preflight: PASS\n" : recovery ? "V76 double recovery preflight: PASS\n" : stream ? "V69 stream preflight: PASS\n" : audio ? "V67 Drift preflight: PASS\n" : endurance ? "V66 Drift preflight: PASS\n" : drift ? "V65 Drift preflight: PASS\n" : switching ? "V64 keys preflight: PASS\n" : keys ? "V63 keys preflight: PASS\n" : drag ? "V62 drag preflight: PASS\n" : touch ? "V58 touch preflight: PASS\n" : motion ? "V56 indexed motion preflight: PASS\n" : presentation ? "V55 palette presentation preflight: PASS\n" :
                            "V54 patched DirectDraw, three original companions and v53 oracle: PASS\n");
                } else if (conversion) {
                    for (int i = 0; i < 4; i++) readDirectDrawV49(context, i);
                    readDirectDrawV53(context);
                    out.append("V53 DirectDraw four pinned providers and new conversion fixture: PASS\n");
                } else if (palette) {
                    for (int i = 0; i < 4; i++) readDirectDrawV49(context, i);
                    readDirectDrawV52(context);
                    out.append("V52 DirectDraw four pinned providers and new indexed fixture: PASS\n");
                } else if (primary) {
                    for (int i = 0; i < 4; i++) readDirectDrawV49(context, i);
                    if (sprite) {
                        readDirectDrawV51(context);
                        out.append("V51 DirectDraw four pinned providers and new fixture: PASS\n");
                    } else {
                        readDirectDrawV50(context);
                        out.append("V50 DirectDraw four pinned providers and new fixture: PASS\n");
                    }
                } else {
                    for (int i = 0; i < V49_NAMES.length; i++) readDirectDrawV49(context, i);
                    out.append("V49 DirectDraw five pinned APK assets: PASS\n");
                }
            } catch (Exception e) {
                return shortReport(out.append(audio ? "RESULT: BLOCKED — V67 assets failed preflight\n" : endurance ? "RESULT: BLOCKED — V66 assets failed preflight\n" : drift ? "RESULT: BLOCKED — V65 assets failed preflight\n" : switching ? "RESULT: BLOCKED — V64 assets failed preflight\n" : keys ? "RESULT: BLOCKED — V63 assets failed preflight\n" : drag ? "RESULT: BLOCKED — V62 assets failed preflight\n" : touch ? "RESULT: BLOCKED — V58 assets failed preflight\n" : motion ? "RESULT: BLOCKED — V56 assets failed preflight\n" : presentation ? "RESULT: BLOCKED — V55 assets failed preflight\n" : patched ? "RESULT: BLOCKED — V54 assets failed preflight\n" : conversion ? "RESULT: BLOCKED — V53 assets failed preflight\n" : palette ? "RESULT: BLOCKED — V52 assets failed preflight\n" : sprite ? "RESULT: BLOCKED — V51 assets failed preflight\n" : primary ? "RESULT: BLOCKED — V50 assets failed preflight\n" : "RESULT: BLOCKED — V49 assets failed preflight\n"), true);
            }
        }
        if (verifyRunning) {
            String stage = CharoiteWine29Sealed012Stage.run(context);
            if (!stage.contains("RESULT: PASS — Wine29 0.12 data staged; NOT RUNNABLE")
                    && !stage.contains("RESULT: PASS — existing Wine29 .0.12 data; NOT RUNNABLE")) {
                String detail = stage.replace(context.getNoBackupFilesDir().getAbsolutePath(),
                                              "[private data]");
                return shortReport(out.append("RESULT: BLOCKED — sealed Wine29 data preparation failed\n")
                    .append(detail), true);
            }
        }
        String preflight = CharoiteWine29Sealed012PePreflight.run(context);
        if (!preflight.contains("RESULT: PASS — isolated Wine29 0.12 34-DLL direct/delay PE preflight; NOT RUNNABLE"))
            return shortReport(out.append("RESULT: BLOCKED — sealed Wine29 34-DLL PE import preflight failed; NO new scratch\n")
                .append(preflight), verifyRunning);
        out.append("Wine29 34-DLL header/ordinary/delay import preflight: PASS\n");
        String gate = CharoiteWine29Sealed012Stage.verifyOnly(context);
        if (!gate.contains("RESULT: PASS — isolated Wine29 0.12 data-only stage; NOT RUNNABLE"))
            return shortReport(out.append("RESULT: BLOCKED — matched Wine29 111-file source/PE/NLS/native SHA-256 gate failed\n")
                .append(gate), verifyRunning);
        out.append("Wine29 staged 111 PE/NLS and APK-native three ELF hashes: PASS\n");

        byte[] servicesImage;
        byte[] userenvImage;
        byte[] scImage;
        byte[][] setupImages;
        byte[] standaloneImage = null;
        String standaloneHash = null;
        try {
            verifyV6Native(context);
            servicesImage=verifyV7Services(context);
            userenvImage=verifyV8Userenv(context);
            scImage=verifyV17Sc(context);
            setupImages=verifyV28Setup(context);
            if (verifyRunning) {
                standaloneImage = readStandaloneAsset(context, "wine29-v31/standalone.exe", 65536);
                standaloneHash = new String(readStandaloneAsset(context, "wine29-v31/standalone.sha256", 65),
                                            java.nio.charset.StandardCharsets.US_ASCII).trim();
                if (!standaloneHash.matches("[0-9a-f]{64}") || !standaloneHash.equals(
                        hex(MessageDigest.getInstance("SHA-256").digest(standaloneImage))))
                    throw new SecurityException("Standalone PE hash mismatch");
            }
            out.append("V28 pinned source-built rundll32.exe/rpcss.exe/wine.inf SHA-256/PE/INF preflight: PASS\n");
            out.append("V28 ARM64 sc.exe source SHA-256/import/PE gate: PASS\n");
            out.append("V8 source-built ARM64X userenv.dll APK SHA-256/PE header: PASS\n");
            out.append("V8 source-built ARM64 services.exe APK SHA-256/PE header: PASS\n");
            out.append("V8 APK-native loader/NTDLL/wineserver hashes: PASS\n");
            out.append("V8 child-loader selector: APK nativeLibraryDir; v6 NTDLL-only loader\n");
            out.append("V8 PE/NLS paths: source-isolated, matched v6 selectors\n");
        } catch (Exception e) {
            return shortReport(out.append("RESULT: BLOCKED — V28 source preflight: ")
                      .append(e.getClass().getSimpleName()).append('\n'), verifyRunning);
        }

        Process serverProc = null, peProc = null, setupProc = null, controlProc = null;
        File serverLog = null, peLog = null, setupLog = null, controlLog = null;
        File scratch = null;
        try {
            File privateBase = context.getNoBackupFilesDir().getCanonicalFile();
            File staged = child(privateBase, STAGE_ROOT);
            if (!staged.isDirectory()) throw new SecurityException("Wine29 stage absent");
            String scratchName = prepareWindow ? "charoite-next-wine29-x64-window-v48"
                : testX64 ? "charoite-next-wine29-x64-smoke-v2"
                : verifyRunning ? "charoite-next-wine29-entry-v35" : SCRATCH;
            if (directDraw) scratchName = V49_SCRATCH;
            if (primary) scratchName = V50_SCRATCH;
            if (sprite) scratchName = V51_SCRATCH;
            if (palette) scratchName = V52_SCRATCH;
            if (audio) scratchName = V67_SCRATCH;
            else if (endurance) scratchName = V66_SCRATCH;
            else if (drift) scratchName = V65_SCRATCH;
            else if (switching) scratchName = V64_SCRATCH;
            else if (keys) scratchName = V63_SCRATCH;
            else if (drag) scratchName = V62_SCRATCH;
            else if (touch) scratchName = V58_SCRATCH;
            else if (motion) scratchName = V56_SCRATCH;
            else if (presentation) scratchName = V55_SCRATCH;
            else if (patched) scratchName = V54_SCRATCH;
            else if (conversion) scratchName = V53_SCRATCH;
            if (wave) scratchName = WAVE_ROOT;
            if (stream) scratchName = V69_SCRATCH;
            if (installedGame) scratchName=library89 ? ROOT89 : resume88 ? ROOT88+(again88 ? 8 : 7) : controlsGame ? CONTROLS87 : alignGame ? ALIGN87 : retryGame ? RETRY87 : driftUpgrade ? ROOT87 : ROOT86+(reopenGame ? "2" : "1");
            if (recovery) scratchName = V76_SCRATCH;
            if (persistence) scratchName=V77_ROOT;
            if (restart) scratchName=V78_ROOT;
            if (orbit) scratchName=V79_ROOT;
            if (settings) scratchName=V80_ROOT;
            if (upgrade) scratchName=V81_ROOT;
            if (sqlite92) scratchName=V92_ROOT;
            if (copy82) scratchName=V82_ROOT;
            if (direct83) scratchName=V83_ROOT;
            if (multi84) scratchName=V84_ROOT;
            if (relative85) scratchName=V85_ROOT;
            if(launcher instanceof Gui93) scratchName="charoite-next-gui-v93-"+((Gui93)launcher).attempt;
            File newScratch = child(privateBase, scratchName);
            if (library89 && newScratch.isDirectory()) return reopenLibrary89(context,newScratch,launcher);
            if (!newScratch.mkdir())
                throw new SecurityException("One-shot scratch exists or cannot be created");
            scratch = newScratch;
            if (!scratch.getCanonicalFile().getParentFile().equals(privateBase))
                throw new SecurityException("V28 private scratch parent changed");
            File nativeDir = new File(context.getApplicationInfo().nativeLibraryDir).getCanonicalFile();
            File loader = child(nativeDir,NATIVE_LOADER);
            File server = child(nativeDir,NATIVE_SERVER);
            if (!loader.isFile() || !server.isFile()
                    || !loader.getCanonicalFile().equals(loader.getAbsoluteFile())
                    || !server.getCanonicalFile().equals(server.getAbsoluteFile()))
                throw new SecurityException("Source-matched native launcher/server absent");
            File lib = child(scratch,"runtime/lib/wine/aarch64-windows");
            File boot = child(scratch,"runtime/lib/wine/arm64-windows/wineboot.exe");
            ByteArrayOutputStream blob = new ByteArrayOutputStream();
            try (InputStream input = context.getAssets().open(INDEX)) {
                byte[] block = new byte[4096]; int n;
                while ((n = input.read(block)) != -1) {
                    if (blob.size()+n > 65536)
                        throw new SecurityException("Wine29 index too large");
                    blob.write(block,0,n);
                }
            }
            JSONObject index = new JSONObject(blob.toString("UTF-8"));
            JSONArray modules = index.getJSONArray("module_files");
            if (modules.length() != COUNT || index.getInt("pe_count") != 35
                    || index.getInt("nls_count") != 76
                    || index.getInt("component_count") != 35
                    || index.getInt("module_count") != 111
                    || index.getInt("native_elf_count") != 3
                    || !"wine10-arm64ec-dependencies.0.12-sealed-data-candidate".equals(
                        index.getString("bundle_version"))
                    || !"c74acb09d51b447f5d5ac56c87608d3ec565a767".equals(
                        index.getString("wine_source_commit"))
                    || index.getBoolean("launch_ready"))
                throw new SecurityException("Wine29 source index mismatch");
            int dll=0, nls=0, exe=0;
            long total=0;
            for (int i=0; i<modules.length();i++) total+=modules.getJSONObject(i).getLong("size");
            if (total < 1 || total > LIMIT
                    || privateBase.getUsableSpace() < 2*total + 64L*1024*1024)
                throw new SecurityException("Insufficient scratch-only capacity");
            for (int i=0;i<modules.length();i++) {
                JSONObject m=modules.getJSONObject(i);
                String name=m.getString("path");
                File dst;
                if (name.matches("pe/arm64ec/[a-z0-9_]+\\.dll")) {
                    dst=child(lib,name.substring("pe/arm64ec/".length())); dll++;
                } else if (name.equals("pe/arm64/wineboot.exe")) {
                    dst=boot; exe++;
                } else if (name.matches("nls/[a-z0-9_]+\\.nls")) {
                    dst=child(scratch,"runtime/share/wine/"+name); nls++;
                } else throw new SecurityException("Unexpected Wine29 module");
                copyVerified(child(staged,name),dst,m.getLong("size"),m.getString("sha256"));
                if (name.equals("pe/arm64/wineboot.exe")) {
                    // Wine first auto-starts C:\\windows\\system32\\wineboot.exe --init.
                    // Its ARM64 builtin search is under WINEDLLDIR0/aarch64-windows.
                    // Copy the EXACT verified source into that leaf as well as boot.
                    copyVerified(child(staged,name),child(lib,"wineboot.exe"),
                                 m.getLong("size"),m.getString("sha256"));
                }
            }
            if (dll!=34 || exe!=1 || nls!=76 || !boot.isFile())
                throw new SecurityException("Wine29 verified scratch inventory incomplete");
            out.append("Fresh v28 scratch: 34 hybrid DLLs + ARM64 wineboot.exe + 76 NLS hashes PASS\n");
            File bootBuiltin=child(lib,"wineboot.exe");
            if (!bootBuiltin.isFile()
                    || !bootBuiltin.getCanonicalFile().equals(bootBuiltin.getAbsoluteFile())
                    || bootBuiltin.length()!=boot.length())
                throw new SecurityException("V6 source-matched builtin Wineboot alias missing");
            File serviceBuiltin=child(lib,"services.exe");
            if (serviceBuiltin.exists() || serviceBuiltin.isFile() || serviceBuiltin.isDirectory())
                throw new SecurityException("V8 services.exe target unexpectedly exists");
            try (FileOutputStream dst=new FileOutputStream(serviceBuiltin)) {
                dst.write(servicesImage);
            }
            MessageDigest serviceDigest=MessageDigest.getInstance("SHA-256");
            try(InputStream src=new FileInputStream(serviceBuiltin)) {
                byte[] buf=new byte[16384]; int n;
                while((n=src.read(buf))!=-1) serviceDigest.update(buf,0,n);
            }
            String serviceExpected=hex(MessageDigest.getInstance("SHA-256").digest(servicesImage));
            if (serviceBuiltin.length()!=servicesImage.length
                    || !serviceExpected.equals(hex(serviceDigest.digest()))
                    || !serviceBuiltin.getCanonicalFile().getParentFile()
                          .equals(bootBuiltin.getCanonicalFile().getParentFile()))
                throw new SecurityException("V7 services.exe source hash or builtin sibling layout mismatch");
            out.append("V28 source-matched services.exe copied beside Wineboot/kernel32: SHA-256 PASS\n");            File userenvBuiltin=child(lib,"userenv.dll");
            if (userenvBuiltin.exists() || userenvBuiltin.isFile() || userenvBuiltin.isDirectory())
                throw new SecurityException("V8 userenv.dll target already present; sealed 34 DLL mismatch");
            if (userenvImage==null || userenvImage.length<1024)
                throw new SecurityException("V8 verified userenv.dll candidate missing");
            try (FileOutputStream dst=new FileOutputStream(userenvBuiltin)) {
                dst.write(userenvImage);
                dst.getFD().sync();
            }
            MessageDigest userenvDigest=MessageDigest.getInstance("SHA-256");
            try (InputStream src=new FileInputStream(userenvBuiltin)) {
                byte[] buf=new byte[16384]; int n;
                while ((n=src.read(buf))!=-1) userenvDigest.update(buf,0,n);
            }
            String userenvExpected=hex(MessageDigest.getInstance("SHA-256").digest(userenvImage));
            if (userenvBuiltin.length()!=userenvImage.length
                    || !userenvExpected.equals(hex(userenvDigest.digest()))
                    || !userenvBuiltin.getCanonicalFile().getParentFile()
                          .equals(bootBuiltin.getCanonicalFile().getParentFile()))
                throw new SecurityException("V8 userenv.dll SHA-256 or builtin sibling layout mismatch");
            out.append("V8 verified userenv.dll copied beside services/kernel32: SHA-256 PASS\n");
            // New source-built SCM query program; never write or look up v8's prefix.
            File scBuiltin=child(lib,"sc.exe");
            if (scBuiltin.exists() || scBuiltin.isFile() || scBuiltin.isDirectory())
                throw new SecurityException("V28 sc.exe target already exists");
            if (scImage==null || scImage.length<1024)
                throw new SecurityException("V28 source-verified SCM executable absent");
            try(FileOutputStream dst=new FileOutputStream(scBuiltin)) {
                dst.write(scImage);dst.getFD().sync();
            }
            MessageDigest scDigest=MessageDigest.getInstance("SHA-256");
            try(InputStream input=new FileInputStream(scBuiltin)) {
                byte[] buf=new byte[16384];int n;
                while((n=input.read(buf))!=-1)scDigest.update(buf,0,n);
            }
            String expectedSc=hex(MessageDigest.getInstance("SHA-256").digest(scImage));
            if (scBuiltin.length()!=scImage.length || !expectedSc.equals(hex(scDigest.digest()))
                || !scBuiltin.getCanonicalFile().getParentFile().equals(lib.getCanonicalFile()))
                throw new SecurityException("V28 sc.exe scratch source SHA-256 mismatch");
            out.append("V28 verified DLL-tree sc.exe copied next to Wineboot/kernel32: SHA-256 PASS\n");

            // V28 only: source-pinned Windows SetupAPI helper and RpcSs binary
            // plus generated Wine INF, all copied into this NEW scratch after
            // candidate imports and hashes were verified BEFORE scratch allocation.
            if (verifyRunning)
                stageV28SetupModule(standaloneImage, child(lib, "charoite-standalone.exe"),
                                    standaloneHash);
            stageV28SetupModule(setupImages[0],child(lib,"rundll32.exe"),PINNED_RUNDLL32_SHA);
            stageV28SetupModule(setupImages[1],child(lib,"rpcss.exe"),PINNED_RPCSS_SHA);
            File verifiedInf=child(scratch,"runtime/share/wine/wine.inf");
            stageV28SetupModule(setupImages[2],verifiedInf,PINNED_WINE_INF_SHA);
            out.append("V28 source-built ARM64 rundll32.exe and rpcss.exe staged: SHA-256 PASS\n");
            out.append("V28 generated wine.inf installed under isolated WINEDATADIR: SHA-256 PASS\n");
            out.append("V28 internal INF permitted; ONE gated explicit DefaultInstall helper MAY run only if Wineboot marker absent\n");
            out.append("V8 built-in auto-init Wineboot copy: ")
                .append("aarch64-windows/wineboot.exe SHA-256 PASS\n");
            // The matched PE directory allows source-verified Wineboot startup. V28 keeps the exact
            // executable, sealed DLL and selector layout, changing only
            // the explicitly authorized argument to -i in brand-new scratch.
            out.append("V8 explicit Wineboot -i executable: aarch64-windows/wineboot.exe (source-verified, matched DLL directory)\n");
            out.append("V8 experiment: new private C: map and source-verified native child re-exec; direct -i\n");
            File rootDir=child(scratch,"runtime/lib/wine");
            File kernel=child(lib,"kernel32.dll");
            if (!kernel.isFile() || !kernel.getCanonicalFile().equals(kernel.getAbsoluteFile()))
                throw new SecurityException("V6 ARM64 kernel32 file absent from Wine lookup layout");
            if (!bootBuiltin.getCanonicalFile().getParentFile()
                     .equals(kernel.getCanonicalFile().getParentFile()))
                throw new SecurityException("Wine29 v6 EXE and kernel32 must share verified PE directory");
            out.append("V8 PE machine lookup: ARM64, search suffix /aarch64-windows\n");
            out.append("V28 WINEDLLPATH: isolated scratch-local verified PE root (path redacted)\n");
            out.append("V8 kernel32 PE: verified aarch64-windows/kernel32.dll present\n");
            out.append("V28 prior Wine29 v1-v27 scratch directories: NOT ACCESSED; independent new scratch\n");
            File prefix=child(scratch,"prefix");
            mkdir(prefix);
            for (String p:new String[]{"home","tmp","cache","config","xdg-runtime"})
                mkdir(child(scratch,p));
            File cLink=prepareFreshDriveC(prefix);
            if (installedGame) map86(context,prefix,reopenGame);
            out.append("V28 PRESEEDED private drive_c: true (not a Wine result)\n");
            out.append("V28 PRESEEDED dosdevices/c: -> ../drive_c: true (not a Wine result)\n");
            out.append("V8 Windows/users/program-file folders NOT precreated: true\n");
            // V6 explicitly requests -i; Wine may internally attempt auto --init as well.
            // A foreground server supplies a known-good socket before PE startup.
            serverLog=child(scratch,"v28-foreground-wineserver.log");
            ProcessBuilder s=serverBuilder(server,prepareWindow);
            if (library89) s.command().set(3,"-p5");
            s.directory(scratch);
            s.redirectErrorStream(true);
            s.redirectOutput(serverLog);
            cleanEnv(s,nativeDir,server,scratch,prefix,lib);
            out.append("V28 native wineserver flags: -f -d -p (persistent during independent help)\n");
            out.append("V28 uses V20's observed persistent server baseline; V20 scratch NEVER ACCESSED\n");
            serverProc=s.start();
            boolean[] live=new boolean[]{false,false};
            boolean serverTimedOut=false, serverOverflow=false;
            long begin=System.nanoTime();
            while (serverProc.isAlive()) {
                boolean[] observed=socketAndLock(prefix);
                live[0]|=observed[0]; live[1]|=observed[1];
                if (live[0]&&live[1]) break;
                if (serverLog.length()>262144L) {serverOverflow=true;break;}
                if (System.nanoTime()-begin > TimeUnit.SECONDS.toNanos(5)) {serverTimedOut=true;break;}
                serverProc.waitFor(100,TimeUnit.MILLISECONDS);
            }
            out.append("V28 foreground wineserver socket observed: ").append(live[0]).append('\n');
            out.append("V28 foreground wineserver lock observed: ").append(live[1]).append('\n');
            out.append("V28 foreground server startup timeout: ").append(serverTimedOut).append('\n');
            out.append("V28 foreground server log cap exceeded: ").append(serverOverflow).append('\n');
            if (live[0]&&live[1]&&serverProc.isAlive()&&!serverOverflow) {
                peLog=child(scratch,"v28-wine-direct-init.log");
                ProcessBuilder p=new ProcessBuilder(loader.getAbsolutePath(),
                                                   bootBuiltin.getAbsolutePath(),"-i");
                p.directory(scratch);
                p.redirectErrorStream(true);
                p.redirectOutput(peLog);
                Map<String,String> initEnv = cleanEnv(p,nativeDir,server,scratch,prefix,lib);
                if (initEnv.containsKey("WINEBOOTSTRAPMODE"))
                    throw new SecurityException("Explicit Wineboot -i inherited bootstrap mode");
                out.append("V28 direct-init launcher WINEBOOTSTRAPMODE: UNSET (verified)\n");
                out.append("Wine may itself enable bootstrap mode for internal auto --init; v6 does not globally override it\n");
                peProc=p.start();
                boolean finished=false, expired=false, overflow=false;
                int exit=-999;
                long start=System.nanoTime();
                while (!finished && !expired && !overflow) {
                    finished=peProc.waitFor(200,TimeUnit.MILLISECONDS);
                    if (finished) exit=peProc.exitValue();
                    overflow=peLog.length()>2L*1024L*1024L;
                    expired=System.nanoTime()-start>=TimeUnit.SECONDS.toNanos(45);
                }
                if (peProc.isAlive()) {
                    peProc.destroyForcibly();
                    peProc.waitFor(2,TimeUnit.SECONDS);
                }
                String peText=boundedLog(peLog);
                boolean defaultInstallObserved = appendV28InfTraceMarkers(out, peLog);
                boolean createdDriveC=child(prefix,"drive_c").isDirectory();
                boolean systemReg=child(prefix,"system.reg").isFile();
                boolean userReg=child(prefix,"user.reg").isFile();
                boolean userdefReg=child(prefix,"userdef.reg").isFile();
                boolean internalCreationFail=peText.contains("run_wineboot failed to start wineboot");
                boolean childExecFailed=peText.contains("CHAROITE_WINE29_V6_CHILD_EXECV_FAILURE");
                out.append("V28 native child execv errno marker: ").append(childExecFailed)
                    .append(" (absence does not prove child success)\n");
                boolean cLinkRetained = OsConstants.S_ISLNK(Os.lstat(cLink.getAbsolutePath()).st_mode)
                    && "../drive_c".equals(Os.readlink(cLink.getAbsolutePath()))
                    && cLink.getCanonicalFile().equals(child(prefix,"drive_c").getCanonicalFile());
                boolean windows=child(prefix,"drive_c/windows").isDirectory();
                boolean system32=child(prefix,"drive_c/windows/system32").isDirectory();
                boolean users=child(prefix,"drive_c/users").isDirectory();
                boolean appdata=child(prefix,"drive_c/users/xuser/AppData").isDirectory();
                boolean programs=child(prefix,"drive_c/Program Files").isDirectory();
                out.append("V8 C: relative symlink retained: ").append(cLinkRetained).append('\n');
                out.append("V28 Windows-created drive_c/windows: ").append(windows).append('\n');
                out.append("V28 Windows-created drive_c/windows/system32: ").append(system32).append('\n');
                out.append("V28 Windows-created drive_c/users: ").append(users).append('\n');
                out.append("V28 Windows-created drive_c/users/xuser/AppData: ").append(appdata).append('\n');
                out.append("V28 Windows-created drive_c/Program Files: ").append(programs).append('\n');
                out.append("V28 private prefix/drive_c directory present (PRESEEDED): ").append(createdDriveC).append('\n');
                out.append("V28 private prefix/system.reg present: ").append(systemReg).append('\n');
                out.append("V28 private prefix/user.reg present: ").append(userReg).append('\n');
                out.append("V28 private prefix/userdef.reg present: ").append(userdefReg).append('\n');
                out.append("V8 internal auto-init child-creation failure marker: ")
                   .append(internalCreationFail).append('\n');
                out.append("V28 PE trace kernel32.dll mentioned: ").append(peText.toLowerCase(Locale.US).contains("kernel32.dll")).append('\n');
                out.append("V28 PE trace rundll32.exe mention: ")
                    .append(peText.toLowerCase(Locale.US).contains("rundll32.exe")).append('\n');
                out.append("V28 PE trace rpcss.exe mention: ")
                    .append(peText.toLowerCase(Locale.US).contains("rpcss.exe")).append('\n');
                out.append("V28 PE trace wine.inf missing warning: ")
                    .append(peText.toLowerCase(Locale.US).contains("wine.inf not found")).append('\n');
                out.append("V8 PE services.exe mention: ")
                    .append(peText.contains("services.exe")).append('\n');
                out.append("V8 PE cannot find builtin library marker: ")
                    .append(peText.contains("cannot find builtin library for")).append('\n');
                out.append("V28 PE trace c0000135 seen: ").append(peText.toLowerCase(Locale.US).contains("c0000135")).append('\n');
                out.append("V28 PE trace attempted aarch64-windows/kernel32: ")
                   .append(peText.contains("aarch64-windows\\kernel32.dll")
                           || peText.contains("aarch64-windows/kernel32.dll")).append('\n');
                out.append("V28 PE trace attempted old arm64-windows/kernel32: ")
                   .append(peText.contains("arm64-windows\\kernel32.dll")
                           || peText.contains("arm64-windows/kernel32.dll")).append('\n');
                out.append("V28 PE trace bootstrap-mode text seen: ").append(peText.contains("WINEBOOTSTRAPMODE")).append(" (absence not proof of mode)\n");
                out.append("Windows PE attempted: true (source-verified Wineboot -i; independent sc.exe query RpcSs gated separately; no games)\n");
                out.append("Direct -i PE process completed within 45s: ").append(finished).append('\n');
                out.append("PE exit code: ").append(finished?Integer.toString(exit):"BOUNDED STOP").append('\n');
                out.append("PE 45s deadline exceeded: ").append(expired).append('\n');
                out.append("PE log 2MiB cap exceeded: ").append(overflow).append('\n');
                out.append("V28 direct Wineboot -i source verified invocation: true\n");
                out.append("V8 launcher bootstrap override: none\n");
                out.append("Foreground server alive after PE process: ").append(serverProc.isAlive()).append('\n');
                out.append("V28 PE trace retained locally; raw process lines/paths NOT copied to report\n");


                // V25 phone: PreInstall observed; DefaultInstall absent; RpcSs SCM 1060.
                // Pinned wineboot.c only runs DefaultInstall after a native processor
                // architecture is identified. This independent source-built helper
                // is permitted ONLY in NEW V28 scratch with explicit one-shot consent.
                boolean setupPassed = defaultInstallObserved;
                boolean queryAfterSetupFailure = false;
                boolean setupGate = finished && exit == 0 && !expired && !overflow
                        && cLinkRetained && windows && system32 && users
                        && !internalCreationFail && serverProc.isAlive();
                out.append("V28 explicit DefaultInstall helper needed (no internal marker): ")
                   .append(!defaultInstallObserved).append('\n');
                if (defaultInstallObserved) {
                    out.append("V28 independent DefaultInstall helper attempted: false — Wineboot marker observed; avoid repeating stage\n");
                } else if (setupGate) {
                    File rundllBuiltin=child(lib,"rundll32.exe");
                    if (!rundllBuiltin.isFile()
                            || !rundllBuiltin.getCanonicalFile().getParentFile()
                                .equals(kernel.getCanonicalFile().getParentFile()))
                        throw new SecurityException("V28 verified rundll32 sibling layout missing");
                    // V28: address verified INF through NEW prefix's C: DOS mapping.
                    // V26 Unix pathname access is unproven; never revisit V26.
                    JSONObject mediaManifest = verifyRunning ? new JSONObject(new String(
                        readStandaloneAsset(context, "wine29-v32/manifest.json", 4096),
                        java.nio.charset.StandardCharsets.UTF_8)) : null;
                    File mappedInfDir=child(prefix,"drive_c/windows/inf");
                    if (verifyRunning) mappedInfDir = child(prefix, "drive_c/charoite-v32-setup");
                    mkdir(mappedInfDir);
                    File mappedInf=child(mappedInfDir,"charoite-v28.inf");
                    if (verifyRunning) mappedInf = child(mappedInfDir, "charoite-v32.inf");
                    if (verifyRunning) stageV32Media(context, mappedInfDir, mediaManifest);
                    else stageV28SetupModule(setupImages[2],mappedInf,PINNED_WINE_INF_SHA);
                    if (!mappedInf.isFile() || !mappedInf.getCanonicalFile().getParentFile()
                              .equals(mappedInfDir.getCanonicalFile()))
                        throw new SecurityException("V28 mapped C: INF stage unsafe");
                    out.append("V28 fresh private mapped C: INF SHA-256 and containment: PASS\n");
                    setupLog=child(scratch,"v28-independent-defaultinstall.log");
                    ProcessBuilder install=new ProcessBuilder(loader.getAbsolutePath(),
                             rundllBuiltin.getAbsolutePath(),
                             "setupapi,InstallHinfSection", "DefaultInstall", "128",
                             verifyRunning ? "C:\\charoite-v32-setup\\charoite-v32.inf" : "C:\\windows\\inf\\charoite-v28.inf");
                    install.directory(scratch);
                    install.redirectErrorStream(true);
                    install.redirectOutput(setupLog);
                    Map<String,String> installEnv=cleanEnv(install,nativeDir,server,scratch,prefix,lib);
                    // The previous generation stopped at a 2 MiB log limit while generic module/process/file/server tracing was enabled.
                    // V28 retains errors and targeted SetupAPI calls only for this ONE source-pinned helper.
                    installEnv.put("WINEDEBUG", "-all,err+all,+setupapi");
                    out.append("V28 helper WINEDEBUG: errors + SetupAPI only; generic file/process/module/server tracing disabled\n");
                    if (installEnv.containsKey("WINEBOOTSTRAPMODE"))
                        throw new SecurityException("V28 standalone INF helper inherited bootstrap mode");
                    out.append("V28 independent DefaultInstall source: pinned ARM64 rundll32.exe + verified private wine.inf\n");
                    out.append("V28 helper bound: 35 seconds / 4 MiB output; trace limited to SetupAPI and errors\n");
                    out.append("V28 independent helper writes LIMITED TO fresh private V28 prefix; no SCM write command\n");
                    setupProc=install.start();
                    boolean setupFinished=false,setupExpired=false,setupOverflow=false;
                    int setupExit=-999;
                    long setupStart=System.nanoTime();
                    while (!setupFinished && !setupExpired && !setupOverflow) {
                        setupFinished=setupProc.waitFor(200,TimeUnit.MILLISECONDS);
                        if (setupFinished) setupExit=setupProc.exitValue();
                        setupOverflow=setupLog.length()>4L*1024L*1024L;
                        setupExpired=System.nanoTime()-setupStart>=TimeUnit.SECONDS.toNanos(35);
                    }
                    if (setupProc.isAlive()) {
                        setupProc.destroyForcibly(); setupProc.waitFor(2,TimeUnit.SECONDS);
                    }
                    appendV28HelperTraceMarkers(out, setupLog, verifyRunning);
                    if (verifyRunning)
                        out.insert(reportHeaderEnd, "Setup payloads installed and digest-verified: "
                            + countV32Installed(prefix, mediaManifest) + "/8\n");
                    String setupText=boundedLog(setupLog);
                    String setupLower=setupText.toLowerCase(Locale.US);
                    boolean setupLoadFailure=setupLower.contains("c0000135")
                            || setupLower.contains("cannot find builtin library for");
                    boolean setupExecFailure=setupText.contains("CHAROITE_WINE29_V6_CHILD_EXECV_FAILURE");
                    setupPassed=setupFinished && setupExit==0 && !setupExpired
                            && !setupOverflow && !setupLoadFailure && !setupExecFailure
                            && serverProc.isAlive();
                    queryAfterSetupFailure = setupFinished && setupExit > 0 && !setupExpired
                            && !setupOverflow && !setupLoadFailure && !setupExecFailure;
                    out.append("V28 independent DefaultInstall helper attempted: true\n");
                    out.append("V28 independent DefaultInstall helper completed within 35s: ").append(setupFinished).append('\n');
                    out.append("V28 independent DefaultInstall helper native exit: ")
                       .append(setupFinished?Integer.toString(setupExit):"BOUNDED STOP").append('\n');
                    out.append("V28 independent DefaultInstall helper module-load failure marker: ").append(setupLoadFailure).append('\n');
                    out.append("V28 independent DefaultInstall helper child-exec failure marker: ").append(setupExecFailure).append('\n');
                    out.append("V28 independent DefaultInstall helper output nonempty: ")
                       .append(setupLog.isFile() && setupLog.length()>0).append('\n');
                    out.append("V28 independent DefaultInstall helper timeout: ").append(setupExpired).append('\n');
                    out.append("V28 independent DefaultInstall helper log cap exceeded: ").append(setupOverflow).append('\n');
                    out.append("V28 helper process gate passed (NOT proof of service): ").append(setupPassed).append('\n');
                    out.append("V28 helper log retained privately; no raw values or paths copied\n");
                } else {
                    out.append("V28 independent DefaultInstall helper attempted: false — -i or server failed gate\n");
                }
                out.append("V28 service registration requires independent SCM and postfinal registry evidence\n");

                // V28 isolates a SECOND native Wine loader invocation for sc.exe while the
                // same private -p wineserver is alive. Only query RpcSs is permitted.
                boolean controlPassed=false;
                boolean serverBeforeControl=serverProc.isAlive();
                out.append("V28 foreground server alive BEFORE independent SCM query: ").append(serverBeforeControl).append('\n');
                if (!verifyRunning) out.append("V28 independent Wineboot --help: NOT ATTEMPTED (no extra control process)\n");
                if (finished && exit==0 && !expired && !overflow
                        && cLinkRetained && windows && system32 && users
                        && !internalCreationFail && serverBeforeControl
                        && (setupPassed || (verifyRunning && queryAfterSetupFailure))) {
                    if (verifyRunning) {
                        StringBuilder scmReport = new StringBuilder();
                        controlPassed = verifyRpcss(scmReport, nativeDir, loader, server, serverProc,
                                                    scratch, prefix, lib, scBuiltin, setupPassed);
                        out.insert(reportHeaderEnd, scmReport);
                        if (controlPassed && prepareWindow) {
                            stageWindowInputs(context, scratch, prefix, directDraw, primary, sprite, palette, conversion, patched, touch, drag, keys, switching, drift, endurance, audio);
                            File host = child(scratch, "display-host/lib/wine");
                            Map<String,String> env = privateEnvironment(nativeDir, server, scratch, prefix, lib);
                            env.put("WINEDLLPATH", host.getCanonicalPath() + ":" + env.get("WINEDLLPATH"));
                            // The JNI host resolves its own PE files. Its APK child loader
                            // inherits the verified private runtime PE directory.
                            env.put("WINEDEBUG", motion ? "-all,err+all,warn+ddraw" : patched ? "-all,err+all,warn+module,+ddraw" : "-all,err+all,warn+module,+loaddll,+android,+explorer");
                            env.put("WINEDEBUGLOG", child(scratch, directDraw
                                    ? (audio ? "directdraw-v67-native.log" : endurance ? "directdraw-v66-native.log" : drift ? "directdraw-v65-native.log" : switching ? "directdraw-v64-native.log" : keys ? "directdraw-v63-native.log" : drag ? "directdraw-v62-native.log" : touch ? "directdraw-v58-native.log" : motion ? "directdraw-v56-native.log" : presentation ? "directdraw-v55-native.log" : patched ? "directdraw-v54-native.log" : conversion ? "directdraw-v53-native.log" : palette ? "directdraw-v52-native.log" : sprite ? "directdraw-v51-native.log" : primary ? "directdraw-v50-native.log" : "directdraw-v49-native.log") : "x64-window-native.log").getCanonicalPath());
                            if (directDraw) {
                                env.put("WINE_D3D_CONFIG", "renderer=no3d");
                                env.put("WINEDLLOVERRIDES", "ddraw,wined3d,opengl32=b");
                            }
                            // Only this isolated JNI host opts in. The native loader consumes the flag.
                            env.put("CHAROITE_WINE29_ISOLATED_JNI_EXIT", "1");
                            if (launcher instanceof Gui93)
                                env.put("WINEDEBUG","-all,err+all,warn+font,warn+module,warn+android,+loaddll");
                            if (wave || stream) {
                                stageWaveOut(context,scratch,prefix,host,nativeDir,loader,server,lib,stream,recovery);
                                env.put("WINEDEBUG",stream ? "-all,err+all,warn+mmdevapi,warn+winmm,warn+directaudio" : "-all,err+all,warn+module,+mmdevapi,+winmm,+directaudio");
                                env.put("WINEDEBUGLOG",child(scratch,recovery ? "directdraw-v76-native.log" : stream ? "directdraw-v69-native.log" : "waveout-v68-native.log").getCanonicalPath());
                            }
                            String[] environment = new String[2 * env.size()];
                            int slot = 0;
                            for (Map.Entry<String,String> entry : env.entrySet()) {
                                environment[slot++] = entry.getKey();
                                environment[slot++] = entry.getValue();
                            }
                            launcher.launch(host, new String[] {loader.getCanonicalPath(),
                                    library89 ? firstLibrary89(context,scratch,prefix).getCanonicalPath() :
                                    resume88 ? resumeGame88(context,scratch,prefix,again88).getCanonicalPath() :
                                    controlsGame ? reopenControls87(context,scratch,prefix).getCanonicalPath() :
                                    retryGame ? patch87(context,scratch,prefix,nativeDir,loader,server,lib,alignGame).getCanonicalPath() :
                                    driftUpgrade ? upgrade87(context,scratch,prefix,nativeDir,loader,server,lib).getCanonicalPath() :
                                    installedGame ? game86(context,scratch,prefix,nativeDir,loader,server,lib,reopenGame).getCanonicalPath() :
                                    child(host, recovery ? V76_FIXTURE : stream ? V69_FIXTURE : wave ? WAVE_EXE : audio ? V67_FIXTURE : endurance ? V66_FIXTURE : drift ? V65_FIXTURE : switching ? V64_FIXTURE : keys ? V63_FIXTURE : drag ? V59_FIXTURE : touch ? V58_FIXTURE : motion ? V56_FIXTURE : presentation ? V55_FIXTURE : conversion ? V53_FIXTURE : palette ? V52_FIXTURE : sprite ? V51_FIXTURE : primary ? V50_FIXTURE : (directDraw ? "x64-ddraw-offscreen.exe" : "x64-window.exe")).getCanonicalPath()}, environment);
                        } else if (controlPassed && persistence) {
                            if (multi84) return check84(context,nativeDir,loader,server,serverProc,scratch,prefix,lib,relative85);
                            if (direct83) return check83(context,nativeDir,loader,server,serverProc,scratch,prefix,lib);
                            if (sqlite92) return check92(context,nativeDir,loader,server,serverProc,scratch,prefix,lib);
                            if (copy82) return check82(context,nativeDir,loader,server,serverProc,scratch,prefix,lib);
                            return checkV77(context,nativeDir,loader,server,serverProc,s,scratch,prefix,lib,restart,orbit,settings,upgrade);
                        } else if (controlPassed && testX64) {
                            out.insert(reportHeaderEnd, runX64Smoke(context, nativeDir, loader, server,
                                serverProc, scratch, prefix, lib));
                        } else if (controlPassed) {
                            File smokeLog = child(scratch, "v31-standalone.log");
                            File standalone = child(lib, "charoite-standalone.exe");
                            int smokeExit = runBoundedPe(nativeDir, loader, server, scratch, prefix,
                                                        lib, standalone, smokeLog);
                            boolean marker = smokeExit == 42 && java.nio.file.Files.readAllLines(
                                smokeLog.toPath(), java.nio.charset.StandardCharsets.UTF_8)
                                .contains("CHAROITE_WINDOWS_ARM64_SMOKE_OK");
                            out.insert(reportHeaderEnd, "Standalone ARM64 PE: exit=" + smokeExit
                                + ", exact output=" + marker
                                + ", private server alive=" + serverProc.isAlive() + "\n");
                        }

                    } else {
                        controlLog=child(scratch,"v28-independent-sc-rpcss-query.log");
                        ProcessBuilder h=new ProcessBuilder(loader.getAbsolutePath(),
                                                          scBuiltin.getAbsolutePath(),"query","RpcSs");
                        h.directory(scratch);
                        h.redirectErrorStream(true);
                        h.redirectOutput(controlLog);
                        Map<String,String> helpEnv=cleanEnv(h,nativeDir,server,scratch,prefix,lib);
                        if (helpEnv.containsKey("WINEBOOTSTRAPMODE"))
                            throw new SecurityException("Independent SCM query inherited bootstrap mode");
                        out.append("V28 independent SCM query launcher WINEBOOTSTRAPMODE: UNSET\n");
                        out.append("V28 independent SCM query requested from source-verified ARM64 sc.exe PE and APK loader\n");
                        controlProc=h.start();
                        boolean helpFinished=false,helpTimedOut=false,helpOverflow=false;
                        int helpExit=-999;
                        long helpStart=System.nanoTime();
                        while (!helpFinished && !helpTimedOut && !helpOverflow) {
                            helpFinished=controlProc.waitFor(200,TimeUnit.MILLISECONDS);
                            if (helpFinished) helpExit=controlProc.exitValue();
                            helpOverflow=controlLog.length()>2L*1024L*1024L;
                            helpTimedOut=System.nanoTime()-helpStart>=TimeUnit.SECONDS.toNanos(20);
                        }
                        if (controlProc.isAlive()) {
                            controlProc.destroyForcibly();
                            controlProc.waitFor(2,TimeUnit.SECONDS);
                        }
                        String helpText=boundedLog(controlLog);
                        boolean helpModuleError=helpText.toLowerCase(Locale.US).contains("c0000135")
                                || helpText.contains("cannot find builtin library for");
                        boolean helpExecFailure=helpText.contains("CHAROITE_WINE29_V6_CHILD_EXECV_FAILURE");
                        boolean helpOutput=controlLog.isFile() && controlLog.length()>0;
                        // Exit code zero alone does not verify that SCM answered the query.
                        String scmLower=helpText.toLowerCase(Locale.US);
                        boolean rpcssName=scmLower.contains("service_name: rpcss")
                                || scmLower.contains("service_name:rpcss");
                        boolean scmState=rpcssName && scmLower.contains("state");
                        boolean scm1060=scmLower.contains("1060");
                        boolean scm1722=scmLower.contains("1722");
                        out.append("V28 independent sc.exe query RpcSs attempted: true\n");
                        out.append("V28 independent sc.exe query completed within 20s: ").append(helpFinished).append('\n');
                        out.append("V28 independent sc.exe query native exit: ")
                           .append(helpFinished?Integer.toString(helpExit):"BOUNDED STOP").append('\n');
                        out.append("V28 independent sc.exe query log nonempty: ").append(helpOutput).append('\n');
                        out.append("V28 SCM output identifies RpcSs: ").append(rpcssName).append('\n');
                        out.append("V28 SCM output includes service state: ").append(scmState).append('\n');
                        out.append("V28 SCM error 1060 marker observed: ").append(scm1060).append('\n');
                        out.append("V28 SCM error 1722 marker observed: ").append(scm1722).append('\n');
                        out.append("V28 independent sc.exe query module load failure marker: ").append(helpModuleError).append('\n');
                        out.append("V28 independent sc.exe query child exec errno marker: ").append(helpExecFailure).append('\n');
                        out.append("V28 independent sc.exe query log cap exceeded: ").append(helpOverflow).append('\n');
                        out.append("V28 independent sc.exe query deadline exceeded: ").append(helpTimedOut).append('\n');
                        out.append("V28 foreground server alive AFTER independent SCM query: ").append(serverProc.isAlive()).append('\n');
                        out.append("V28 independent SCM query raw output and paths retained privately, not copied\n");
                        controlPassed=helpFinished && helpExit==0 && helpOutput && scmState
                                && !scm1060 && !scm1722 && serverProc.isAlive()
                                && !helpModuleError && !helpExecFailure && !helpOverflow && !helpTimedOut;
                    }
                } else {
                    out.append("SCM check skipped because initialization, INF setup, or server readiness failed\n");
                }
                out.append("V28 initial registry presence before SCM; bounded service markers observed only AFTER private finalization\n");
                out.append("V28 foreground server alive BEFORE intentional finalization: ").append(serverProc.isAlive()).append('\n');
                if (!verifyRunning) out.append("V28 control conclusion: only RpcSs service queried; wider SCM/service/game capability not inferred\n");
                if (verifyRunning)
                    out.insert(reportHeaderEnd, controlPassed
                        ? "RESULT: VERIFIED — fresh-prefix SCM reports RpcSs RUNNING\n"
                        : "RESULT: INCOMPLETE — fresh-prefix RpcSs RUNNING unverified\n");
                else if (controlPassed)
                    out.append("RESULT: OBSERVED — source-pinned INF setup then independent sc.exe query RpcSs returned service status; wider SCM/games NOT TESTED\n");
                else
                    out.append("RESULT: PARTIAL — source-pinned explicit DefaultInstall and independent RpcSs SCM registration not fully proven; wider SCM/games NOT TESTED\n");
            } else {
                out.append("Windows PE attempted: false — foreground server was not ready\n");
                out.append("RESULT: FAIL — V28 private server handshake unavailable; no -i attempted\n");
            }
        } catch (Exception e) {
            if (installedGame && e.getMessage()!=null && e.getMessage().matches("Drift setup exit -?[0-9]+"))
                return (driftUpgrade ? "V87 upgrade incomplete: " : "V86 install incomplete: ")+e.getMessage();
            out.append("RESULT: BLOCKED — ").append(e.getClass().getSimpleName())
               .append("; error details retained locally; no old data accessed\n");
        } finally {
            try {
                if (setupProc!=null&&setupProc.isAlive()) {
                    setupProc.destroyForcibly(); setupProc.waitFor(2,TimeUnit.SECONDS);
                }
                if (controlProc!=null&&controlProc.isAlive()) {
                    controlProc.destroyForcibly(); controlProc.waitFor(2,TimeUnit.SECONDS);
                }
                if (peProc!=null&&peProc.isAlive()) {
                    peProc.destroyForcibly(); peProc.waitFor(2,TimeUnit.SECONDS);
                }
                if (serverProc!=null&&serverProc.isAlive()) {
                    serverProc.destroyForcibly(); serverProc.waitFor(2,TimeUnit.SECONDS);
                }
                out.append("V28 private foreground server intentionally terminated at probe end if still running; no other prefix/server targeted\n");
                if (serverLog!=null) {
                    String serverText=boundedLog(serverLog);
                    out.append("V28 server trace internal auto-init marker observed: ")
                       .append(serverText.contains("--init")).append(" (absence not proof it did not run)\n");
                    out.append("V28 server trace retained locally; raw lines/paths NOT copied\n");
                }
            } catch (Exception e) {
                out.append("V28 finalization diagnostics: ")
                   .append(e.getClass().getSimpleName()).append('\n');
            }
        }
        if (scratch!=null && scratch.isDirectory()) {
            try {
                File prefix=child(scratch,"prefix");
                for(String reg:new String[]{"system.reg","user.reg","userdef.reg"}) {
                    File f=child(prefix,reg);
                    out.append("V28 POST-FINALIZATION retained ").append(reg).append(" metadata: ")
                       .append(f.isFile() ? f.length() + " bytes" : "absent")
                       .append("; contents checked ONLY by fixed V28 marker scan\n");
                }
                if (verifyRunning) {
                    boolean programFiles = child(prefix, "drive_c/Program Files").isDirectory();
                    out.insert(reportHeaderEnd, "Post-finalization Program Files present: "
                        + programFiles + "\n");
                }
                appendV28RegistryMarkers(out, scratch);
            } catch(Exception ignored) {
                out.append("V28 final registry metadata/marker evidence unavailable; no raw contents reported\n");
            }
        }
        if (!verifyRunning) out.append("V28 scratch retained; NEVER retry or delete V28 after first use\n");
        return shortReport(out, verifyRunning);

    }
}

