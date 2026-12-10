# The Git Log isn't refreshed

**Severity:** minor. The log can show another project's commits, or miss new ones.

**Found:** `feat/git-log` @ `6c8996d`, by reading the code. Not reproduced.

## Cause
The log is fetched only when the Git Log tab is tapped (`GithubBar.switchTab`). `show()`, which every refresh calls (project opened, app resumed, terminal command finished), only updates the views.

## Fix idea
Fetch the log in `show()` while the Log tab is active.
