# The Compose editor UI is still in the code but never started

**Severity:** code quality. It confuses readers and agents: several problems in [../closed/](../closed/) were found in this code path.

**Found:** `UI` @ `1d1e68c`, while planning Stage 1 (by reading the code).

## Where
These have no references outside `composables/`:
- `composables/` `MainScreen`, `CodeArea`, `Directory`, `MenuActions`, `LanguageMenu`, `SettingMenu`, `ButtonRowState`, `showDialogWithTwoButtons`;
- `viewmodels/` `CodeVM`, `DirectoryTreeVM(+Factory)`;
- `FileVM`: still created in `MainActivity`, but only `MainScreen` reads it.

Also unreachable:
- `TermuxConnectionActivity` (only an unused import in `MainActivity`; the Termux panel replaced it);
- `FileExplorerActivity` (declared in the manifest, never started);
- `MainActivity`'s field `currentLanguage`.

`TerminalPanel.kt` in the same package is used.

Its git parts (`GitMenu`, `GitDialogs`, the git fields) were removed on `fix/git1` together with the old git API they called. On `feat/git-gui2`, `MainScreen`'s Git submenu lost Git Status, Add All and Commit, which the Git panel replaced.

## Fix idea
Delete them in one cleanup PR, and confirm with a build and the test suite.
