# Whole files go through `evaluateJavascript`

**Severity:** minor (performance). It was fine at 350 KB on the emulator, but may be slow on weak devices.

**Found:** `monaco-editor` @ `47f8a05`.
**Status @ `UI` `1d1e68c`:** partly applies. `CodeEditorController.setCode` sends the whole file as a JSON string, and every save reads the whole text back with `getCode`. The 300 ms debounce that sent the text back after every change belonged to the unused Compose path.

The diff view on `feat/git-diff3` sends both versions of a file the same way, but only up to 1 MB each.
