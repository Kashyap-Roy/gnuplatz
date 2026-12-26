# Phase 1 verification record — gnuplot engine

Date: 2026-12-26
Scope: Phase 1 only (engine, on-device sandbox, SVG preview, PNG export,
licences, proof). Phases 2–6 are not started.

This file records what was built, the exact hashes of the artefacts, the
commands used to reproduce them, the test results and the checks that could not
be performed in this environment.

## 1. Toolchain and test environment

| Item | Value |
| --- | --- |
| JDK | Eclipse Temurin 17.0.21.1+2 |
| Gradle | 8.9 (wrapper) |
| Android Gradle Plugin | 8.7.3 |
| Kotlin | 2.0.21 |
| compileSdk / targetSdk | 35 / 35 |
| minSdk | 26 (Android 8.0) |
| NDK | 30.0.16248370, LLVM prebuilt `windows-x86_64` toolchain |
| Python | 3 (native build driver) |
| Runtime test device | `Medium_Phone_API_37.0` AVD, Android 17 / API 37, x86_64, 1080×2400 |
| Instrumentation | AndroidX Test 1.7.0, Espresso 3.7.0, UiAutomator 2.4.1, Compose BOM 2024.12.01 |

Espresso 3.6.x cannot run on API 37 (`NoSuchMethodException:
InputManager.getInstance`), so the instrumented test dependencies were moved to
the 2025-era releases listed above.

## 2. Native engine provenance and build

Upstream source: gnuplot 6.0.5 tarball from
`https://sourceforge.net/projects/gnuplot/files/gnuplot/6.0.5/gnuplot-6.0.5.tar.gz/download`.

| File | SHA-256 | Size |
| --- | --- | --- |
| `third_party/gnuplot-6.0.5.tar.gz` (not committed; downloaded by script) | `73237f37f03306d68bfae133a9a50d5e9341384e198d5ab37eeca9ab534deed8` | 7.23 MiB |
| `native/gnuplot/patches/gnuplatz-sandbox.patch` | `bf16fcc9fc70892b78f81313cae3d9f41ac0ad16fbfe239d72cc13ba753c32c` | 25,647 bytes |
| `app/src/main/jniLibs/arm64-v8a/libgnuplot.so` | `e61b19d841a62f175269ac17750932c7ec16e255ca22cc4b68b690f454304355` | 1,044,824 bytes |
| `app/src/main/jniLibs/x86_64/libgnuplot.so` | `e4288d793f5c71c28cc0fdbf0a20a50c25c61e71962a3c487f94a1c3a3bcdaec` | 1,134,224 bytes |
| `app/build/outputs/apk/debug/app-debug.apk` (recorded build) | `da35b51b1ff6629550766ca340c530ee22cfbfdc07f11d056d0fe26bbba7dac` | debug APK |

The patch touches eight source files (785 insertions, 6 deletions):

- `src/sandbox.c` (new), `src/sandbox.h` (new) — sandbox constructor and wrappers
- `src/plot.c` — Android-gated `setuid` startup check
- `src/term.h`, `term/svg.trm` — SVG-only terminal set
- `src/version.c`, `src/version.h`, `src/show.c` — `GNUPLATZ sandbox build 2`
  banner and modified-version contact

`native/gnuplot/config-android.h` is applied by `native/build-gnuplot.py` when
compiling; it is not part of the source patch.

### Reproducibility check

The patch was applied to a freshly extracted, unmodified 6.0.5 tree in a
temporary directory with `git apply --check` and `git apply`, then built with:

```powershell
python native\build-gnuplot.py --source <clean-tree> --abi arm64-v8a --abi x86_64 --jobs 8
```

The clean-tree rebuild produced binaries with **identical SHA-256 hashes** to
the files in `jniLibs` (`e61b19…` arm64, `e4288d…` x86_64).
`scripts/build-native.ps1` was also run end-to-end from the repository root
(inside the project's own Git checkout) and reproduced the same binary hashes
and ELF checks. `scripts/build-native.sh` passes `bash -n` syntax checking; it
was not executed on a macOS/Linux host here.

### ELF verification

Command: `python native\verify-elf.py` (uses NDK `llvm-readelf`).

```
[ok] arm64-v8a: PIE AArch64, 3 LOAD segments @ 0x4000, NEEDED ['libc.so', 'libdl.so', 'libm.so'], sha256 e61b19d841a62f175269ac17750932c7ec16e255ca22cc4b68b690f454304355, 1044824 bytes
[ok] x86_64: PIE Advanced Micro Devices X86-64, 3 LOAD segments @ 0x4000, NEEDED ['libc.so', 'libdl.so', 'libm.so'], sha256 e4288d793f5c71c28cc0fdbf0a20a50c25c61e71962a3c487f94a1c3a3bcdaec, 1134224 bytes
```

Both files are ELF64 `ET_DYN` (PIE executable), have `FLAGS_1: NOW PIE`,
three `LOAD` segments each with alignment `0x4000` (16 KiB), and depend only
on bionic `libc.so`, `libm.so`, `libdl.so`. This satisfies the static 16 KiB
page-size requirement for Android 15+ devices.

### APK contents

`app/build/outputs/apk/debug/app-debug.apk` contains:

```
1044824  lib/arm64-v8a/libgnuplot.so      sha256 e61b19d841a62f17…
1134224  lib/x86_64/libgnuplot.so         sha256 e4288d793f5c71c2…
   816   assets/ANDROIDSVG-NOTICE.txt
 11357   assets/APACHE-2.0.txt
  1495   assets/GNUPLOT-COPYING.txt
  3415   assets/GNUPLOT-MODIFICATIONS.md
  2286   assets/THIRD_PARTY_NOTICES.md
 25647   assets/gnuplatz-sandbox.patch
```

The 16 KiB `libandroidx.graphics.path.so` dependency is present for both ABIs.
Merged manifest: `android:extractNativeLibs="true"`; `aapt2 dump badging`:
`package com.gnuplatz.app versionCode=1 versionName=0.1.0-phase1`,
`minSdkVersion:'26'`, `targetSdkVersion:'35'`, `native-code: 'arm64-v8a' 'x86_64'`.
`ndk.abiFilters` removes the 32-bit ABIs so the APK is not offered where the
engine cannot run.

## 3. Build and test commands

PowerShell environment used:

```powershell
$env:JAVA_HOME = "C:\Users\Kashyap\Documents\GNUPLOT ANDROID\tools\jdk\jdk-17.0.21.1+2"
$env:ANDROID_HOME = "D:\Android_sdk"
$env:ANDROID_SDK_ROOT = "D:\Android_sdk"
```

```powershell
# Native engine from a clean patched tree (optional; prebuilt .so are committed)
.\scripts\build-native.ps1

# App and test APKs
.\gradlew.bat --no-daemon assembleDebug assembleDebugAndroidTest

# JVM unit tests
.\gradlew.bat --no-daemon testDebugUnitTest

# Instrumented tests on emulator-5554
.\gradlew.bat --no-daemon connectedDebugAndroidTest
```

The native build requires `ANDROID_NDK_HOME` or an NDK under
`ANDROID_SDK_ROOT/ndk`. The Gradle wrapper properties point at the standard
Gradle 8.9 distribution.

## 4. Automated test results

### JVM unit tests — 13/13 passed

`app/build/test-results/testDebugUnitTest/TEST-com.gnuplatz.engine.EngineErrorMapperTest.xml`
reports `tests=13 failures=0 errors=0`.

Covers parsing of gnuplot error lines with user line-number offset, preferred
`Cannot find or open file` reporting, log cleaning, warnings/sandbox notice
extraction, and timeout/memory/output/log-limit summaries.

### Instrumented tests — 18/18 passed

`app/build/outputs/androidTest-results/connected/debug/` for the final run
reports `tests=18 failures=0 errors=0 skipped=0` on the API 37 x86_64 AVD.
The final run was executed after adding the ABI packaging filter and rebuilding
the APK (`assembleDebug assembleDebugAndroidTest`), so it covers the exact
packaged artifact recorded above.

| # | Test | What it verifies |
| --- | --- | --- |
| 1 | `EngineInstrumentedTest.realGnuplotProducesSvgAndPng` | Real packaged gnuplot executes, emits a valid SVG, rasterises to PNG |
| 2 | `EngineInstrumentedTest.scriptErrorsReportTheUsersLineNumber` | Errors map back to the caller's line despite the managed preamble |
| 3 | `EngineInstrumentedTest.invalidInputIsRejectedBeforeLaunch` | Empty/NUL/oversized/invalid data inputs fail before spawn |
| 4 | `EngineInstrumentedTest.shellCommandsAreBlocked` | Shell escape attempts are refused or fail the run as sandbox errors |
| 5 | `EngineInstrumentedTest.changingTerminalOrOutputIsRefusedOrHasNoEffect` | Only the managed `svg` terminal / `out.svg` output can be used |
| 6 | `EngineInstrumentedTest.dataFilesInsideTheRunDirectoryWork` | Relative data files are readable in the per-run directory |
| 7 | `EngineInstrumentedTest.fileReadsOutsideTheRunDirectoryAreBlocked` | Absolute/parent traversal reads outside the run directory fail |
| 8 | `EngineInstrumentedTest.twoRunsAreIsolatedFromEachOther` | A later run cannot read an earlier run's directory |
| 9 | `EngineInstrumentedTest.concurrentRunsEachGetTheirOwnDirectory` | Parallel runs use distinct sandbox directories |
| 10 | `EngineInstrumentedTest.infiniteLoopHitsTheTimeLimit` | Wall-clock/CPU limit terminates a hanging script as `TIMEOUT` |
| 11 | `EngineInstrumentedTest.excessiveSvgOutputHitsTheOutputLimit` | Oversized SVG is rejected as `OUTPUT_TOO_LARGE` |
| 12 | `EngineInstrumentedTest.excessiveConsoleOutputHitsTheLogLimit` | Runaway console output is capped/killed as `LOG_LIMIT` |
| 13 | `EngineInstrumentedTest.hugeAllocationHitsTheMemoryLimit` | Heap budget makes a huge allocation fail cleanly as `MEMORY` |
| 14 | `EngineInstrumentedTest.engineExecutableLivesInNativeLibraryDir` | The executed file is in `applicationInfo.nativeLibraryDir` |
| 15 | `EngineInstrumentedTest.onlyTheSvgTerminalIsCompiledIn` | Only `svg`/internal terminal types are available |
| 16 | `EngineInstrumentedTest.engineMetadataReportsSandboxInVersionOutput` | `show version` reports version 6.0.5, sandbox build marker, SVG-only and GNUPLATZ contact |
| 17 | `PreviewUiTest.pinchZoomPanAndResetWork` | Compose pinch zoom (160→480 px), pan pixel difference, reset to `1.0×` |
| 18 | `EngineDemoFlowTest.runSampleThenExportPngThroughDocumentsUi` | Run → PNG → DocumentsUI SAVE → snackbar → 1600×1200 PNG read back from Downloads |

The engine suite runs the packaged executable from the installed debug APK, not
a host binary. `@Before` clears stale `cacheDir/gnuplot-runs`, and `@After`
asserts that no run directories leak.

## 5. Manual proof artefacts

These were captured on the API 37 x86_64 emulator from the installed debug APK.
Copies are committed under `docs/proof/` (originals were captured under the
git-ignored `tools/` folder).

| File | Dimensions / format | Evidence |
| --- | --- | --- |
| `shot-light-run.png` | 1080×2400 PNG, background RGB (247, 251, 246) | Light theme after Run: editor, preview, `1.0×`, Reset zoom and PNG controls visible |
| `shot-dark-run.png` | 1080×2400 PNG, background RGB (16, 21, 18) | Dark theme after Run: same screen with dark surfaces |
| `shot-saf.png` | 1080×2400 PNG | System DocumentsUI opened in Downloads with prefilled `gnuplatz-graph.png` and a `SAVE` button |
| `shot-saved.png` | 1080×2400 PNG, background RGB (247, 251, 246) | Return to the app after DocumentsUI save |
| `exported-gnuplatz-graph.png` | 1600×1200 RGBA PNG, white background, 59,659 bytes | File saved by DocumentsUI, pulled from `/sdcard/Download/gnuplatz-graph.png`; decodes as a full graph |

The manual flow took ~109 ms for the first sample run. The same flow (with a
unique export name and programmatic cleanup) is also verified by
`EngineDemoFlowTest`, including decoding the bytes read back from Downloads and
asserting width 1600 and height 1200.

No proof screenshot is committed for the initial empty screen; the earlier
`tools/shot-empty.png` capture was corrupted by PowerShell output redirection
and was discarded. This does not affect application behaviour or tests.

## 6. Sandbox limits actually enforced

| Control | Where | Default / value |
| --- | --- | --- |
| Executable | Kotlin `resolveExecutable()` | Only canonical `nativeLibraryDir/libgnuplot.so`, executable, outside writable/external roots |
| Wall clock | Kotlin parent | 5,000 ms default, process force-killed |
| CPU | Native `RLIMIT_CPU` | `ceil(timeoutMs/1000)+1` s soft (`6 s` default), hard +1 s |
| Heap budget | Wrapped `malloc/calloc/realloc/free` | 256 MiB default, clamped 32 MiB–2 GiB; over-budget returns `NULL` |
| Address space | Native `RLIMIT_AS` | Current VmSize + heap budget + 256 MiB fence |
| Stack | Native `RLIMIT_STACK` | 8 MiB default, 1–64 MiB |
| Open files | Native `RLIMIT_NOFILE` | 32 (clamped 16–256) |
| Core dumps | Native `RLIMIT_CORE` | 0 |
| Output file | Native `RLIMIT_FSIZE` + Kotlin check | 4 MiB default (64 KiB–32 MiB) |
| Console log | Kotlin reader thread | 32 KiB default; kill process on excess |
| Script / data | Kotlin pre-validation | 256 KiB script, 2 MiB total data, relative safe names |
| Filesystem reads | Wrapped `fopen` + `realpath` | Run directory only; traversal/symlinks out refused |
| Filesystem writes | Wrapped `fopen` | `out.svg` only; temp files anonymous inside the run directory |
| Processes / pipes / shell | Build config + wrappers + seccomp | `popen/system` refused with `EPERM` and sandbox notice; fork/exec/clone denied |
| Network | seccomp-BPF | socket/connect/bind/listen/accept/send/recv/setsockopt etc. return `EPERM` |
| Other sensitive syscalls | seccomp-BPF | mount/namespace, ptrace, process_vm_*, bpf, perf_event_open, userfaultfd, io_uring, kexec/modules, keyrings, credential changes denied |
| Fail-closed | Kotlin `EngineErrorMapper.sandboxSummary()` | Any sandbox notice makes the run `EngineErrorKind.SANDBOX`, even on exit 0 |
| Cleanup | Kotlin `finally` | Each `run-<UUID>` directory deleted |

## 7. Not done / not verifiable in this phase environment

1. **arm64-v8a was not executed.** It is cross-compiled from the clean patched
   source with reproducible hashes and passes static ELF/PIE/16 KiB checks, but
   no arm64 physical device or 16 KiB-page device/emulator was available. Only
   the x86_64 binary was run, on Android 17 (API 37) x86_64. Android 8.0 (API
   26) runtime was not separately tested; it is the declared `minSdk`.
2. **Server-side Cloud Run sandbox is deferred.** Phase 1 is the on-device
   engine and sandbox. An isolated per-request Cloud Run service (no network,
   no secrets, resource limits) is not implemented yet; the development machine
   has no Docker CLI, so container verification is also deferred to the backend
   phase. The app currently has no backend, Firebase, or networking code.
3. **Release signing is not configured.** Only debug builds were produced and
   verified; release signing is a Phase 6 concern.
4. **No adversarial security audit.** Sandbox tests cover the documented
   behaviours (file confinement, shell/pipe blocking, limits, concurrency).
   The seccomp filter is deny-list based and does not claim to block every
   possible unknown kernel attack; it is a defence-in-depth layer on top of
   the app's unprivileged UID and Android application sandbox.
5. **No dedicated Android 8 (API 26) device run** and no 32-bit ABI support;
   the APK is restricted to 64-bit `arm64-v8a`/`x86_64`.
6. **Phases 2–6 are out of scope and not started:** playground, accounts/sync,
   graph matching + learn panel, competitions, updater/releases. The Phase 1
   demo screen is only for engine verification.

## 8. Phase 1 sign-off checklist

- [x] Real gnuplot 6.0.5 cross-compiled for arm64-v8a and x86_64
- [x] PIE executable shipped as `libgnuplot.so`; executed only from
      `applicationInfo.nativeLibraryDir`; `extractNativeLibs="true"`
- [x] 16 KiB-aligned LOAD segments statically verified for both ABIs
- [x] Sandbox: private run directory, rlimits, heap budget, seccomp, file/process
      wrappers, fail-closed mapping
- [x] SVG output, zoom/pan preview, PNG export via SAF
- [x] Licences + modification notice + source patch in repository and APK assets
- [x] JVM tests 13/13, instrumented tests 18/18, manual light/dark/SAF proof
- [ ] arm64 execution on hardware (not possible here; statically verified)
- [ ] Server-side Cloud Run sandbox (deferred to backend phase)
