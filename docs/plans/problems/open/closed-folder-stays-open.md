# After "Close folder", a picked folder still gets new files and comes back on "Continue project"

**Severity:** minor. Files can be created in a folder the user closed, and the closed folder reopens on the next start.

**Found:** `fix/git1`, while making the git actions depend on the open project (by reading the code). Not reproduced yet.

## Cause (suspected)
"Close folder" calls `MainActivity.setCurrentProjectPath(null)`, which leaves `currentDirectoryUri` set. `getRecursiveDirectories()` (the New File dialog's folders) prefers `currentDirectoryUri`, and `saveSessionToPrefs()` saves it as `last_directory_uri`, which "Continue project" opens first.

The terminal and the git actions already treat a picked folder as open only while `currentDirectoryUri` equals `currentProjectPath` (`MainActivity.isPickedFolderOpen()`).

## Fix idea
Clear `currentDirectoryUri` in `setCurrentProjectPath`: only "Close folder" and app-private projects call it.
