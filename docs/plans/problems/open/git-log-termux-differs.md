# A Termux project's Git Log has no graph and other content

**Severity:** minor. The same repository looks different in Termux and in shared storage.

**Found:** `feat/git-log` @ `6c8996d`, by reading the code.

- **No graph:** every commit is in column 0, and the colour changes with every row.
- **Content:** `--all` branches (JGit: only `HEAD`'s history); the committer's relative date (JGit: the author's absolute date); refs as `HEAD -> main` (JGit: `HEAD`, `main`).
- **A `|` in a subject** cuts the subject and shifts the other fields: the format separates fields with `|`. Pinned by `TermuxGitServiceTest.logKeepsAPipeInTheSubject` (`@Ignore`d).

## Fix idea
Move the lane algorithm out of `JGitService` into a pure function over (hash, parents, refs), used by both backends: easier to test too. In the CLI format, separate fields with `%x1f` and records with `%x1e`, and use the same date and branch choice as JGit.
