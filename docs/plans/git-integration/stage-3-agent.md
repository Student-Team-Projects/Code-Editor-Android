# Stage 3: gaps and suggestions (`feat/git-diff3`)

Fills gaps in [stage-3.md](stage-3.md). Builds on the Git panel from [stage-2-agent.md](stage-2-agent.md).

## What each row compares

| Row | Original (left) | Modified (right) |
| --- | --- | --- |
| Staged | `HEAD` (empty if added) | index |
| Changes | index (empty if untracked) | working tree (empty if deleted) |

- `GitService.readBlob(path, side)`, where `side` is one of `HEAD`, `INDEX` or `WORKTREE`:
  - **JGit:** `TreeWalk.forPath` on the `HEAD` tree; `repo.readDirCache().getEntry(path)` for the index; the file itself for the working tree.
  - **CLI:** `git show HEAD:<path>` and `git show :<path>`. `cat` isn't needed for the working tree when the app can read it through SAF.
- Choosing the two sides from the row is a pure function, `diffSides(kind, staged)`.
- **Before** a Changes diff, save the open file (using `git1`'s callback), so the diff matches the editor.
- **Binary or big files:** a NUL byte in the first 8 KB, or a size over 1 MB, shows "Binary file" or "File too large to diff" instead. The whole text goes through `evaluateJavascript` as base64.

## Monaco (`assets/index.html`)

- A second element, `#diffContainer`, hidden by default. It's separate from `#container` so the custom pointer handler doesn't affect it ([../problems/README.md](../problems/README.md)).
- `showDiff(origB64, modB64, ext)` creates `monaco.editor.createDiffEditor(el, { readOnly: true, originalEditable: false, automaticLayout: true, renderSideBySide })`, with two new models in the language chosen by `getLanguageByExtension`. `hideDiff()` disposes the editor and both models.
- The main editor's model isn't touched, so unsaved edits and undo survive.
- Side by side on wide screens, inline on narrow ones. The bundled Monaco 0.44.0 does this on its own with `useInlineViewWhenSpaceIsLimited` (the option exists in `editor.main.js`; check the width at which it switches).
- The theme follows the existing `setTheme` call (diff editors share it).

## UI

- Tapping a row in the Git panel opens a **diff tab** in the tab strip from `ui-tweaks1`: `main.cpp (staged)` or `main.cpp (changes)`, with a close button. There's one diff tab at a time; tapping another row replaces it.
- Header actions: **Open file** (switches to the editor tab with that file) and **Refresh**.
- Opening the editor tab hides the diff (`#diffContainer` off, `#container` on) but keeps the diff tab until it's closed.

## Tests

- **JVM:** `diffSides` for every kind and both sections, and `readBlob` for each side on a temp repository, including untracked, deleted, and no `HEAD` yet.
- **E2E:** modify a tracked file, then:
  - open its Changes diff: the debug hook reports the expected original and modified text;
  - typing in the diff changes nothing;
  - close the diff: the editor text and its undo are intact.
- **Manual:** gestures on the diff (scrolling, pinch) on a phone and a tablet; whether inline/side-by-side switches on rotation.

## Outcome (`feat/git-diff3`, on `feat/git-gui2`)

- Built as planned, except:
  - **No `#diffContainer` kept while the editor tab is shown:** selecting the diff tab creates the diff editor from the texts kept by the app, and leaving it disposes of it. Simpler, at the cost of the diff's scroll position.
  - **The CLI reads all three sides** (`git cat-file`, `cat`): mapping a repository path to a SAF URI isn't needed then. Through SSH the content arrives as text, so binary files are only recognised if a NUL byte survives (it does).
  - **Conflicts** compare HEAD with the working tree: the index has no single version of them.
  - **Open file** finds the file under the project (SAF: by name, one folder at a time); files outside the project folder can't be opened from the diff.
- **Monaco's web worker now starts** (`3b7e6dd`). The page's worker URL was an empty `data:` script, so the diff showed both versions without marking the changes. A `data:` worker now loads Monaco's `workerMain.js` from `file://`, and the E2E test waits for the changed line.
- Visual check, dark and light app themes: the panel, the tree marks and the diff highlights are readable. Monaco stays dark in the light theme, like the editor. Two minor points: the restore icon ↶ is small and faint, and so is the folder dot •. Switching the theme reopens the folder picker: [RecreateReopensFolderPicker](../problems/open/recreate-reopens-folder-picker.md).
- Tests: as planned, in `GitDiffTest` (JVM: `diffPlan`, `DiffText`, the tab title), `JGitServiceTest.readBlobFromEachSide`, `TermuxGitServiceTest` and the E2E `GitDiffTest`.
- Still manual: scrolling and pinching the diff on a phone and a tablet; where inline and side by side switch, also on rotation.
