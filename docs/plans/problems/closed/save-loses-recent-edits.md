# Save / autosave drops the last ~300 ms of edits

**Severity:** data loss (reproducible every time).

**Found:** `monaco-editor` @ `47f8a05`.
**Resolution:** no longer applies, for the same reason as [cross-file-overwrite.md](cross-file-overwrite.md). No regression test.

## Reproduction
1. Open `Big.java`, type `RACE_SAVE_MARKER` and tap 💾 within ~300 ms (`racesave.sh`).
   → The marker is visible in the editor, but `grep RACE_SAVE_MARKER Big.java` on the device finds nothing.
2. Type `SWITCH_MARKER_1` and immediately tap another file in the tree (autosave on) (`raceswitch.sh`).
   → The marker is never written; when you come back to the file it is gone.
3. Typing, then waiting >0.3 s, then saving works.

The same applies to "Exit app" (autosave before `exitProcess`).

## Likely cause
`MainActivity.saveCodeToFile()` writes `codeVM.text.value`, but `CodeVM` only gets the text 300 ms after the last change (debounce in `index.html`).
`getEditorValueForSave()` in `index.html` was added for this (commit cb032f7) but nothing in Kotlin calls it.

## Fix ideas
- Make save asynchronous: `evaluateJavascript("getEditorValueForSave()") { json -> write(decode(json)) }`, and do the switch or exit only in the callback.
- Or flush in JS on blur/visibilitychange; this is still racy for tree taps, so prefer the explicit fetch.
