# Running the tests

| What | Command | Time |
| --- | --- | --- |
| Everything before a PR | `scripts/test-all.sh` | ~1.5 min |
| JVM unit tests | `./gradlew testDebugUnitTest` | < 20 s |
| E2E smoke tests | see below | < 90 s |
| All E2E tests | `scripts/test-all.sh --extended` | longer |

The E2E tests need the [test emulator](emulator.md), [prepared](termux-setup.md) and running. `scripts/test-all.sh` passes them the Termux password. To run the smoke tests by hand:

```bash
source .e2e/termux.env
./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.annotation=com.example.codeeditor.e2e.Smoke \
  -Pandroid.testInstrumentationRunnerArguments.termuxPassword="$TERMUX_PASSWORD"
```

One class: `-Pandroid.testInstrumentationRunnerArguments.class=com.example.codeeditor.e2e.SidebarTest`.

## Step by step (e.g. for a sandboxed agent)

Build with `./gradlew assembleDebug assembleDebugAndroidTest`, then only these need the emulator:

```bash
adb shell pkill -f com.mobilenext.mobilecli   # if mobile-mcp was used
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb install -r -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -e annotation com.example.codeeditor.e2e.Smoke -e termuxPassword <password> \
  com.example.codeeditor.test/androidx.test.runner.AndroidJUnitRunner
```

## Writing tests

- Mark the quick, essential ones `@Smoke`; the smoke run must stay under 90 s.
- Shared helpers are in `e2e/E2e.kt`; files the tests copy to the device are in `androidTest/assets/fixtures/`.
- Compose parts need a `testTag` to be found (see `TerminalTestTags`).

## Troubleshooting

- `UiAutomationService … already registered`: another tool holds UI automation, usually mobile-mcp's helper. `scripts/test-all.sh` stops it; by hand see above.
- `Can't connect to Termux`: `sshd` isn't running; open the Termux app on the emulator.
