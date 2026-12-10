package com.example.codeeditor.git

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.function.Consumer

/** What the git actions work on. */
sealed class GitProject {
    object None : GitProject()

    /** A project with no filesystem path, e.g. from a cloud provider. */
    object NotLocal : GitProject()

    data class Local(val path: String) : GitProject()
}

/**
    The git panel's actions for the open project. Each saves the open file first, so git sees the editor's text,
    then runs off the main thread, one action at a time. Afterwards it publishes the panel's new state through
    [onState], and its outcome, if worth a message, through [show].
 */
class GitActions(
    private val scope: CoroutineScope,
    private val project: () -> GitProject,
    private val author: () -> GitAuthor,
    /** Saves the open file, then runs its argument; doesn't run it if saving failed. */
    private val saveFirst: Consumer<Runnable>,
    private val show: Consumer<String>,
    private val serviceFor: (String) -> GitService,
    private val onState: Consumer<GitPanelState>,
    /** Runs after an action changed files in the working tree, so the editor and the tree can reload them. */
    private val onFilesChanged: Runnable,
) {
    private val lock = Mutex()
    private var refreshQueued = false

    /**
        Publishes the project's status, without saving first. Calls made while one is waiting are dropped:
        the waiting one reads the status later anyway.
     */
    fun refresh() {
        if (refreshQueued) return
        refreshQueued = true
        scope.launch {
            lock.withLock {
                refreshQueued = false
                // Read the project only now: it may have changed while this waited.
                val state = when (val target = project()) {
                    GitProject.None -> GitPanelState.Unavailable(NO_PROJECT)
                    GitProject.NotLocal -> GitPanelState.Unavailable(NOT_LOCAL)
                    is GitProject.Local -> stateOf(serviceFor(target.path), target.path)
                }
                onState.accept(state)
            }
        }
    }

    fun init() = launch { service, path ->
        val status = service.status()
        if (status.isRepo && status.root == path) return@launch "Already a Git repository."
        service.init()
        "Initialized a Git repository in $path"
    }

    fun stage(row: GitRow.File) = launch { service, _ ->
        service.add(row.paths)
        null
    }

    fun stageAll() = launch { service, _ ->
        requireRepo(service)
        service.addAll()
        null
    }

    fun unstage(row: GitRow.File) = launch { service, _ ->
        service.unstage(row.paths)
        null
    }

    fun unstageAll() = launch { service, _ ->
        service.unstage(requireRepo(service).staged.flatMap { GitRow.File(GitSection.STAGED, it).paths })
        null
    }

    /** Restores the file's staged version, or deletes it if it's untracked. The caller asks for confirmation. */
    fun discard(row: GitRow.File) = launch { service, _ ->
        if (row.change.kind == ChangeKind.UNTRACKED) service.deleteUntracked(row.paths) else service.restore(row.paths)
        onFilesChanged.run()
        null
    }

    /** Reads the two versions [row] compares, then passes them to [show]. A Changes diff sees the editor's edits. */
    fun openDiff(row: GitRow.File, show: Consumer<GitDiff>) = launch { service, path ->
        val plan = diffPlan(row)
        suspend fun read(source: DiffSource?) =
            DiffText.of(source?.let { service.readBlob(it.path, it.side, DiffText.READ_LIMIT) })
        val root = requireRepo(service).root ?: path
        show.accept(GitDiff.of(row, read(plan.original), read(plan.modified), projectRelative(row.change.path, root, path)))
        null
    }

    /** [onCommitted] runs on success, e.g. to clear the message box. */
    @JvmOverloads
    fun commit(message: String, onCommitted: Runnable = Runnable {}) {
        val trimmed = message.trim()
        if (trimmed.isEmpty()) return show.accept("Commit message cannot be empty.")
        launch { service, _ ->
            if (requireRepo(service).staged.isEmpty()) return@launch "Nothing to commit. Stage changes first."
            service.commit(trimmed, author())
            onCommitted.run()
            "Committed: $trimmed"
        }
    }

    fun push(username: String?, password: String?) = launch { service, _ ->
        jgitOnly(service).push(username, password)
        "Push successful!"
    }

    fun addRemote(name: String, url: String) {
        if (name.isBlank() || url.isBlank()) return show.accept("Remote name and URL cannot be empty.")
        launch { service, _ ->
            jgitOnly(service).addRemote(name.trim(), url.trim())
            "Remote '${name.trim()}' added: ${url.trim()}"
        }
    }

    fun fetchLog(show: Consumer<List<GitLogCommit>>) {
        val path = when (val target = project()) {
            GitProject.None -> return show.accept(emptyList())
            GitProject.NotLocal -> return show.accept(emptyList())
            is GitProject.Local -> target.path
        }
        scope.launch {
            val list = try {
                lock.withLock {
                    val service = serviceFor(path)
                    service.log(100)
                }
            } catch (e: Exception) {
                emptyList()
            }
            show.accept(list)
        }
    }

    /** Runs [action], whose result is a message to show, if any, then publishes the new state. */
    private fun launch(action: suspend (GitService, String) -> String?) {
        val path = when (val target = project()) {
            GitProject.None -> return show.accept(NO_PROJECT)
            GitProject.NotLocal -> return show.accept(NOT_LOCAL)
            is GitProject.Local -> target.path
        }
        saveFirst.accept(Runnable {
            scope.launch {
                val message = lock.withLock {
                    val service = serviceFor(path)
                    val message = try {
                        action(service, path)
                    } catch (e: GitException) {
                        e.message ?: "Git failed"
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        "Git failed: ${e.message ?: e.javaClass.simpleName}"
                    }
                    onState.accept(stateOf(service, path))
                    message
                }
                message?.let { show.accept(it) }
            }
        })
    }

    private suspend fun stateOf(service: GitService, path: String): GitPanelState = try {
        val status = service.status()
        if (status.isRepo) GitPanelState.Repo(status, path) else GitPanelState.NotARepo
    } catch (e: GitException) {
        GitPanelState.Unavailable(e.message ?: "Git failed")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        GitPanelState.Unavailable("Git failed: ${e.message ?: e.javaClass.simpleName}")
    }

    private suspend fun requireRepo(service: GitService): GitStatus =
        service.status().also { if (!it.isRepo) throw GitException(JGitService.NOT_A_REPO) }

    private fun jgitOnly(service: GitService): JGitService =
        service as? JGitService ?: throw GitException("For projects in Termux, use git in the terminal for this.")

    companion object {
        const val NO_PROJECT = "Open a project first."
        const val NOT_LOCAL = "Git works only for projects in this device's storage or in Termux."
    }
}
