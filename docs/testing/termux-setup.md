# Preparing Termux for the tests

With the [test emulator](emulator.md) running, run once:

```bash
scripts/e2e-setup.sh            # or: scripts/e2e-setup.sh -s emulator-5556
```

It takes a few minutes the first time (package downloads) and can be rerun safely.

## What it does

1. `adb root`, after checking that the image allows it.
2. Installs Termux (pinned release from GitHub, checksum verified) and launches it once for its bootstrap. `TERMUX_APK=path` uses a local APK instead.
3. As Termux's own user (`su <uid>` with Termux's environment): `pkg install openssh clang make git`, `ListenAddress 127.0.0.1` in `sshd_config`, a random test password, and `sshd` started from `~/.bashrc`.
4. Relabels Termux's files: files created through `su` lack the app's SELinux categories, and Termux couldn't use them.
5. Restarts Termux, so `sshd` runs inside the app as it would on a phone.
6. Gives Termux all-files access, so it can build projects in shared storage.
7. Saves the emulator snapshot `e2e-ready`.

## The password

The script writes the Termux user and password to `.e2e/termux.env` (git-ignored), and `scripts/test-all.sh` passes them to the tests as instrumentation arguments (`termuxUser`, `termuxPassword`). The password exists only in this AVD. A rerun keeps it; delete the file to get a new one.

## Notes

- Shared storage is mounted `noexec`, so the test project's Makefile builds the binary in Termux's home.
- On a phone, set Termux up by hand as the app's Termux connection panel describes; the script targets the emulator only.
