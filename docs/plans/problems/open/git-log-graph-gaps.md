# The Git Log's lanes are broken between rows

**Severity:** minor (cosmetic).

**Found:** `feat/git-log` @ `6c8996d`, on the emulator (both themes).

## Cause
`item_git_commit_log.xml`: the row has `6dp` padding, and the graph view is a fixed `48dp`, so each row's lines stop short of the next row's.

## Fix idea
No vertical padding on the row, and the graph view as tall as the row (`match_parent`).
