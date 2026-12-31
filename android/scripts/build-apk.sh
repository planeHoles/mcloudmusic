#!/bin/bash
# Build the debug APK. The generated APK stays out of git.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
PROJECT_ROOT="$(cd "$ROOT/.." && pwd)"
JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
ANDROID_HOME="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}"
ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-/opt/homebrew/share/android-ndk}"

if [ ! -f "$ROOT/app/libs/tailnet.aar" ]; then
  echo "Missing app/libs/tailnet.aar. Run android/scripts/build-tailnet-aar.sh first." >&2
  exit 1
fi

export JAVA_HOME ANDROID_HOME ANDROID_SDK_ROOT="$ANDROID_HOME" ANDROID_NDK_HOME ANDROID_NDK_ROOT="$ANDROID_NDK_HOME"
export ANDROID_USER_HOME="${ANDROID_USER_HOME:-$HOME/.android}"
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$HOME/.gradle}"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"

cd "$ROOT"
./gradlew :app:testDebugUnitTest :app:assembleDebug --console=plain

OUT_DIR="$PROJECT_ROOT/artifacts/android"
mkdir -p "$OUT_DIR"
cp "$ROOT/app/build/outputs/apk/debug/app-debug.apk" "$OUT_DIR/mcloudmusic-debug.apk"
echo "APK: $OUT_DIR/mcloudmusic-debug.apk"
