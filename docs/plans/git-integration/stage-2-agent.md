# Stage 2: gaps and suggestions (`feat/git-gui2`)

Fills gaps in [stage-2.md](stage-2.md). Builds on `GitService` from [stage-1-agent.md](stage-1-agent.md) and on the side panel from [../gui/stage-1-agent.md](../gui/stage-1-agent.md).

## The Git panel (`GithubBar`, `github_bar.xml`)

Today it's a column of text buttons, and results appear as toasts. Proposed layout, from top to bottom:

1. **A commit message box** (multi-line) and a **Commit** button. The button is disabled while the message is empty or nothing is staged.
2. **Staged Changes (n)**: one row per file with its status letter (`A`/`M`/`D`/`R`), its name, its folder greyed out, and an **Unstage** (−) button. A header button unstages everything.
3. **Changes (n)**: modified, deleted and untracked files, with **Stage** (+) and **Restore** (↶) buttons. A header button stages everything (the current "add all").
4. **An overflow menu (⋯)** for the actions that stay: init, push, add remote, clone. When the folder isn't a repository, the lists are replaced by an **Initialize repository** button.

- **Rows:** a `RecyclerView` with one adapter for both sections, fed from `GitStatus`. Tapping a row is left free for `git-diff3`.
- **New `GitService` methods:**
  - `unstage(paths)`: JGit `reset().addPath()`, CLI `git restore --staged --`. Before the first commit there is no `HEAD`, so use `rm --cached`.
  - `restore(paths)`: JGit `checkout().addPath()`, CLI `git restore --`.
  - Restoring an untracked file means deleting it. Show it as "Delete" instead.
- **Restore asks for confirmation**, because it loses work. If the restored file is open in the editor, reload it afterwards (`openFileFromUri` skips reloading the current file, so add a force flag).
- **Refresh** when the panel opens, after each git action, after a save, and after a terminal command finishes (the terminal may have run git). There's no file watching.
- **Status line:** branch name and "n staged, m changed" in the panel header. This replaces the "git status" button.

## Project tree

- After each refresh, build a `Map<String, ChangeKind>` from `GitStatus`, keyed by the path relative to the repository root.
- `DirectoryTreeController` has two copies of its builder (`File` and `DocumentFile`). Both get a `relPath` parameter as they recurse, and look up the colour:
  - untracked and added: green;
  - modified: amber;
  - conflict: red;
  - a folder takes the strongest colour of what's inside it.
- Put a letter at the right edge (`U`/`A`/`M`), so status isn't shown by colour alone. Files with no changes look as they do today.
- The project folder may be below the repository root (the root is found by walking up). Prefix the relative paths with that offset.
- Use colours from the theme (both light and dark), not hard-coded ones.

## Tests

- **JVM:**
  - `unstage`/`restore` in `JGitService`, including before the first commit;
  - building the folder colours from the status;
  - the adapter's section model: counts, and what's shown when the folder isn't a repository.
- **E2E:** edit a tracked file, then:
  - the row appears under Changes and the tree entry turns amber;
  - Stage moves the row; Unstage moves it back;
  - Restore after confirming brings back the content on disk;
  - commit from the message box: both lists empty and the tree uncoloured.
- **Manual:** both themes, and a repository with about 1,000 files: the panel opens without lag.

## Outcome (`feat/git-gui2`, on `fix/git1`)

- Built as planned, except:
  - **Reloading after Restore:** instead of a force flag on `openFileFromUri`, the open file is re-read and shown if it differs from its last saved text (git actions save first, so no edits are lost). If git deleted it, it's closed without saving, which would bring it back.
  - **Opening the panel saves the open file**, as the terminal tab does, so the lists include unsaved edits.
  - **Refresh:** also when the app resumes. A refresh asked for while one waits is dropped. A failed status, e.g. Termux not connected, shows in the panel's status line instead of a toast.
  - **Conflicts** have no Restore button: staging the fixed file resolves them.
  - **Tree letters:** `U`, `A`, `M`, `D`, `R`, `!` for files and `•` for folders; the entry's description says the status too ("main.cpp, modified"), for TalkBack and tests.
  - **⋯ menu:** Initialize repository (with any project), Push and Add remote (in a repository), Clone repository (always).
- The dead Compose menu lost its Git Status, Add All and Commit items ([DeadComposeCode](../problems/open/dead-compose-code.md)).
- Tests: as planned, in `GitPanelStateTest`, `TreeMarksTest`, `GitActionsTest`, `JGitServiceTest`, `TermuxGitServiceTest` and `GitSharedStorageTest.stageUnstageRestoreCommit_fromThePanel_withTheTreeMarked`.
- Checked on the emulator in both app themes: the colours are readable (the visual check is in [stage-3-agent.md](stage-3-agent.md)).
- Still manual: a repository with about 1,000 files; TalkBack on the rows and tree.
