# The Git Log graph draws lines from nowhere

**Severity:** minor (cosmetic).

**Found:** `feat/git-log` @ `6c8996d`, by unit tests, and seen on the emulator.

- A line runs into the newest commit from the top of its row.
- Beside a merge, the second lane starts with a straight half-line from the middle of the row, next to the curve from the merge.

## Cause
`JGitService.log()` adds the top-half segments after giving the commit its lane, and the bottom-half straight segments for every open lane, including one the merge just opened.

## Fix idea
Draw a top half only for lanes that existed before the row, and no straight bottom half for lanes opened by the merge. Pinned by `JGitLogTest.theNewestCommitHasNoLineAbove` and `aMergeDrawsOnlyItsTwoLinesBelowIt` (`@Ignore`d).
