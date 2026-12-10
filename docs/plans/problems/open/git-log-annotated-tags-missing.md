# The Git Log doesn't show annotated tags

**Severity:** minor. Release tags (`git tag -a`) are missing; lightweight ones are shown.

**Found:** `feat/git-log` @ `6c8996d`, by a unit test, and seen on the emulator.

## Cause
`JGitService.log()` groups refs by `ref.objectId`. An annotated tag points at the tag object, not the commit.

## Fix idea
Use `repo.refDatabase.peel(ref).peeledObjectId ?: ref.objectId`. Pinned by `JGitLogTest.annotatedTagsLabelTheirCommits` (`@Ignore`d).
