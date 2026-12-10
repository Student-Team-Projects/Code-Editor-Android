# The diff tab shows no diff

**Severity:** major (regression). Stage 3's diff view doesn't work at all.

**Found:** `feat/git-log` @ `6c8996d`, by the E2E `GitDiffTest` (fails every run; passes with the parent commit's `index.html`).
**Resolution:** fixed in `53ec7d4`, which brings the toolbar back ([NoUndoOrPasteWithoutKeyboard](no-undo-or-paste-without-keyboard.md)), so `setDiffShown()` finds it again. Checked on the emulator: `GitDiffTest` passes, and it is the regression test.

## Cause
`6c8996d` removed the `#toolbar` element from `index.html`, but `setDiffShown()` still runs `document.getElementById('toolbar').style.display = …`. That throws, so `hideDiff()` (called first by `showDiff()`) stops before the diff editor is created, and closing a diff skips `editor.layout()`.

