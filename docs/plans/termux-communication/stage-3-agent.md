# Stage 3: gaps and suggestions (`fix/termux3`)

Fills gaps in [stage-3.md](stage-3.md). Written against `UI` @ `1d1e68c`.

## Cause

Opening a folder calls `MainActivity.updateTerminalProject()`, then `TerminalPanelHost.setProjectDirectory()`, then `filesystemPathOf(treeUri)` in `terminal/ProjectPaths.kt`. That function only understands the `com.android.externalstorage.documents` authority. A folder picked from Termux's own entry in the system picker has the authority `com.termux.documents`, so the function returns `null`, and `TerminalVM.setProjectDirectory(null)` leaves the terminal where it was.

## Fix

1. In `ProjectPaths.kt`, generalise `externalStoragePath(authority, documentId)` into `filesystemPath(authority, documentId)`, which also maps `com.termux.documents`. Termux's provider uses the absolute path as the document ID, e.g. `/data/data/com.termux/files/home/proj`, so the path is the ID itself. **(device)** Check the ID format on a real picker result before relying on it.
2. Fix [TerminalStorageAdviceForTermuxPaths](../problems/closed/terminal-storage-advice-for-termux-paths.md); it shows up as soon as step 1 works.
3. This function becomes the single place where URIs become paths ([DuplicateUriToPath](../problems/closed/duplicate-uri-to-path.md)); `git1` switches to it.

## Also suggested for this PR

[SafWritePermissionNotPersisted](../problems/closed/saf-write-permission-not-persisted.md): check it first; the fix is one flag. Not planned: [AppProjectsUnreachableFromTermux](../problems/open/app-projects-unreachable-from-termux.md).

## Tests

- JVM: `filesystemPath` for primary storage, an SD card, Termux home, a Termux subfolder with spaces, and an unknown provider (`null`).
- E2E (see [../testing/strategy-agent.md](../testing/strategy-agent.md)): pick `~/proj` from Termux in the picker, switch to the terminal, run `pwd`, expect `/data/data/com.termux/files/home/proj`. Then open a shared-storage folder: `pwd` follows.
- Move `StandardWorkflowTest` (on `test/strategy` @ `7642c06`) into Termux storage: create `~/e2e-<time>` over the test's Termux connection, pick it from Termux's entry in the picker, and run `make && ./main` there. Drop the shared-storage workaround: the fixture Makefile that builds into `~/.cache`, and the `make run` target. Update `docs/testing/termux-setup.md` and the workflow section of [../testing/strategy-agent.md](../testing/strategy-agent.md) to match.
- Manual: after a restart and "Continue project", the terminal starts in the project, and saving still works.

## Outcome (`fix/termux3`, built on `test/strategy` @ `a7d439a`)

- Step 1's device check: on the emulator, Termux's provider is `com.termux.documents`, and its document IDs are absolute paths (`content query --uri content://com.termux.documents/root`).
- All three steps and SafWritePermissionNotPersisted are done; the problems are in `../problems/closed/`.
- The tests are as planned. The manual check (restart, "Continue project", terminal and saving) became part of `TerminalFollowsProjectTest`.
- The E2E tests now turn animations off: taps on the app while the picker's window faded out were dropped as untrusted.
