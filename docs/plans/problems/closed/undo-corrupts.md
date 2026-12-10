# Ctrl+Z produces garbage instead of undoing

**Severity:** data loss.

**Found:** `monaco-editor` @ `47f8a05`.
**Resolution:** fixed in `4f72880` ("fix: ctrl+z"): `CodeWebView` sends Ctrl+Z/Ctrl+Y to Monaco's undo before the IME sees them, and the HTML toolbar has Undo/Redo for touch. Whether undo groups words, not single characters, is still a check in [../../testing/manual-checklist.md](../../testing/manual-checklist.md). No regression test.

## Reproduction (hardware keyboard via `adb shell input keycombination`)
1. Open `Big.java` (5000 lines). Ctrl+A, Ctrl+X → the editor is empty (correct).
2. Ctrl+Z → the editor contains only `pub`. Ctrl+Z again → `\npublic`. The original text never comes back.
3. Small edit: type `UNDOME` at the end of line 5, then Ctrl+Z → only `E` is removed (character-level undo).
   Ten more Ctrl+Z → the line becomes `// line UNDOM`: the original `5` is removed and the typed text comes back.

There is also no undo for touch-only users: the toolbar with Undo/Redo is commented out in `CodeArea.kt`.

## Likely cause (unverified)
The undo stack looks like the browser's *native* undo of Monaco's hidden `<textarea>` (which holds only a window of text around the cursor), not Monaco's model undo:
- Ctrl+Z through the Android IME may reach the page as `keyCode 229` / `beforeinput: historyUndo`, which Monaco doesn't map to its `undo` command. Chrome then undoes the textarea, and Monaco reads the textarea change as typing.
- Character-level undo also suggests each `input text` key arrives as a separate IME commit, and each commit becomes its own undo stop.
- File loads use `editor.setValue`, which clears the history (fine), but the textarea's native history is not cleared.

## Things to check
- Log `keydown` (`key`, `keyCode`, `ctrlKey`) and `beforeinput` (`inputType`) in `index.html`.
- Intercept `beforeinput` with `historyUndo`/`historyRedo` → `preventDefault()` + `editor.trigger('keyboard','undo')`.
- Re-enable an Undo/Redo button (`editorUndo()` already exists).
