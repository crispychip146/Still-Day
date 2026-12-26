#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${NDK:?Set NDK to the Android NDK r28c root}"
ref=0376b39f91ade6d482b3a863771cb18114c6fa9e
src="$PWD/.native/llama-$ref"
mkdir -p .native
archive="$PWD/.native/$ref.tar.gz"
if [[ ! -f "$archive" ]]; then
    curl -fsSL --retry 3 "https://codeload.github.com/ggml-org/llama.cpp/tar.gz/$ref" -o "$archive.part"
    mv "$archive.part" "$archive"
fi
printf '01c4cdd27b6e9cf22181d2061666beadd95e23ff023f9161a825cc0fc65ac342  %s\n' "$archive" | sha256sum --check -
mkdir -p "$src"
tar xzf "$archive" --strip-components=1 -C "$src"
for arch in arm64-v8a x86_64; do
    cmake -S native -B ".native/$arch" -G Ninja -DLLAMA_DIR="$src" \
      -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
      -DANDROID_ABI="$arch" -DANDROID_PLATFORM=android-30 -DANDROID_STL=c++_static \
      -DCMAKE_BUILD_TYPE=Release -DCMAKE_CXX_FLAGS_RELEASE="-O2 -DNDEBUG"
    cmake --build ".native/$arch" --target still --parallel "${JOBS:-3}"
    mkdir -p "app/src/main/jniLibs/$arch"
    "$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" \
        -o "app/src/main/jniLibs/$arch/libstill.so" ".native/$arch/libstill.so"
done
