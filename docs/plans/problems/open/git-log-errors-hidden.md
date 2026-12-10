# A failing Git Log looks like an empty one

**Severity:** minor. E.g. a Termux project while Termux isn't connected shows an empty log with no reason.

**Found:** `feat/git-log` @ `6c8996d`, by reading the code; pinned by a unit test.

## Cause
`GitActions.fetchLog()` turns every exception into an empty list, and `TermuxGitService.log()` returns an empty list for any non-zero exit.

## Fix idea
Show the error the way the other actions do (the panel's status line, as for a failed status). Pinned by `GitActionsTest.aFailedLogIsShown` (`@Ignore`d).
