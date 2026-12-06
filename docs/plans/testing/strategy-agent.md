# Strategy: how to implement it (`test/strategy`)

Fills gaps in [strategy.md](strategy.md). Written against `UI` @ `1d1e68c`. **Implemented** on `test/strategy` @ `0d81ab5`; the sections below describe what was built, and the docs for running it are in the project's `docs/testing/`. The editor-specific advice in [e2e-recommendations.md](e2e-recommendations.md) still applies; this file adds the workflow test, the Termux environment, and how everything is run.

## Where things are now

- **JVM:** 8 real test classes in `app/src/test` (terminal, `termux`, `ssh`, `TerminalVM`), plus the template `ExampleUnitTest` in both Java and Kotlin (delete them).
- **Instrumented:** only the template `ExampleInstrumentedTest`. Espresso and the Compose test rule are already dependencies; UiAutomator isn't.
- **Hard to test:** most logic sits in `MainActivity` and the static Java controllers. Per [strategy.md](strategy.md), new code (as the Stage 1 Agent files plan it) goes into pure classes; old code is extracted only when a PR touches it.

## The TODO in strategy.md: where fixtures live

In the project, under `app/src/androidTest/assets/fixtures/`. The automated tests need them, so storing them there keeps the tests self-contained. Quasi-automated checks push the same files with `adb push`, so there's one copy. Tests copy them into a fresh folder per run and never touch the user's files.

## E2E: the standard workflow (`StandardWorkflowTest`, smoke)

Driven from `StartActivity`:

1. **New project:** "New project" opens the system picker. The test creates `~/e2e-<time>` in Termux's home over its Termux connection (the picker's own "New folder" proved flaky, and it isn't the app's code), then `FolderPicker` opens Termux's root, the folder, "Use this folder" and "Allow". The real picker is the only way to get a tree URI permission, so it stays in the test.
2. **Write a C++ app and a Makefile:** the New File dialog (Espresso), then set the text through the `WebView` (`evaluateJavascript("editor.setValue(..)")` on the UI thread). The Makefile needs a real tab. Then save, and read the file back over Termux. Typing itself is covered by the editor tests in [e2e-recommendations.md](e2e-recommendations.md), not here.
3. **Compile and run:** the Terminal tab, then `make && ./main` in the project (`TerminalScreen`; Compose rule with `TerminalTestTags`). Wait up to 60 s for the output and no failure line. Since `fix/termux3` the project is in Termux's home, so shared storage's `noexec` no longer needs a workaround.
4. **Git** (since `fix/git1`): init, add all and commit from the Git panel, then the repository has the commit and a clean status.
5. **Open existing:** restart the activity through "Continue project". The tree lists `main.cpp`, and opening it shows the saved text.

Extended tests cover the rest: `TerminalFollowsProjectTest` (the terminal enters shared-storage and Termux projects, also after "Continue project") and `GitSharedStorageTest` (git through JGit, unsaved edits, the author setting).

## Environment: an emulator with Termux

**Decided:** this environment, the terminal's test tags and the password argument. `su` to Termux's uid works on the API 34 Google APIs image, so the `RUN_COMMAND` fallback isn't needed.

A script in the project, `scripts/e2e-setup.sh`, so the tests "just work" after one setup run. It configures an already created AVD; how to create that AVD, and how to run the script, goes in the repo's `docs/` (see below).

- **AVD:** a separate test AVD (e.g. `e2e`) from a *Google APIs* x86_64 image, API 34. Not *Google Play*: Play images refuse `adb root`, which is needed below. It's the same emulator, only a different system image. Pin the image, because the picker's UI differs between versions.
- **Start** it, then `adb root`.
- **Install** the x86_64 Termux APK from Termux's GitHub releases, and launch it once (`am start`) for its bootstrap. Wait until `$PREFIX/bin/bash` exists.
- **As Termux's uid** (`adb root`, then `su <uid>` with Termux's `PREFIX`/`HOME`/`PATH`): `pkg install -y openssh clang make git`, then `ListenAddress 127.0.0.1`, set a test password, and start `sshd`. Never run `pkg` as root: it leaves files Termux can't use. Files created through `su` also lack the app's SELinux categories, so the script relabels them (`chcon -hR` with the label of Termux's data folder), then restarts Termux, whose `~/.bashrc` starts `sshd` inside the app.
- **Storage access:** the script grants it to Termux; the tests grant it to the app themselves, because installing the app (e.g. `connectedAndroidTest`) resets it.
- **Snapshot:** save an emulator snapshot `e2e-ready` (`adb emu avd snapshot save`). Tests start from it, which keeps one run within the 2-minute budget (no bootstrap, `sshd` already running).
- The test gets the password as the instrumentation argument `termuxPassword` (kept in a git-ignored file), finds Termux's user from its uid, clears the stored host key (it changes when Termux is set up again) and connects the app's shared `TermuxSession` directly; the connection panel itself is left to its own tests.
- **Animations off:** every test starts with `E2e.prepareDevice()`, which also sets the animation scales to 0. While the picker's window faded out over the app, Android dropped Espresso's taps as untrusted ("occlusion" in logcat); that was also the cause of `SidebarTest`'s occasional failures.
- **UI-automation conflict:** another tool's on-device helper may hold the UI-automation connection, so UiAutomator fails with "already registered". `test-all.sh` stops the helper first. Nothing secret is committed: the password exists only in the test AVD.

## Docs in the repo (`docs/`)

Create a `docs/` folder in the project, one file per aspect:

- `docs/testing/emulator.md`: creating the test AVD (`sdkmanager` for the pinned image, `avdmanager create avd`), and why it isn't a Play Store image;
- `docs/testing/termux-setup.md`: running `scripts/e2e-setup.sh`, what it does, how to redo it, and the password argument;
- `docs/testing/running.md`: the commands in the table below.

## Running and the 2-minute budget

| Layer | Command | Target time |
| --- | --- | --- |
| JVM unit | `./gradlew testDebugUnitTest` | < 20 s |
| E2E smoke (a custom `@Smoke` annotation: UI checks + the workflow) | `connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.annotation=…Smoke` | < 90 s |
| E2E extended (everything else, per feature) | `connectedDebugAndroidTest` | only before a PR |
| Quasi-automated | [manual-checklist.md](manual-checklist.md) | agent part < 10 min |

`scripts/test-all.sh` runs the first two and prints the time each took.

## Quasi-automated checks

Tag every item in [manual-checklist.md](manual-checklist.md) as `(agent)`, meaning it can be done with adb as in [setup.md](setup.md), or `(human)`, meaning it needs real fingers, a real IME or a judgement of feel. Keep the `(human)` list to about 10 items. Each Stage 1 PR's checks (in its Agent file) move into the checklist when the PR merges, but only if they are still worth repeating.

## First PR contents

- `scripts/e2e-setup.sh` and `scripts/test-all.sh`;
- the `docs/` folder above;
- the fixtures folder;
- the UiAutomator dependency and test tags;
- `StandardWorkflowTest`;
- a sidebar/tab smoke test for `ui-tweaks1`: each icon shows its panel, tapping it again collapses the side panel, and the tabs switch;
- the checklist tags;
- the template tests deleted.

## Open questions

- **CI:** unit tests on GitHub Actions are cheap. The Termux emulator would be slow and flaky there. Suggested: unit tests only in CI; E2E runs locally before each PR.
- **Termux on a real phone:** the script targets the emulator only. On a phone, the setup stays the manual steps in [../termux-communication/stage-1-agent.md](../termux-communication/stage-1-agent.md).
