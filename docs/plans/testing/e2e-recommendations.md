# What to automate and how

## Key point: assert on state, not pixels
Most problems found here are *state* bugs (Monaco text ≠ `CodeVM` ≠ file on disk). Tests should read all three:
- Monaco: `webView.evaluateJavascript("window.editor.getValue()")`, `getSelection()`, `getScrollTop()`.
- Kotlin: `codeVM.text.value`, `fileVM.fileUri.value`.
- Disk: read the file back via `contentResolver`.
Add a small test-only JS hook (e.g. `window.__test = {value, selection, scrollTop, pendingSync}`) so tests can wait for the debounce instead of `sleep`.

## Layers
1. **JVM unit tests** (fast, no device): extract the sync logic out of `CodeArea.kt` into a plain class (a "document session": current URI, version, dirty flag, last text from JS).
   Test the orderings directly: `load(B)` arriving before/after a late `onTextChanged(A)`, save during a pending debounce, autosave flag across recompositions. This is where #1–#3 should be pinned down; races are deterministic here.
2. **Instrumented tests with Espresso-Web / `androidx.test.espresso.web`** on the real WebView + Monaco: load a file, `evaluateJavascript` edits, trigger a switch/save through Compose test rules, then assert on disk. Cover the save flush, switch, and per-file view state.
3. **Input-level e2e** (UiAutomator or adb `input` like `../testing/setup.md`, or Maestro): only a few smoke flows, since timing on CI emulators is flaky. Use them for: swipe-scroll does not create a selection, type-after-scroll doesn't delete, Enter inserts a newline after a word that has a suggestion, Ctrl+Z restores after a cut.

## Fixtures
Keep the `montest` set (big file, single huge line, nested dirs, files with distinct content) under `app/src/androidTest/assets/` and copy it to a temp dir per test. Never test on user dirs.

## Not worth automating
Smoothness, IME quirks per vendor keyboard, touch-target feel. Keep those in [manual-checklist.md](manual-checklist.md).
