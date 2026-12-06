# Stage 1: gaps and suggestions (`fix/git1`)

Fills gaps in [stage-1.md](stage-1.md). Written against `UI` @ `1d1e68c`. Internet features (clone, push, remotes) stay as they are and aren't tested.

## Problems this PR fixes

All of them are in [../problems/priorities.md](../problems/priorities.md) under Git, plus [DuplicateUriToPath](../problems/closed/duplicate-uri-to-path.md). The design below follows from [GitTermuxFilesystem](../problems/closed/git-termux-filesystem.md).

## Recommended changes

- **`git/GitService.kt`:** an interface that returns data instead of toast strings:
  ```kotlin
  interface GitService {
      suspend fun init(); suspend fun status(): GitStatus
      suspend fun add(paths: List<String>); suspend fun addAll()
      suspend fun commit(message: String, author: GitAuthor)
      // git-gui2: unstage, restore; git-diff3: readBlob(path, GitSide)
  }
  data class GitStatus(val isRepo: Boolean, val root: String?, val staged: List<FileChange>, val unstaged: List<FileChange>)
  data class FileChange(val path: String, val kind: ChangeKind) // ADDED, MODIFIED, DELETED, UNTRACKED, CONFLICT
  ```
  `GitService.forProject(path)` picks the backend. Callers run it in `lifecycleScope` and show the result. `FileLogic`'s git methods move into the JGit backend, and clone/push/remote stay JGit-only.
- **`JGitService`** for paths the app can read: shared storage (with "all files" access) and the app's own files.
- **`TermuxGitService`** for Termux paths. It runs `git` through `TermuxSession`, with `cwd` set to the project:
  - status: `git status --porcelain=v1 -z`, parsed by a pure function;
  - commit: `git -c user.name=.. -c user.email=.. commit -m <q(msg)>`, using `ShellQuoting`, because `exec` has no stdin;
  - when not connected: "Connect to Termux to use git here";
  - when `git` is missing (exit 127): "Run `pkg install git` in Termux".
- **Paths:** one function from `ProjectPaths.kt` (see [../termux-communication/stage-3-agent.md](../termux-communication/stage-3-agent.md)). A path under `/data/data/com.termux` → Termux backend, anything else → JGit.
- **The other fixes**, one per problem file:
  - with no project open, the git actions are disabled;
  - status uses `isClean()`;
  - `saveOpenFile` gets a completion callback, and git actions run after it;
  - `GitService` calls happen on `Dispatchers.IO`;
  - the tree hides `.git`.
- **Author:** two fields, name and email, in the Settings panel, stored in `SharedPreferences`. Define the defaults once, as constants, and use a repository's own `user.name`/`user.email` if it has them.

**Decided:** build the Termux backend (accepted over limiting git to shared-storage projects), because [stage-1.md](stage-1.md) asks for both filesystems, and `git-gui2`/`git-diff3` then work there for free.

## Tests

- **JVM:**
  - `JGitService` on a temp directory: init, status for each kind (including deleted), add, add all, commit with the author, and init refused with no project.
  - The porcelain `-z` parser: renames, paths with spaces, untracked, and `UU` conflicts.
  - Backend choice by path.
- **E2E:** in the standard workflow ([../testing/strategy-agent.md](../testing/strategy-agent.md)), after building: init, add all, commit, then status shows a clean tree. Run it once on shared storage and once on Termux home.
- **Manual:**
  - edit without saving, then commit: the commit contains the edit;
  - a repository already initialised in the terminal with `git init` opens fine (JGit and the CLI read the same `.git`);
  - in the terminal, `git status` in a shared-storage repository: if git reports "dubious ownership", note the `safe.directory` workaround in the terminal help.

## Outcome (`fix/git1`, on `fix/termux3`)

- Built as recommended, with `GitActions` (Kotlin) between `MainActivity` and `GitService`. Push and add remote stay JGit-only; for Termux projects they say to use the terminal.
- `FileLogic` is gone. The dead Compose git UI (`GitMenu`, `GitDialogs`) called its old API, so it went too ([DeadComposeCode](../problems/open/dead-compose-code.md)).
- Author: JGit reads only the repository's own config. The CLI uses whatever identity git finds, including Termux's `~/.gitconfig`, and fills in only what's missing.
- Manual checks, done on the emulator:
  - an unsaved edit gets committed: automated in `GitSharedStorageTest`;
  - a repository made by Termux's git in shared storage opens in JGit, and the CLI reads JGit's commits;
  - Termux's git refuses the app's shared-storage repositories ("detected dubious ownership"). The Termux setup help now has an optional `git config --global --add safe.directory '/storage/emulated/0/*'` step.
- Found on the way: [ClosedFolderStaysOpen](../problems/open/closed-folder-stays-open.md).
