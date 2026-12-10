# In the Git Log, a merged branch's line runs down to the bottom

**Severity:** minor. The graph shows a branch that doesn't exist below its fork point.

**Found:** `feat/git-log` @ `6c8996d`, by a unit test, and seen on the emulator.

## Cause
`JGitService.log()` keeps lanes by the hash they wait for. When two lanes wait for the same parent (a fork point), the commit takes only the first; the other lane keeps the hash forever and is drawn on every older row.

## Fix idea
When a commit takes a lane, clear every other lane waiting for it (drawing a curve into the node). Pinned by `JGitLogTest.belowAForkPoint_onlyOneLaneContinues` (`@Ignore`d until fixed).
