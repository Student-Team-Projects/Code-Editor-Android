# Git → Init with no project open creates a repository in the app's data directory

**Severity:** major. Every later project under the app's `files/` (`Projects/`, `Local Files/`) is then inside that repository: `findGitRoot` walks up and finds it, so "add all" stages the app's own files.

**Found:** `UI` @ `1d1e68c`, while planning Stage 1 (by reading the code).
**Resolution:** fixed on `fix/git1`, commit "fix: git through a GitService, off the main thread, for Termux projects too": the git buttons (except clone) are disabled with no project, and JGit doesn't look for a repository in the app's files dir or above it. Regression tests: `GitSharedStorageTest.gitActionsNeedAProject`, `JGitServiceTest` (the ceiling).

## Cause
`MainActivity.getProjectUri()` falls back to `getFilesDir()` when no project is open, and `FileLogic.initGitRepository` initialises whatever it gets.

## Fix idea
Disable the git actions when no project is open. Planned in `fix/git1`.
