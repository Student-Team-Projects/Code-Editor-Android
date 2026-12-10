# Two functions convert picker URIs to filesystem paths

**Severity:** code quality. They already disagree: neither handles Termux URIs, and only `FileLogic`'s handles `/document/` URIs.

**Found:** `UI` @ `1d1e68c`, while planning Stage 1 (by reading the code).
**Resolution:** fixed on `fix/git1`, commit "fix: git through a GitService, off the main thread, for Termux projects too": `FileLogic` is gone, and `ProjectPaths.kt` is the only conversion (`ProjectPathsTest`).

## Where
`FileLogic.getFileFromUri` (git) and `terminal/ProjectPaths.kt` `filesystemPathOf` (terminal).

## Fix idea
Keep `ProjectPaths.kt` as the single conversion. Planned across `fix/termux3` and `fix/git1`.
