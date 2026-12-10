# Stage 1: stack plan

Fills gaps in [stage-1.md](stage-1.md). Written against `Code-Editor-Android` branch `UI` @ `1d1e68c`, which is the head of PR #5 (`UI` → `main`). Details of each PR are in the Agent file next to the human plan it implements.

## The stack

Each branch starts from the one above it, and each PR targets the branch above it.

| # | Branch | Base | Details |
| --- | --- | --- | --- |
| 0 | `UI` (PR #5) | `main` | n/a |
| 1 | `chore/ui-tweaks1` | `UI` | [../gui/stage-1-agent.md](../gui/stage-1-agent.md) |
| 2 | `test/strategy` | `chore/ui-tweaks1` | [../testing/strategy-agent.md](../testing/strategy-agent.md) |
| 3 | `fix/termux3` | `test/strategy` | [../termux-communication/stage-3-agent.md](../termux-communication/stage-3-agent.md) |
| 4 | `fix/git1` | `fix/termux3` | [../git-integration/stage-1-agent.md](../git-integration/stage-1-agent.md) |
| 5 | `feat/git-gui2` | `fix/git1` | [../git-integration/stage-2-agent.md](../git-integration/stage-2-agent.md) |
| 6 | `feat/git-diff3` | `feat/git-gui2` | [../git-integration/stage-3-agent.md](../git-integration/stage-3-agent.md) |
| 7 | `fix/editor-focus` | `feat/git-diff3` | [../problems/closed/keys-navigate-after-leaving-editor.md](../problems/closed/keys-navigate-after-leaving-editor.md) |
| 8 | `feat/git-log` | `fix/editor-focus` | not planned; its problems are under Git and Editor in [../problems/priorities.md](../problems/priorities.md) |

The order is the one in [stage-1.md](stage-1.md). `fix/editor-focus` isn't in that plan: it fixes a bug found while testing `git-diff3`, so it sits on top. `feat/git-log` isn't either: another contributor's Git Log tab (`6c8996d`). The same commit also rewrites the editor's pointer handling and removes the editor toolbar, which brought back [TouchScrollSelects](../problems/closed/touch-scroll-selects.md) and broke the diff ([DiffTabShowsNoDiff](../problems/closed/diff-tab-shows-no-diff.md)); both are fixed on the branch since. These real dependencies make it a stack rather than independent PRs:
- `test/strategy` comes after `ui-tweaks1` because the UI tests look views up by their IDs, and `ui-tweaks1` changes them.
- `git1` reuses the URI → filesystem path mapping that `termux3` extends to Termux folders.
- `git-gui2` builds its panel and tree colours on `git1`'s `GitService`, inside the side panel container from `ui-tweaks1`.
- `git-diff3` opens from the `git-gui2` file lists and shows the diff as a tab in `ui-tweaks1`'s tab strip.

## Keeping the stack in sync

- After changing a lower branch, check out the top branch (`feat/git-log`) and run `git rebase --update-refs <changed branch>`. That moves every branch in between too, so no extra tooling is needed.
- PR #5 is still open, and its description says to double-check it. If it gets new commits, run the same rebase from `UI`. When it merges, retarget PR #6 (`chore/ui-tweaks1`) to `main`.
- Following [../AGENTS.md](../AGENTS.md), an agent prepares the branches locally. Pushing them and opening the PRs need an explicit request.

## Tests in every PR (from `termux3` onwards)

- Unit tests for every new or changed pure-logic module, plus at least one E2E test or quasi-automated check for the user-visible change, as [../testing/strategy-agent.md](../testing/strategy-agent.md) describes.
- Before opening a PR, run the whole suite. The PR description lists only the tests the PR adds, at a high level, not their results; manual checks still pending stay in the Agent file of the PR.
- `ui-tweaks1` predates the test setup. `test/strategy` covers it in its UI smoke tests.

## Open decisions

- **Explorer and Files panels.** Keep them separate, or move the file actions into the Explorer's header ([../gui/stage-1-agent.md](../gui/stage-1-agent.md)).
