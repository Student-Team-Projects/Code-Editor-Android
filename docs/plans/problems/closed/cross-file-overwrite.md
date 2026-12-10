# Switching files can write one file's content into another

**Severity:** data loss (a whole file overwritten, silently).

**Found:** `monaco-editor` @ `47f8a05`.
**Resolution:** no longer applies since the `UI` merge: the Compose `MainScreen`/`CodeArea` path isn't started by any activity, and saving reads `editor.getValue()` directly ([../open/dead-compose-code.md](../open/dead-compose-code.md)). No regression test.

## Reproduction (reproduced 1 of ~10 attempts, timing dependent)
1. Open the folder `montest` with autosave on (default).
2. Open `Small.kt`, tap into the editor, type something.
3. Tap `notes.txt` in the tree **about 250–400 ms after the last keystroke**.
4. Keep alternating: type, then switch, with delays between 0.22 and 0.27 s
   (`racewin.sh`, see [../testing/setup.md](../../testing/setup.md)).

Observed: the editor showed `notes.txt` text, highlighted as Kotlin, while the current file was `Small.kt`.
The next autosave wrote it, so `Small.kt` on disk became `plain text file B\nsecond line\n_M5__M7__N2__N3__N4_`.
Nothing in the UI shows which file is open, so the user cannot notice.

## Likely cause
`CodeArea.kt` + `index.html`:
- JS sends the text 300 ms after the last change (debounce). Kotlin sets `isSelfUpdate = true` and updates `CodeVM`.
- If that delayed `onTextChanged(oldFileText)` arrives after `readTextFromUri` has put the new file into `CodeVM`, it overwrites `CodeVM` with the old file's text. The `LaunchedEffect` then sees `isSelfUpdate` and skips pushing anything to Monaco.
- More generally, `isSelfUpdate` is a single boolean shared across asynchronous events. A stale `true` makes the next real external update (a file load) be skipped.
- `fileUri` changes independently of the text, so the text and file identity can diverge.

## Fix ideas
- On a file switch, cancel the pending debounce in JS, or send the file id along with the text and ignore text for a file that is no longer current.
- Replace `isSelfUpdate` with a version counter (Kotlin increments it on load; JS echoes it back).
- Better: one Monaco model per file URI (`monaco.editor.createModel(text, lang, uri)` + `editor.setModel`), with Kotlin reading the text from JS when saving.
