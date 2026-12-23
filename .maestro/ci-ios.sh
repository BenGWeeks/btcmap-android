#!/usr/bin/env bash
# Build the simulator host and test on a fresh, disposable iPhone.
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ ! -x iosApp/run-simulator.sh ]]; then
    echo "This checkout needs the iOS simulator host in iosApp/run-simulator.sh." >&2
    exit 1
fi

results=build/maestro/ios
mkdir -p "$results"
device=$(xcrun simctl create "BTC Map Maestro" com.apple.CoreSimulator.SimDeviceType.iPhone-17-Pro)
finish() {
    if [[ $1 != 0 ]]; then
        xcrun simctl io "$device" screenshot "$results/final-screen.png" || true
    fi
    xcrun simctl shutdown "$device" || true
    xcrun simctl delete "$device" || true
}
trap 'finish $?' EXIT
SMOKE_TEST=1 ./iosApp/run-simulator.sh "$device"
bash .maestro/run.sh ios "$device"
