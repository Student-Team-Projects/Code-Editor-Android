# Scroll position and selection carry over into the next opened file

**Severity:** minor (confusing; combined with [touch-scroll-selects.md](touch-scroll-selects.md) (fixed in `4c5921c`, back in `6c8996d`) it raises the risk of overwriting).

**Found:** `monaco-editor` @ `47f8a05`.
**Status @ `UI` `1d1e68c`:** still applies (`setEditorValueFromAndroid` restores the selection and scroll after `setValue`).

## Reproduction
1. In `Big.java`, fling down ~8 times (around line 2000).
2. Open `longline.js`.
   → It opens scrolled into the middle (element ~13655), not at the top.
3. Going back to `Big.java` opens it at the top: per-file position is not remembered.

## Likely cause
`index.html` `setEditorValueFromAndroid`: saves `getSelection()` / `getScrollTop()` before `setValue()` and restores them *after loading a different file*.
This was meant for re-sync of the same file, but it also runs on a file switch.
`setValue` on the single model also wipes undo history and decorations.

## Fix idea
One model per file plus `editor.saveViewState()` / `restoreViewState()` keyed by URI (VS Code style).
For a new file: reset to the top.
