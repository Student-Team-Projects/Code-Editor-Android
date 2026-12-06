#!/usr/bin/env bash
# Runs the JVM unit tests and the E2E smoke tests, and prints how long each took.
# Needs the emulator prepared by scripts/e2e-setup.sh. See docs/testing/running.md.
#
# Usage: scripts/test-all.sh [--extended]   --extended runs every E2E test, not only the smoke ones
set -euo pipefail

ROOT=$(cd "$(dirname "$0")/.." && pwd)
CREDENTIALS="$ROOT/.e2e/termux.env"
cd "$ROOT"

[[ -f $CREDENTIALS ]] || { echo "error: $CREDENTIALS missing: run scripts/e2e-setup.sh first" >&2; exit 1; }
# shellcheck source=/dev/null
source "$CREDENTIALS"

filter=(-Pandroid.testInstrumentationRunnerArguments.annotation=com.example.codeeditor.e2e.Smoke)
[[ ${1:-} == --extended ]] && filter=()

timed() {
    local name=$1; shift
    local start=$SECONDS
    "$@"
    echo "$name: $((SECONDS - start)) s"
}

# mobile-mcp's helper holds the UI-automation connection that UiAutomator needs.
adb shell pkill -f com.mobilenext.mobilecli >/dev/null 2>&1 || true

timed "JVM unit tests" ./gradlew -q testDebugUnitTest
timed "E2E tests" ./gradlew -q connectedDebugAndroidTest "${filter[@]}" \
    -Pandroid.testInstrumentationRunnerArguments.termuxUser="$TERMUX_USER" \
    -Pandroid.testInstrumentationRunnerArguments.termuxPassword="$TERMUX_PASSWORD"
