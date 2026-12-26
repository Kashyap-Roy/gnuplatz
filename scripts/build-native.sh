#!/usr/bin/env bash
# Rebuild the hardened gnuplot executables from the pinned upstream tarball.
# Requires: Python 3, Android NDK (ANDROID_NDK_HOME / ANDROID_SDK_ROOT), git.
# Optional: curl (only when third_party/gnuplot-6.0.5.tar.gz is not present).
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

VERSION="6.0.5"
URL="https://sourceforge.net/projects/gnuplot/files/gnuplot/${VERSION}/gnuplot-${VERSION}.tar.gz/download"
TARBALL="third_party/gnuplot-${VERSION}.tar.gz"
SOURCE_DIR="third_party/gnuplot-${VERSION}"
PATCH="native/gnuplot/patches/gnuplatz-sandbox.patch"
EXPECTED_SHA256="73237f37f03306d68bfae133a9a50d5e9341384e198d5ab37eeca9ab534deed8"

PYTHON="${PYTHON:-python3}"
if ! command -v "$PYTHON" >/dev/null 2>&1; then
    PYTHON="python"
fi

mkdir -p third_party
if [ ! -f "$TARBALL" ]; then
    echo "Downloading gnuplot ${VERSION}..."
    curl -L --fail --retry 3 -o "$TARBALL" "$URL"
fi

if command -v sha256sum >/dev/null 2>&1; then
    ACTUAL_SHA256="$(sha256sum "$TARBALL" | awk '{print $1}')"
else
    ACTUAL_SHA256="$(shasum -a 256 "$TARBALL" | awk '{print $1}')"
fi
if [ "$ACTUAL_SHA256" != "$EXPECTED_SHA256" ]; then
    echo "SHA-256 mismatch for $TARBALL:" >&2
    echo "  expected $EXPECTED_SHA256" >&2
    echo "  actual   $ACTUAL_SHA256" >&2
    exit 1
fi
echo "Tarball SHA-256 OK: $ACTUAL_SHA256"

rm -rf "$SOURCE_DIR"
tar -xzf "$TARBALL" -C third_party
if command -v git >/dev/null 2>&1; then
    # Make the extracted tree its own repository. Otherwise, when this project
    # is itself a Git checkout, `git apply` inside a nested directory resolves
    # paths against the outer repository and silently skips them.
    (cd "$SOURCE_DIR" && git init -q && git apply --check "$ROOT/$PATCH" && git apply "$ROOT/$PATCH")
else
    (cd "$SOURCE_DIR" && patch -p1 < "$ROOT/$PATCH")
fi
echo "Applied $PATCH"

if [ -z "${JOBS:-}" ]; then
    if command -v nproc >/dev/null 2>&1; then
        JOBS="$(nproc)"
    elif command -v sysctl >/dev/null 2>&1; then
        JOBS="$(sysctl -n hw.ncpu)"
    else
        JOBS=4
    fi
fi

"$PYTHON" native/build-gnuplot.py --source "$SOURCE_DIR" \
    --abi arm64-v8a --abi x86_64 --jobs "$JOBS"
"$PYTHON" native/verify-elf.py
