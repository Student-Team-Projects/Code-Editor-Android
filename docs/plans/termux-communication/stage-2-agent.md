# Stage 2: gaps and suggestions

Fills gaps in [stage-2.md](stage-2.md). Written against `feat/terminal-emulator` @ `d10082a`.

## Found in the code

- Since the `UI` merge the main screen is `activity_main.xml` + `MainActivity.java`. `composables/MainScreen.kt` is unused, and it held the only "Termux" menu entry, so the Stage 1 screen is unreachable. Add the entry to `res/menu/menu_main.xml`.
- `LeftSidebarLayout` (the bar left of the explorer) is empty: a natural home for the toggle.

## Terminal semantics

1. **Each command is a separate `exec`**, so `cd` and `export` don't carry over. Suggested: keep `exec` and let the terminal track its cwd. A line that is just `cd [args]` runs as `cd -- <cwd> && cd <args> && pwd`; the printed path becomes the new cwd. `export` doesn't persist (say so in the help).
   - Rejected: one long-lived `startShell()` fed via stdin. It keeps all state, but exit codes need end markers parsed out of the output. A PTY needs a VT100 emulator: out of scope.
2. **Start directory:** the open project if it's under `/storage/emulated/0` (needs `termux-setup-storage`), else `$HOME`. If that `cd` fails, print why and use `$HOME`. Prompt shows the cwd: `~/proj $`.
3. **No timeout** for terminal commands (builds, servers); Stop cancels. Make `ExecRequest.timeoutSec` nullable.
4. **While a command runs** Accept becomes Stop. No stdin to the program in Stage 2 (`cin`/`input()` get EOF). Later: an input channel on `ExecRequest`, written to the session's stdin.
5. **No PTY = programs behave as if piped:** no colours, and stdout is block-buffered, so program output arrives in bursts or at exit. Prefix commands with `export PYTHONUNBUFFERED=1;`. For C/C++ the user needs `fflush`/`std::endl` or `stdbuf -oL` (check Termux ships it). Strip ANSI escapes anyway.
6. **Transcript:** one `OutputBuffer` (256 KB cap) for the session. Each command echoed as `<cwd> $ <cmd>`, stderr in the error colour, a status line only for non-zero/killed/error. A Clear button; a bare `clear` is handled locally.
7. **History:** in memory, last 100, no consecutive duplicates. ↑/↓ walk it; the unsent draft comes back after ↓ past the newest. Not persisted.

## UI placement

8. **Toggle:** icon button in `LeftSidebarLayout` switches `CodeTextLayout` between Monaco and the terminal; the explorer stays. Use visibility only: removing the `WebView` loses Monaco's state and undo history.
9. **Terminal view:** a `ComposeView` inside `CodeTextLayout`, reusing the Stage 1 Compose output code. State in a `TerminalVM` scoped to `MainActivity`.
10. **Keyboard:** landscape + soft keyboard leaves little height. `adjustResize` is already set; check the input row stays visible and the transcript sticks to the bottom.
11. **Disconnected:** the terminal shows the state and a "Connect…" button opening the connection screen. With a key set up, Accept while disconnected connects first (also covers Android killing `sshd`).

## Singleton

12. **`termux/TermuxSession.kt`:** an `object` with `StateFlow<TermuxConnection?>` and its own `CoroutineScope(SupervisorJob() + Dispatchers.Default)`, since connect/disconnect must outlive screens. `connect(new)` disconnects the old one (moved from `TermuxTestVM.connect`). Backend-agnostic.
13. **Lifetime:** until Disconnect or process death; nothing disconnects in `onCleared`.
14. **Test screen:** rename to `TermuxConnectionActivity`, keep settings, status, setup help and key management, and drop the run-command section so there's one copy of the run logic. *Your call* if you want it kept as a debugging tool (sshj allows parallel sessions, so it's safe).

## SSH key

15. **Type:** ed25519 generated with BouncyCastle (JCA Ed25519 needs API 33, minSdk is 31). Verify sshj 0.41.2 signs with it via `authPublickey(user, KeyPairWrapper(kp))`; fallback ECDSA P-256.
16. **Storage:** PKCS#8 file in `noBackupFilesDir` (app-private, not backed up), unencrypted. Not Android Keystore: its keys aren't usable through the BouncyCastle provider sshj signs with.
17. **Installing into Termux:**
    - "Copy setup command": `mkdir -p ~/.ssh && chmod 700 ~/.ssh && echo '<pubkey>' >> ~/.ssh/authorized_keys && chmod 600 ~/.ssh/authorized_keys`, pasted by the user. Needs no `passwd` at all.
    - "Install over this connection" when connected by password: same command via `exec`.
    - `RUN_COMMAND`: not now (needs `allow-external-apps` and a runtime permission).
18. **Auth:** key if one exists, else password; password field becomes optional and is still never saved. `SshConfig` gets `auth: SshAuth` (`Password` / `Key`). Show the key fingerprint; "Delete key" reminds to remove it from `authorized_keys`.

## Tests

- JVM: `cd` tracking (success, failure keeps cwd, bare `cd` → `$HOME`); history with a draft; `TerminalVM` on `FakeTermuxConnection` (Stop, connect-first); public-key line `ssh-ed25519 AAAA… <comment>`.
- Device: toggle keeps Monaco undo; `cd` into project then `ls`; a 90 s `sleep` isn't cut off; `python -c 'import time;[print(i) or time.sleep(1) for i in range(3)]'` streams; key login with no password set; stop `sshd`, then Accept → clear message.
