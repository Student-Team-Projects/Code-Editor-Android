# Git actions use what's on disk, not the editor's unsaved text

**Severity:** major. A commit silently misses the latest edits. This answers "Git menu after editing" in [../../testing/still-to-test.md](../../testing/still-to-test.md).

**Found:** `UI` @ `1d1e68c`, while planning Stage 1 (by reading the code).
**Resolution:** fixed on `fix/git1`, commit "fix: git through a GitService, off the main thread, for Termux projects too": `saveOpenFile` takes a completion callback, and `GitActions` runs after it. Regression tests: `GitSharedStorageTest` (an unsaved edit gets committed) and `GitActionsTest`.

## Cause
The git actions in `MainActivity` call `FileLogic` directly. Nothing saves first: the open file is saved only on a file switch, close, "save", showing the terminal, and `onPause`. `saveOpenFile` is asynchronous and has no completion callback.

## Fix idea
Give `saveOpenFile` a completion callback and run git actions after it. Planned in `fix/git1`.
