# Documenting problems: conventions

Fills gaps in [strategy.md](strategy.md).

## One file per problem

- **Name:** a kebab-case summary of the symptom, e.g. `git-status-ignores-deleted.md`. A list of small issues gets one file per item, not a shared "misc" file.
- **Title:** what the user sees, not the cause.
- **Header lines:**
  - `**Severity:**`, one of: data loss, major, minor, code quality. Add a few words on why.
  - `**Found:**` the branch @ commit, and how (by playing with the app, or by reading the code). Say if it hasn't been reproduced.
  - `**Status @ <branch> <commit>:**` (open problems only), added when a problem is re-checked on newer code: still applies, partly applies, or needs re-verification.
- **Sections, as needed:** Reproduction, Cause (mark it "suspected" when it isn't confirmed), Fix idea, Check.
- **Links to plans:** when a plan picks a problem up, the problem names the planned branch, and the plan links the problem instead of describing it again.

## Closing

1. `git mv open/X.md closed/X.md`.
2. Add `**Resolution:**`: the fixing commit, or "no longer applies" and why; how it was checked (on a device, or by reading the code); and the regression test, or why there is none.
3. Remove the problem from [priorities.md](priorities.md). If a test pins it (`@Ignore` naming the problem's file), remove the `@Ignore`.
4. Update the links to it: `grep -rn "X.md" ..` from this directory.

## Reopening

A closed problem that comes back moves to `open/` again, with a `**Status @ …:**` line in place of its Resolution that names the commit that brought it back.

## priorities.md

- **Categories by area:** Editor, Files, Git, Terminal, UI, Code quality, plus *Needs re-verification* for problems found on code that has changed since.
- **Order within a category:** severity first, then how often users hit it, then how cheap the fix is.
- The "Planned in" column names the branch that fixes it.
