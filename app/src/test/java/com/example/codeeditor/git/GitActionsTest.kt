package com.example.codeeditor.git

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.function.Consumer

class GitActionsTest {
    private class FakeGit(var status: GitStatus = GitStatus.NOT_A_REPO) : GitService {
        val calls = mutableListOf<String>()
        override suspend fun init() { calls += "init" }
        override suspend fun status(): GitStatus = status
        override suspend fun add(paths: List<String>) { calls += "add $paths" }
        override suspend fun addAll() { calls += "addAll" }
        override suspend fun unstage(paths: List<String>) { calls += "unstage $paths" }
        override suspend fun restore(paths: List<String>) { calls += "restore $paths" }
        override suspend fun deleteUntracked(paths: List<String>) { calls += "delete $paths" }
        override suspend fun commit(message: String, fallbackAuthor: GitAuthor) {
            calls += "commit $message by ${fallbackAuthor.name}"
        }
    }

    private val shown = mutableListOf<String>()
    private val events = mutableListOf<String>()
    private var saveSucceeds = true

    private fun TestScope.actions(git: GitService, project: GitProject = GitProject.Local("/p")) = GitActions(
        scope = this,
        project = { project },
        author = { GitAuthor("Me", "me@example.com") },
        saveFirst = Consumer { then -> events += "save"; if (saveSucceeds) then.run() },
        show = Consumer { shown += it },
        serviceFor = { path -> events += "service $path"; git },
    )

    private val repo = GitStatus(true, "/p", emptyList(), emptyList())

    @Test
    fun withoutAProjectNothingRuns() = runTest {
        val git = FakeGit()
        actions(git, GitProject.None).init()
        actions(git, GitProject.NotLocal).status()
        advanceUntilIdle()
        assertEquals(listOf(GitActions.NO_PROJECT, GitActions.NOT_LOCAL), shown)
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun savesTheOpenFileFirst_andSkipsTheActionIfThatFails() = runTest {
        val git = FakeGit(repo)
        actions(git).addAll()
        advanceUntilIdle()
        assertEquals(listOf("save", "service /p"), events)
        assertEquals(listOf("addAll"), git.calls)

        saveSucceeds = false
        actions(git).addAll()
        advanceUntilIdle()
        assertEquals(listOf("addAll"), git.calls)
    }

    @Test
    fun initRefusesAnExistingRepository_butNotOneAboveTheProject() = runTest {
        val git = FakeGit(repo)
        actions(git).init()
        advanceUntilIdle()
        assertEquals("Already a Git repository.", shown.last())
        assertEquals(emptyList<String>(), git.calls)

        git.status = repo.copy(root = "/")
        actions(git).init()
        advanceUntilIdle()
        assertEquals(listOf("init"), git.calls)
    }

    @Test
    fun commitNeedsAMessage_aRepository_andStagedChanges() = runTest {
        val git = FakeGit()
        actions(git).commit("  ")
        actions(git).commit("msg")
        advanceUntilIdle()
        git.status = repo
        actions(git).commit("msg")
        advanceUntilIdle()
        git.status = repo.copy(staged = listOf(FileChange("a", ChangeKind.ADDED)))
        actions(git).commit(" msg \n")
        advanceUntilIdle()

        assertEquals(
            listOf("Commit message cannot be empty.", JGitService.NOT_A_REPO, "Nothing to commit. Use \"add all\" first.", "Committed: msg"),
            shown
        )
        assertEquals(listOf("commit msg by Me"), git.calls)
    }

    @Test
    fun errorsAreShown() = runTest {
        val git = object : GitService by FakeGit(repo) {
            override suspend fun addAll() = throw GitException("disk full")
        }
        actions(git).addAll()
        advanceUntilIdle()
        assertEquals(listOf("disk full"), shown)
    }

    @Test
    fun pushIsOnlyForJGit() = runTest {
        actions(FakeGit(repo)).push(null, null)
        advanceUntilIdle()
        assertEquals("For projects in Termux, use git in the terminal for this.", shown.single())
    }

    @Test
    fun describesTheStatus() {
        assertEquals(JGitService.NOT_A_REPO, GitActions.describe(GitStatus.NOT_A_REPO))
        assertEquals("Working tree clean. Nothing to commit.", GitActions.describe(repo))
        val status = repo.copy(
            staged = listOf(FileChange("a", ChangeKind.ADDED)),
            unstaged = listOf(
                FileChange("b", ChangeKind.MODIFIED),
                FileChange("c", ChangeKind.DELETED),
                FileChange("d", ChangeKind.UNTRACKED),
                FileChange("e", ChangeKind.CONFLICT),
            ),
        )
        assertEquals(
            "Staged: 1 file(s)\nChanged: 2 file(s)\nUntracked: 1 file(s)\nConflicts: 1 file(s)",
            GitActions.describe(status)
        )
    }
}
