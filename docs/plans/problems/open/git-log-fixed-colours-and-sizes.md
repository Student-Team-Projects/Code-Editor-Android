# The Git Log's colours and sizes ignore the theme and the screen density

**Severity:** code quality (minor visual).

**Found:** `feat/git-log` @ `6c8996d`, by reading the code, and on the emulator in the light theme (the ref labels' light blue is hard to read).

- `item_git_commit_log.xml` hard-codes the text and label colours; `GitLogGraphView` the node's inner colour.
- `GitLogGraphView` uses pixels (`18f` per lane, `7f` node radius) in a `40dp` view: lanes are narrower on denser screens, and past four lanes (on the test emulator) they are clipped.
- The colour list exists three times (`JGitService`, `TermuxGitService`, `GitLogGraphView`), with `colorInt` fields nobody reads.
