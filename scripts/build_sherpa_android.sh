#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$BASH_SOURCE[0]")/.." && pwd)"
ABI="${1:-arm64-v8a}"

case "$ABI" in
  arm64-v8a)
    SHERPA_BUILD_SCRIPT="build-android-arm64-v8a.sh"
    SHERPA_BUILD_DIR="build-android-arm64-v8a"
    ANDROID_TRIPLE="aarch64-linux-android"
    ;;
  armeabi-v7a)
    SHERPA_BUILD_SCRIPT="build-android-armv7-eabi.sh"
    SHERPA_BUILD_DIR="build-android-armv7-eabi"
    ANDROID_TRIPLE="arm-linux-androideabi"
    ;;
  *)
    echo "Unsupported Android ABI: $ABI" >&2
    echo "Supported ABIs: arm64-v8a, armeabi-v7a" >&2
    exit 2
    ;;
esac
# Pin the first upstream commit that includes source-separation progress callbacks.
# The v2.0.3 release tag predates this API by one day.
SHERPA_VERSION="v2.0.3"
SHERPA_COMMIT="850ce66123f8a769107c697d375b3b255e0c1371"
SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
ANDROID_NDK="${ANDROID_NDK:-$SDK_ROOT/ndk/27.0.12077973}"
SHERPA_SOURCE_DIR="${SHERPA_SOURCE_DIR:-${RUNNER_TEMP:-${TMPDIR:-/tmp}}/sherpa-onnx-$SHERPA_COMMIT}"

if [[ ! -d "$ANDROID_NDK" ]]; then
  echo "Android NDK not found at: $ANDROID_NDK" >&2
  exit 1
fi

if [[ -d "$SDK_ROOT/cmake/3.22.1/bin" ]]; then
  export PATH="$SDK_ROOT/cmake/3.22.1/bin:$PATH"
fi

if [[ ! -d "$SHERPA_SOURCE_DIR/.git" ]]; then
  rm -rf "$SHERPA_SOURCE_DIR"
  mkdir -p "$SHERPA_SOURCE_DIR"
  git -C "$SHERPA_SOURCE_DIR" init
  git -C "$SHERPA_SOURCE_DIR" remote add origin https://github.com/k2-fsa/sherpa-onnx.git
fi

if [[ "$(git -C "$SHERPA_SOURCE_DIR" rev-parse HEAD 2>/dev/null || true)" != "$SHERPA_COMMIT" ]]; then
  git -C "$SHERPA_SOURCE_DIR" fetch --depth 1 origin "$SHERPA_COMMIT"
  git -C "$SHERPA_SOURCE_DIR" checkout --detach FETCH_HEAD
fi

# The upstream callback reports every UVR model window, but its return value
# is currently ignored. Honour a non-zero value so a user cancellation stops
# before the next expensive model window.
python3 - "$SHERPA_SOURCE_DIR/sherpa-onnx/csrc/offline-source-separation-uvr-impl.h" <<'PY'
from pathlib import Path
import sys

path = Path(sys.argv[1])
source = path.read_text()
old = """      if (callback) {
        callback(i + 1, num_chunks, callback_arg);
      }"""
new = """      if (callback && callback(i + 1, num_chunks, callback_arg) != 0) {
        return {};
      }"""
if new in source:
    pass
elif old in source:
    source = source.replace(old, new, 1)
    path.write_text(source)
else:
    raise SystemExit("Could not apply UVR cancellation callback patch safely.")
PY

ANDROID_PLATFORM="${SHERPA_ONNX_ANDROID_PLATFORM:-android-27}"
if [[ ! "$ANDROID_PLATFORM" =~ ^android-[0-9]+$ ]]; then
  echo "Invalid Android platform: $ANDROID_PLATFORM" >&2
  exit 2
fi

export ANDROID_NDK
export BUILD_SHARED_LIBS=ON
export SHERPA_ONNX_ENABLE_C_API=ON
export SHERPA_ONNX_ENABLE_JNI=OFF
export SHERPA_ONNX_ENABLE_BINARY=OFF
export SHERPA_ONNX_ENABLE_TTS=OFF
export SHERPA_ONNX_ENABLE_SPEAKER_DIARIZATION=OFF
export SHERPA_ONNX_ENABLE_PORTAUDIO=OFF
export SHERPA_ONNX_ENABLE_TESTS=OFF
export SHERPA_ONNX_ENABLE_CHECK=OFF
export SHERPA_ONNX_ANDROID_PLATFORM="$ANDROID_PLATFORM"
export SHERPA_ONNX_ONNXRUNTIME_VERSION=1.28.2

cd "$SHERPA_SOURCE_DIR"

# Upstream ARMv7 defaults to API 21. Match the ARM64 target so both
# native runtimes are built against the same Android 8.1+ AI platform.
if [[ "$ABI" == "armeabi-v7a" ]]; then
  python3 - "$SHERPA_BUILD_SCRIPT" "$ANDROID_PLATFORM" <<'PY'
from pathlib import Path
import sys

path = Path(sys.argv[1])
platform = sys.argv[2]
source = path.read_text()
old = "-DANDROID_PLATFORM=android-21 .."
new = f"-DANDROID_PLATFORM={platform} .."
if new in source:
    pass
elif old in source:
    path.write_text(source.replace(old, new, 1))
else:
    raise SystemExit("Could not update the upstream ARMv7 Android platform safely.")
PY
fi

./"$SHERPA_BUILD_SCRIPT"

INSTALL_LIB_DIR="$SHERPA_SOURCE_DIR/$SHERPA_BUILD_DIR/install/lib"
DEST_DIR="$ROOT_DIR/app/src/main/jniLibs/$ABI"
mkdir -p "$DEST_DIR"

test -f "$INSTALL_LIB_DIR/libsherpa-onnx-c-api.so"
test -f "$INSTALL_LIB_DIR/libonnxruntime.so"
cp -L "$INSTALL_LIB_DIR"/*.so "$DEST_DIR/"

# Package the matching NDK C++ runtime when the native libraries need it.
CXX_RUNTIME="$ANDROID_NDK/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/lib/$ANDROID_TRIPLE/libc++_shared.so"
if [[ -f "$CXX_RUNTIME" ]]; then
  cp "$CXX_RUNTIME" "$DEST_DIR/libc++_shared.so"
fi

test -s "$DEST_DIR/libsherpa-onnx-c-api.so"
test -s "$DEST_DIR/libonnxruntime.so"
echo "Prepared Sherpa-ONNX $SHERPA_VERSION ($SHERPA_COMMIT) native libraries for $ABI:"
ls -lh "$DEST_DIR"/*.so
