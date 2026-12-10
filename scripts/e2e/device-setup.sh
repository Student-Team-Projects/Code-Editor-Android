# Device part of scripts/e2e-setup.sh. Runs on the emulator as root (after `adb root`), with Android's sh:
#   adb push scripts/e2e/device-setup.sh .e2e/termux.env /data/local/tmp/
#   adb shell sh /data/local/tmp/device-setup.sh
# Expects Termux installed. Bootstraps it, installs the packages as Termux's user, starts sshd with the
# password from termux.env and grants Termux all-files access.
set -e
T=/data/data/com.termux/files
TMP=/data/local/tmp

die() { echo "error: $*" >&2; exit 1; }
step() { printf '\n== %s\n' "$*"; }

[ "$(id -u)" = 0 ] || die "not root: run adb root first (needs a Google APIs image, see docs/testing/emulator.md)"
[ -f $TMP/termux.env ] || die "$TMP/termux.env missing: push .e2e/termux.env"
. $TMP/termux.env
rm $TMP/termux.env

step "Bootstrapping Termux (first launch)"
am start -n com.termux/.app.TermuxActivity >/dev/null
i=0
while [ ! -x $T/usr/bin/bash ] && [ $i -lt 120 ]; do sleep 1; i=$((i + 1)); done
[ -x $T/usr/bin/bash ] || die "Termux didn't finish its bootstrap"
TERMUX_UID=$(stat -c %u /data/data/com.termux)

# Runs a bash script as Termux's user, with Termux's environment.
as_termux() {
    printf '%s\n' "$1" > $TMP/e2e-cmd.sh
    chmod 644 $TMP/e2e-cmd.sh
    su "$TERMUX_UID" $T/usr/bin/env -i HOME=$T/home PREFIX=$T/usr TMPDIR=$T/usr/tmp \
        PATH=$T/usr/bin LD_PRELOAD=$T/usr/lib/libtermux-exec.so LANG=en_US.UTF-8 TERM=dumb \
        $T/usr/bin/bash $TMP/e2e-cmd.sh
    rm $TMP/e2e-cmd.sh
}

step "Installing packages (a few minutes on the first run)"
as_termux 'yes | pkg update -y >/dev/null 2>&1; pkg install -y openssh clang make git'

step "Configuring sshd"
as_termux "
cfg=\$PREFIX/etc/ssh/sshd_config
grep -q '^ListenAddress 127.0.0.1' \"\$cfg\" || echo 'ListenAddress 127.0.0.1' >> \"\$cfg\"
printf '%s\n%s\n' '$TERMUX_PASSWORD' '$TERMUX_PASSWORD' | passwd >/dev/null
grep -q 'pgrep -x sshd' ~/.bashrc 2>/dev/null || echo 'pgrep -x sshd >/dev/null || sshd' >> ~/.bashrc
"

step "Starting sshd inside the Termux app"
# Files created through su lack the app's SELinux categories, so Termux itself couldn't use them.
chcon -hR "$(ls -Zd $T | cut -d' ' -f1)" $T
am force-stop com.termux
am start -n com.termux/.app.TermuxActivity >/dev/null
i=0
while ! pgrep -x sshd >/dev/null && [ $i -lt 30 ]; do sleep 1; i=$((i + 1)); done
pgrep -x sshd >/dev/null || die "sshd didn't start"

step "Granting Termux all-files access"
appops set com.termux MANAGE_EXTERNAL_STORAGE allow
echo "Termux is ready (user $(stat -c %U /data/data/com.termux))"
