#!/usr/bin/env bash
# Run the same suite against an already installed, signed-out app.
set -euo pipefail
cd "$(dirname "$0")/.."
platform=${1:?Specify android or ios}
device=${2:?Specify an emulator serial or simulator UDID}
case "$platform" in
    android) app_id=org.btcmap.debug ;;
    ios) app_id=org.btcmap.simulator ;;
    *) echo "Expected android or ios" >&2; exit 2 ;;
esac
export MAESTRO_CLI_NO_ANALYTICS=1 MAESTRO_CLI_NO_UPDATE_CHECK=1
results="build/maestro/$platform"
mkdir -p "$results"
maestro --device "$device" test -e "APP_ID=$app_id" \
    --format JUNIT --output "$results/report.xml" \
    --debug-output "$results" --test-output-dir "$results" --flatten-debug-output \
    .maestro/flows
