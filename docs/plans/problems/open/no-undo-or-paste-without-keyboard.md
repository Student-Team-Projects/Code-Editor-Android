# Without a hardware keyboard, there's no Undo, Redo or Paste

**Severity:** major. On a phone, a mistaken edit can't be undone.

**Found:** `feat/git-log` @ `6c8996d`, by reading the code; the missing toolbar checked on the emulator.

## Cause
`6c8996d` removed the editor's toolbar (Undo, Redo, Select All, Copy, Paste, Suggest) from `index.html`, in a commit about the Git Log. Undo/Redo remain only as Ctrl+Z / Ctrl+Shift+Z (`CodeWebView`). Touch selection has only the desktop menu ([LongPressDesktopMenu](long-press-desktop-menu.md)), and the soft keyboard has no undo.

## Fix idea
Ask the commit's author whether the removal was intended. If so, put these actions in the Android UI (e.g. the tab strip) instead; the JS functions (`editorUndo()` …) are still there.
