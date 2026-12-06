# All git operations run on the main thread

**Severity:** minor now, and major for large repositories (ANR).

**Found:** `UI` @ `1d1e68c`, while planning Stage 1 (by reading the code).
**Resolution:** fixed on `fix/git1`, commit "fix: git through a GitService, off the main thread, for Termux projects too": `JGitService` runs on `Dispatchers.IO`. Checked by reading the code; no regression test.

## Cause
`MainActivity`'s git methods call `FileLogic` (JGit) synchronously from click listeners.

## Fix idea
Run them on `Dispatchers.IO`, and show the result on the main thread. Planned in `fix/git1` (`GitService`).
