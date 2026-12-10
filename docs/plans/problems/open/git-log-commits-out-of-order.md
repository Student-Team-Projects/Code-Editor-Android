# The Git Log can list a commit above its own child

**Severity:** minor. The graph then connects the wrong rows.

**Found:** `feat/git-log` @ `6c8996d`, on the emulator: in a repository whose commits share a timestamp, "fork point" was listed above its child "feature: a".

## Cause
`JGitService.log()` uses `git.log()`, which sorts by commit time only. The lane algorithm needs a topological order. Clock skew, rebases and quick scripted commits all break it.

## Fix idea
Walk with `RevSort.TOPO` (plus `COMMIT_TIME_DESC`), as `git log --graph` does.
