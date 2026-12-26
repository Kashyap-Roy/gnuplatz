#!/usr/bin/env python3
"""Verify that the packaged gnuplot executables are PIE, target the right ABI,
use 16 KiB-aligned LOAD segments and link only against bionic's core libraries.

Usage: python native/verify-elf.py [--readelf PATH] [--out DIR]
"""
from __future__ import annotations

import argparse
import hashlib
import os
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

EXPECTED_MACHINE = {
    "arm64-v8a": "AArch64",
    "x86_64": "Advanced Micro Devices X86-64",
}
ALLOWED_NEEDED = {"libm.so", "libdl.so", "libc.so"}
LOAD_ALIGNMENT = "0x4000"


def find_readelf(explicit: Path | None) -> Path:
    if explicit:
        return explicit.resolve()
    env = os.environ
    candidates: list[Path] = []
    for key in ("ANDROID_NDK_HOME", "ANDROID_NDK_ROOT", "NDK_HOME"):
        if env.get(key):
            candidates.append(Path(env[key]))
    for key in ("ANDROID_SDK_ROOT", "ANDROID_HOME"):
        if env.get(key) and (Path(env[key]) / "ndk").is_dir():
            candidates.extend(sorted((Path(env[key]) / "ndk").iterdir(), reverse=True))
    for fixed in (Path(r"D:\Android_sdk\ndk"), Path(r"C:\Android\sdk\ndk"),
                  Path.home() / "Android" / "Sdk" / "ndk", Path("/opt/android-sdk/ndk")):
        if fixed.is_dir():
            candidates.extend(sorted(fixed.iterdir(), reverse=True))
    exe = "llvm-readelf.exe" if os.name == "nt" else "llvm-readelf"
    for ndk in candidates:
        prebuilt = ndk / "toolchains" / "llvm" / "prebuilt"
        if not prebuilt.is_dir():
            continue
        for host in prebuilt.iterdir():
            tool = host / "bin" / exe
            if tool.is_file():
                return tool
    raise SystemExit("llvm-readelf not found. Pass --readelf or set ANDROID_NDK_HOME.")


def readelf(tool: Path, flag: str, binary: Path) -> str:
    proc = subprocess.run([str(tool), flag, str(binary)], text=True,
                          stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    if proc.returncode != 0:
        raise RuntimeError(f"llvm-readelf {flag} failed for {binary}:\n{proc.stdout}")
    return proc.stdout


def verify(tool: Path, abi: str, binary: Path) -> None:
    problems: list[str] = []
    header = readelf(tool, "-h", binary)
    segments = readelf(tool, "-l", binary)
    dynamic = readelf(tool, "-d", binary)

    if not re.search(r"Class:\s+ELF64", header):
        problems.append("not ELF64")
    if not re.search(r"Type:\s+DYN\b", header):
        problems.append("not a PIE/position-independent executable (ET_DYN)")
    machine = re.search(r"Machine:\s+(.+)", header)
    if not machine or machine.group(1).strip() != EXPECTED_MACHINE[abi]:
        problems.append(f"unexpected machine: {machine.group(1).strip() if machine else 'missing'}")

    loads = [line for line in segments.splitlines() if re.match(r"\s*LOAD\s", line)]
    if not loads:
        problems.append("no LOAD segments")
    for line in loads:
        tokens = line.split()
        alignment = tokens[-1]
        if alignment.lower() != LOAD_ALIGNMENT:
            problems.append(f"LOAD segment alignment {alignment} != {LOAD_ALIGNMENT}: {line.strip()}")

    needed = set(re.findall(r"Shared library: \[([^\]]+)\]", dynamic))
    extra = needed - ALLOWED_NEEDED
    if extra:
        problems.append(f"unexpected shared libraries: {sorted(extra)}")

    flags1 = ""
    for line in dynamic.splitlines():
        if "FLAGS_1" in line:
            flags1 = line
            break
    if "PIE" not in flags1 or "NOW" not in flags1:
        problems.append(f"FLAGS_1 must contain PIE and NOW, got: {flags1.strip() or 'missing'}")

    digest = hashlib.sha256(binary.read_bytes()).hexdigest()
    if problems:
        for problem in problems:
            print(f"[FAIL] {abi}: {problem}")
        raise SystemExit(1)
    print(f"[ok] {abi}: PIE {EXPECTED_MACHINE[abi]}, {len(loads)} LOAD segments @ 0x4000, "
          f"NEEDED {sorted(needed)}, sha256 {digest}, {binary.stat().st_size} bytes")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--readelf", type=Path, default=None)
    parser.add_argument("--out", type=Path, default=ROOT / "app" / "src" / "main" / "jniLibs")
    args = parser.parse_args()
    tool = find_readelf(args.readelf)
    for abi in EXPECTED_MACHINE:
        binary = args.out.resolve() / abi / "libgnuplot.so"
        if not binary.is_file():
            print(f"[FAIL] {abi}: missing {binary}")
            return 1
        verify(tool, abi, binary)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
