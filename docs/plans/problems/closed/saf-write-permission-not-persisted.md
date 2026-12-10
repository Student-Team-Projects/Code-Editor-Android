# Saving into a picked folder may fail after an app restart

**Severity:** major if confirmed: the edits aren't written (the user gets an "Error saving file" toast). Termux-home projects are hit hardest, because the "all files" permission doesn't cover them.

**Found:** `UI` @ `1d1e68c`, while planning Stage 1 (by reading the code). Not reproduced yet.
**Resolution:** confirmed on the emulator: `dumpsys activity permissions` showed grants taken by the old code as `persisted=0x1` (read only). Fixed on `fix/termux3`, commit "fix: keep the write grant of picked folders and files" (now `0x3`). `TerminalFollowsProjectTest` saves after "Continue project", but the unpersisted grant only expires on a reboot, which no test does.

## Cause (suspected)
`openDirectoryLauncher` persists only `FLAG_GRANT_READ_URI_PERMISSION`. The write grant from the picker lasts only until the process dies, so after "Continue project" the app can read the files but not write them.

## Check
Pick a folder, kill the app, "Continue project", edit and save.

## Fix idea
Persist `FLAG_GRANT_WRITE_URI_PERMISSION` too. Suggested for `fix/termux3` ([../../termux-communication/stage-3-agent.md](../../termux-communication/stage-3-agent.md)).
