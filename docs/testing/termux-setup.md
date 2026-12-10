# Preparing Termux for the tests

With the [test emulator](emulator.md) running, run once:

```bash
scripts/e2e-setup.sh            # or: scripts/e2e-setup.sh -s emulator-5556
```

It takes a few minutes the first time (package downloads) and can be rerun safely.

## What it does

1. `scripts/e2e/prepare.sh` (host): downloads the pinned Termux release to `.e2e/termux.apk` (checksum verified) and writes a random test password to `.e2e/termux.env`. Both are git-ignored.
2. `adb root`, then installs Termux.
3. `scripts/e2e/device-setup.sh` (on the device, as root):
   - launches Termux once for its bootstrap;
   - as Termux's own user (`su <uid>` with Termux's environment): `pkg install openssh clang make git`, `ListenAddress 127.0.0.1` in `sshd_config`, the test password, and `sshd` started from `~/.bashrc`;
   - relabels Termux's files: files created through `su` lack the app's SELinux categories, and Termux couldn't use them;
   - restarts Termux, so `sshd` runs inside the app as it would on a phone;
   - gives Termux all-files access, so the terminal can enter projects in shared storage.
4. Saves the emulator snapshot `e2e-ready`.

## Step by step (e.g. for a sandboxed agent)

The same steps, where only the `adb` commands need to reach the emulator:

```bash
scripts/e2e/prepare.sh                      # needs github.com
adb root
adb install -g .e2e/termux.apk              # skip if Termux is installed
adb push scripts/e2e/device-setup.sh .e2e/termux.env /data/local/tmp/
adb shell sh /data/local/tmp/device-setup.sh
adb emu avd snapshot save e2e-ready
```

## The password

`scripts/test-all.sh` passes the password to the tests as the instrumentation argument `termuxPassword`; the tests find Termux's user themselves. The password exists only in this AVD. A rerun keeps it; delete `.e2e/termux.env` to get a new one.

## Notes

- The workflow test keeps its project in Termux's home: shared storage is mounted `noexec`, so a program built there couldn't run.
- On a phone, set Termux up by hand as the app's Termux connection panel describes; the script targets the emulator only.
