# Every commit is authored by `Code Editor User <user@codeeditor.app>`

**Severity:** minor. Commits pushed elsewhere are misattributed.

**Found:** `UI` @ `1d1e68c`, while planning Stage 1 (by reading the code).
**Resolution:** fixed on `fix/git1`, commit "feat: commit author name and email in Settings". Regression tests: `GitSharedStorageTest`, `JGitServiceTest.commitPrefersTheRepositorysOwnIdentity`.

## Cause
`FileLogic.gitCommit(context, uri, message)` passes constants, and there's no setting for them.

## Fix idea
Name and email fields in Settings, with defaults defined once; use the repository's own `user.name`/`user.email` if set. Planned in `fix/git1`.
