# GNUPLATZ

GNUPLATZ is an Android app for learning, practising and competing in gnuplot.
The project is being built in phases. **Phase 1 — the gnuplot engine — is
implemented in this repository. Phases 2–6 have not been started yet.**

Phase 1 delivers a real, modified gnuplot 6.0.5 cross-compiled for Android
(`arm64-v8a` and `x86_64`), a sandboxed on-device engine API, SVG preview with
zoom/pan, PNG export, a small demo screen used for verification, the required
licences and tests.

![GNUPLATZ demo, light theme](docs/proof/shot-light-run.png)

## What is in this phase

- **Engine:** gnuplot 6.0.5 patched as `GNUPLATZ sandbox build 2`, built with
  the Android NDK LLVM toolchain as a PIE executable shipped as
  `libgnuplot.so`, with 16 KiB-aligned LOAD segments.
- **Kotlin API:** `GnuplotEngine` / `AndroidGnuplotEngine` run gnuplot in a
  fresh private directory per request and return an SVG `PlotResult.Success`
  or a typed `EngineError`.
- **Sandbox:** pre-`main()` constructor applies rlimits, a heap budget, a
  seccomp-BPF deny filter and link-wrapped file/process functions; the parent
  enforces wall-clock time, log size, SVG size and fail-closed sandbox checks.
- **SVG preview and export:** AndroidSVG renders the vector preview with pinch
  zoom (1×–8×), pan and reset. Export rasterizes the same SVG to a 1600 px-wide
  white-background PNG and writes it through Android's Storage Access Framework.
- **Terminal set:** only the `svg` terminal is compiled in.
- **Licences:** gnuplot licence, modification notice and patch, AndroidSVG
  Apache-2.0 notice, and third-party notices are packaged in the APK assets.
- **Tests:** JVM unit tests, instrumented tests against the real engine, a
  Compose gesture test and an end-to-end Run → PNG export test.

Phase 1 is the engine only. A full playground, accounts, learn mode, graph
matching, competitions and the updater belong to later phases.

## Repository layout

```
app/src/main/java/com/gnuplatz/
  engine/       AndroidGnuplotEngine, EngineErrorMapper, EngineModels
  svg/          SvgRasterizer (AndroidSVG preview + PNG)
  ui/           EngineDemoScreen, EngineDemoViewModel, ZoomableSvg, theme
  app/          MainActivity, GnuplatzApplication
app/src/main/jniLibs/{arm64-v8a,x86_64}/libgnuplot.so   prebuilt engines
app/src/main/res/                                       manifest resources
app/src/test/                                           JVM engine tests
app/src/androidTest/                                    device/emulator tests
native/
  build-gnuplot.py         direct NDK cross-compile script
  verify-elf.py            PIE / ABI / 16 KiB alignment / NEEDED checks
  gnuplot/config-android.h hand-audited gnuplot config
  gnuplot/patches/gnuplatz-sandbox.patch   full diff against gnuplot 6.0.5
scripts/build-native.ps1   fetch + verify + patch + build + verify (Windows)
scripts/build-native.sh    same for macOS/Linux
licenses/                  licence texts and modification notices
docs/PHASE-1.md            verification record, hashes and test results
docs/proof/                captured screenshots and exported PNG
```

## Requirements

- JDK 17 (project built with Temurin 17.0.21.1+2).
- Android SDK with platform 35 and build-tools 35; minimum app API is 26
  (Android 8.0).
- For rebuilding the native engine only: Android NDK r30
  (`30.0.16248370` was used), Python 3, `git`, and an NDK host toolchain.
  The prebuilt `libgnuplot.so` files are committed, so an ordinary app build
  does not need the NDK.
- An Android device or emulator for instrumented tests. Phase 1 was verified
  on an API 37 x86_64 emulator (`Medium_Phone_API_37.0`, 1080×2400).

No project-specific Gradle plugin or custom Gradle task is needed.

## Quick start

PowerShell (replace the paths with your own):

```powershell
$env:JAVA_HOME = "C:\path\to\jdk-17"
$env:ANDROID_HOME = "D:\Android_sdk"
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME

# Build the debug APK
.\gradlew.bat --no-daemon assembleDebug

# Install on a connected device/emulator
& "$env:ANDROID_HOME\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk
```

On macOS/Linux use `./gradlew --no-daemon assembleDebug` and `adb install -r ...`.

The Phase 1 screen lets you edit a gnuplot script, press **Run**, inspect the
result, pinch/drag to zoom and pan, press **Reset zoom**, and export with
**PNG**. The exporter asks where to save through the system file picker; no
storage permission is requested.

## Rebuilding the native engine

The build scripts start from the pinned upstream tarball, verify its SHA-256,
apply `gnuplatz-sandbox.patch` to a clean gnuplot 6.0.5 tree, cross-compile
both ABIs and run the ELF checks:

```powershell
# Windows (downloads the tarball only if third_party\gnuplot-6.0.5.tar.gz is missing)
.\scripts\build-native.ps1
```

```bash
# macOS / Linux
./scripts/build-native.sh
```

Expected outputs:

```
[ok] arm64-v8a: app\src\main\jniLibs\arm64-v8a\libgnuplot.so (1044824 bytes)
[ok] x86_64: app\src\main\jniLibs\x86_64\libgnuplot.so (1134224 bytes)
```

Set `ANDROID_NDK_HOME` (or install the NDK under `ANDROID_HOME/ndk`) to select
the NDK. After rebuilding `libgnuplot.so`, rebuild and reinstall the APK.

## Running the tests

```powershell
# JVM unit tests (EngineErrorMapper): 13 tests
.\gradlew.bat --no-daemon testDebugUnitTest

# Instrumented tests on a connected device/emulator: 18 tests
.\gradlew.bat --no-daemon connectedDebugAndroidTest

# Run one class only, for example the real-engine suite
.\gradlew.bat --no-daemon connectedDebugAndroidTest `
  "-Pandroid.testInstrumentationRunnerArguments.class=com.gnuplatz.engine.EngineInstrumentedTest"
```

The connected suite contains:

- `EngineInstrumentedTest` (16 tests): real gnuplot SVG output, PNG
  rasterization, script errors with user line numbers, invalid input, 16 KiB
  output isolation, terminal/output restrictions, runtime/output/memory/log
  limits, concurrent runs, outside-file blocking, shell blocking, SVG-only
  build and version metadata.
- `PreviewUiTest`: Compose pinch zoom, pan pixel check and reset.
- `EngineDemoFlowTest`: runs the sample with the packaged engine, opens
  DocumentsUI, saves the PNG through SAF, reads it back and checks it is a
  1600×1200 PNG.

Instrumented tests clean up their run directories and exported files. On
Android 17 the suite uses AndroidX Test 1.7.0 / Espresso 3.7.0 / UiAutomator
2.4.1 because Espresso 3.6.x crashes with `NoSuchMethodException:
InputManager.getInstance`.

## Engine API

```kotlin
val engine: GnuplotEngine = AndroidGnuplotEngine(context)
val request = GnuplotRequest(
    script = "plot sin(x) title 'sine'",
    dataFiles = mapOf("points.dat" to "1 2\n2 4\n3 3\n".toByteArray()),
    limits = EngineLimits(timeoutMs = 5_000L, memoryBytes = 256L * 1024 * 1024),
)
when (val result = engine.run(request)) {
    is PlotResult.Success -> {
        // result.svg is the complete SVG; result.warnings lists gnuplot warnings.
    }
    is PlotResult.Failure -> {
        // result.error.kind, summary, detail, optional user script line, exit code.
    }
}
```

The engine prepends a fixed managed preamble (UTF-8, `set terminal svg ...`,
`set output 'out.svg'`) and appends `set output` so every run writes exactly
`out.svg`. Because the preamble has four lines, script error line numbers are
mapped back to the caller's script.

Default limits (`EngineLimits`): 5 s wall time, 256 MiB heap budget, 8 MiB
stack, 4 MiB SVG output, 32 KiB console log, 256 KiB script, 2 MiB total data
files, 800×600 SVG canvas, 32 open files. Invalid or oversized input is
rejected before the process starts.

## Sandbox and security model

The security model has two layers. Native code is trusted in the sense that it
is the engine, but it is constrained so a gnuplot script cannot escape the run
directory, start processes, use the network or exhaust the device.

1. **Executable location.** The engine only executes
   `applicationInfo.nativeLibraryDir/libgnuplot.so` after canonicalising it,
   checking it is a regular executable file in that directory, and refusing
   paths under writable app data or shared/external storage. The APK is
   packaged with `android:extractNativeLibs="true"` and legacy JNI packaging so
   the file is extracted read-only by the platform.
2. **Per-run directory.** Each run gets a random directory under
   `cacheDir/gnuplot-runs/`. The parent writes `script.gp` and any relative
   data files there, starts gnuplot with the directory as cwd, sets
   `GNUPLATZ_SANDBOX_DIR`, and deletes the directory in `finally`.
3. **Pre-`main()` native constructor** (`src/sandbox.c`):
   - enters the supplied run directory, sets `umask(077)`;
   - disables core dumps (`RLIMIT_CORE=0`);
   - limits CPU (`RLIMIT_CPU`), file size (`RLIMIT_FSIZE`), stack
     (`RLIMIT_STACK`) and open files (`RLIMIT_NOFILE=32`);
   - sets an adaptive `RLIMIT_AS` of current virtual size + heap budget +
     256 MiB as a fence, because bionic's Scudo allocator keeps a ~10.7 GiB
     `PROT_NONE` reservation that makes a flat small `RLIMIT_AS` unusable;
   - charges `malloc`/`calloc`/`realloc`/`free` (link-wrapped with a 16-byte
     header) against the `GNUPLATZ_MEMORY_BYTES` budget so an over-budget
     allocation returns `NULL` and gnuplot reports `out of memory`;
   - installs a seccomp-BPF filter with `no_new_privs` that returns `EPERM`
     for `execve/execveat`, `fork/vfork/clone/clone3`, socket and networking
     calls, mounts/namespaces/`chroot`, tracing/`process_vm_*`, kernel module
     and `kexec` calls, `bpf`, `perf_event_open`, `userfaultfd`, io_uring,
     keyrings and credential-changing calls. Foreign syscall ABIs are killed.
4. **Link-time interposition** (`-Wl,--wrap=...`): `fopen`, `tmpfile`, `popen`,
   `pclose` and `system` are wrapped. Reads are allowed only inside the run
   directory after `realpath()` resolution (symlinks out are refused; missing
   out-of-root files keep `ENOENT` without confirming existence). Writes are
   allowed only to `out.svg`; `tmpfile()` creates an unlinked anonymous file
   in the run directory; every shell/pipe call fails with `EPERM` and logs a
   `GNUPLATZ sandbox:` notice.
5. **Build-time reductions.** `config-android.h` removes pipes, `popen`,
   `fork`, plugins, external functions, Lua, libz, readline history and GUI
   toolkits. `term.h` and `svg.trm` compile only the SVG terminal.
6. **Parent enforcement.** The Kotlin engine kills the process on wall-clock
   timeout (5 s default) or when console output exceeds the log cap, checks the
   output file before reading it (cap + SVG root check), and maps failures to
   `EngineErrorKind`. Any sandbox notice in the log (blocked read/write,
   pipe/shell request, `system()` warning) fails the run as `SANDBOX` even if
   gnuplot exited 0 and produced an SVG (fail-closed).
7. **Android-specific privilege check.** Upstream gnuplot calls
   `setuid(getuid())` at startup. Android's zygote seccomp policy rejects that
   even as a same-UID no-op, so the check is compiled only for non-Android
   Linux and the syscall is denied in the sandbox filter.

This is a defence-in-depth sandbox for running gnuplot scripts, not a
virtual-machine or formally verified exploit boundary. The seccomp filter is a
deny-list over the socket/process/mount families; unlisted syscalls are
allowed. It has been tested with the behavioural suite above, not with an
adversarial exploit corpus.

## SVG rendering and PNG export

The preview and the exported PNG both use the same AndroidSVG 1.4 renderer.
The preview is drawn as a vector picture on a Compose canvas and supports
pinch zoom from 1× to 8×, pan with clamping, and reset. **PNG** rasterises the
SVG at 1600 px wide (aspect ratio preserved, white background, PNG at quality
100) and launches `ActivityResultContracts.CreateDocument("image/png")` with
the default name `gnuplatz-graph.png`. The user chooses the destination; the
app writes only the bytes it generated. The default 800×600 graph therefore
exports at 1600×1200.

## Licences

See [`licenses/THIRD_PARTY_NOTICES.md`](licenses/THIRD_PARTY_NOTICES.md) and
[`licenses/GNUPLOT-MODIFICATIONS.md`](licenses/GNUPLOT-MODIFICATIONS.md).
gnuplot 6.0.5 is modified; the full corresponding source patch is
[`native/gnuplot/patches/gnuplatz-sandbox.patch`](native/gnuplot/patches/gnuplatz-sandbox.patch)
and is included in the APK under `assets/gnuplatz-sandbox.patch`. The gnuplot
licence, modification notice, AndroidSVG notice and Apache-2.0 text are in
`licenses/` and in APK assets.

## Phase 1 verification and current limitations

The complete record is in [`docs/PHASE-1.md`](docs/PHASE-1.md). Summary:

- 13/13 JVM unit tests pass; 18/18 instrumented tests pass on the API 37
  x86_64 emulator.
- Both `libgnuplot.so` files are ELF64 PIE with three LOAD segments aligned to
  `0x4000` and only `libc.so`, `libm.so`, `libdl.so` as `NEEDED`.
- The debug APK contains both engine ABIs and the licence/patch assets;
  merged manifest has `extractNativeLibs="true"`, `minSdk=26`, `targetSdk=35`.
- **Not executed on arm64 hardware/16 KiB devices.** `arm64-v8a` is compiled,
  reproducible from the clean patched tree and statically verified, but only
  `x86_64` was run (on the emulator).
- **Server-side sandbox / Cloud Run backend is deferred.** Phase 1 covers the
  on-device sandbox. The development environment has no Docker CLI, so the
  isolated per-request Cloud Run gnuplot service will be implemented and
  verified in the backend phase.
- **Release signing is not configured.** Phase 1 is verified with debug builds.
- **32-bit ABIs are not supported.** Gradle filters packaging to `arm64-v8a`
  and `x86_64`; gnuplot itself requires 64-bit.
- **SVG is the only output terminal.** Scripts cannot select other terminals;
  PNG is produced by rasterising the SVG in the app.
- **Phases 2–6 are not started** (playground, accounts/sync, matching/learn,
  competitions, updater/releases).
