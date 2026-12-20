#!/usr/bin/env bash
# Reopen the installed Android Auto phone and Google's head-unit simulator.
set -euo pipefail
cd "$(dirname "$0")/.."
config="$PWD/tools/projected.ini"
phone_options=()
head_unit=()
if [[ ${WF_HEADLESS:-0} == 1 ]]; then
    command -v xvfb-run >/dev/null || { echo 'Install xvfb-run for background projection.' >&2; exit 1; }
    phone_options=(-no-window -no-audio)
    head_unit=(xvfb-run -a)
fi
sdk=${ANDROID_HOME:-$HOME/Android/Sdk}
adb="$sdk/platform-tools/adb"
dhu=${DHU_BIN:-$sdk/extras/google/auto/desktop-head-unit}
avd=WaveForestAuto
mode=${1:-hybrid}
case "$mode" in touch|rotary|hybrid) ;; *) echo "Use touch, rotary or hybrid" >&2; exit 2;; esac
[[ -x "$dhu" ]] || { echo "Install Android Auto Desktop Head Unit in SDK Tools." >&2; exit 1; }
serial=
for device in $("$adb" devices | awk '/^emulator-.*device$/{print $1}'); do
    if "$adb" -s "$device" emu avd name | tr -d '\r' | grep -Fxq "$avd"; then
        serial=$device
        break
    fi
done
if [[ -z "$serial" ]]; then
    "$sdk/emulator/emulator" -list-avds | grep -Fxq "$avd" || { echo "Missing AVD $avd" >&2; exit 1; }
    serial=emulator-5566
    if "$adb" devices | grep -q "^$serial[[:space:]]"; then
        echo "$serial is occupied. Start $avd from Device Manager first." >&2
        exit 1
    fi
    mkdir -p .gradle
    nohup "$sdk/emulator/emulator" "${phone_options[@]}" -avd "$avd" -port 5566 -no-boot-anim -gpu auto -memory 4096 >.gradle/phone-emulator.log 2>&1 </dev/null &
fi
phone(){ "$adb" -s "$serial" "$@"; }
timeout 120 "$adb" -s "$serial" wait-for-device
phone emu avd name | tr -d '\r' | grep -Fxq "$avd" || exit 1
for i in {1..90}; do
    [[ "$(phone shell getprop sys.boot_completed)" == 1 ]] && break
    sleep 1
done
running(){ phone shell dumpsys activity services com.google.android.projection.gearhead | grep -F 'ServiceRecord{' | grep -F 'DeveloperHeadUnitNetworkService' >/dev/null; }
if ! running; then
    phone shell am start -a com.google.android.projection.gearhead.SETTINGS -p com.google.android.projection.gearhead
    echo 'In Android Auto on the emulator, choose ⋮ → Start head unit server.'
    for i in {1..120}; do running && break; sleep 1; done
    running || exit 1
fi
port=$(phone forward tcp:0 tcp:5277)
trap 'phone forward --remove "tcp:$port"' EXIT
lib=/opt/android-ndk/toolchains/llvm/prebuilt/linux-x86_64/lib
if [[ -f "$lib/libc++abi.so.1" ]]; then export LD_LIBRARY_PATH="$lib${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"; fi
cd "$(dirname "$dhu")"
"${head_unit[@]}" "./$(basename "$dhu")" -c "$config" --adb="localhost:$port" --input="$mode"
