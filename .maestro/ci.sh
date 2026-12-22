#!/usr/bin/env bash
# For disposable CI emulators only. Local instructions are in README.md.
set -euo pipefail
device=${1:?Pass the Android emulator serial}
[[ $device =~ ^emulator-[0-9]+$ ]] || exit 1
adb_device() { adb -s "$device" "$@"; }

adb_device shell cmd connectivity airplane-mode enable
adb_device shell svc wifi disable
adb_device install -r app/build/outputs/apk/debug/app-x86_64-debug.apk

args=()
if [[ ${GITHUB_EVENT_NAME:-} == pull_request ]]; then
    args+=(--include-tags smoke)
fi

results=build/maestro
mkdir -p "$results"
# Android screenrecord stops automatically after three minutes.
adb_device shell screenrecord --size 720x1280 --bit-rate 2000000 /sdcard/maestro.mp4 &
recorder=$!
finish() {
    adb_device shell pkill -INT screenrecord || true
    wait "$recorder" || true
    if [[ $1 != 0 ]]; then
        adb_device exec-out screencap -p > "$results/final-screen.png" || true
        adb_device pull /sdcard/maestro.mp4 "$results/" || true
    fi
}
trap 'finish $?' EXIT
maestro --device "$device" test --format JUNIT --output "$results/report.xml" \
    --debug-output "$results" --test-output-dir "$results" --flatten-debug-output \
    "${args[@]}" .maestro/flows
