#!/usr/bin/env bash
# Run Google's Desktop Head Unit with a phone that has Head unit server enabled.
set -euo pipefail
cd "$(dirname "$0")/.."
serial=${1:?Supply the Android Auto phone serial from adb devices}
mode=${2:-rotary}
case "$mode" in touch|rotary|hybrid) ;; *) echo 'Use touch, rotary or hybrid' >&2; exit 2;; esac
dhu=${DHU_BIN:-${ANDROID_HOME:?Set ANDROID_HOME}/extras/google/auto/desktop-head-unit}
[[ -x "$dhu" ]] || { echo 'Install Android Auto Desktop Head Unit in SDK Tools or set DHU_BIN.' >&2; exit 1; }
version=$(adb -s "$serial" shell dumpsys package com.google.android.projection.gearhead | sed -n 's/.*versionName=//p' | head -1)
if [[ -z "$version" || "$version" == *stub* ]]; then
    echo 'Full Android Auto is missing on this device. Use a compatible phone with Android Auto updated.' >&2
    exit 1
fi
./gradlew -PprojectedGlobe assembleDebug
adb -s "$serial" install -r app/build/outputs/apk/debug/app-debug.apk
port=$(adb -s "$serial" forward tcp:0 tcp:5277)
trap 'adb -s "$serial" forward --remove "tcp:$port"' EXIT
config="$PWD/tools/projected.ini"
lib=/opt/android-ndk/toolchains/llvm/prebuilt/linux-x86_64/lib
if [[ -f "$lib/libc++abi.so.1" ]]; then export LD_LIBRARY_PATH="$lib${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"; fi
cd "$(dirname "$dhu")"
"./$(basename "$dhu")" -c "$config" --adb="localhost:$port" --input="$mode"
