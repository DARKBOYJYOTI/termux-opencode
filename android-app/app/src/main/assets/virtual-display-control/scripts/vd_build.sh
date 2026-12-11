#!/bin/bash
set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
BUILD_DIR="/tmp/opencode/vd-skill-build"
DEX_OUT="/sdcard/OpenCode/vd.dex"
BUNDLED_DEX="$SCRIPT_DIR/../vd.dex"
ANDROID_JAR_URL="https://raw.githubusercontent.com/Reginer/aosp-android-jar/main/android-31/android.jar"
R8_JAR_URL="https://dl.google.com/dl/android/maven2/com/android/tools/r8/9.6.1/r8-9.6.1.jar"

if [ -f "$DEX_OUT" ] && [ "${1:-}" != "--force" ]; then
  echo "vd.dex already exists at $DEX_OUT ($(stat -c%s "$DEX_OUT") bytes) — skipping build."
  exit 0
fi
if [ -f "$BUNDLED_DEX" ] && [ "${1:-}" != "--force" ]; then
  mkdir -p /sdcard/OpenCode
  cp "$BUNDLED_DEX" "$DEX_OUT"
  echo "copied bundled vd.dex to $DEX_OUT"
  exit 0
fi

mkdir -p "$BUILD_DIR/classes" "$BUILD_DIR/out" /sdcard/OpenCode
if ! command -v javac >/dev/null 2>&1; then
  apt-get install -y --no-install-recommends openjdk-21-jdk-headless
fi
[ -f "$BUILD_DIR/android31.jar" ] || curl -fL -o "$BUILD_DIR/android31.jar" "$ANDROID_JAR_URL"
[ -f "$BUILD_DIR/r8.jar" ] || curl -fL -o "$BUILD_DIR/r8.jar" "$R8_JAR_URL"
rm -rf "$BUILD_DIR/classes" "$BUILD_DIR/out"
mkdir -p "$BUILD_DIR/classes" "$BUILD_DIR/out"
javac -source 8 -target 8 -cp "$BUILD_DIR/android31.jar" -d "$BUILD_DIR/classes" "$SCRIPT_DIR/Vd.java"
java -cp "$BUILD_DIR/r8.jar" com.android.tools.r8.D8 --lib "$BUILD_DIR/android31.jar" --output "$BUILD_DIR/out" "$BUILD_DIR/classes/Vd.class" "$BUILD_DIR/classes/Vd\$Cb.class"
cp "$BUILD_DIR/out/classes.dex" "$DEX_OUT"
echo "built $DEX_OUT ($(stat -c%s "$DEX_OUT") bytes)"
