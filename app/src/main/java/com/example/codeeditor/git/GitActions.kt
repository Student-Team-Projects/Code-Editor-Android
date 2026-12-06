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
    then runs off the main thread, one action at a time, and reports its outcome through [show].
 */
class GitActions(
    private val scope: CoroutineScope,
    private val project: () -> GitProject,
    private val author: () -> GitAuthor,
    /** Saves the open file, then runs its argument; doesn't run it if saving failed. */
    private val saveFirst: Consumer<Runnable>,
    private val show: Consumer<String>,
    private val serviceFor: (String) -> GitService,
) {
    private val lock = Mutex()

    fun init() = launch { service, path ->
        val status = service.status()
        if (status.isRepo && status.root == path) return@launch "Already a Git repository."
        service.init()
        "Initialized a Git repository in $path"
    }

    fun status() = launch { service, _ -> describe(service.status()) }

    fun addAll() = launch { service, _ ->
        requireRepo(service)
        service.addAll()
        "Staged ${service.status().staged.size} file(s)."
    }

    fun commit(message: String) {
        val trimmed = message.trim()
        if (trimmed.isEmpty()) return show.accept("Commit message cannot be empty.")
        launch { service, _ ->
            if (requireRepo(service).staged.isEmpty()) return@launch "Nothing to commit. Use \"add all\" first."
            service.commit(trimmed, author())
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

    private fun launch(action: suspend (GitService, String) -> String) {
        val path = when (val target = project()) {
            GitProject.None -> return show.accept(NO_PROJECT)
            GitProject.NotLocal -> return show.accept(NOT_LOCAL)
            is GitProject.Local -> target.path
        }
        saveFirst.accept(Runnable {
            scope.launch {
                val message = lock.withLock {
                    try {
                        action(serviceFor(path), path)
                    } catch (e: GitException) {
                        e.message ?: "Git failed"
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        "Git failed: ${e.message ?: e.javaClass.simpleName}"
                    }
                }
                show.accept(message)
            }
        })
    }

    private suspend fun requireRepo(service: GitService): GitStatus =
        service.status().also { if (!it.isRepo) throw GitException(JGitService.NOT_A_REPO) }

    private fun jgitOnly(service: GitService): JGitService =
        service as? JGitService ?: throw GitException("For projects in Termux, use git in the terminal for this.")

    companion object {
        const val NO_PROJECT = "Open a project first."
        const val NOT_LOCAL = "Git works only for projects in this device's storage or in Termux."

        fun describe(status: GitStatus): String {
            if (!status.isRepo) return JGitService.NOT_A_REPO
            if (status.isClean) return "Working tree clean. Nothing to commit."
            val byKind = status.unstaged.groupingBy { it.kind }.eachCount()
            val changed = (byKind[ChangeKind.MODIFIED] ?: 0) + (byKind[ChangeKind.DELETED] ?: 0) + (byKind[ChangeKind.ADDED] ?: 0)
            return listOfNotNull(
                status.staged.size.takeIf { it > 0 }?.let { "Staged: $it file(s)" },
                changed.takeIf { it > 0 }?.let { "Changed: $it file(s)" },
                byKind[ChangeKind.UNTRACKED]?.let { "Untracked: $it file(s)" },
                byKind[ChangeKind.CONFLICT]?.let { "Conflicts: $it file(s)" },
            ).joinToString("\n")
        }
    }
}
