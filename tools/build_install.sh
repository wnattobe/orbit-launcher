#!/usr/bin/env bash
# Build the debug APK, install it on the pinned device.
set -e
export JAVA_HOME="/c/Program Files/Eclipse Adoptium/jdk-17.0.20.8-hotspot"
export MSYS_NO_PATHCONV=1
cd "$(dirname "$0")/.."
./gradlew :app:assembleDebug --console=plain -q 2>&1 | grep -E "^e: |FAILURE" || true
adb -s "${ORBIT_SERIAL:?Set ORBIT_SERIAL (no default serial is stored).}" install -r app/build/outputs/apk/debug/app-debug.apk | tail -1
