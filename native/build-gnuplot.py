#!/usr/bin/env python3
"""Cross-compile the hardened GNUPLATZ gnuplot for Android (arm64-v8a, x86_64).

No Gradle/CMake/make is required: this script drives the NDK LLVM toolchain
directly. It expects a gnuplot 6.0.5 source tree with
native/gnuplot/patches/gnuplatz-sandbox.patch already applied (scripts/build-native.sh
or build-native.ps1 does that), or an already-patched --source tree.

Outputs:
  app/src/main/jniLibs/arm64-v8a/libgnuplot.so
  app/src/main/jniLibs/x86_64/libgnuplot.so
"""
from __future__ import annotations

import argparse
import concurrent.futures
import os
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_SOURCE = ROOT / "third_party" / "gnuplot-6.0.5"

# gnuplot_SOURCES from src/Makefile.am (guarded terminal list: SVG only).
SOURCES = [
    "alloc.c", "amos_airy.c", "axis.c", "boundary.c", "breaders.c", "color.c", "command.c",
    "contour.c", "complexfun.c", "datablock.c", "datafile.c", "dynarray.c",
    "encoding.c", "eval.c", "external.c", "filters.c", "fit.c", "gadgets.c",
    "getcolor.c", "gplocale.c", "graph3d.c", "graphics.c", "help.c",
    "hidden3d.c", "history.c", "internal.c", "interpol.c", "jitter.c",
    "libcerf.c", "loadpath.c", "matrix.c", "misc.c", "mouse.c", "multiplot.c",
    "parse.c", "plot.c", "plot2d.c", "plot3d.c", "pm3d.c", "readline.c",
    "save.c", "scanner.c", "set.c", "show.c", "specfun.c", "standard.c",
    "stats.c", "stdfn.c", "tables.c", "tabulate.c", "term.c", "time.c",
    "unset.c", "util.c", "util3d.c", "voxelgrid.c", "vplot.c", "watch.c",
    "xdg.c", "version.c", "sandbox.c",
]

ABIS = {
    "arm64-v8a": "aarch64-linux-android26",
    "x86_64": "x86_64-linux-android26",
}

WRAPPED = ["fopen", "tmpfile", "popen", "pclose", "system",
           "malloc", "calloc", "realloc", "free"]
# __wrap_malloc etc. read a 16-byte header placed in front of every allocation.
COMMON_FLAGS = [
    "-O2", "-g0", "-fPIE", "-fstack-protector-strong", "-D_FORTIFY_SOURCE=2",
    "-ffunction-sections", "-fdata-sections", "-fno-strict-aliasing",
    "-std=gnu11", "-DHAVE_CONFIG_H", "-D_GNU_SOURCE", "-DNO_GIH",
    "-DBINDIR=\"/nonexistent\"", "-DGNUPLOT_SHARE_DIR=\"/nonexistent\"",
    "-DGNUPLOT_PS_DIR=\"/nonexistent\"", "-DGNUPLOT_JS_DIR=\"/nonexistent\"",
    "-DGNUPLOT_LUA_DIR=\"/nonexistent\"", "-DCONTACT=\"https://github.com/Kashyap-Roy/gnuplatz\"",
]
LINK_FLAGS = [
    "-pie", "-Wl,--gc-sections", "-Wl,-z,noexecstack", "-Wl,-z,relro",
    "-Wl,-z,now", "-Wl,-z,max-page-size=16384", "-Wl,-z,common-page-size=16384",
    "-Wl,--build-id=sha1", "-Wl,--no-undefined",
] + [f"-Wl,--wrap={name}" for name in WRAPPED]


def find_ndk() -> Path:
    env = os.environ
    candidates: list[Path] = []
    for key in ("ANDROID_NDK_HOME", "ANDROID_NDK_ROOT", "NDK_HOME"):
        if env.get(key):
            candidates.append(Path(env[key]))
    for key in ("ANDROID_SDK_ROOT", "ANDROID_HOME"):
        if env.get(key):
            ndk_dir = Path(env[key]) / "ndk"
            if ndk_dir.is_dir():
                candidates.extend(sorted(ndk_dir.iterdir(), reverse=True))
    for fixed in (Path(r"D:\Android_sdk\ndk"), Path(r"C:\Android\sdk\ndk"),
                  Path.home() / "Android" / "Sdk" / "ndk",
                  Path("/opt/android-sdk/ndk")):
        if fixed.is_dir():
            candidates.extend(sorted(fixed.iterdir(), reverse=True))
    for candidate in candidates:
        tc = candidate / "toolchains" / "llvm" / "prebuilt"
        if tc.is_dir() and any(tc.iterdir()):
            return candidate
    raise SystemExit("Android NDK not found. Set ANDROID_NDK_HOME or ANDROID_SDK_ROOT.")


def toolchain(ndk: Path) -> Path:
    prebuilt = ndk / "toolchains" / "llvm" / "prebuilt"
    hosts = [p for p in prebuilt.iterdir() if p.is_dir()]
    if not hosts:
        raise SystemExit(f"No LLVM prebuilt toolchain under {prebuilt}")
    return hosts[0] / "bin"


def run(cmd: list[str], cwd: Path | None = None) -> None:
    proc = subprocess.run(cmd, cwd=str(cwd) if cwd else None, text=True,
                          stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    if proc.returncode != 0:
        raise RuntimeError("command failed:\n  " + " ".join(cmd) + "\n" + proc.stdout)


def build_abi(abi: str, triplet: str, source: Path, bin_dir: Path, files: list[str],
              out_dir: Path, jobs: int) -> Path:
    exe = ".exe" if os.name == "nt" else ""
    cc = bin_dir / ("clang" + exe)
    strip = bin_dir / ("llvm-strip" + exe)
    if not cc.exists():
        raise SystemExit(f"missing compiler: {cc}")
    build = ROOT / "native" / "build" / abi
    if build.exists():
        shutil.rmtree(build)
    gen = build / "generated"
    obj_dir = build / "obj"
    gen.mkdir(parents=True)
    obj_dir.mkdir(parents=True)
    shutil.copyfile(ROOT / "native" / "gnuplot" / "config-android.h", gen / "config.h")

    includes = [f"-I{gen}", f"-I{source / 'src'}", f"-I{source / 'term'}"]
    target = [f"--target={triplet}"]
    base = target + COMMON_FLAGS + includes

    # Apply the patched source's own term.h and sandbox.c, never stale copies.
    for required in ("src/term.h", "src/sandbox.c", "src/sandbox.h",
                     "term/svg.trm", "term/estimate.trm", "src/version.c"):
        if not (source / required).is_file():
            raise SystemExit(f"source missing {required}: {source}")

    def compile_one(name: str) -> tuple[str, str]:
        obj = obj_dir / (name[:-2] + ".o")
        cmd = [str(cc)] + base + ["-c", str(source / "src" / name), "-o", str(obj)]
        proc = subprocess.run(cmd, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        return name, "" if proc.returncode == 0 else proc.stdout

    failures: list[str] = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=jobs) as pool:
        for name, err in pool.map(compile_one, files):
            if err:
                failures.append(f"--- {name} ---\n{err}")
    if failures:
        raise RuntimeError(f"{abi}: {len(failures)} compile failure(s):\n" + "\n".join(failures[:8]))

    objects = [str(obj_dir / (name[:-2] + ".o")) for name in files]
    out = out_dir / abi / "libgnuplot.so"
    out.parent.mkdir(parents=True, exist_ok=True)
    link = [str(cc)] + target + ["-fPIE"] + LINK_FLAGS + ["-o", str(out)] + objects + ["-lm"]
    run(link)
    if strip.exists():
        run([str(strip), "--strip-all", str(out)])
    print(f"[ok] {abi}: {out.relative_to(ROOT)} ({out.stat().st_size} bytes)")
    return out


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--source", type=Path, default=DEFAULT_SOURCE)
    ap.add_argument("--ndk", type=Path, default=None)
    ap.add_argument("--out", type=Path, default=ROOT / "app" / "src" / "main" / "jniLibs")
    ap.add_argument("--abi", action="append", choices=sorted(ABIS), default=None)
    ap.add_argument("--jobs", type=int, default=max(2, os.cpu_count() or 4))
    args = ap.parse_args()

    source = args.source.resolve()
    if not (source / "src" / "term.c").is_file():
        raise SystemExit(f"not a gnuplot source tree: {source}")
    ndk = (args.ndk or find_ndk()).resolve()
    print(f"NDK: {ndk}")
    bin_dir = toolchain(ndk)
    print(f"Toolchain: {bin_dir}")
    print(f"Source: {source}")
    for abi in (args.abi or list(ABIS)):
        build_abi(abi, ABIS[abi], source, bin_dir, SOURCES, args.out.resolve(), args.jobs)
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except RuntimeError as exc:
        print(str(exc), file=sys.stderr)
        raise SystemExit(1)
