# GNUPLATZ modifications to gnuplot 6.0.5

GNUPLATZ ships a **modified** gnuplot as the executable `libgnuplot.so`
(`applicationInfo.nativeLibraryDir/libgnuplot.so`) in the Android app.

- **Base release:** gnuplot 6.0.5, https://sourceforge.net/projects/gnuplot/files/gnuplot/6.0.5/
- **Base tarball SHA-256:** `73237F37F03306D68BFAE133A9A50D5E9341384E198D5AB37EECA9AB534DEED8`
- **Modified version identification:** `GNUPLATZ sandbox build 2` (printed by `show version`)
- **Primary contact for this modified version:** Kashyap Roy, GNUPLATZ project —
  https://github.com/Kashyap-Roy/gnuplatz
- **Corresponding modifications:** `gnuplatz-sandbox.patch`, distributed with
  this notice and with every APK (packaged under `assets/gnuplatz-sandbox.patch`).
  The patch is applied to an unmodified gnuplot 6.0.5 source tree before
  cross-compilation.

## Summary of changes

The complete, authoritative diff is `gnuplatz-sandbox.patch`. In summary:

1. **Android build configuration** (`native/gnuplot/config-android.h`, applied
   outside the patch): hand-written `config.h` for Android 8.0+ (API 26) that
   disables pipes, `popen`, `fork`, GUI toolkits, external function calls,
   plugins, Lua, libz and readline history, and selects the built-in readline.
2. **SVG-only terminal set** (`src/term.h`, `term/svg.trm`): every terminal
   driver except `svg` is excluded, including the DomTerm alias.
3. **Mandatory pre-`main()` sandbox** (`src/sandbox.c`, `src/sandbox.h`):
   a constructor that enters the engine-supplied private run directory,
   applies `umask`, `RLIMIT_CORE`, `RLIMIT_CPU`, `RLIMIT_FSIZE`,
   `RLIMIT_STACK`, `RLIMIT_NOFILE` and an adaptive `RLIMIT_AS` fence.
   It installs a seccomp-BPF filter that denies process creation/exec,
   sockets/networking, mounts/namespaces, tracing, BPF, kernel module
   operations, keyrings, io_uring and credential changes.
4. **Link-time interposition** (`-Wl,--wrap=...`): `fopen`, `tmpfile`,
   `popen`, `pclose` and `system` are wrapped. Reads are confined to the
   run directory after `realpath()` resolution (and path traversal outside
   it is refused), writes are confined to `out.svg`, temporary files are
   anonymous files inside the run directory, and shell/pipe operations
   fail with `EPERM` and a `GNUPLATZ sandbox:` diagnostic.
5. **Heap budget** (`malloc`, `calloc`, `realloc`, `free` wrappers in
   `src/sandbox.c`): gnuplot-side allocations carry a 16-byte header and are
   charged against the `GNUPLATZ_MEMORY_BYTES` budget so an over-budget
   request fails cleanly through gnuplot's normal "out of memory" path.
   This is required because Android's Scudo allocator reserves a large
   virtual range that makes a small flat `RLIMIT_AS` unusable.
6. **Android privilege check** (`src/plot.c`): gnuplot's startup
   `setuid(getuid())` call is skipped on Android, where the zygote seccomp
   policy rejects `setuid()` even for an unprivileged no-op.
7. **Version and support identification** (`src/version.c`, `src/version.h`,
   `src/show.c`): adds the `GNUPLATZ sandbox build 2` banner and the
   modified-version contact address to `show version`.

## Building the modified engine

See `README.md` and `scripts/build-native.sh` / `scripts/build-native.ps1`.
The build uses only the Android NDK LLVM toolchain and Python 3, and writes
`app/src/main/jniLibs/arm64-v8a/libgnuplot.so` and
`app/src/main/jniLibs/x86_64/libgnuplot.so`.
