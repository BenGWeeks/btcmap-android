#!/bin/bash
# Build the native Compose framework and install a simulator-only SwiftUI host.
set -euo pipefail
cd "$(dirname "$0")/.."
device=${1:-booted}
if [[ "$device" != booted ]]; then
    xcrun simctl bootstatus "$device" -b
fi
if [[ -z "${JAVA_HOME:-}" && -x /opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home/bin/java ]]; then
    export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
fi
./gradlew "-Dorg.gradle.jvmargs=-Xmx5g -Dfile.encoding=UTF-8" :ui:linkDebugFrameworkIosSimulatorArm64 \
    :ui:iosSimulatorArm64AggregateResources --console=plain

frameworks="$PWD/ui/build/bin/iosSimulatorArm64/debugFramework"
app="$PWD/iosApp/build/BTCMap.app"
# Do not merge old resources or database snapshots into the new bundle.
rm -rf "$app"
mkdir -p "$app/Frameworks"
ditto ui/build/kotlin-multiplatform-resources/aggregated-resources/iosSimulatorArm64 "$app/compose-resources"
ditto "$frameworks/BTCMapKit.framework" "$app/Frameworks/BTCMapKit.framework"
xcrun --sdk iphonesimulator swiftc -parse-as-library -target arm64-apple-ios18.0-simulator \
    -sdk "$(xcrun --sdk iphonesimulator --show-sdk-path)" -F "$frameworks" \
    -framework BTCMapKit -Xlinker -rpath -Xlinker @executable_path/Frameworks \
    iosApp/BTCMap.swift -o "$app/BTCMap"
cp iosApp/Info.plist app/src/main/assets/bundled-*.sqlite "$app/"
cp app/src/main/assets/material-symbols-outlined-2026-08-28.ttf "$app/material-symbols.ttf"
for scale in 2 3; do
    sips -Z "$((60 * scale))" desktopApp/src/main/resources/btc-map.png \
        --out "$app/AppIcon60x60@${scale}x.png" >/dev/null
done
codesign --force --sign - "$app/Frameworks/BTCMapKit.framework"
codesign --force --sign - "$app"
xcrun simctl install "$device" "$app"
open -a Simulator
if [[ "${SMOKE_TEST:-0}" == 1 ]]; then
    # simctl redirects /tmp paths into the simulated device when the checkout
    # lives under /tmp. Capture on the host first, then keep the usual build logs.
    mkdir -p "$HOME/Library/Logs"
    log_dir=$(mktemp -d "$HOME/Library/Logs/BTCMap.XXXXXX")
    log="$log_dir/launch.log"
    errors="$log_dir/launch-errors.log"
    touch "$log" "$errors"
    trap 'mv "$log" "$errors" iosApp/build/ && rmdir "$log_dir"' EXIT
    result=$(xcrun simctl launch --terminate-running-process --stdout="$log" \
        --stderr="$errors" "$device" org.btcmap.simulator)
    echo "$result"
    pid=${result##* }
    for ((i = 0; i < 60; i++)); do
        if ! kill -0 "$pid" 2>/dev/null; then
            echo "BTC Map exited before the first markers appeared." >&2
            exit 1
        fi
        if grep -Fq 'BTC Map: first markers drawn' "$log"; then
            echo "Loaded a non-empty map viewport."
            exit 0
        fi
        sleep 1
    done
    echo "No markers reported in 60 seconds. Check the current viewport and launch logs." >&2
    exit 1
fi
xcrun simctl launch --terminate-running-process "$device" org.btcmap.simulator
