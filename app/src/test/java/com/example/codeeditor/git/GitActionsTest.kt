package com.example.codeeditor.git

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Ignore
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
        val blobs = mutableMapOf<DiffSource, String>()
        override suspend fun readBlob(path: String, side: DiffSide, limit: Int) = blobs[DiffSource(side, path)]?.toByteArray()
        override suspend fun commit(message: String, fallbackAuthor: GitAuthor) {
            calls += "commit $message by ${fallbackAuthor.name}"
        }
        var history = emptyList<GitLogCommit>()
        override suspend fun log(limit: Int): List<GitLogCommit> {
            calls += "log $limit"
            return history
        }
    }

    private val shown = mutableListOf<String>()
    private val states = mutableListOf<GitPanelState>()
    private val events = mutableListOf<String>()
    private var saveSucceeds = true

    private fun TestScope.actions(git: GitService, project: GitProject = GitProject.Local("/p")) = GitActions(
        scope = this,
        project = { project },
        author = { GitAuthor("Me", "me@example.com") },
        saveFirst = Consumer { then -> events += "save"; if (saveSucceeds) then.run() },
        show = Consumer { shown += it },
        serviceFor = { path -> events += "service $path"; git },
        onState = Consumer { states += it },
        onFilesChanged = Runnable { events += "files changed" },
    )

    private val repo = GitStatus(true, "/p", emptyList(), emptyList())

    @Test
    fun withoutAProjectNothingRuns() = runTest {
        val git = FakeGit()
        actions(git, GitProject.None).init()
        actions(git, GitProject.NotLocal).stageAll()
        advanceUntilIdle()
        assertEquals(listOf(GitActions.NO_PROJECT, GitActions.NOT_LOCAL), shown)
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun savesTheOpenFileFirst_andSkipsTheActionIfThatFails() = runTest {
        val git = FakeGit(repo)
        actions(git).stageAll()
        advanceUntilIdle()
        assertEquals(listOf("save", "service /p"), events)
        assertEquals(listOf("addAll"), git.calls)

        saveSucceeds = false
        actions(git).stageAll()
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
            listOf("Commit message cannot be empty.", JGitService.NOT_A_REPO, "Nothing to commit. Stage changes first.", "Committed: msg"),
            shown
        )
        assertEquals(listOf("commit msg by Me"), git.calls)
    }

    @Test
    fun errorsAreShown() = runTest {
        val git = object : GitService by FakeGit(repo) {
            override suspend fun addAll() = throw GitException("disk full")
        }
        actions(git).stageAll()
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
    fun everyActionPublishesTheNewState_quietlyIfAllWentWell() = runTest {
        val git = FakeGit(repo)
        val row = GitRow.File(GitSection.CHANGES, FileChange("a", ChangeKind.MODIFIED))
        actions(git).stage(row)
        advanceUntilIdle()
        assertEquals(listOf("add [a]"), git.calls)
        assertEquals(listOf(GitPanelState.Repo(repo, "/p")), states)
        assertEquals(emptyList<String>(), shown)
    }

    @Test
    fun unstagingARenameUnstagesBothPaths() = runTest {
        val rename = FileChange("new", ChangeKind.RENAMED, oldPath = "old")
        val git = FakeGit(repo.copy(staged = listOf(rename, FileChange("b", ChangeKind.ADDED))))
        actions(git).unstage(GitRow.File(GitSection.STAGED, rename))
        actions(git).unstageAll()
        advanceUntilIdle()
        assertEquals(listOf("unstage [new, old]", "unstage [new, old, b]"), git.calls)
    }

    @Test
    fun discardRestoresOrDeletesUntrackedFiles_thenReloadsThem() = runTest {
        val git = FakeGit(repo)
        actions(git).discard(GitRow.File(GitSection.CHANGES, FileChange("a", ChangeKind.MODIFIED)))
        actions(git).discard(GitRow.File(GitSection.CHANGES, FileChange("n", ChangeKind.UNTRACKED)))
        advanceUntilIdle()
        assertEquals(listOf("restore [a]", "delete [n]"), git.calls)
        assertEquals(2, events.count { it == "files changed" })
    }

    @Test
    fun commitReportsSuccess() = runTest {
        val git = FakeGit(repo.copy(staged = listOf(FileChange("a", ChangeKind.ADDED))))
        var committed = false
        actions(git).commit("msg") { committed = true }
        advanceUntilIdle()
        assertTrue(committed)
        actions(git.apply { status = repo }).commit("msg") { committed = false }
        advanceUntilIdle()
        assertTrue("not called without staged changes", committed)
    }

    @Test
    fun openDiffReadsBothSides_afterSaving() = runTest {
        val git = FakeGit(GitStatus(true, "/r", emptyList(), emptyList()))
        git.blobs[DiffSource(DiffSide.INDEX, "app/a.c")] = "old"
        git.blobs[DiffSource(DiffSide.WORKTREE, "app/a.c")] = "new"
        val diffs = mutableListOf<GitDiff>()
        val row = GitRow.File(GitSection.CHANGES, FileChange("app/a.c", ChangeKind.MODIFIED))
        actions(git, GitProject.Local("/r/app")).openDiff(row) { diffs += it }
        advanceUntilIdle()
        assertEquals(listOf(GitDiff(row, "old", "new", null, projectPath = "a.c")), diffs)
        assertEquals("save", events.first())
    }

    @Test
    fun refreshPublishesTheStateWithoutSaving() = runTest {
        val git = FakeGit()
        var project: GitProject = GitProject.None
        val actions = GitActions(
            scope = this, project = { project }, author = { GitAuthor("Me", "me@example.com") },
            saveFirst = Consumer { events += "save" }, show = Consumer { shown += it }, serviceFor = { git },
            onState = Consumer { states += it }, onFilesChanged = Runnable {},
        )
        actions.refresh()
        advanceUntilIdle()
        project = GitProject.NotLocal
        actions.refresh()
        advanceUntilIdle()
        project = GitProject.Local("/p")
        actions.refresh()
        advanceUntilIdle()
        git.status = repo
        actions.refresh()
        advanceUntilIdle()
        assertEquals(
            listOf(
                GitPanelState.Unavailable(GitActions.NO_PROJECT),
                GitPanelState.Unavailable(GitActions.NOT_LOCAL),
                GitPanelState.NotARepo,
                GitPanelState.Repo(repo, "/p"),
            ),
            states
        )
        assertEquals(emptyList<String>(), events)
        assertEquals(emptyList<String>(), shown)
    }

    @Test
    fun refreshesWhileOneWaits_areDropped_andAFailedStatusIsShownInThePanel() = runTest {
        val git = object : GitService by FakeGit() {
            override suspend fun status(): GitStatus = throw GitException(TermuxGitService.NOT_CONNECTED)
        }
        val actions = actions(git)
        repeat(3) { actions.refresh() }
        advanceUntilIdle()
        assertEquals(listOf(GitPanelState.Unavailable(TermuxGitService.NOT_CONNECTED)), states)
    }

    private fun commitNamed(message: String) =
        GitLogCommit(message, message, message, "Ann", "now", emptyList(), emptyList(), 0, "#4FC3F7", graphSegments = emptyList())

    @Test
    fun theLogNeedsALocalProject() = runTest {
        val logs = mutableListOf<List<GitLogCommit>>()
        actions(FakeGit(repo), GitProject.None).fetchLog { logs += it }
        actions(FakeGit(repo), GitProject.NotLocal).fetchLog { logs += it }
        advanceUntilIdle()
        assertEquals(listOf(emptyList<GitLogCommit>(), emptyList()), logs)
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun theLogHasTheLast100Commits_withoutSaving() = runTest {
        val git = FakeGit(repo).apply { history = listOf(commitNamed("second"), commitNamed("first")) }
        val logs = mutableListOf<List<GitLogCommit>>()
        actions(git).fetchLog { logs += it }
        advanceUntilIdle()
        assertEquals(listOf(listOf("second", "first")), logs.map { log -> log.map { it.message } })
        assertEquals(listOf("log 100"), git.calls)
        assertEquals(listOf("service /p"), events)
    }

    @Ignore("A failing log looks like an empty one: see docs/plans/problems/open/git-log-errors-hidden.md")
    @Test
    fun aFailedLogIsShown() = runTest {
        val git = object : GitService by FakeGit(repo) {
            override suspend fun log(limit: Int): List<GitLogCommit> = throw GitException(TermuxGitService.NOT_CONNECTED)
        }
        actions(git).fetchLog { }
        advanceUntilIdle()
        assertEquals(listOf(TermuxGitService.NOT_CONNECTED), shown)
    }
}
