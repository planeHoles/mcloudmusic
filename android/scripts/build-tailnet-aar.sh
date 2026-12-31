#!/bin/bash
# Build the embedded Tailscale (tsnet) AAR with gomobile.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
ANDROID_HOME="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}"
ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-/opt/homebrew/share/android-ndk}"
GO_BIN="${GO_BIN:-$(command -v go || true)}"

if [ -z "$GO_BIN" ] || [ ! -x "$GO_BIN" ]; then
  echo "go is required (for example: brew install go)" >&2
  exit 1
fi
if [ ! -d "$ANDROID_NDK_HOME" ]; then
  echo "ANDROID_NDK_HOME is missing: $ANDROID_NDK_HOME" >&2
  exit 1
fi

export JAVA_HOME ANDROID_HOME ANDROID_SDK_ROOT="$ANDROID_HOME" ANDROID_NDK_HOME ANDROID_NDK_ROOT="$ANDROID_NDK_HOME"
export GOPATH="${GOPATH:-$HOME/go}"
export PATH="$JAVA_HOME/bin:$(dirname "$GO_BIN"):$GOPATH/bin:$ANDROID_HOME/platform-tools:$PATH"
export GOPROXY="${GOPROXY:-https://proxy.golang.org,direct}"

if ! command -v gomobile >/dev/null 2>&1; then
  echo "Installing gomobile..."
  "$GO_BIN" install golang.org/x/mobile/cmd/gomobile@latest
fi

mkdir -p "$ROOT/app/libs"
cd "$ROOT/tailnet"
gomobile init
gomobile bind -target=android/arm64 -androidapi 26 -o "$ROOT/app/libs/tailnet.aar" .
echo "Built $ROOT/app/libs/tailnet.aar"
