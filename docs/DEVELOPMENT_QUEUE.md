## 2026-12-18 — v44 candidate CI in flight; static contract assertion corrected

Native+experimental candidate [f7046b32](https://github.com/rgarn023/CharoitePortal/commit/f7046b3260f0a6c91b3155198b5e0426fee51a34); source-matched [provider run 50299019112](https://github.com/rgarn023/CharoitePortal/actions/runs/50299019112) pending behind superseded 50298442866. [Static CI 50299019062](https://github.com/rgarn023/CharoitePortal/actions/runs/50299019062) ran 375 tests, one failed: an exact workflow path-list assertion that did not include the two new v44 source/test triggers. Corrected this assertion without relaxing any security or build gate; all eight first-provider contract tests pass locally. Whole-suite rerun pending. Native crossbuild/postbuild, exact source-cohort pinning, signing and publication not yet verified. No phone action; v44 APK intentionally not built with stale binaries. v42 remains baseline, v43 consumed, stable package and existing data untouched. Readiness 44%.

## 2026-12-18 — v44 HWND retirement independent of retained GDI wrappers; packaging gated

Follow-up to [initial v44 source](https://github.com/rgarn023/CharoitePortal/commit/575759cb0626a54755127b8eb008e314925fad06) ([provider run 50298442866](https://github.com/rgarn023/CharoitePortal/actions/runs/50298442866), superseded, in progress at entry). Pinned ANDROID_DestroyWindow previously released one wrapper reference; the actual destroy ioctl occurred only when the last cached GDI/DC reference was gone. v43 J/F recorded Win32 popup destruction/focus restoration but the owner never received a third release and no popup destroy ioctl/Java destruction checkpoint was recorded. Explicitly retire the HWND at free_win_data, atomically once, independently of wrapper refcount; late final release does not issue a second destruction. Keep the wrapper alive for retained references. Device registry is retired before Java callback and missing HWND rejected. Host retains the native-popup-destroy gate and prompts tap 2 only after it receives the callback. Exact mutex identity still unproven.

Fresh create-only window-v44 private directory; v1–v43 are consumed; read-only report fallback preserves older reports. Both new native markers mandatory in provider and APK staging. Old native artifact pins deliberately cannot pass the v44 gate; DO NOT trigger signed Android build until new matching provider artifacts and postbuild are verified and pinned. Local five lifecycle host regressions + 36 related Java/fixture source-contract tests passed, exact pinned anchors applied after the existing GDI device patch, 19 provider shell blocks syntax PASS. No Android/native compilation or signed release claimed. P0 verify new provider and postbuild; pin exact cohort and build signed experimental only. Owner action NO. v42 remains last full pass, readiness 44%. No uninstall/clear, stable package, games/saves, prior rootfs/prefix/scratch unchanged.

## 2026-12-18 — v44 native lifecycle source candidate and local host regression

From v43 build 1267 (signal 11, destroyed mutex after shutdown; popup blue and Win32 J/F passed, final owner click/teal missing), the pinned Wine source exposes a mutable scaled-surface target: replacement can release the target while an in-flight flush or driver-target reader still uses it. The device registry also clears its slot only after freeing it, and the Java event/APC hand-off leaks a native reference when enqueue fails. These are concrete lifetime hazards, not a proven stack trace for the v43 fault. V44 makes published scaled targets immutable (identical target/scale reuse only, otherwise replace wrapper), retires native registry entries before Java destruction notification, rejects missing native HWND destruction, releases failed event/APC transfers, and fixes the missing-window unlock path. Provider CI requires both new native binary markers. Five local host tests including compiled reference-lifetime model passed; exact patch anchors applied against the pinned upstream device/window/dce source and 19 workflow shell blocks passed syntax. No actual native crossbuild or device proof yet.

P0: wait for this source-pinned provider and postbuild; verify exact matching artifact IDs/digests and binary markers, then integrate fresh v44-only scratch and signed experimental APK. Preserve v42 known-good and v43 consumed (no repeat). Acceptance: purple owner, real two digits, button 1, blue owned popup/OK, destruction and restored focus, real final owner button 2, both Win32 teal and Android teal, normal status 68, no signal or destroyed mutex. Owner action NO until signed CI/release verified. Stable com.charoite, experimental existing data, games/saves, rootfs, prefixes and prior scratch untouched. Readiness 44% pending device proof.

## 2026-11-25 00:20 UTC — v24 source + provider + native artifact pinning PASS; official signing workflow queued

- [PR #72](https://github.com/rgarn023/CharoitePortal/pull/72) v24 Win32u fixup preserves exact visible dummy-surface-only `SWP_SHOWWINDOW` rearm to reach real native CreateWindowSurface; native [provider #45489493053](https://github.com/rgarn023/CharoitePortal/actions/runs/45489493053) **SUCCESS** and [postbuild #45490390239](https://github.com/rgarn023/CharoitePortal/actions/runs/45490390239) **SUCCESS**. Source `2e5de0b7`, matched Java host #14965418391 / display #14965018928 / Explorer #14965827499, all same source/run, GitHub ZIP digests verified as metadata. Static source CI PASS.
- [PR #73](https://github.com/rgarn023/CharoitePortal/pull/73) MERGED `446dbb2e` v24 strict provider-source/ZIP SHA256/inner manifest/four native byte-compare pinning to experimental-only APK; static regression [45517077821](https://github.com/rgarn023/CharoitePortal/actions/runs/45517077821) SUCCESS. [Official Android run #45517169974](https://github.com/rgarn023/CharoitePortal/actions/runs/45517169974) QUEUED on explicit [next-apk] [wine29-display] commit, signing/publication not yet verified.
- **P0 next:** check all official Android asset/checksum/Gradle/persisted-signer/release gates, verify immutable signed release and only then request ONE new create-only v24 Galaxy x64 display test with copied report. If failure, preserve first result and correct real driver/data allocation. **v1–v23 permanently consumed**; do not rerun, clear, uninstall or modify old scratch. Stable Portal, experimental app data, games/saves, rootfs/prefixes protected. Approx v1.0 readiness **40%** pending genuine Windows pixels plus Android updated-frame proof. Owner action NO now.

## 2026-11-24 21:17 UTC — v24 source root cause and guarded native GDI fix merged; provider compile queued

- **Source-confirmed v23 failure mechanism:** pinned Win32u `fixup_swp_flags()` clears SHOWWINDOW for visible HWND before `get_window_surface()` can use it to request real GDI allocation; owner v23 exit 15, Android HWND existed but driver/backend surface did not. This cancellation is definite source flow; full phone graphics still unproven.
- **Functional v24 patch:** [PR #72](https://github.com/rgarn023/CharoitePortal/pull/72) merged [2e5de0b7](https://github.com/rgarn023/CharoitePortal/commit/2e5de0b7ef6d2a8de2c3d9ddf35e7235cac39876); preserve SHOWWINDOW only for an actual Win32u dummy-backed, already-visible *top-level*, exact one-shot no-geometry/no-activation repair; retain normal behavior and all genuine GDI/native frame/Win32 dual-pixel gates. Strict source-only [CI 45489368780](https://github.com/rgarn023/CharoitePortal/actions/runs/45489368780) **SUCCESS**.
- **Fresh test preservation:** v24 create-only private scratch, v24→v1 bounded readonly log fallback, user Copy report feature retained, prior v1–v23 permanently consumed and immutable.
- **Native provider next:** [Wine29 source-pinned provider run 45489493053](https://github.com/rgarn023/CharoitePortal/actions/runs/45489493053) QUEUED at entry, no native PE/ELF success or artifacts yet. Only after successful compilation + postbuild and exact source-matched ZIP/internal SHA native quartet verify → explicit signed experimental-only v24 APK → ONE owner-opt-in Galaxy v24 private test. No phone action now; don't try v24 using signed UI-only 1213. Stable Portal, games/saves, prefixes/rootfs and older scratch untouched. Overall 1.0 estimate **40%** until actual graphics.

## 2026-11-23 17:21 UTC — Copy report signed/public (1213); v23 consumed; v24 native investigation P0

- **UI delivery VERIFIED:** [Signed Actions #45225685513](https://github.com/rgarn023/CharoitePortal/actions/runs/45225685513) SUCCESS and [official Meteorite Alpha 1213](https://github.com/rgarn023/CharoitePortal/releases/tag/charoite-next-vc1213) PUBLISHED, exact source `6f1fb523`, signed experimental APK SHA256 `d9a1c9e79e3e665e21424f857b40356f68b0001f806275dc3f9e098c50eb067c`. New Copy report in result dialog and System → Copy last Wine29 test report; includes exit result/frame checkpoints/build + bounded sanitized last native log; static CI #45225451155 PASS. Native host cohort staging **SKIPPED** in this UI-only signing run; no native graphics changes or phone proof.
- **v23 failure final:** Signed 1210 one-shot 360×220 HWND registered, native surface request entered, real Android GDI still absent and both Windows purple pixels failed exit **15**. **v1–v23 permanently consumed**; never repeat, clear, or modify private scratch.
- **Next actual engineering P0:** trace Win32u eligibility → `pCreateWindowSurface` → `ANDROID_CreateWindowSurface` Android HWND data life cycle, isolate missing GDI surface allocation and implement new source repair only after grounded analysis. Build native ARM64 PE/ELF/provider and source-matched signed experimental only for **new** v24 private test. Preserve strict independent real Win32 GetPixel and TextureView frame requirements.
- **Owner action optional:** update existing experimental `com.charoitx` in app to 1213 to use Copy UI; do not rerun v23 merely to copy. Stable Portal, games/saves, rootfs, user prefixes and all historical scratch preserved. Overall estimated completion **40%**.

## 2026-11-23 17:16 UTC — P0 copyable Wine29 reports merged; experimental UI update signing, v23 consumed

- **v23 owner one-shot FAILED exit 15:** Android 360×220 HWND `0x2003e` registered, v23 visible-only surface-creation request executed, but fallback v21 still reported no Android GDI surface. Neither Windows client/screen purple GetPixel matched; no authenticated Android child frame or native buffer post. **v1–v23 consumed: never rerun, clear, delete or overwrite.** Next native change must target Win32u eligibility/actual Android `CreateWindowSurface` and HWND data lifecycle.
- **Actual user-facing feature merged:** [PR #71](https://github.com/rgarn023/CharoitePortal/pull/71) [6f1fb523](https://github.com/rgarn023/CharoitePortal/commit/6f1fb523893404926aeb9e819c15a40af056240b): Copy report on result dialog and persistent System `Copy last Wine29 test report`. Copies full exit reason + Android frame checkpoint + last sanitized 16 KiB native log + package/build. Atomic 32 KiB private finalized-result retention, user-action clipboard only. No screenshot or automatic upload. Old native log reader still copyable and readonly. [Static CI #45225451155](https://github.com/rgarn023/CharoitePortal/actions/runs/45225451155) PASS.
- **Signed experimental-only UI build:** [Actions #45225685513](https://github.com/rgarn023/CharoitePortal/actions/runs/45225685513) TRIGGERED on merge `[next-apk]`; Gradle/signing/release **NOT YET VERIFIED**. Confirm before asking owner to update. Existing 1210 does not have the complete copy action.
- **Next P0 native work:** isolate Windows Win32u surface create gate and Android HWND native data; reserve NEW v24 one-shot only after source patch + provider compilation. Preserve all stable Portal/app data, games/saves, prefixes/rootfs and old tests. Owner action **NO** until release; no v23 repeat. Overall estimated 1.0 **40%** pending on-device graphics proof.

## 2026-11-23 17:01 UTC — signed v23 Meteorite Alpha build 1210 PUBLISHED; one isolated phone test P0

- **Verified signed build/release:** [Android Actions #45221482027](https://github.com/rgarn023/CharoitePortal/actions/runs/45221482027) SUCCESS with v23 source-matched native Java host, final asset verification, Gradle, persisted signing key and official release job; [`charoite-next-vc1210`](https://github.com/rgarn023/CharoitePortal/releases/tag/charoite-next-vc1210) published 2026-11-23 16:58:41 UTC from `846bda8a`. Signed APK SHA256 `697d0c5ecfaf6b399d9a02f34b908cd5a2cd03b09a6f57d9e3a04d355eadd4d6`, 466621448 bytes. Native provider 45220173185 and postbuild 45221082674 SUCCESS; no on-device success proof.
- **Owner action YES ONCE:** existing experimental `com.charoitx` → System → Check for updates → in-app update to **1210**; run private `Wine29 x64 window v23` **ONCE** and preserve test exit, actual purple Win32 client+screen pixels, actual Android TextureView frame, bounded last native log. Inspect Win32u `needs_surface` and `ANDROID_CreateWindowSurface` outcomes to identify root blocker. The earlier test v22 failed exit 15; **v1–v22 consumed**, never reuse or clear.
- **Next implementation only after v23 result:** if Win32u gate absent fix eligibility; if Android CreateWindowSurface reports HWND data missing, repair that registration/creation ordering; if native bitmap exists but no post, fix real buffer flush; if Windows pixels pass but no Android frame, repair Java TextureView native post. Preserve strict dual-pixel & Android frame proof. All stable Portal, games, saves, user prefixes/rootfs and archived scratch untouched. Estimated readiness **40%**.

## 2026-11-23 16:54 UTC — v23 native provider/postbuild PASS, signed experimental APK build in progress

- **v22 owner one-shot (CONSUMED):** Android 360×220 HWND registered but no actual native GDI backend/post/updated child frame, Windows dual GetPixel exit **15**; do not rerun v1–v22, clear data, or touch historical scratch.
- **Actual native fix:** [PR #68](https://github.com/rgarn023/CharoitePortal/pull/68) [b4642f08](https://github.com/rgarn023/CharoitePortal/commit/b4642f08600302197e55023fc7502d77f6b80b69) merged, guarded visible-only `SWP_SHOWWINDOW` to force Win32u's actual GDI allocation gate; fail-closed real driver/bitmap/window/pixel/frame checks, bounded driver gate markers. New create-only v23 scratch.
- **Native compiled:** [Wine29 provider 45220173185](https://github.com/rgarn023/CharoitePortal/actions/runs/45220173185) SUCCESS, [postbuild 45221082674](https://github.com/rgarn023/CharoitePortal/actions/runs/45221082674) SUCCESS. Exact native Java host artifact #14841775498 SHA `1486897e9bb6607549cba2391f407548bb544568f5d5b446776fc3740b67b8a3`; display #14840920851 SHA `92835ef588f0b87cee9274cd44b72de7445a0039a1a2a7e8d9d4e2e1e0f7fa34`; Explorer #14840820839 SHA `4fbb46191fc0c7833c0cf68d3e16e1d82c7191e014533afdbf445fd7d50dd182`. Same source/run.
- **APK integration:** [PR #70](https://github.com/rgarn023/CharoitePortal/pull/70) merged 846bda8a; exact source ZIP/internal SHA and native quartet gate, [static 45221252802](https://github.com/rgarn023/CharoitePortal/actions/runs/45221252802) PASS. [Signed experimental Android run 45221482027](https://github.com/rgarn023/CharoitePortal/actions/runs/45221482027) RUNNING at entry; no signed release verified yet.
- **Dialog accuracy:** [PR #69](https://github.com/rgarn023/CharoitePortal/pull/69) merged 21e99667. Deliberate fixture exit shows `test ended`, interruption label reserved for crashes/missing evidence, no fake frame success.
- **Next P0:** verify integrated asset stages + Android compilation/signing/publication; then ONE opt-in owner Galaxy v23 x64 window result. If still failed, use bounded Win32u/native Android creation markers for next direct source fix without rerunning v23. Owner action NO until release. Preserve stable Portal, games/saves, prefixes/rootfs, all consumed scratch. Readiness estimate **40%** until actual graphics pass.

## 2026-11-23 16:47 UTC — v23 visible native GDI allocation merged, provider compiling

- **Device v22:** signed build 1203, Android surface registered but real driver still missing, both Win32 purple pixel checks **exit 15**; no Android updated-frame evidence. One-shot v22 consumed, as are v1–v21.
- **Real native source implementation:** [PR #68](https://github.com/rgarn023/CharoitePortal/pull/68), [commit b4642f08](https://github.com/rgarn023/CharoitePortal/commit/b4642f08600302197e55023fc7502d77f6b80b69) merged. On already-visible HWND, one guarded `SWP_SHOWWINDOW` request to Win32u normal GDI surface allocation gate, preserving flags and exact native backend/bitmap pixel requirements; new bounded Win32u and Android CreateWindowSurface source markers. Fresh create-only v23 scratch and read-only v23→v1 log fallback. Lightweight [CI 45220122115](https://github.com/rgarn023/CharoitePortal/actions/runs/45220122115) PASS.
- [Native provider 45220173185](https://github.com/rgarn023/CharoitePortal/actions/runs/45220173185) running; no source-matched artifact hashes, APK or device proof yet. Strict historical source-archive audit failure separate.
- **Next:** native compile/postbuild PASS → source-matched native quartet and Java/Explorer artifacts → verified signed experimental-only APK → one fresh v23 Galaxy graphics test. **Owner action NO.** Preserve all stable/app data, games/saves, prefixes/rootfs and consumed scratch. v1.0 estimate 40% pending pixels + Android frame.

## 2026-11-23 UTC — v22 Galaxy exit 15, v23 native visible-surface allocation source candidate

- **Owner v22:** signed 1203, 360×220 HWND native registration succeeded; real Android GDI target remained unavailable after v21 SWP_FRAMECHANGED fallback, dual Win32 GetPixel failed **exit 15**, no native post or Android frame. v22 one-shot consumed permanently, never retry v1–v22.
- **P0 real implementation:** [PR #68](https://github.com/rgarn023/CharoitePortal/pull/68) changes bounded refresh recovery on **already visible** HWND to the normal Win32u `SWP_SHOWWINDOW` allocation gate plus FRAMECHANGED, preserving coordinates, size, z-order, activation and exact native driver/real bitmap checks. Adds fail-closed native instrumentation at Win32u needs_surface and WineAndroid CreateWindowSurface for a more decisive future result. Strict source CI [45219812744](https://github.com/rgarn023/CharoitePortal/actions/runs/45219812744) PASS; no Wine binaries or Android run yet. Fresh create-only private v23 scratch and readonly old-log fallback.
- **Next:** merge #68 → provider ARM64 ELF/PE compile → source-matched native trio SHA and internal manifests → signed isolated Meteorite Alpha v23 release → single owner-approved v23 graphics test. No owner action before signed release. Protect stable Portal, existing experimental app data, games/saves, user prefixes/rootfs, consumed one-shots. Estimate **40%** pending actual pixel+frame success.

## 2026-11-23 16:32 UTC — signed Meteorite Alpha v22 build 1203 PUBLISHED; Galaxy graphics test is P0 gate

- **Real delivery:** [Official Android run 45216315455](https://github.com/rgarn023/CharoitePortal/actions/runs/45216315455) **SUCCESS** including exact v22 native artifact cohort, Gradle, final asset verification, persisted APK signer, upload and official publication job. [Release `charoite-next-vc1203`](https://github.com/rgarn023/CharoitePortal/releases/tag/charoite-next-vc1203) **PUBLISHED** from source commit `3a717db8` at 2026-11-23 16:31:20 UTC, signed APK SHA256 `6d6db6989d1153f9c17b43d715ae3fd59c5784e10df0771ffff1c693b506795b`, sources ZIP included. Native provider [45211800904](https://github.com/rgarn023/CharoitePortal/actions/runs/45211800904) + postbuild [45213004200](https://github.com/rgarn023/CharoitePortal/actions/runs/45213004200) SUCCESS.
- **P0 owner action YES:** update existing experimental `com.charoitx` *in app* to build **1203**, then run **one** NEW isolated v22 x64 360×220 graphics test. Capture Windows client + screen dual GetPixel exit status (15/16/17/42), native real scaled target detection, native GDI buffer post and Android TextureView updated-frame evidence. If failed, preserve first result without retry.
- **Following implementation:** if scaled target is confirmed but no native post, focus WineAndroid lock/post; if still no Android target, trace Win32u surface allocation and actual driver registration; if pixels pass but Android child frame absent, focus Android TextureView linkage. Do not claim runtime success based on APK signing alone.
- **Preserve:** v1–v21 historical tests permanently consumed; no uninstall/clear or stable `com.charoite`, games/saves, rootfs, user prefixes changes. Overall 1.0 estimate **40%** until graphics proof. Historical archive source audit is a separate blocker.

## 2026-11-23 16:26 UTC — v22 native provider/postbuild PASS, signed APK integration merged and running

- [Source-pinned v22 native provider 45211800904](https://github.com/rgarn023/CharoitePortal/actions/runs/45211800904) **PASS**; [postbuild 45213004200](https://github.com/rgarn023/CharoitePortal/actions/runs/45213004200) **PASS**. Exact same-commit artifact IDs + GitHub SHA: Java host #14838255023 `7d871248c53a610ba27fbc9e252a3af25d5877febbc5d4878db798ba16f7ba00`, display #14836507866 `0912eaf81f3c6e574b5f5bb0a0d1c9783956dc7dab3b14c00dae563bca88717b`, Explorer #14836598137 `e41ef0bb37b32f2b89c66f7ae0d8fe732fc0568b9c5b390a17e4c4883ff0bf57`.
- [PR #67](https://github.com/rgarn023/CharoitePortal/pull/67) merged `3a717db8`, strict signed APK v22 provenance and native driver quartet byte-match staging, updated static test assertions; [CI #45216102686](https://github.com/rgarn023/CharoitePortal/actions/runs/45216102686) **PASS**.
- [Official Meteorite Alpha Android v22 run 45216315455](https://github.com/rgarn023/CharoitePortal/actions/runs/45216315455) **RUNNING** at entry; package Gradle/signing/release not yet verified. Do not claim APK ready.
- **Next P0:** inspect staged asset hashes, build and signing, then official immutable public release. Only then ONE opt-in Galaxy x64-window **v22** test with real GDI driver target, Windows client+screen GetPixel, and Android frame checkpoint. **v1–v21 consumed; never rerun or clear**. Stable Portal, games/saves, prefixes/rootfs preserved. Owner action NO. Overall 1.0 estimate **40%** until phone graphics proof.

## 2026-11-23 16:02 UTC — v22 scaled Android GDI driver handling merged; native provider in progress

- **Device proof:** v21 signed build 1198 exit **15**, registered 360×220 HWND 0x2003e; rearm ran but current GDI backend check still failed, no real buffer/Android frame. v1–v21 one-shot tests permanently consumed; never rerun/reset/delete.
- **Functional change MERGED:** [PR #66](https://github.com/rgarn023/CharoitePortal/pull/66), [commit 495af7a0](https://github.com/rgarn023/CharoitePortal/commit/495af7a054be51118d6794789fe3b33e06a14843), native Win32u target-ref helper unwraps DPI `scaled_surface` only to verify exact Android driver; pixel painting/flush still runs through original scaled surface. Dummy/offscreen fail closed; previous single rearm and strict dual Win32 + Android frame success remain. New create-only private v22 scratch, v22→v1 read-only log. [Source CI 45211737407](https://github.com/rgarn023/CharoitePortal/actions/runs/45211737407) PASS.
- **P0 compilation:** [Wine29 provider 45211800904](https://github.com/rgarn023/CharoitePortal/actions/runs/45211800904) RUNNING on merged source; v22 native ELF/PE and matched trio NOT yet verified. No signed v22 release/phone evidence.
- **Next:** real provider compile → source-matched Java host/display/Explorer ZIP hash + inner manifests → signed experimental-only release → ONE owner-authorized v22 Galaxy graphics test. Owner action NO now. All stable/app data and archived scratch protected. Overall 1.0 readiness estimate **40%**.

## 2026-11-23 16:00 UTC — P0 real DPI-scaled Win32u driver target recognition (v22); v21 consumed

- **Device v21:** signed 1198 one-shot exit **15**; real HWND `0x2003e` 360×220 registered, native rearm ran but reported missing Android GDI surface after rearm; no Win32 purple pixels/native-post/Android child frame. **Never rerun v1–v21** or clear app data.
- **More precise source hypothesis:** pinned Win32u `dce.c` can use `scaled_surface_funcs` wrapper above the actual Android driver. v20/v21 compare only outer `surface->funcs`, so falsely treating a scaled target as missing is plausible but not yet runtime proven.
- **Implemented v22 source candidate:** check a referenced *underlying driver* via new Win32u helper, accept only exact native Android `android_surface_funcs`, flush through original scaled wrapper; keep single rearm fallback on real missing backend; never fill fake pixels or alter strict dual Windows and Android updated-frame gates. New create-only `v22` private scratch and v22→v1 readonly latest log fallback. [Static 45211363489](https://github.com/rgarn023/CharoitePortal/actions/runs/45211363489) **PASS**; native provider not yet built.
- **Next P0:** merge source → pinned native provider compile and exact hash publication → stage matched native trio in signed experimental APK → ONE opt-in v22 Galaxy test. Source-audit historical-archive failure separate. No owner action now, preserve stable/experimental apps, prefixes, saves, games, rootfs, consumed tests. 1.0 readiness estimate **40%** until real frame.

## 2026-11-23 15:05 UTC — P0 v21 signed released, ONE fresh Galaxy graphics check needed

- **Signed experimental APK verified:** GitHub [Actions #45200139822](https://github.com/rgarn023/CharoitePortal/actions/runs/45200139822) **SUCCESS**. v21 native host staging, Android Gradle, APK signing identity, in-APK verification and official publication job passed. [Immutable Meteorite Alpha build 1198](https://github.com/rgarn023/CharoitePortal/releases/tag/charoite-next-vc1198) published at 15:04:36 UTC from commit `d398823e`, APK SHA256 `6359029446aec741f7dc0441726057c1431d495ddcd3c51fd969acae5ceee208` (466620432 bytes), LGPL ZIP included.
- **Owner action YES, once:** Existing `com.charoitx` System → Check for updates → Update in app → approve Android over-install of 1198, then ONE private v21 x64 360×220 purple-window test. Capture exit status (15/16/17/42), actual visible pixels/Android frame callback and bounded latest native log (v21 rearm/attached/posted markers). Do not rerun v1–v20 or v21 after first use.
- **Next source work:** based on v21 result distinguish failed Win32u rearm (still dummy/no Android GDI), attached GDI but no real buffer post, Win32 pixel failure, or Android TextureView update/composition failure. Do not claim success from native compilation alone. `uxtheme.dll c0000135` and Explorer ioctl `c0000034` tracked but not proven root causes.
- **Safety:** no uninstall, clear, delete, scratch reuse, direct Wine/SCM execution, or stable Portal/game/rootfs/prefix changes. Overall estimated 40% until actual Android graphics proof.

## 2026-11-23 15:00 UTC — v21 native GDI rearm provider compiled, official signed build running

- **Device v20:** native window registered, actual Android GDI surface missing on refresh; 360×220 HWND 0x2003e, both pixel checks exit 15; no real post/TextureView frame. v20 scratch permanently consumed; no repeats or deletes.
- **Functional source:** [PR #63](https://github.com/rgarn023/CharoitePortal/pull/63) merged 55a626f6, one guarded rearm via native SetWindowPos only if non-Android surface; strict real DIB gate. [Native provider 45198706088](https://github.com/rgarn023/CharoitePortal/actions/runs/45198706088) **SUCCESS**, Java host #14830427285, display #14830207787, Explorer #14830162796 from exact source commit; all artifact metadata SHA256 retrieved.
- **Test reservation:** [PR #64](https://github.com/rgarn023/CharoitePortal/pull/64) merged 5e139170, NEW v21 scratch/fail-closed mkdir, v21→v1 old-log fallback; static [45199220477](https://github.com/rgarn023/CharoitePortal/actions/runs/45199220477) PASS.
- **APK integration:** [PR #65](https://github.com/rgarn023/CharoitePortal/pull/65) merged d398823e with verified v21 source-run/digest pins, inner SHA256SUMS, four real native binary identity gate; static [45199995818](https://github.com/rgarn023/CharoitePortal/actions/runs/45199995818) PASS. [Official signed experimental build 45200139822](https://github.com/rgarn023/CharoitePortal/actions/runs/45200139822) RUNNING; do not claim release until signing and publication succeed.
- **Next P0:** verify green Android signing & immutable public release → request ONE owner-approved in-app update and v21 test; inspect GDI backend rearm, real buffer post and Android child frame + Win32 dual GetPixel. uxtheme/Explorer device warnings separately tracked. No owner action now, preserve all data. 1.0 readiness estimate **40%** until phone graphics proof.

## 2026-11-23 14:55 UTC — v21 real GDI surface recovery and private one-shot ready; native provider building

- **Device root clue:** Owner's v20 Galaxy (signed 1193) had registered Android HWND/TextureView 360×220 but native replay found a non-Android/default GDI surface; both Win32 pixel gates failed **exit 15**, no posted native or Android frame proof. v20 one-shot CONSUMED; no repeat, deletion or data reset.
- **Actual code merged:** [PR #63](https://github.com/rgarn023/CharoitePortal/pull/63) [55a626f6](https://github.com/rgarn023/CharoitePortal/commit/55a626f63f63c2bbcd9e2ca8f9eb3a82178936ad) guarded SetWindowPos surface rearm + real repaint + existing dirty DIB replay. Explicit v21 patch tests [45198438430](https://github.com/rgarn023/CharoitePortal/actions/runs/45198438430) PASS. Native provider [45198706088](https://github.com/rgarn023/CharoitePortal/actions/runs/45198706088) compiling; no native release proof yet.
- **Next private test isolation merged:** [PR #64](https://github.com/rgarn023/CharoitePortal/pull/64) [5e139170](https://github.com/rgarn023/CharoitePortal/commit/5e1391705b043a6fd2d2176abc2123f99f53d5bd), new v21 x64 window scratch and v21→v1 read-only log fallback, [CI 45199220477](https://github.com/rgarn023/CharoitePortal/actions/runs/45199220477) PASS. Older private scratch untouched.
- **P0 next:** verify source-built Wine29 v21 host/display/Explorer outputs and inner SHA256SUMS; repin experimental-only APK with exact provenance, run Android signing, verify official in-app update, request one Galaxy v21 result only after release. Track `uxtheme.dll` and separate Explorer device-open errors without conflating them with the missing surface. Owner action NO. Overall readiness estimate **40%** until real graphics proof.

## 2026-11-23 14:50 UTC — v20 real native GDI surface missing, isolated v21 candidate PR #63

- **Galaxy v20 on signed 1193:** 360×220 HWND 0x2003e registered and refresh handler executed, but `Wine29 native replay HWND 0x2003e has no Android GDI surface` logged. Win32 dual GetPixel **exit 15**, no proven Android frame or successful native buffer post. v20 one-shot **CONSUMED**, never rerun or clear.
- **P0 implementation:** [PR #63](https://github.com/rgarn023/CharoitePortal/pull/63) source-only guarded real GDI backend rearm through Win32u SetWindowPos (without geometry/Z-order/activation changes), re-check `android_surface_funcs` before real bitmap replay, preserve all failure gates; pending static validation and provider compile.
- **Next:** PR source tests → native provider PE/ELF compile → source-matched host/display artifact pinning → fresh v21 test isolation and signed experimental release → ONE opt-in owner phone test. No further v20 tests. uxtheme missing and Explorer WineAndroid device-open warnings tracked separately, not yet proven root causes.
- Owner action **NO** now; preserve stable Portal, all games/saves, rootfs, prefixes, archived one-shots. Estimated v1.0 readiness **40%** pending real on-device graphics.

## 2026-11-23 14:37 UTC — P0 signed Meteorite Alpha 1193 v20 RELEASED, Galaxy proof next

- **Delivery confirmed:** [official signed build 45113103826](https://github.com/rgarn023/CharoitePortal/actions/runs/45113103826) **SUCCESS** including native v20 byte cohort, Android Gradle, signing, APK assets, official publish job; [immutable public build 1193](https://github.com/rgarn023/CharoitePortal/releases/tag/charoite-next-vc1193) **PUBLISHED** from merge `67c2787c` with signed APK and LGPL sources attached (GitHub SHA256 `f5a9ca07d72cf958fd66ca49ded05bf8024e2772a9f85f23be42aa7ddc24ae5a`).
- **Next P0 owner action YES:** in existing `com.charoitx`, System → Check for updates → Update in app to 1193; ONCE execute brand-new private v20 x64 window test, report purple window visibility, Win32 exit 15/16/17/42, Android frame/update checkpoint and, if failure, last bounded Wine29 log including real native `GDI buffer posted` marker. No v1–v19 reuse.
- **Post-test P0 implementation:** if no Win32 purple pixel, isolate GDI paint and native flush/queue based on evidence; if Win32 pixels pass but no Android updated frame, fix Java TextureView/native buffer integration. Do not claim runtime success based on APK signing alone.
- **Preservation:** stable Portal, games/saves, user prefixes/rootfs and all historical scratch untouched. Completion estimate **40%** pending on-device graphics proof; historical source-archive audit failure separate.

## 2026-11-23 04:40 UTC — v20 signed packaging gates green; Android Gradle step underway

- [Signed run 45113103826](https://github.com/rgarn023/CharoitePortal/actions/runs/45113103826): verified v20 artifact provenance/ZIP hashes/inner checksums/four matching native binaries at **successful** `Stage verified Wine29 Java host assets`; version assignment PASS. `Build integrated Windows runtime preview` IN PROGRESS. No signed APK/public release or real Galaxy frame proof claimed.
- Provider [45112110313](https://github.com/rgarn023/CharoitePortal/actions/runs/45112110313), postbuild [45112714985](https://github.com/rgarn023/CharoitePortal/actions/runs/45112714985), main static [45113103822](https://github.com/rgarn023/CharoitePortal/actions/runs/45113103822): PASS. Native graphics replay and packaging PRs #60/#61/#62 merged.
- **P0:** finish Android Gradle/signing/release verification, then ONE owner-authorized private v20 Galaxy graphics run. Preserve old one-shots and all user data. No user action yet; overall **40%** until actual pixels + Android frame.

## 2026-11-23 04:39 UTC — v20 native source packaged into running signed experimental pipeline

- **Merged:** [PR #62](https://github.com/rgarn023/CharoitePortal/pull/62), [commit 67c2787c](https://github.com/rgarn023/CharoitePortal/commit/67c2787c69ec653156b391b12f781ed3f1d0bb3b), source-matched Wine29 v20 host/display/Explorer pinning with exact provenance/digest and native byte-comparison checks. PR static CI [45113025338](https://github.com/rgarn023/CharoitePortal/actions/runs/45113025338) PASS. Provider [45112110313](https://github.com/rgarn023/CharoitePortal/actions/runs/45112110313) and postbuild [45112714985](https://github.com/rgarn023/CharoitePortal/actions/runs/45112714985) PASS.
- **Running:** Signed experimental Android [45113103826](https://github.com/rgarn023/CharoitePortal/actions/runs/45113103826) triggered by explicit `[next-apk] [wine29-display]` merge message. No proof of signed release or device graphics yet. Historical archive audit separately blocked on upstream archive.
- **Next P0 gate:** verify integrated native byte-cohort + Java build + Android signing + release publication; after that, one approved owner Galaxy v20 display test for both strict Windows purple pixel gates and Android frame callback. If fail, use new native buffer-post instrumentation to isolate GDI queueing. Do not repeat v1–v19.
- **Owner action NO.** Preserve stable Portal, apps, games/saves, prefixes/rootfs, historical tests; overall readiness estimate **40%** pending phone rendering proof.

## 2026-11-23 04:38 UTC — v20 source-matched host/display/Explorer provider PASS, APK integration PR #62

- **Real implementation complete in source:** [native PR #60](https://github.com/rgarn023/CharoitePortal/pull/60) replay flushes existing GDI bitmap after visible native refresh; [test PR #61](https://github.com/rgarn023/CharoitePortal/pull/61) reserves a new one-shot v20 directory and log fallback. Native provider [45112110313](https://github.com/rgarn023/CharoitePortal/actions/runs/45112110313) and postbuild [45112714985](https://github.com/rgarn023/CharoitePortal/actions/runs/45112714985) **SUCCESS**; exact v20 host/display/Explorer metadata hashes and source-run identity retrieved.
- **APK integration:** [PR #62](https://github.com/rgarn023/CharoitePortal/pull/62) pins all three v20 artifacts, adds fail-closed source/run provenance and digest gate, preserves ZIP/internal SHA checks and four independent display binary comparisons. Updated existing stale artifact-ID tests. Static CI latest attempt pending; no signed v20 release yet.
- **Priority P0:** green source/static verification → merge `[next-apk] [wine29-display]` → signed Meteorite Alpha release → one owner-approved Galaxy v20 check for both Win32 purple GetPixel gates and Android frame callback. Historical source-audit archive remains unrelated external blocker.
- **Safeguards:** no stable Portal touch, no install/clear/phone action, no scratch reuse. Overall 1.0 estimate remains **40%** until physical rendering proof. Owner action **NO**.

## 2026-11-23 04:34 UTC — v20 native bitmap replay built in source, cross-build pending

- **Galaxy v19:** 360×220 window and native redraw handler confirmed executed, yet exit 15 means neither Windows pixel matched and there was no Android updated frame. No v19 reruns.
- **Real native fix:** [PR #60](https://github.com/rgarn023/CharoitePortal/pull/60) merged: on visible CPU HWND surface-refresh, flush the real previously painted Wine GDI surface once; explicit posted-buffer success marker; no artificial pixel fill or weakened success gate. Native provider [45112110313](https://github.com/rgarn023/CharoitePortal/actions/runs/45112110313) compiling ARM64 modules after source checks passed.
- **Isolation:** [PR #61](https://github.com/rgarn023/CharoitePortal/pull/61) merged fresh v20 scratch and v20→v1 log fallback; [static 45112260679](https://github.com/rgarn023/CharoitePortal/actions/runs/45112260679) PASS. Separate Debug APK [45112260727](https://github.com/rgarn023/CharoitePortal/actions/runs/45112260727) FAILED due Maven Central HTTP 429 dependency throttling, not verified Java code failure.
- **Next:** verify provider and matched native host/display/Explorer SHA256SUMS; pin immutable artifact IDs/digests into experimental signed Android workflow; publish and obtain one v20 Galaxy test. No phone action now. Overall estimated 40%; stable Portal, games, saves, user prefixes/rootfs and v1–v19 tests untouched.

## 2026-11-23 04:29 UTC — Native GDI buffer replay v20 candidate, v19 consumed

- **Galaxy v19 result:** Native `WM_ANDROID_REFRESH` executed for hwnd 0x2003e after 360×220 surface registration; Windows pixel gate still exit 15 (neither client nor screen purple); no Android updated-frame evidence. The native refresh request alone did not fix painting. Do not rerun v19 or earlier one-shot scratch.
- **Implemented source-only:** A fail-closed WineAndroid patch now obtains the real current `window_surface` on that native-refresh event, checks `android_surface_funcs`, marks the real bitmap dirty and calls `window_surface_flush` once. Success trace distinguishes actual native buffer post; never fabricate pixel results or modify games/prefixes. Integrated into fresh native-provider CI with strict tests, before any APK.
- **Next:** static checks → native ARM64 PE / AArch64 ELF source-build and matching ZIP/inner binary hashes → new private v20 scratch with fresh signed experimental APK → one Galaxy test. No new phone test yet. Overall v1.0 readiness estimated 40%.

## 2026-11-23 04:20 UTC — Meteorite Alpha build 1188 published; on-device v19 graphics pending

- **Galaxy prior v18:** Exit 15 = neither Windows client nor screen pixel purple despite 360×220 native surface registration; no Android frame-update event in checkpoint. Do not repeat consumed v18 or modify earlier tests. Foreground screen-awake already works.
- **Native code implemented:** [PR #56](https://github.com/rgarn023/CharoitePortal/pull/56) requests real visible-HWND GDI redraw after Android native-surface refresh. [Provider 45105262930](https://github.com/rgarn023/CharoitePortal/actions/runs/45105262930) and [postbuild 45105717342](https://github.com/rgarn023/CharoitePortal/actions/runs/45105717342) **SUCCESS**. All matching native source/ZIP/PE/ELF SHA256SUMS independently verified; host and display driver binaries byte-identical.
- **v19 APK RELEASED:** [PR #59](https://github.com/rgarn023/CharoitePortal/pull/59) merges exact artifact pins and fail-closed native cohort check; [Android Actions 45110695253](https://github.com/rgarn023/CharoitePortal/actions/runs/45110695253) **SUCCESS**; official signed [Meteorite Alpha 1188](https://github.com/rgarn023/CharoitePortal/releases/tag/charoite-next-vc1188) published with APK. New private one-shot v19 is ready; no actual Galaxy test yet. Duplicate PR #58 closed.
- **One action needed:** Owner updates in-app to 1188 and runs one isolated v19 window test. Record Win32 15/16/17/42 status, Android presentation frame checkpoint, and native log on failure. If still 15, work on native GDI dirty flush/queue after surface registration, not repeated desktop-only repaints.
- **Preservation/progress:** Stable Portal, games, saves, user prefixes/rootfs, all v1–v18 scratch untouched. Approximate v1.0 readiness remains 40%.

## 2026-11-23 — Verified v19 native driver candidate packaging

- **Native fix already merged:** [PR #56](https://github.com/rgarn023/CharoitePortal/pull/56) requests GDI redraw after visible CPU HWND receives Android native surface. [PR #57](https://github.com/rgarn023/CharoitePortal/pull/57) stages fresh isolated v19 one-shot. Duplicate PR #58 closed. v18 owner test exited 15 with no updated Android frame.
- **Provider + postbuild GREEN:** [45105262930](https://github.com/rgarn023/CharoitePortal/actions/runs/45105262930) and [45105717342](https://github.com/rgarn023/CharoitePortal/actions/runs/45105717342). Downloaded and verified artifact archives and internal SHA256SUMS: native host 14786954701, Explorer 14786854846, display 14787417115. Native host and separate display binaries **byte-identical**.
- **Next candidate:** `fix/wine29-v19-native-artifact-pins` repins exact output hashes into the experimental official APK workflow, verifies display cohort matches native host, preserves strict v18 GDI repaint Windows fixture and makes a *new* v19 scratch. Source-only CI, signed Android APK and device runtime pending; do not yet call v19 released.
- **Safety:** Do not access stable Portal or wipe games, saves, rootfs, user prefixes or prior tests. Estimated completion 40%.

## 2026-11-23 — v19 native provider build, source implemented

- **v18 Galaxy failure:** registered window and texture but exit 15 (neither Win32 client nor desktop screen purple); no Android updated frame. Do not reuse v18.
- **Code merged:** [PR #56](https://github.com/rgarn023/CharoitePortal/pull/56) adds visible-HWND native surface-refresh invalidation / GDI repaint; preserves GL and stringent pixel proof. [Provider run 45105262930](https://github.com/rgarn023/CharoitePortal/actions/runs/45105262930) running, patch checks passed and ARM64 module compilation underway; not yet a driver build success.
- **Isolation merged:** [PR #57](https://github.com/rgarn023/CharoitePortal/pull/57) reserves distinct v19 scratch and latest-log recovery, preserving v1–v18, static CI passed. No APK release yet.
- **Next:** verified source-matched ARM64 PE + ELF and Java host hashes → new signed experimental APK → one owner-approved Galaxy v19 runtime test. Overall ~40%. Do not touch stable Portal, games or prefix data.

## 2026-11-23 — Native GDI refresh fix and isolated v19 preparation

- **P0 new native fix:** [PR #56](https://github.com/rgarn023/CharoitePortal/pull/56) merged; after Android native-window registration, visible CPU HWND now requests actual `NtUserRedrawWindow`, not just stale-surface exposure. Native provider [CI 45105262930](https://github.com/rgarn023/CharoitePortal/actions/runs/45105262930) in progress; patch/source tests pass, ELF/PE not yet verified.
- **Fresh test only:** `v19` one-shot private scratch staged, older v1–v18 preserved and read-only. No v19 APK released, no phone action.
- **Next:** verify provider outputs + matching Java host/Explorer ELF/PE digests before updating signed experimental APK. Require one opt-in v19 Galaxy test to distinguish HWND drawing vs Android TextureView frame. Overall 40% estimated.

## 2026-11-23 — Native surface refresh repaint after repeated Galaxy exit 15

- **Latest user report:** After 1183 test request, another 360×220 visible, registered Android window and exit **15: neither Windows pixel matched**; no Android frame-update event. Screenshot does not show build number. Avoid rerunning any possibly consumed v18 scratch.
- **New actual WineAndroid code change:** Pinned `WM_ANDROID_REFRESH` CPU path now exposes surface **and** requests one real visible-HWND GDI invalidation/update after native surface registration. Previous test EXE-only redraw has not worked; this modification targets the native driver ordering. Keep OpenGL path and strict readback gates unchanged.
- **CI:** Source-only `patch_android_refresh_redraw.py` with exact-match tests, integrated into isolated [Wine29 provider workflow](https://github.com/rgarn023/CharoitePortal/actions/workflows/wine29-first-provider-crossbuild.yml). Native PE/ELF build is pending, **not a verified graphics fix**.
- **Next:** pass CI, inspect compiled driver and matching Java host, package only to a fresh experimental v19 signed release, obtain at most one owner-approved test. No stable Portal data touched; overall readiness estimate stays 40%.

## 2026-11-23 01:42 UTC — Meteorite Alpha build 1183 signed and released

- **Owner-confirmed v17:** 360×220 native window surface reached Android, but neither Win32 client nor screen pixel purple. Exit 15, no Android frame-update checkpoint. v17 consumed; do not repeat.
- **Implemented GDI repair attempt:** Bounded direct HWND client paint on attempts 0/20/60 preserves WM_PAINT and independent purple GetPixel checks. [Desktop Wine 45095286821](https://github.com/rgarn023/CharoitePortal/actions/runs/45095286821) **SUCCESS** with strict exit 42.
- **Official signed experimental release:** [Meteorite Alpha 1183](https://github.com/rgarn023/CharoitePortal/releases/tag/charoite-next-vc1183) published after [Android 45095546802](https://github.com/rgarn023/CharoitePortal/actions/runs/45095546802) **SUCCESS** including signing and publication. New private v18 only, all v1–v17 scratch and old binaries intact. No Galaxy v18 test yet.
- **Next owner gate:** Normal in-app update to 1183 and one v18 window test. Capture Android frame history, Windows 15/16/17/42 exit and last native log on failure. If still 15 with no Android callback, work on underlying native window surface and GDI flush/queue.
- **Stable/safety:** No touch to stable Portal, games, saves, rootfs or user prefixes. Estimated 40% overall readiness until new device evidence.

## Current 2026-11-23 — Galaxy v17 fail and v18 native painting recovery

- **Owner v17:** Status 15 = neither client nor desktop screen pixel purple, despite visible 360×220 window, Android TextureView availability and native surface handoff. No updated Android frame event. v17 consumed; NO reruns.
- **P0 implementation:** [PR #54](https://github.com/rgarn023/CharoitePortal/pull/54) merged, direct GetDC(hwnd)/FillRect/GdiFlush bounded paint fallback. [Desktop Wine 45095286821](https://github.com/rgarn023/CharoitePortal/actions/runs/45095286821) PASS strict both pixels exit 42; exact artifact ZIP and PE hashes verified.
- **P0 Next APK:** [PR #55](https://github.com/rgarn023/CharoitePortal/pull/55) merged, verifies binary and stages fresh v18 scratch in experimental-only app. Static [45095495656](https://github.com/rgarn023/CharoitePortal/actions/runs/45095495656) PASS. Signed [Android workflow 45095546802](https://github.com/rgarn023/CharoitePortal/actions/runs/45095546802) IN PROGRESS, release pending.
- **Then:** only after official signed release, one Galaxy v18 test; check both Win32 status and Android frame history. If no frame still, trace GDI surface allocation/dirty flush and native buffer queue in pinned driver; avoid useless repeat phone diagnostics. Stable Portal and user data preserved. Estimated 40%.

## 2026-11-23 01:38 UTC — Next release candidate v18 GDI paint recovery

- **Verified owner result v17:** Exit **15**, neither Windows client nor screen DC purple. Android 360×220 surface registered but no frame-update checkpoint. Do not repeat v17.
- **Actual source change:** [PR #54](https://github.com/rgarn023/CharoitePortal/pull/54) merged, bounded Windows GDI GetDC/FillRect/GdiFlush recovery only 3/100 attempts, preserves strict dual-pixel proof.
- **Desktop Wine** [45095286821](https://github.com/rgarn023/CharoitePortal/actions/runs/45095286821) **SUCCESS**, exact verified source-built fixture artifact ZIP sha256 `05f4d80c56312ef9fdd567cce61c3c939e21b047a5bf9a3ec469c6c6545e08c8`, PE sha256 `80c1df49ed02b61aa4bf479b7fc6805a258a24e1559cf7e0408a19c1a72eb670`.
- **Experimental candidate:** source stage and isolated **v18** scratch; signed Android build and Galaxy verification **PENDING**. Next: source tests → signed APK + hashes → one Galaxy v18 test, preserve all history. Estimated 40%.

## 2026-11-23 01:33 UTC — v17 failure directs direct GDI repaint recovery

- **On-device v17 verified:** hwnd 0x2003e 360×220 visible/drawable, Android `SurfaceTexture` available, WineAndroid surface registered. **Exit 15 = neither Windows client nor desktop screen pixel matched**. No reported Android frame-update event. Do not reuse v17.
- **P0 implementation:** Source-only x64 GUI fixture now retries direct `GetDC(hwnd)`/GDI `FillRect` on bounded attempts 0, 20, 60, alongside existing WM_PAINT/UpdateWindow path. Never bypass the independent two-purple-pixel + visible-window exit 42 gate. Desktop CI pending.
- **Then:** prove desktop build and hashes, new v18 one-shot scratch, signed separate experimental release, one opted-in Galaxy test. If failure persists, focus WineAndroid `pCreateWindowSurface`/GDI dirty flush and buffer queue rather than reiterating generic logs. Overall readiness ~40%; no stable/user data touched.

## 2026-11-23 00:51 UTC — Public build 1179 signed, v17 Galaxy evidence required

- **Screen awake confirmed:** owner reports no sleep while active in experimental Portal; foreground-only `FLAG_KEEP_SCREEN_ON` feature is working on Galaxy.
- **Desktop source proven:** x64 dual-readback fixture passed [Wine run 45090425972](https://github.com/rgarn023/CharoitePortal/actions/runs/45090425972) with exit 42 and verified ZIP/PE SHA-256 artifact hashes.
- **Experimental release confirmed:** [Meteorite Alpha 1179](https://github.com/rgarn023/CharoitePortal/releases/tag/charoite-next-vc1179) published with signed APK, [Android Actions 45090730363](https://github.com/rgarn023/CharoitePortal/actions/runs/45090730363) **SUCCESS** (build and publication). Includes **fresh private v17 window test**, Android 20-event presentation record, and 15/16/17/42 diagnostics. APK installation/on-device graphics are **not** yet verified.
- **Next (owner action):** one normal in-app update and one isolated v17 test; send Wine29 display check and v17 window log. No repetitive phone testing. If client-only purple (16), focus screen readback/compositing; if neither (15), focus paint/flush and whether Android receives a posted frame.
- **Safety and readiness:** v1–v16 scratch, stable Portal, user games/saves/prefixes/rootfs untouched; v1.0 readiness estimated ~40%.

## 2026-11-23 00:47 UTC — v17 fixture packaged in source, full Android CI running

- **No sleep:** foreground keep-screen-on behavior observed successful by owner on Galaxy.
- **Exact fixture:** [desktop run 45090425972](https://github.com/rgarn023/CharoitePortal/actions/runs/45090425972) **SUCCESS**; artifact ZIP `f82c963c8de53429c889c6338c27e1091889838e96e2bed0403b0973bbf5c226`; PE `c8f19ccfc4804029837589def8c500d1f41ff071d2f91153dc6b8aff66b5f727`. Strict exit 42 still requires client+screen readback and visible HWND.
- **v17 integration:** [PR #53](https://github.com/rgarn023/CharoitePortal/pull/53) merged [4080e5fa](https://github.com/rgarn023/CharoitePortal/commit/4080e5faa9f78ac873f5b74525169b57b124e731); bounded Android frame events and exit 15/16/17 explanation, new private one-shot v17 only. [Static run 45090684361](https://github.com/rgarn023/CharoitePortal/actions/runs/45090684361) **PASS**; [signed Android run 45090730363](https://github.com/rgarn023/CharoitePortal/actions/runs/45090730363) **RUNNING**. Do not claim a release or Android purple pixels yet.
- **Next:** verify full build and release; one owner-approved v17 Galaxy test; use separate Android texture evidence to distinguish actual presentation. Preserve all consumed scratch. Estimated completion 40%.

## 2026-11-23 00:45 UTC — v17 discriminating graphics gate

- **Owner-confirmed UX:** no-sleep while foreground in Meteorite Alpha works on Galaxy. No further UX change needed.
- **Verified desktop fixture:** [Wine CI 45090425972](https://github.com/rgarn023/CharoitePortal/actions/runs/45090425972) **SUCCESS**, strict dual-pixel exit 42. Artifact 14780807305 ZIP digest `f82c963c8de53429c889c6338c27e1091889838e96e2bed0403b0973bbf5c226`, internal PE `c8f19ccfc4804029837589def8c500d1f41ff071d2f91153dc6b8aff66b5f727` independently verified.
- **In progress Android v17:** Pin both hashes into experimental signed workflow, launch from **fresh private v17** scratch, collect bounded Android TextureView event history, and give diagnostic meanings for exits 15 (neither pixel), 16 (client only), 17 (screen only), 42 (both). Strict pass remains unchanged. Android CI and Galaxy runtime not yet verified.
- **Next:** green source-only tests → signed APK → single authorized v17 Galaxy check. No historical scratch reuse or stable Portal data access. Overall 1.0 estimated 40%.

## 2026-11-23 00:41 UTC — Galaxy confirmation and discriminating paint fixture

- **Confirmed device UX:** Owner reports "No sleep" — Meteorite Alpha foreground screen awake works on Galaxy; no need to change device power settings.
- **P0 rendering:** 360×220 window creation and surface registration observed; native posted purple frame remains unverified. Do not count this as a graphics pass.
- **Source-only next test:** x64 fixture now samples HWND client DC and desktop DC separately. Exit 42 still requires both purple and visible; exits 15/16/17 identify neither/client-only/screen-only. Desktop Wine CI must pass before new pinned fixture artifact is staged in fresh v17 scratch. Do not rerun any previously executed one-shot scratch.
- **Overall:** ~40% estimated.

## 2026-11-23 00:35 UTC — Build 1175 signed and released, Galaxy test pending

- **P0 screen awake RELEASED in experimental Next:** [Meteorite Alpha 1175](https://github.com/rgarn023/CharoitePortal/releases/tag/charoite-next-vc1175), [Actions 45089079910](https://github.com/rgarn023/CharoitePortal/actions/runs/45089079910) **SUCCESS**. Foreground activity `FLAG_KEEP_SCREEN_ON` enabled, cleared on pause, no persistent wake lock. Actual device behavior pending.
- **P0 rendering v16 RELEASED, not runtime verified:** Verified new WineAndroid host/Explorer assets packaged with exact ZIP hashes; fresh private window-v16 test avoids historical scratch. One owner-authorized Galaxy test needed; obtain screenshot/exit and last bounded v16 log. Previous evidence shows 360×220 native surface registration but exit 15, not a purple-pixel pass.
- **Next after device evidence:** If no Android `TextureView` frame callback, trace native `android_surface_flush`, buffer lock/post error status and WM_PAINT. If Android RGB is purple yet Win32 screen-DC GetPixel remains invalid, separate presentation pass from readback failure; never mark game rendering complete without visible pixels.
- **Progress:** estimated v1.0 40%. Stable Portal, user data and prior scratch untouched.

## 2026-11-23 00:30 UTC — Merged screen-awake and v16 native driver

- **P0 foreground screen awake:** [PR #51](https://github.com/rgarn023/CharoitePortal/pull/51) merged as [d873786d](https://github.com/rgarn023/CharoitePortal/commit/d873786d86145b24ebba737af2c34e03a3d3a671). Experimental-only `CharoiteNextAwakeApplication` keeps each resumed Charoite activity awake and clears flag on pause. No background wake lock; stable Portal unchanged.
- **P0 native graphics:** Matched Wine29 host and Explorer assets from successful provider [45084634107](https://github.com/rgarn023/CharoitePortal/actions/runs/45084634107) have been repinned by exact ZIP SHA-256; the next test uses fresh **v16** scratch, preserving consumed v15. No purple screen readback is yet verified on device.
- **Tests:** Static [45089079934](https://github.com/rgarn023/CharoitePortal/actions/runs/45089079934) **SUCCESS**. Signed [Android 45089079910](https://github.com/rgarn023/CharoitePortal/actions/runs/45089079910) **RUNNING**, release not yet verified. Verify signature/install/update and native artifact hashes before requesting one v16 Galaxy test.
- **Overall:** ~40% estimated. No phone tests or game/prefix modifications in this development session.

## 2026-11-23 00:26 UTC — Next experimental release candidate

- **P0 screen awake:** [PR #51](https://github.com/rgarn023/CharoitePortal/pull/51) adds experimental-only `CharoiteNextAwakeApplication` using resumed-activity `FLAG_KEEP_SCREEN_ON` and pause-time cleanup. No background wake lock, stable package changes or settings permission.
- **P0 graphics v16:** Provider [45084634107](https://github.com/rgarn023/CharoitePortal/actions/runs/45084634107) **SUCCESS**, postbuild [45085211043](https://github.com/rgarn023/CharoitePortal/actions/runs/45085211043) **SUCCESS**. Next APK workflow repins matching host/explorer ZIP hashes from that run and stages a **fresh, non-reusable `x64-window-v16` scratch**. Desktop fixture's strict purple-pixel gate remains. Actual Android rendering **NOT VERIFIED**.
- **CI gate:** Run static contracts and signed Next-only APK build; do not claim v16 shipped until official release and APK published. Request one Galaxy v16 test after update; never repeat consumed v15.
- **Completion:** Estimated 40%; without a verified on-device purple frame, unchanged.

## 2026-11-22 — Sleep prevention and Galaxy window trace

- **Requested foreground screen-awake behavior:** experimental-only `CharoiteNextAwakeApplication` installs callbacks for every resumed Charoite activity, adds `FLAG_KEEP_SCREEN_ON`, and clears on pause. This covers main Portal/boot, setup/gameplay, and the separate Wine29 test process; no persistent wake lock or stable Portal modification. Source-only tests pending CI.
- **Rendering:** Galaxy build 1169 window test still exits **15**, after 1440×2581 desktop dimensions and x64 360×220 surface registration. Android visible purple frame and Win32 screen pixel are not verified. Do not reuse consumed v15 scratch.
- **Native driver:** [provider CI 45084634107](https://github.com/rgarn023/CharoitePortal/actions/runs/45084634107) **SUCCESS** with [postbuild 45085211043](https://github.com/rgarn023/CharoitePortal/actions/runs/45085211043) **SUCCESS**. Next graphics batch must verify pinned manifest hashes, stage the new driver into a fresh versioned experimental build, and use one authorized phone test. Build 1169 does not carry this native patch.
- **Readiness:** ~40%, not a gameplay or rendering success.

## 2026-11-22 23:42 UTC — Graphics P0 native flush work merged

- **P0 graphics:** [PR #50](https://github.com/rgarn023/CharoitePortal/pull/50) merged as [6ef18241](https://github.com/rgarn023/CharoitePortal/commit/6ef18241cf8e0e01a0f8c3fb3c1064246d22de31). Native Android CPU surface flush now fails closed on missing window, lock error, or post error, with bounded Wine WARN status. Workflow source-only offline test step PASSED. [Provider cross-build 45084634107](https://github.com/rgarn023/CharoitePortal/actions/runs/45084634107) **RUNNING**; no PE/ELF or on-device pass is claimed.
- **P0 device gate:** Signed [Meteorite Alpha 1169](https://github.com/rgarn023/CharoitePortal/releases/tag/charoite-next-vc1169) [Android 45077167201](https://github.com/rgarn023/CharoitePortal/actions/runs/45077167201) **PASSED**. Run exactly one new isolated v15 window test on owner's Galaxy when authorized, then inspect preserved Android TextureView frame sample vs strict Win32 screen-DC GetPixel. This release does *not* include source-only PR #50.
- **Independent blocker:** [Source audit 45084581615](https://github.com/rgarn023/CharoitePortal/actions/runs/45084581615) passed all source tests but its historical original artifact download failed ("no artifact matches"). Do not count entire audit as passing or rebuild/overwrite consumed scratch to compensate.
- **Next action (engineering):** Verify provider workflow compile and manifest before packaging another experimental driver update. No additional phone reruns or historical prefix modification. Estimated v1.0 readiness **40%**, not audited.

## Native Android frame flush — 2026-11-22

- **P0 Android graphics (source implementation):** The pinned Wine29 CPU `android_surface_flush` path ignored a failed `NATIVE_WINDOW_UNLOCK_AND_POST` and reported successful flush on an unsuccessful `NATIVE_WINDOW_LOCK`. A fail-closed source patch on `fix/wine29-android-surface-flush-gate` now propagates errors through FALSE and emits bounded Wine WARN markers. Exact-anchor source-only regression tests and provider-workflow integration have been committed; native provider CI / Galaxy verification are pending. Not a verified rendering fix.
- **Signed current build:** Meteorite Alpha [1169](https://github.com/rgarn023/CharoitePortal/releases/tag/charoite-next-vc1169), [GitHub Actions 45077167201](https://github.com/rgarn023/CharoitePortal/actions/runs/45077167201) PASSED. The v15 Galaxy purple-frame check has not yet been run/verified.
- **Next:** Inspect provider CI (actual artifact hashes, source patch gate, Android ELF and Windows PE), then decide whether native driver should be pinned into a new APK. Preserve strict Win32 GetPixel test and all old evidence. Never test or modify stable Portal/user data/historical scratch.
- **Overall:** 40% estimated; only increase with runtime evidence.

## Active graphics integration update — 2026-11-22

- **v15 source merged:** [PR #49](https://github.com/rgarn023/CharoitePortal/pull/49) improves Android child-window frame proof and isolates the next test in new v15 scratch. Static PR CI [45077079556](https://github.com/rgarn023/CharoitePortal/actions/runs/45077079556) passed; full [Android build 45077167201](https://github.com/rgarn023/CharoitePortal/actions/runs/45077167201) is pending.
- **Highest unblocked gate:** confirm signed build/release, then user-authorized Galaxy test of **native purple Android frame versus Win32 GetPixel(screen)**. Do not count either as passed until directly observed.
- **Estimated readiness:** 40%. No fresh device test until the release is verified; never reuse v14 or older consumed scratch.

## Current graphics priority — 2026-11-22

- **P0, actively progressing:** Galaxy v14 x64 fixture reached native Android registration of a 360×220 window; the Win32 screen-DC pixel test still exited 15. No Galaxy visual/purple-pixel pass has been verified.
- **P0, proposed on `fix/wine29-galaxy-frame-proof-v15`:** Verify actual **Android TextureView presentation** after a posted child frame, using a bounded 64×64 readback and first-frame/purple-color checkpoint. The Win32 screen-DC test remains strict and separate. Pending lightweight CI and an explicitly authorized future Galaxy test; this change is not a rendering success claim.
- **P1, if Android reports a posted nonpurple frame:** inspect the native `android_surface_flush` / buffer queue and paint path with bounded evidence rather than guessing. If Android reports purple but Win32 `GetPixel(screen)` remains invalid, investigate the screen-DC readback separately.
- **Isolation:** all source work targets experimental Meteorite Alpha. Do not reuse consumed v1–v14 window scratch or touch stable Portal, saves, prefixes, games, or rootfs. Readiness stays approximately **40%** until runtime proof improves.

# Charoite Portal — Development Queue

**Scope:** experimental Wine29 source-only provider work on `main`. Updated 2026-11-12. Queue entries are priorities, not claims of completed tests.

| Priority | Task | State | Exit evidence / next action |
| --- | --- | --- | --- |
| P0 | Verify latest five-module workflow run(s) and `batch-import-closure.json` | **WAITING FOR EVIDENCE** | Retrieve actual run ID, job conclusion, artifact manifests and import table; investigate failures with logs; do not assume pass |
| P0 | Resolve candidate PE import dependencies | **IN PROGRESS** | Track `mouhid.sys`, `hidclass.sys`, `hidparse.sys`, `winehid.sys`, `winexinput.sys`; compare external imports to verified sealed module set; distinguish unresolved imports |
| P1 | Build `mscms.dll` with pinned LCMS2 dependencies | **NOT STARTED** | Pin dependency, verify license/build, ARM64 PE header and imports in source-only CI |
| P1 | Build `winebth.sys`, `winebus.sys`, `wineusb.sys` | **NOT STARTED** | Confirm Android/Bionic Unix companion availability and build closure; PE-only output is insufficient |
| P1 | Build bounded, automated provider-closure report | **IN PROGRESS — postbuild static validation committed** | Report per-module source hashes, PE machine, ordinary/delay imports, missing providers, native companions, provenance and explicit unverified runtime |
| P2 | Integrate fully verified modules into isolated NEW Wine29 scratch | **BLOCKED** | Requires full dependency closure and owner approval for new runtime/phone test |
| P2 | Validate Wine29 prefix bootstrap, RpcSs, and installer functionality | **BLOCKED** | Requires opt-in, fresh scratch only, controlled logs and non-destructive tests |
| P3 | Portal/Next integration, UX and gameplay regression | **BLOCKED** | Requires working runtime and owner-authorized device test |

## Automated verification update (2026-11-12)
- [Postbuild workflow hardening a6b04d0](https://github.com/rgarn023/CharoitePortal/commit/a6b04d0bd0f3e7470e3886ee02dafdda0f73c746) adds read-only artifact provenance, ZIP limits, PE header/hash and candidate import-partition consistency checks. It runs on matching cross-build completion events. **Committed only; postbuild job success has not been independently verified.**
- Next: verify an actual postbuild run and its upstream artifact; investigate any failure before extending providers. No owner action required.


- [Source inventory commit 97f2504](https://github.com/rgarn023/CharoitePortal/commit/97f25042c015b7d8017add554a34a5b72823822c) adds a source-only Makefile inventory for `mscms.dll`, `winebth.sys`, `winebus.sys`, `wineusb.sys` to the existing cross-build job. **No modules compiled by this change; CI result unverified.**


- [Build probe 7065f8c](https://github.com/rgarn023/CharoitePortal/commit/7065f8c183596244f17b8e71bee82a52c8f2abf5) and [PE-header gate 91bbcc8](https://github.com/rgarn023/CharoitePortal/commit/91bbcc82b20851cae36a26f230d83ad4c33a7700) now attempt bounded source-only PE cross-builds of the four remaining providers (`mscms.dll`, `winebth.sys`, `winebus.sys`, `wineusb.sys`) in CI after the existing five-module build. Each attempt records bounded logs and only copies a candidate with a readable PE header; failures are nonblocking to preserve established evidence. **No probe run results verified yet; no added module counted as built.**

- [Probe manifest commit 47f4893](https://github.com/rgarn023/CharoitePortal/commit/47f48935fcf7c605ffa7b73c89790890734a7254) now gates each of four remaining provider build probes on actual ARM64 PE signature/machine and emits SHA-256, size, source provenance and explicit unverified closure flags. Bounded logs and per-module status are preserved. **Build execution and module success remain unverified.**

## Known evidence (do not overstate)
- [Three-module CI run #43247190822](https://github.com/rgarn023/CharoitePortal/actions/runs/43247190822) **SUCCESS**; `mouhid.sys`, `hidclass.sys` and supporting `hidparse.sys` built/inspected as ARM64 PE. Two of eight original missing provider modules source-built; **0/8 full closure verified**.
- Five-module expansion [commit 1c33328](https://github.com/rgarn023/CharoitePortal/commit/1c333282a0b32acb0f1fc3cc937b7057ef590a44). Owner screenshot suggested workflow #13 success, but run/job/artifact evidence was not independently inspected.
- [Batch import report commit 6e07661](https://github.com/rgarn023/CharoitePortal/commit/6e076612d9d40f58d2848ab7644bb2a1e3f23ab9) and [Actions summary fix 7e131c2](https://github.com/rgarn023/CharoitePortal/commit/7e131c2001e2454d531792e3557a825698bc6096) **committed, not yet run-verified**.
- [Issue #7](https://github.com/rgarn023/CharoitePortal/issues/7) enumerates original eight: `mscms.dll`, `hidclass.sys`, `mouhid.sys`, `winebth.sys`, `winebus.sys`, `winehid.sys`, `wineusb.sys`, `winexinput.sys`. `hidparse.sys` is supporting dependency.

## Session discipline
- Work through multiple safe tasks per active ChatGPT session, then update this queue and [CURRENT_HANDOFF.md](CURRENT_HANDOFF.md).
- No routine owner notifications; only ask for permission, access, APK installation, or testing when truly necessary.
- Avoid repeated source-only workflow commits merely to trigger a run. Diagnose failed runs before modifying CI.
- Never modify or access stable app data, user games/saves, consumed Wine29 generations or historical scratch.
