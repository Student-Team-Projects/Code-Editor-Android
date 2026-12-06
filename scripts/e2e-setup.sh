#!/usr/bin/env bash
# Prepares a running test emulator (docs/testing/emulator.md) for the E2E tests:
# installs Termux with openssh, clang, make and git, starts sshd with a test password,
# and saves the snapshot `e2e-ready`. See docs/testing/termux-setup.md.
#
# Usage: scripts/e2e-setup.sh [-s SERIAL]
#   TERMUX_APK=path   use a local Termux APK instead of downloading the pinned one
set -euo pipefail

TERMUX_VERSION=v0.118.3
TERMUX_URL="https://github.com/termux/termux-app/releases/download/$TERMUX_VERSION/termux-app_${TERMUX_VERSION}%2Bgithub-debug_x86_64.apk"
TERMUX_SHA256=3550e61f4d9eb49b712fd1bd9519dc37085a4d8eb597c57a340f0a64859b7144
SNAPSHOT=e2e-ready

ROOT=$(cd "$(dirname "$0")/.." && pwd)
CREDENTIALS="$ROOT/.e2e/termux.env"
T=/data/data/com.termux/files

ADB=(adb)
if [[ ${1:-} == -s ]]; then ADB=(adb -s "$2"); fi

step() { printf '\n== %s\n' "$*"; }
die() { echo "error: $*" >&2; exit 1; }
sh_() { "${ADB[@]}" shell "$@"; }

WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

# Runs a bash script as Termux's user, with Termux's environment.
as_termux() {
    printf '%s\n' "$1" > "$WORK/cmd.sh"
    "${ADB[@]}" push -q "$WORK/cmd.sh" /data/local/tmp/e2e-cmd.sh
    sh_ chmod 644 /data/local/tmp/e2e-cmd.sh
    sh_ su "$TERMUX_UID" $T/usr/bin/env -i HOME=$T/home PREFIX=$T/usr TMPDIR=$T/usr/tmp \
        PATH=$T/usr/bin LD_PRELOAD=$T/usr/lib/libtermux-exec.so LANG=en_US.UTF-8 TERM=dumb \
        $T/usr/bin/bash /data/local/tmp/e2e-cmd.sh
}

# Files created through su lack the app's SELinux categories, so Termux itself couldn't use them.
relabel() {
    sh_ 'chcon -hR "$(ls -Zd '$T' | cut -d" " -f1)" '$T
}

step "Checking the emulator"
[[ $(sh_ getprop ro.build.type | tr -d '\r') == userdebug ]] \
    || die "not a Google APIs (userdebug) image: Play Store images refuse adb root. See docs/testing/emulator.md"
"${ADB[@]}" root >/dev/null
"${ADB[@]}" wait-for-device
until [[ $(sh_ getprop sys.boot_completed | tr -d '\r') == 1 ]]; do sleep 1; done
[[ $(sh_ id -u | tr -d '\r') == 0 ]] || die "adb root didn't take effect"

step "Installing Termux $TERMUX_VERSION"
if ! sh_ pm path com.termux >/dev/null 2>&1; then
    apk=${TERMUX_APK:-}
    if [[ -z $apk ]]; then
        apk="$WORK/termux.apk"
        curl -fsSL -o "$apk" "$TERMUX_URL"
        echo "$TERMUX_SHA256  $apk" | sha256sum -c --quiet || die "Termux APK checksum mismatch"
    fi
    "${ADB[@]}" install -g "$apk"
else
    echo "already installed"
fi

step "Bootstrapping Termux (first launch)"
sh_ am start -n com.termux/.app.TermuxActivity >/dev/null
for _ in $(seq 120); do
    sh_ "[ -x $T/usr/bin/bash ]" && break
    sleep 1
done
sh_ "[ -x $T/usr/bin/bash ]" || die "Termux didn't finish its bootstrap"
TERMUX_UID=$(sh_ stat -c %u /data/data/com.termux | tr -d '\r')
TERMUX_USER=$(sh_ stat -c %U /data/data/com.termux | tr -d '\r')

step "Installing packages (a few minutes on the first run)"
as_termux 'yes | pkg update -y >/dev/null 2>&1; pkg install -y openssh clang make git'

step "Configuring sshd"
if [[ -f $CREDENTIALS ]]; then
    # shellcheck source=/dev/null
    source "$CREDENTIALS"
else
    TERMUX_PASSWORD=$(head -c 24 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 16)
fi
as_termux "
cfg=\$PREFIX/etc/ssh/sshd_config
grep -q '^ListenAddress 127.0.0.1' \"\$cfg\" || echo 'ListenAddress 127.0.0.1' >> \"\$cfg\"
printf '%s\n%s\n' '$TERMUX_PASSWORD' '$TERMUX_PASSWORD' | passwd >/dev/null
grep -q 'pgrep -x sshd' ~/.bashrc 2>/dev/null || echo 'pgrep -x sshd >/dev/null || sshd' >> ~/.bashrc
"
mkdir -p "$(dirname "$CREDENTIALS")"
printf 'TERMUX_USER=%s\nTERMUX_PASSWORD=%s\n' "$TERMUX_USER" "$TERMUX_PASSWORD" > "$CREDENTIALS"
chmod 600 "$CREDENTIALS"

step "Starting sshd inside the Termux app"
relabel
sh_ am force-stop com.termux
sh_ am start -n com.termux/.app.TermuxActivity >/dev/null
for _ in $(seq 30); do
    sh_ pgrep -x sshd >/dev/null && break
    sleep 1
done
sh_ pgrep -x sshd >/dev/null || die "sshd didn't start"

step "Granting Termux all-files access"
sh_ appops set com.termux MANAGE_EXTERNAL_STORAGE allow

step "Saving snapshot $SNAPSHOT"
"${ADB[@]}" emu avd snapshot save "$SNAPSHOT"

echo
echo "Done. Credentials are in ${CREDENTIALS#"$ROOT/"} (git-ignored). Run scripts/test-all.sh."
