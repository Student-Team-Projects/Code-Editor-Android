# `.git` is shown in the file tree

**Severity:** minor. It can be expanded into thousands of object files, and tapping inside it is risky.

**Found:** `UI` @ `1d1e68c`, while planning Stage 1 (by reading the code).
**Resolution:** fixed on `fix/git1`, commit "fix: hide .git in the file tree and the new-file folder list". Regression test: `GitSharedStorageTest`.

## Cause
`DirectoryTreeController` lists every child, in both its `File` and its `DocumentFile` version.

## Fix idea
Skip `.git`. Planned in `fix/git1`.
