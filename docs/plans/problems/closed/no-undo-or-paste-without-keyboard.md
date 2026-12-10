# Without a hardware keyboard, there's no Undo, Redo or Paste

**Severity:** major. On a phone, a mistaken edit can't be undone.

**Found:** `feat/git-log` @ `6c8996d`, by reading the code; the missing toolbar checked on the emulator.
**Resolution:** fixed in `53ec7d4`: the toolbar's markup and styles are back as they were before `6c8996d`. Regression test: `EditorInputTest.theToolbarUndoesRedoesAndPastes` taps Undo, Redo, Select All and Paste on the screen.

## Cause
`6c8996d` removed the editor's toolbar (Undo, Redo, Select All, Copy, Paste, Suggest) from `index.html`, in a commit about the Git Log. Undo/Redo remain only as Ctrl+Z / Ctrl+Shift+Z (`CodeWebView`). Touch selection has only the desktop menu ([LongPressDesktopMenu](long-press-desktop-menu.md)), and the soft keyboard has no undo.

If the toolbar's removal was meant as a redesign, the actions need another place (e.g. the Android tab strip) before it goes again.
