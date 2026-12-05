#!/usr/bin/env bash
# Cross-compile nether-pathfinder for Android.
#
# Usage:
#   ANDROID_NDK_HOME=/path/to/ndk ./scripts/build-natives.sh
#
# Optional environment:
#   VERSIONS="1.6 1.5 1.4.1 1.3.0 1.2 1.0"   nether-pathfinder tags to build
#   ABIS="arm64-v8a x86_64"                   Android ABIs (32-bit is unsupported upstream)
#   OUT_DIR="src/main/resources/assets/baritone_android_patch/natives"
#
# Requirements: git, cmake >= 3.16, ninja, Android NDK r26+.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
: "${ANDROID_NDK_HOME:?set ANDROID_NDK_HOME to an Android NDK (r26 or newer)}"
NDK="$ANDROID_NDK_HOME"
VERSIONS="${VERSIONS:-1.6 1.5 1.4.1 1.3.0 1.2 1.0}"
ABIS="${ABIS:-arm64-v8a x86_64}"
OUT_DIR="${OUT_DIR:-$ROOT/src/main/resources/assets/baritone_android_patch/natives}"
SRC_ROOT="$ROOT/build/npf-src"
BIN_ROOT="$ROOT/build/npf-build"
PROBE="$ROOT/native/probe/bap_probe.cpp"

mkdir -p "$OUT_DIR" "$SRC_ROOT" "$BIN_ROOT"

for version in $VERSIONS; do
  tag="v$version"
  src="$SRC_ROOT/$version"
  if [ ! -d "$src" ]; then
    git clone --quiet --depth 1 --branch "$tag" https://github.com/babbaj/nether-pathfinder "$src"
  fi
  cp "$PROBE" "$src/src/bap_probe.cpp"
  rm -f "$src/src/bap_alias.cpp"
  if [ -f "$ROOT/native/alias/$version.cpp" ]; then
    cp "$ROOT/native/alias/$version.cpp" "$src/src/bap_alias.cpp"
  fi

  if grep -q "add_subdirectory(zlib-ng)" "$src/CMakeLists.txt"; then
    zlib_commit="$(git -C "$src" ls-tree HEAD zlib-ng | awk '{print $3}')"
    zlib_dir="$src/zlib-ng"
    if [ ! -d "$zlib_dir" ] || [ -z "$(ls -A "$zlib_dir" 2>/dev/null)" ]; then
      rm -rf "$zlib_dir"
      git clone --quiet https://github.com/zlib-ng/zlib-ng "$zlib_dir"
      git -C "$zlib_dir" checkout --quiet "$zlib_commit"
      rm -rf "$zlib_dir/.git"
    fi
  fi

  for abi in $ABIS; do
    case "$abi" in
      arm64-v8a) target="aarch64-linux-android21" ;;
      x86_64)    target="x86_64-linux-android21" ;;
      *) echo "unsupported ABI: $abi" >&2; exit 1 ;;
    esac

    build="$BIN_ROOT/npf-$version-$abi"
    rm -rf "$build"
    echo "==> nether-pathfinder $version / $abi"
    cmake -G Ninja -S "$src" -B "$build" \
      -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
      -DANDROID_ABI="$abi" \
      -DANDROID_PLATFORM=android-21 \
      -DANDROID_STL=c++_static \
      -DCMAKE_BUILD_TYPE=Release \
      -DPATHFINDER_TARGET="$target" \
      -DSHARED_LIBRARY=ON \
      -DCMAKE_CXX_FLAGS="-DJNI_VERSION_1_8=JNI_VERSION_1_6" \
      -DCMAKE_SHARED_LINKER_FLAGS="-Wl,-z,max-page-size=16384 -Wl,--gc-sections" \
      >/dev/null
    cmake --build "$build" --parallel

    mkdir -p "$OUT_DIR/npf-$version/$abi"
    cp "$build/libnether_pathfinder.so" "$OUT_DIR/npf-$version/$abi/libnether_pathfinder.so"
    SO="$OUT_DIR/npf-$version/$abi/libnether_pathfinder.so"
    if command -v llvm-strip >/dev/null 2>&1; then
      llvm-strip --strip-unneeded "$SO"
    elif [ -x "$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" ]; then
      "$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" --strip-unneeded "$SO"
    fi
    echo "    -> $SO ($(stat -c%s "$SO") bytes)"
  done
done
