# The terminal can't enter projects stored in the app's own files

**Severity:** minor (a limitation). For folders under the app's `files/` (`Projects/`, `Local Files/`, and those made with `InternalStorageActivity`), the terminal silently stays where it was.

**Found:** `UI` @ `1d1e68c`, while planning Stage 1 (by reading the code).

## Cause
These folders are private to the app, so Termux can't reach them. `MainActivity.updateTerminalProject` passes `null` for anything that wasn't picked with the system picker.

## Fix idea
Have the terminal say once that the project isn't reachable from Termux. Longer term: steer users towards shared-storage or Termux-home projects.
