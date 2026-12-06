# Running the tests

| What | Command | Time |
| --- | --- | --- |
| Everything before a PR | `scripts/test-all.sh` | ~1.5 min |
| JVM unit tests | `./gradlew testDebugUnitTest` | < 20 s |
| E2E smoke tests | see below | < 90 s |
| All E2E tests | `scripts/test-all.sh --extended` | longer |

The E2E tests need the [test emulator](emulator.md), [prepared](termux-setup.md) and running. `scripts/test-all.sh` passes them the Termux credentials. To run the smoke tests by hand:

```bash
source .e2e/termux.env
./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.annotation=com.example.codeeditor.e2e.Smoke \
  -Pandroid.testInstrumentationRunnerArguments.termuxUser="$TERMUX_USER" \
  -Pandroid.testInstrumentationRunnerArguments.termuxPassword="$TERMUX_PASSWORD"
```

One class: `-Pandroid.testInstrumentationRunnerArguments.class=com.example.codeeditor.e2e.SidebarTest`.

## Writing tests

- Mark the quick, essential ones `@Smoke`; the smoke run must stay under 90 s.
- Shared helpers are in `e2e/E2e.kt`; files the tests copy to the device are in `androidTest/assets/fixtures/`.
- Compose parts need a `testTag` to be found (see `TerminalTestTags`).

## Troubleshooting

- `UiAutomationService … already registered`: another tool holds UI automation, usually mobile-mcp's helper. `scripts/test-all.sh` stops it; by hand: `adb shell pkill -f com.mobilenext.mobilecli`.
- `Can't connect to Termux`: `sshd` isn't running; open the Termux app on the emulator.
