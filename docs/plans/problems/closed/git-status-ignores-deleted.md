# Git status says "Working tree clean" when files were deleted

**Severity:** major. The status is misleading: a deletion isn't shown until it's staged ("add all" does stage it).

**Found:** `UI` @ `1d1e68c`, while planning Stage 1 (by reading the code).
**Resolution:** fixed on `fix/git1`, commit "fix: git through a GitService, off the main thread, for Termux projects too": status lists missing and conflicting files. Regression test: `JGitServiceTest.statusReportsEveryKind_includingDeleted`.

## Cause
`FileLogic.gitStatus` counts unstaged changes from `getModified()` only. The "clean" check ignores `getMissing()` and `getConflicting()`.

## Fix idea
Use `Status.isClean()`, and list missing and conflicting files. Planned in `fix/git1`.
