#!/usr/bin/env bash
# Install the local debug build on a running Automotive virtual device.
set -eu
cd "$(dirname "$0")/.."
if [[ -n "${1:-}" ]]; then export ANDROID_SERIAL="$1"; fi
adb shell pm has-feature android.hardware.type.automotive | grep -q true || {
    echo "Select a running Android Automotive device with tools/car-globe.sh SERIAL" >&2
    exit 1
}
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -W -n fm.waveforest/.MainActivity
