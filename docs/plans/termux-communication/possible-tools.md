# Possible tools for talking to Termux

There are two candidates for the layer between the editor and Termux:

- **`acodex_server` (`axs`)**: a small HTTP/WebSocket server built for Acode.
- **OpenSSH in Termux (`sshd`)**, with **sshj** as the Kotlin/Java client.

The implementation plan is in [stage-1-agent.md](stage-1-agent.md). These notes only cover how the tools behave.

Everything below was checked against the upstream sources on 2026-11-03:

| Repo | Version checked |
| --- | --- |
| `acodex_server` | `main` @ `ee2cbfe` (Cargo version 0.2.17, newest tag `v0.2.18-test`) |
| `termux-packages/packages/openssh` | `openssh` 10.6p1, revision 3 |
| `sshj` | `master`, 2026-09-21 (bundles BouncyCastle 1.84) |

The source doesn't settle everything. Claims that still need a real device are marked **(device)**.

## Verdict

- **Start with `axs`.** Its client is a single HTTP POST. It also has a ready LSP bridge, which we'd otherwise have to write.
- **Keep OpenSSH as plan B.** Switch if the first device test hits an `axs` limit:
  - `/execute-command` fails to open a PTY;
  - the 30-second timeout is too short;
  - we need a reliable exit code;
  - we need to compile projects in app-private storage.
- **Neither tool helps with the editor side of LSP.** CodeView has no API for completion popups or error squiggles, whichever transport we pick.

| | `axs` `/execute-command` | Termux `sshd` + sshj |
| --- | --- | --- |
| Client effort | OkHttp, about 1 day | sshj + BouncyCastle setup + key handling, 2–4 days |
| Phone setup | Run `install.sh`, then `axs` | `pkg install openssh`, add a key or set a `passwd`, then `sshd` |
| Exit code | Not returned (see the workaround below) | `getExitStatus()` |
| stdout / stderr | Merged into one PTY stream | Separate streams |
| Time limit | Fixed 30 s, and it only fires when the program goes quiet | Chosen by the client |
| PTY | Always uses one (`portable-pty`) | None for `exec` |
| App-private sources | Termux can't see them | Upload them over SFTP into `$HOME` |
| LSP | `axs lsp` already adds the JSON-RPC framing | We'd frame `clangd` stdio ourselves |
| Who can connect | Any app on the phone, no auth | Only someone holding the key or password |
| Exposed on Wi-Fi by default | No (binds `127.0.0.1`) | **Yes** (binds all interfaces), unless `ListenAddress` is set |

## acodex_server (`axs`)

### Install and run

- Install: `install.sh` downloads the release binary for the CPU (`armv7`, `arm64`, `x86_64`) into `$PREFIX/bin/axs`.
- Start it with `axs`. It listens on **`127.0.0.1:8767`**.
- Flags:
  - `-p` sets the port.
  - `-i` binds to the LAN address instead. Never use this here: there's no auth.
  - `-c` overrides the shell for interactive terminals only.
  - `--allow-any-origin` loosens CORS.
- CORS only matters to browsers. By default only `https://localhost` is allowed. A Kotlin client doesn't send `Origin`, so it doesn't need `--allow-any-origin`.
- There's no API key or any other auth. Any app on the phone that can reach loopback can run commands as the Termux user.
- Nothing supervises it: start and stop are manual. Android kills it along with Termux.

Routes (`src/terminal/mod.rs`):

| Route | Purpose |
| --- | --- |
| `GET /status` | Returns `OK` |
| `GET /` | Returns a banner string |
| `POST /execute-command` | Runs one command and returns its output |
| `POST /terminals` | Opens an interactive PTY session; body `{cols, rows}`, returns the PID as text |
| `GET /terminals/{pid}` | WebSocket for that session: binary frames carry the PTY data, and a final text frame `{"type":"exit",...}` follows |
| `POST /terminals/{pid}/resize` | Resizes the session |
| `POST /terminals/{pid}/terminate` | Kills the session |

### `/execute-command`

This is `execute_command` in `src/terminal/handlers.rs:474`.

- Request: `{ "command": "...", "cwd": "/abs/path" }`. `u_cwd` is an alias for `cwd`.
- If `cwd` is empty, the command runs in `$HOME`.
- If `cwd` doesn't exist, the response is **400** with `{"output":"","error":"Working directory does not exist"}`.
- The command runs as `sh -c <command>` inside a fresh 80×24 PTY from `portable_pty::native_pty_system()`.
- Success is **200** with `{"output": "...", "error": null}`.
- Any failure is **500** with empty `output` and an `error` string. Failures include the timeout, a spawn error, and a PTY that can't be opened.

Limits, all confirmed in the source:

1. **The exit code is thrown away.** `child.wait()` runs, but its status is never put in the response. A failed compile is still 200 with `error: null`.
   - Workaround inside the command: append `; echo "__AXS_EXIT=$?"` and parse the marker. Limit 5 below can drop that marker.
2. **stdout and stderr are merged.** That's the PTY. Compiler diagnostics end up in `output`, with `\r\n` line endings.
3. **The 30-second timeout is fragile** (`handlers.rs:543`).
   - The check only runs when no output has arrived for 100 ms. A program that keeps printing is never killed, so a student's infinite print loop hangs the request.
   - On timeout the response is a 500 and **all output collected so far is discarded**.
4. **The PTY may fail on some devices.** `/terminals` tries an Android-specific `TIOCGPTPEER` fallback first (`handlers.rs:71`, `pty_fallback.rs`). The comment there says the standard `openpty()` can fail "because SELinux blocks `open("/dev/pts/N")`". `/execute-command` only uses the standard path, so on those devices it fails with a 500. **(device)**
5. **Output at the end can be lost.** The loop stops as soon as `try_wait()` reports the child exited (`handlers.rs:561`). Chunks still in the channel at that moment are never added to `output`. Short commands are the most exposed. **(device)**
6. **ANSI stripping is incomplete.** The regex (`handlers.rs:578`) covers at most two numeric parameters. clang's bold colour codes have three (`ESC[0;1;31m`), so they survive. Clang colours its output because it detects a TTY. Always pass `-fno-color-diagnostics`.

### Fallback: interactive terminal session

If limits 3–5 cause trouble, use the following steps. They need no fork of the server:

1. Send `POST /terminals` with `{"cols":200,"rows":50}`.
2. Open the WebSocket.
3. Send `clang++ ...; echo "__EXIT=$?"; exit` followed by `\n`.
4. Read binary frames until the `{"type":"exit"}` text frame arrives.

How this compares to `/execute-command`:

- It uses the Android PTY fallback and has **no timeout**.
- The session starts `login`, an interactive Termux shell, so the output includes the echoed command and the prompt.
- The exit frame carries only `0` or `1` (`handlers.rs:284`, `:385`; it's derived from `success()`). Take the real compiler exit code from the marker.

### LSP bridge (`axs lsp`)

This is `src/lsp.rs`.

- Command: `axs lsp -p 9876 clangd [-- clangd args]`. It serves a WebSocket on `/` and a JSON status on `GET /status`.
- Each WebSocket text or binary (UTF-8) frame is one JSON-RPC message. `axs` adds and strips the `Content-Length` headers.
- **Each WebSocket connection starts a new `clangd`**, in `axs`'s working directory. The process is killed when the socket closes.
- If `-p` is left at the default (8767), the bridge picks a random port. It writes the port to `$HOME/.axs/lsp_ports/<server>_<session-or-pid>`.
  - That file sits in Termux's private home, so our app (a different UID) can't read it. Always pin the port with `-p`.

### Do we need to fork it?

Not for the first milestones. Use the upstream binary and treat the repo as protocol documentation. Workarounds for every limit above can live in our client: the exit marker, `-fno-color-diagnostics`, and the terminal-session fallback.

A fork only makes sense if limit 4 or 5 shows up on real devices and the terminal-session fallback is worse than building and shipping our own `axs`. A fork would be small:

- return `exit_code`;
- drain the channel after exit;
- make the timeout a wall-clock deadline;
- use the PTY fallback (or plain pipes) in `/execute-command`.

## OpenSSH in Termux

All of this comes from `termux-packages/packages/openssh`.

### Package and daemon

- Install with `pkg install openssh` (10.6p1). It pulls in `openssh-sftp-server` as a dependency, so SFTP works out of the box.
- `sshd` listens on **port 8022**. The default is patched in `servconf.c.patch`, because an app can't bind ports below 1024.
- **It listens on every interface.** `ListenAddress` is left commented out. Add `ListenAddress 127.0.0.1` to `$PREFIX/etc/ssh/sshd_config` (or a file in `sshd_config.d/`), or the phone accepts SSH logins from the Wi-Fi network.
- Start and stop are manual (`sshd`, `pkill sshd`), as with `axs`.
- `termux-services` adds supervision: the package ships a runit service, and `sv-enable sshd` turns it on. It still runs inside Termux and dies with it.

### Login

The install script (`postinst`) does the following:

- generates host keys (`rsa`, `ecdsa`, `ed25519`) in `$PREFIX/etc/ssh/`;
- creates `~/.ssh/authorized_keys` with mode 600.

Login behaviour:

- **The username is ignored.** `auth.c.patch` replaces `getpwnam(user)` with `getpwuid(getuid())`, so any name logs in as the Termux user. The app doesn't need to know the `u0_aNNN` name.
- **Password auth** goes through `termux-auth`. It only works after the user has set a password with `passwd` in Termux.
- **Public-key auth is the better fit:**
  1. The app generates an ed25519 key pair and keeps the private key in app-private storage.
  2. The public key is appended to `~/.ssh/authorized_keys`. Our app can't write that file. Either the user pastes the key in Termux, or a one-time `RUN_COMMAND` intent appends it.
- **Host key:** trust on first use, then pin it. That's enough for `127.0.0.1`.

### What an `exec` session looks like

- There's no PTY. The command runs through the Termux login shell's `-c`.
- `PATH` and `PREFIX` are inherited from the shell that started `sshd`, so they point at `$PREFIX/bin` (`session.c.patch`). The build also sets `--with-default-path=$PREFIX/bin` as a fallback. `LD_PRELOAD` (`termux-exec`) is passed through too.
- There's no working-directory field, so the command has to start with `cd`:
  `cd <dir> && clang++ -fno-color-diagnostics -Wall -Wextra -o "$HOME/.cache/code-editor/<name>" <file>`
- With SFTP, the app can read a project file itself and upload it under `$HOME`. App-private projects then never have to be on shared storage, and the binary lands where it can be executed.

### What stays just as hard

- Termux must be the F-Droid build, with `clang` installed and the daemon running.
- Shared-storage projects that aren't uploaded still need `termux-setup-storage`.
- `/storage/emulated/0` is still `noexec`, so the binary must not be written there.
- LSP over SSH means running `clangd` over `exec` and framing `Content-Length` ourselves. That's the work `axs lsp` already does.

## sshj (client library)

- `SSHClient` → `startSession()` → `exec(cmd)` returns a `Command` with these members:
  - `getInputStream()` for stdout;
  - `getErrorStream()` for stderr;
  - `join(timeout)` to wait for the command;
  - `getExitStatus()` and `getExitSignal()` (`SessionChannel.java:97–123`).
- `newSFTPClient()` gives an SFTP client (see `examples/.../SFTPUpload.java`). Our timeout is `join(timeout)`, followed by closing the session.
- **BouncyCastle setup:** sshj depends on `bcprov`/`bcpkix-jdk18on`. Android ships its own stripped-down provider, also registered under the name `"BC"`.
  - Before creating the client, remove Android's `"BC"` provider and insert the real `BouncyCastleProvider` at position 1. Otherwise some key exchange or key algorithms may be missing. **(device)**
  - Don't use `net.schmizz.sshj.AndroidConfig`. It registers the obsolete **SpongyCastle** provider. Use `DefaultConfig`.
- The release history in the README stops at 0.39.0. Check Maven Central for the current version before adding the dependency.

## Check on the first device pass

- [ ] The app can reach a server in Termux over loopback (`axs` `GET /status`; `nc`/sshj to 8022).
- [ ] `/execute-command` with `echo hello`: does the standard PTY path work on this phone, or is it a 500?
- [ ] A short command whose output ends right before exit: is the end of the output there?
- [ ] `clang++ -fno-color-diagnostics` on a broken file: the diagnostics and the `__AXS_EXIT` marker both come through.
- [ ] An infinite printing loop: confirm it really is never killed.
- [ ] sshj: key-exchange and ed25519 public-key login succeed after BouncyCastle is replaced.
