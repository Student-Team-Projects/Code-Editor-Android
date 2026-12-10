# Switching the theme reopens the folder picker and closes the open file

**Severity:** minor. The user has to pick the project again after each theme switch, and the open file, the open diff and the panel state are gone.

**Found:** `feat/git-diff3` @ `3b7e6dd`, during the Git panel's visual check, on the Pixel Tablet API 34 emulator. It is also on `main`, by reading the code.

## Reproduction
1. Start a project with "New project" and pick a folder.
2. Settings → Switch theme, or switch the system's dark mode.
3. The folder picker opens again. After picking, the editor shows "No file".

## Cause
Recreating `MainActivity` runs `onCreate` again with the same launch intent. `onCreate` checks the intent's `open_folder_picker` and `resume_session` extras first. Only when neither is set does it restore `savedInstanceState`. Rotation doesn't recreate the activity, because the manifest handles it through `configChanges`.

## Fix idea
Restore from `savedInstanceState` whenever it isn't null, and act on the intent's extras only on the first creation.
