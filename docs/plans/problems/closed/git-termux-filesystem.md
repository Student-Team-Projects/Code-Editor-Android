# Git doesn't work for projects in Termux's home

**Severity:** major. Every git action on a Termux-home project fails with "Not a Git repository" or an init error.

**Found:** `UI` @ `1d1e68c`, while planning Stage 1 (by reading the code).
**Resolution:** fixed on `fix/git1`, commit "fix: git through a GitService, off the main thread, for Termux projects too": `TermuxGitService` runs the git CLI over the Termux connection. Regression test: `StandardWorkflowTest` (init, add all, commit in Termux's home).

## Cause
JGit needs a `java.io.File`, but Termux's home (`/data/data/com.termux/...`) is private to Termux, and the app reaches it only through Termux's SAF provider. `FileLogic.getFileFromUri` only understands shared-storage URIs. For a Termux URI it falls back to `uri.getPath()` (`/tree//data/...`), which doesn't exist.

## Fix
Planned in `fix/git1`: run the `git` CLI through the Termux connection ([../../git-integration/stage-1-agent.md](../../git-integration/stage-1-agent.md)).
