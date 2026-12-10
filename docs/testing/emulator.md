# The test emulator

The E2E tests run on a separate AVD made from a **Google APIs** x86_64 image, API 34. It's the same emulator you already use, only a different system image:

- Not *Google Play*: Play images are production builds and refuse `adb root`, which `scripts/e2e-setup.sh` needs.
- Keep API 34: the tests drive the system folder picker, whose UI differs between versions.

## Creating it

In Android Studio: Device Manager → *Create Virtual Device* → *Pixel Tablet* → the *x86_64 / API 34 / Google APIs* image (not "Google Play").

Or on the command line (`$ANDROID_HOME/cmdline-tools/latest/bin`):

```bash
sdkmanager "system-images;android-34;google_apis;x86_64"
avdmanager create avd -n e2e -d pixel_tablet -k "system-images;android-34;google_apis;x86_64"
```

Start it from the Device Manager or with `emulator -avd e2e`, then prepare it once with [termux-setup.md](termux-setup.md).

## Starting it later

`scripts/e2e-setup.sh` saves the snapshot `e2e-ready`. Start from it so Termux and `sshd` are already running:

```bash
emulator -avd e2e -snapshot e2e-ready
```

If `sshd` isn't running (e.g. after a cold boot), opening the Termux app starts it.
