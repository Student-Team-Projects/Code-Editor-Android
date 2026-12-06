# Stage 1: recommended implementation

This plan covers the requirements in [stage-1.md](stage-1.md): a simple activity that connects to Termux, runs a chosen command, and can `cd` into a directory first. It's written with [goals.md](goals.md) in mind, so that what Stage 1 builds carries into the later stages: running builds, running programs, and showing their output.

The tool analysis behind it is in [possible-tools.md](possible-tools.md).

## Decision: OpenSSH (`sshd` in Termux) with sshj

`axs` is the shortest route to compiling a single file, but [goals.md](goals.md) asks for more than that, and on those points `axs`'s `/execute-command` falls short:

| Goal | `axs` `/execute-command` | `sshd` + sshj |
| --- | --- | --- |
| Build commands (`make` can run longer than 30 s) | Killed at 30 s, and the output is discarded | No limit; we pick the timeout |
| Run programs, including scripts that print forever | The timeout never fires on a program that keeps printing | We can cancel at any time |
| View output while it runs | Only once the command has finished | Streamed |
| Show errors in the code | One merged stream, no exit code, colour codes left in | Separate stderr and a real exit code |
| Works on every device | May fail where SELinux blocks the standard PTY | No PTY involved |

What SSH adds, compared with `axs`:

- **Login.** For Stage 1 the user sets a password with `passwd`. Key login can come later.
- **One BouncyCastle setup step** in the app.

Both are small, so the extra work is about a day. LSP is out of scope (see [goals.md](goals.md)), which takes away the main thing `axs` offered on top, its LSP bridge.

**Fallback:** if sshj won't connect on the test device, switch to `axs`. Even after BouncyCastle is replaced, key exchange may still fail (see "Risks"). Because the app uses Termux only through `TermuxConnection` (see "Code structure"), switching means adding one implementation class and its settings composable.

## Setup on the phone (manual in Stage 1)

The activity shows these steps on its screen:

1. Install Termux from F-Droid.
2. Run `pkg install openssh`.
3. Run `passwd` to set a password. Without one, password login is refused.
4. Restrict `sshd` to the phone itself:
   `echo "ListenAddress 127.0.0.1" >> $PREFIX/etc/ssh/sshd_config`
   Without this, `sshd` accepts logins from the Wi-Fi network.
5. Start it with `sshd`. It listens on port 8022.
6. Optional: run `termux-setup-storage` to test a working directory under `/storage/emulated/0`.

The username doesn't matter: Termux's `sshd` logs in as the Termux user whatever name is sent.

Stage 1 doesn't include starting `sshd` from the app (`RUN_COMMAND`) or key-based login.

## Code changes

### Dependencies (`app/build.gradle`)

```groovy
implementation 'com.hierynomus:sshj:<latest>'                  // check Maven Central
implementation 'org.bouncycastle:bcprov-jdk18on:<same as sshj>' // see below
```

- **Why `bcprov` is listed separately:** sshj declares it as an `implementation` dependency. It ends up on our runtime classpath, but not on our compile classpath, so `BouncyCastleProvider` can't be imported without our own declaration. Use the same version sshj's POM asks for (1.84 on sshj's current `master`).
- **If the build fails with "2 files found with path `META-INF/versions/9/OSGI-INF/MANIFEST.MF`":** that comes from `bcprov` and `bcpkix` together. Add it to the existing `packaging.resources.excludes`.
- **Java target:** sshj targets Java 8, which matches `compileOptions`. Network security config isn't needed, because SSH isn't HTTP. `INTERNET` is already in the manifest.

### BouncyCastle setup

Android already has a cut-down provider registered under the name `"BC"`. sshj's own registration (`SecurityUtils.register`) finds that name and stops, leaving sshj without the algorithms it needs. Replace the provider once, before the first connection. A `lazy` or an `object` initialiser in the client is enough:

```kotlin
Security.removeProvider("BC")
Security.insertProviderAt(BouncyCastleProvider(), 1)
```

Use `DefaultConfig`, which is what `SSHClient()` uses anyway. **Don't** use `AndroidConfig`: it registers the obsolete SpongyCastle provider.

### Code structure: one interface, one implementation per backend

[stage-1.md](stage-1.md) asks that the app reach Termux through an interface that hides the backend. Everything goes in a new package, `com.example.codeeditor.termux`:

| File | Purpose | Backend-specific? |
| --- | --- | --- |
| `TermuxConnection.kt` | The interface and its data types | No |
| `TermuxException.kt` | Errors the UI can explain without knowing the backend | No |
| `ShellQuoting.kt` | `q()` and `withCwd(command, cwd)` | No (`axs` doesn't need it, but it's harmless) |
| `ssh/SshConfig.kt` | Host, port, password | Yes |
| `ssh/SshTermuxConnection.kt` | The only class that imports sshj | Yes |
| `ssh/HostKeyStore.kt` | Trust-on-first-use fingerprints in `SharedPreferences` | Yes |

The interface:

```kotlin
interface TermuxConnection {
    val state: StateFlow<ConnectionState>          // Disconnected, Connecting, Connected(info), Failed(TermuxException)
    suspend fun connect()                           // throws TermuxException
    suspend fun exec(request: ExecRequest, output: OutputSink): ExecResult
    suspend fun disconnect()
}

data class ExecRequest(val command: String, val cwd: String? = null, val timeoutSec: Long = 60)

enum class OutputStream { STDOUT, STDERR }
fun interface OutputSink { fun onOutput(stream: OutputStream, text: String) }

data class ExecResult(
    val exitCode: Int?,      // null when unknown, killed, or timed out
    val exitSignal: String?,
    val timedOut: Boolean,
)

sealed class TermuxException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class NotReachable(cause: Throwable) : TermuxException("Termux service is not running", cause)
    class AuthFailed(cause: Throwable) : TermuxException("Authentication failed", cause)
    class Untrusted(val detail: String) : TermuxException("Server identity changed: $detail")
    class Failed(cause: Throwable) : TermuxException(cause.message ?: "Command failed", cause)
}
```

The contract every backend has to keep:

- **Cancelling** the coroutine that runs `exec` kills the remote process. There's no separate `cancel()` method; the activity's Cancel button cancels the job.
- **Streams:** a backend that can't tell stdout from stderr reports everything as `STDOUT`. `axs` would do that.
- **Exit code:** a backend that can't report one returns `exitCode = null`. The UI shows "exit unknown"; it doesn't treat that as success.
- **Where things run:** a `null` `cwd` means `$HOME`, and the timeout is enforced by the backend. The backend chooses the threads, so callers can call from the main dispatcher.
- **Errors:** every failure is a `TermuxException`, so the UI never catches sshj or OkHttp types.

Code that names a backend:

- **The activity's configuration section** builds `SshTermuxConnection(SshConfig(...), HostKeyStore(context))`. This is the configuration case [stage-1.md](stage-1.md) allows.
- **Details only one backend has,** such as the SSH host-key fingerprint or "reset stored host key", come from `ConnectionState.Connected(info: Map<String, String>)` plus a backend-specific settings composable. They don't go on the interface.
- Nothing else does. The ViewModel, the output panel and the later build/run actions see only `TermuxConnection`.

An `axs` fallback would then be a single `axs/AxsTermuxConnection.kt` plus its settings composable, with no changes elsewhere.

### `ssh/SshTermuxConnection.kt`

This is the Stage 1 implementation. Notes:

- Everything runs on `Dispatchers.IO`.
- `connect()` calls `SSHClient().connect(host, port)`, then `authPassword("termux", password)`. Termux ignores the username.
- `exec` sends one command string to sshd:
  - with a `cwd`: `cd -- <q(cwd)> && <command>`;
  - without one: `<command>`, which runs in `$HOME`.

  `q()` single-quotes the path, replacing each `'` with `'\''`. SSH has no working-directory field, so the `cd` has to go into the command. Both helpers live in `ShellQuoting.kt`.
- `exec` reads `getInputStream()` and `getErrorStream()` in two coroutines and forwards each chunk, decoded as UTF-8, to `OutputSink` as `STDOUT` / `STDERR`. When both streams have closed, `join()` waits for the command and `getExitStatus()` / `getExitSignal()` give the result.
- On a timeout or a coroutine cancel, `exec` sends `signal(Signal.KILL)` and then closes the session. **(device)** Check that the remote process really stops. Without a PTY, closing the channel alone doesn't kill it. If the signal turns out not to be honoured, start the command with `echo $$ >&2; exec ...` and send `kill <pid>` from a second session.
- Each `exec` opens a new session (`startSession()`) on the one connection. sshj sessions can't be reused after `exec`.
- **Host key:** use trust on first use. `HostKeyStore` saves `SecurityUtils.getFingerprint(key)` in `SharedPreferences` on the first connection, and refuses to connect if the key changes later. That's a small custom `HostKeyVerifier`.
  - Don't use `PromiscuousVerifier`, even in Stage 1. The check costs about 15 lines.
- **Errors:** sshj exceptions become `TermuxException`s inside this class. The SSH settings composable then turns them into concrete advice:

  | sshj exception | Becomes | The SSH settings show |
  | --- | --- | --- |
  | `ConnectException` | `NotReachable` | sshd isn't running: start it in Termux with `sshd` |
  | `UserAuthException` | `AuthFailed` | Wrong password, or none set yet: run `passwd` |
  | Host key mismatch | `Untrusted` | The stored host key doesn't match: Termux was reinstalled, so reset the stored key |

### `activities/TermuxTestActivity.kt`

This is a Compose activity, a lab screen rather than part of the IDE. Its state lives in a small `TermuxTestVM` (the `viewmodels/` package already has VMs), so a running command survives rotation. The VM holds a `TermuxConnection` and never names the SSH classes.

- **Connection section:** this is the only backend-specific UI.
  - `SshSettings` composable: host (`127.0.0.1`), port (`8022`), password (masked, never saved), and "reset stored host key".
  - From those fields it builds the `SshTermuxConnection` and hands it to the VM.
  - **Connect / Disconnect** and a status line come from `state`, which includes the host key fingerprint from `Connected.info`.
- **Command row:**
  - working directory, empty by default (meaning `$HOME`);
  - command, multi-line;
  - timeout in seconds, default 60;
  - **Run** and **Cancel** buttons.
- **Output:** one scrollable monospace area that appends output as it arrives, with stderr in the error colour. A footer shows `exit 0`, `exit 3`, `killed by KILL` or `timed out after 60 s`, plus the duration.
  - Keep at most the last ~256 KB of output, so a program stuck in an endless print loop can't run the app out of memory.
- **Setup help:** a collapsible card with the phone setup steps above. It opens automatically when the last error was "sshd isn't running" or an authentication failure.

### Wiring

- **Manifest:** add `<activity android:name=".activities.TermuxTestActivity" android:exported="false" />`.
- **`MenuActions.kt`:** add a "Termux" button in the third row, next to "Git". Its action is `mainActivity.startActivity(Intent(mainActivity, TermuxTestActivity::class.java))`. A hard-coded label is fine for a lab screen, the way "Git" is already hard-coded; a `LanguageMap` entry can come later.

## Tests

### Unit tests (JVM)

- `ShellQuoting`: no `cwd`, a `cwd` with spaces, a `cwd` containing `'`.
- sshj exception → `TermuxException` mapping.
- The output buffer keeps only the most recent 256 KB.
- `TermuxTestVM` against a `FakeTermuxConnection`: streams output, reports exit, maps errors, cancels the job. This also checks that the VM depends only on the interface.

### Device pass

Stage 1 is done when all of these behave as expected on a real phone with Termux set up:

| # | Command / action | Expected |
| --- | --- | --- |
| 1 | Connect with the wrong password | Message points to `passwd` |
| 2 | Connect with `sshd` stopped | Message says to start `sshd` |
| 3 | `echo hello` | `hello`, exit 0 |
| 4 | `echo out; echo err >&2; exit 3` | `err` shown as stderr, exit 3 |
| 5 | `pwd` with cwd `/data/data/com.termux/files/home` | That path |
| 6 | cwd that doesn't exist | stderr from `cd`, non-zero exit, and the command doesn't run |
| 7 | `for i in 1 2 3 4 5; do echo $i; sleep 1; done` | Lines appear one per second, not all at the end |
| 8 | `sleep 120` with timeout 5 | `timed out after 5 s`; `pgrep sleep` in Termux finds nothing |
| 9 | `yes` then Cancel | Stops; the app stays responsive; output is capped |
| 10 | `clang++ --version`, `python --version` (if installed) | The tools are on `PATH` |
| 11 | `ls` with cwd `/storage/emulated/0/...` (after `termux-setup-storage`) | The project files |
| 12 | Reinstall Termux (new host key), then connect | Refused with a host-key message |

Items 8 and 9 answer the open question about killing the process. Item 7 confirms that output can be streamed, which is what the later "run the program" stage relies on.

## Risks

- **sshj key exchange on Android.** This is the most likely day-one snag. If replacing BouncyCastle isn't enough, log `SSHClient`'s negotiated algorithms via slf4j. With no binding there's no output, so add `slf4j-android` temporarily, then compare with what `sshd -T` reports.
- **Process not killed on cancel.** This is covered by the PID fallback above.
- **Android stopping Termux in the background.** If `sshd` disappears between tests, the "sshd isn't running" message covers it for Stage 1. Auto-start and Termux's wake lock belong to a later stage.

## After Stage 1 (not part of this plan)

- Key-based login: generate an ed25519 key in the app, and append it to `authorized_keys` once via `RUN_COMMAND`.
- Starting `sshd` from the app.
- A build/run action on the open project, with clang/gcc diagnostics parsed from stderr into in-editor markers.
