#!/usr/bin/env bash
# Prepares a running test emulator (docs/testing/emulator.md) for the E2E tests:
# installs Termux with openssh, clang, make and git, starts sshd with a test password,
# and saves the snapshot `e2e-ready`. See docs/testing/termux-setup.md.
# The steps are in scripts/e2e/, so a sandboxed agent can run them one by one.
#
# Usage: scripts/e2e-setup.sh [-s SERIAL]
set -euo pipefail

ROOT=$(cd "$(dirname "$0")/.." && pwd)
ADB=(adb)
if [[ ${1:-} == -s ]]; then ADB=(adb -s "$2"); fi

"$ROOT/scripts/e2e/prepare.sh"

"${ADB[@]}" root >/dev/null
"${ADB[@]}" wait-for-device
until [[ $("${ADB[@]}" shell getprop sys.boot_completed | tr -d '\r') == 1 ]]; do sleep 1; done

"${ADB[@]}" shell pm path com.termux >/dev/null 2>&1 || "${ADB[@]}" install -g "$ROOT/.e2e/termux.apk"
"${ADB[@]}" push -q "$ROOT/scripts/e2e/device-setup.sh" "$ROOT/.e2e/termux.env" /data/local/tmp/
"${ADB[@]}" shell sh /data/local/tmp/device-setup.sh
"${ADB[@]}" emu avd snapshot save e2e-ready

echo
echo "Done: snapshot e2e-ready saved. Run scripts/test-all.sh."
