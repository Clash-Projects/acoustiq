#!/bin/bash
# AcoustiQ Native Local Deploy
# Builds Android APK locally via Gradle and installs to connected USB/wireless ADB device(s).
# Usage: ./deploy.sh [--debug]

set -euo pipefail

export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
export PATH="$PATH:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools"

if [ -z "${JAVA_HOME:-}" ] || [ ! -x "$JAVA_HOME/bin/javac" ]; then
  if [ -x "/usr/lib/jvm/java-17-openjdk-amd64/bin/javac" ]; then
    export JAVA_HOME="/usr/lib/jvm/java-17-openjdk-amd64"
  fi
fi

VARIANT="release"
GRADLE_TASK="assembleRelease"
APK_PATH="app/build/outputs/apk/release/app-release.apk"

if [ "${1:-}" = "--debug" ]; then
  VARIANT="debug"
  GRADLE_TASK="assembleDebug"
  APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
fi

echo "=========================================="
echo "AcoustiQ Native Deploy ($VARIANT)"
echo "=========================================="

SERIALS=$(adb devices | awk 'NR>1 && $2=="device" {print $1}')
if [ -z "$SERIALS" ]; then
  echo "No ADB device found."
  echo "Connect via USB or run: adb connect <DEVICE_IP>:5555"
  exit 1
fi

echo "Target device(s):"
adb devices | grep "device$"

echo ""
echo "[1/3] Building $VARIANT APK via Gradle (capped workers & low CPU/IO priority)..."
nice -n 10 ionice -c 3 ./gradlew "$GRADLE_TASK" --max-workers=1
./gradlew --stop >/dev/null 2>&1 || true

if [ ! -f "$APK_PATH" ]; then
  echo "Error: APK not found at $APK_PATH"
  exit 1
fi

echo ""
echo "[2/3] Installing APK via ADB..."
for SERIAL in $SERIALS; do
  echo " -> Installing to $SERIAL"
  adb -s "$SERIAL" install -r -d "$APK_PATH"
done

echo ""
echo "[3/3] Launching AcoustiQ..."
for SERIAL in $SERIALS; do
  adb -s "$SERIAL" shell am start -n com.clashprojects.acoustiq/.MainActivity
done

echo ""
echo "Deployed successfully ($VARIANT)."
