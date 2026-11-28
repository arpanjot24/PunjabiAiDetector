#!/usr/bin/env bash
# Rebuilds the Pro app's native libraries (app/src/pro/jniLibs/arm64-v8a/*.so).
# Usage: tools/build_pro_native.sh LLAMA_CPP_SOURCE_DIR ANDROID_SDK_DIR
# llama.cpp source used for the shipped build: the vendor/ dir of the llama-cpp-python 0.3.38 sdist (PyPI).
set -euo pipefail
SRC=$1; SDK=$2
NDK=$SDK/ndk/27.2.12479018; CMAKE=$SDK/cmake/3.31.5/bin
REPO=$(cd "$(dirname "$0")/.." && pwd); OUT=$REPO/app/src/pro/jniLibs/arm64-v8a; INC=$REPO/app/src/pro/cpp/include
BUILD=$(mktemp -d)
"$CMAKE/cmake" -S "$SRC" -B "$BUILD" -G Ninja -DCMAKE_MAKE_PROGRAM="$CMAKE/ninja" \
  -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-26 -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON \
  -DBUILD_SHARED_LIBS=ON -DLLAMA_BUILD_COMMON=OFF -DLLAMA_BUILD_TESTS=OFF -DLLAMA_BUILD_EXAMPLES=OFF -DLLAMA_BUILD_TOOLS=OFF \
  -DLLAMA_BUILD_SERVER=OFF -DLLAMA_CURL=OFF -DGGML_OPENMP=OFF -DGGML_LLAMAFILE=OFF -DCMAKE_BUILD_TYPE=Release
"$CMAKE/cmake" --build "$BUILD" --target llama -j4
mkdir -p "$OUT" "$INC"
cp "$SRC/include/llama.h" "$SRC"/ggml/include/*.h "$INC/"
STRIP=$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip
cp "$NDK/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so" "$OUT/"
for l in libllama libggml libggml-base libggml-cpu; do "$STRIP" -o "$OUT/$l.so" "$BUILD/bin/$l.so"; done
"$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android26-clang++" -shared -fPIC -O2 -std=c++17 -s -Wl,-z,max-page-size=16384 \
  -Wno-deprecated-declarations -I"$INC" "$REPO/app/src/pro/cpp/jni.cpp" "$REPO/app/src/pro/cpp/llm_features.cpp" \
  -L"$OUT" -lllama -lggml -lggml-base -o "$OUT/libllmjni.so"
ls -la "$OUT"
