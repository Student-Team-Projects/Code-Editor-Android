# The terminal advises `termux-setup-storage` for any folder it can't open

**Severity:** minor. The advice is wrong for Termux's own paths. It shows up once `fix/termux3` lets Termux paths reach the terminal.

**Found:** `UI` @ `1d1e68c`, while planning Stage 1 (by reading the code).
**Resolution:** fixed on `fix/termux3`, commit "fix: the terminal enters projects opened from Termux's home": the hint is given only for `/storage/` paths. Regression test: `TerminalVMTest.unreachableTermuxProjectNeedsNoStoragePermission`.

## Cause
`TerminalVM.checkCwd` prints the same hint for every failure.

## Fix idea
Give the hint only for `/storage/...` paths. Planned in `fix/termux3`.
