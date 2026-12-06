#!/usr/bin/env bash
# Host part of scripts/e2e-setup.sh; needs no device, so it also runs in a sandbox.
# Downloads the pinned Termux APK to .e2e/termux.apk and creates .e2e/termux.env with a test password.
set -euo pipefail

TERMUX_VERSION=v0.118.3
TERMUX_URL="https://github.com/termux/termux-app/releases/download/$TERMUX_VERSION/termux-app_${TERMUX_VERSION}%2Bgithub-debug_x86_64.apk"
TERMUX_SHA256=3550e61f4d9eb49b712fd1bd9519dc37085a4d8eb597c57a340f0a64859b7144

DIR="$(cd "$(dirname "$0")/../.." && pwd)/.e2e"
mkdir -p "$DIR"

apk="$DIR/termux.apk"
if ! echo "$TERMUX_SHA256  $apk" | sha256sum -c --quiet >/dev/null 2>&1; then
    curl -fsSL -o "$apk.part" "$TERMUX_URL"
    echo "$TERMUX_SHA256  $apk.part" | sha256sum -c --quiet || { echo "error: Termux APK checksum mismatch" >&2; exit 1; }
    mv "$apk.part" "$apk"
fi

# A rerun keeps the password, so a prepared emulator stays usable.
env="$DIR/termux.env"
if [[ ! -f $env ]]; then
    printf 'TERMUX_PASSWORD=%s\n' "$(head -c 24 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 16)" > "$env"
    chmod 600 "$env"
fi
echo "Prepared .e2e/termux.apk and .e2e/termux.env"
