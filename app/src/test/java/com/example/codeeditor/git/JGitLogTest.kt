package com.example.codeeditor.git

import kotlinx.coroutines.runBlocking
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.Config
import org.eclipse.jgit.lib.PersonIdent
import org.eclipse.jgit.revwalk.RevCommit
import org.eclipse.jgit.storage.file.FileBasedConfig
import org.eclipse.jgit.util.FS
import org.eclipse.jgit.util.SystemReader
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Date
import java.util.TimeZone

/** The Git Log tab's history and branch graph, from [JGitService.log]. */
class JGitLogTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var dir: File
    private lateinit var git: Git

    /** Commits get increasing times, so the log's order doesn't depend on how fast the test runs. */
    private var clock = 1_700_000_000_000L

    /** Hides the developer's own git config (e.g. signing settings JGit can't parse), as on Android. */
    @Before
    fun setUp() {
        val empty = tmp.newFolder("config")
        SystemReader.setInstance(object : SystemReader.Delegate(SystemReader.getInstance()) {
            override fun openUserConfig(parent: Config?, fs: FS) = FileBasedConfig(parent, File(empty, "user"), fs)
            override fun openSystemConfig(parent: Config?, fs: FS) = FileBasedConfig(parent, File(empty, "system"), fs)
            override fun openJGitConfig(parent: Config?, fs: FS) = FileBasedConfig(parent, File(empty, "jgit"), fs)
        })
        dir = tmp.newFolder("proj")
        git = Git.init().setDirectory(dir).setInitialBranch("main").call()
    }

    @After
    fun tearDown() {
        git.close()
        SystemReader.setInstance(null)
    }

    private fun commit(message: String, author: String = "Ann"): RevCommit {
        // A new file per commit, so branches merge without conflicts.
        File(dir, "${clock}.txt").writeText(message)
        git.add().addFilepattern(".").call()
        clock += 60_000
        val who = PersonIdent(author, "$author@example.com", Date(clock), TimeZone.getTimeZone("UTC"))
        return git.commit().setMessage(message).setAuthor(who).setCommitter(who).setSign(false).call()
    }

    private fun branch(name: String) = git.checkout().setCreateBranch(true).setName(name).call()

    private fun checkout(name: String) = git.checkout().setName(name).call()

    /** Merges [branch] into the current branch with a merge commit. */
    private fun merge(branch: String): RevCommit {
        clock += 60_000
        val who = PersonIdent("Ann", "Ann@example.com", Date(clock), TimeZone.getTimeZone("UTC"))
        val result = git.merge().include(git.repository.resolve(branch))
            .setFastForward(org.eclipse.jgit.api.MergeCommand.FastForwardMode.NO_FF).setCommit(false).call()
        check(result.mergeStatus.isSuccessful) { result.toString() }
        return git.commit().setMessage("merge $branch").setAuthor(who).setCommitter(who).setSign(false).call()
    }

    private fun log() = runBlocking { JGitService(dir).log(100) }

    @Test
    fun outsideARepositoryAndBeforeTheFirstCommit_theLogIsEmpty() = runBlocking {
        assertEquals(emptyList<GitLogCommit>(), JGitService(tmp.newFolder()).log(100))
        assertEquals(emptyList<GitLogCommit>(), log())
    }

    @Test
    fun newestFirst_withHashesMessageAuthorAndParents() {
        val first = commit("first", author = "Ann")
        val second = commit("second line\n\nbody", author = "Bob")

        val log = log()
        assertEquals(listOf("second line", "first"), log.map { it.message })
        assertEquals(listOf("Bob", "Ann"), log.map { it.author })
        assertEquals(second.name, log[0].fullHash)
        assertEquals(second.name.take(7), log[0].hash)
        assertEquals(listOf(first.name.take(7)), log[0].parentHashes)
        assertEquals(emptyList<String>(), log[1].parentHashes)
        assertTrue(log.all { it.date.matches(Regex("""\d{4}-\d\d-\d\d \d\d:\d\d""")) })
    }

    @Test
    fun theLimitKeepsTheNewest() = runBlocking {
        repeat(5) { commit("c$it") }
        assertEquals(listOf("c4", "c3"), JGitService(dir).log(2).map { it.message })
    }

    @Test
    fun branchesAndLightweightTagsLabelTheirCommits() {
        commit("first")
        git.tag().setName("v1").setAnnotated(false).call()
        commit("second")

        val log = log()
        assertEquals(listOf("HEAD", "main"), log[0].refs.sorted())
        assertEquals(listOf("v1"), log[1].refs)
    }

    @Ignore("Annotated tags aren't shown: see docs/plans/problems/open/git-log-annotated-tags-missing.md")
    @Test
    fun annotatedTagsLabelTheirCommits() {
        commit("first")
        git.tag().setName("v1").setAnnotated(true).setMessage("release").call()
        commit("second")

        assertEquals(listOf("v1"), log()[1].refs)
    }

    @Test
    fun aLinearHistoryIsOneLane_drawnThroughEveryRow() {
        repeat(3) { commit("c$it") }

        val log = log()
        assertTrue(log.all { it.columnIndex == 0 })
        assertEquals(1, log.map { it.branchColorHex }.distinct().size)
        val (_, middle, root) = log
        // The root has nothing below it.
        assertEquals(listOf(true, false), middle.graphSegments.map { it.isTopHalf })
        assertEquals(listOf(true), root.graphSegments.map { it.isTopHalf })
    }

    @Ignore("A line runs into the newest commit from above: see docs/plans/problems/open/git-log-stray-line-stubs.md")
    @Test
    fun theNewestCommitHasNoLineAbove() {
        repeat(2) { commit("c$it") }
        assertEquals(listOf(false), log().first().graphSegments.map { it.isTopHalf })
    }

    @Test
    fun aMergeOpensASecondLane_forItsSecondParent() {
        commit("base")
        branch("feature")
        commit("on feature")
        checkout("main")
        commit("on main")
        merge("feature")

        val log = log()
        assertEquals(listOf("merge feature", "on main", "on feature", "base"), log.map { it.message })
        val merge = log[0]
        assertEquals(2, merge.parentHashes.size)
        // From the merge's node, one line goes down its own lane and one curves into a second lane.
        val below = merge.graphSegments.filter { !it.isTopHalf }.map { it.fromCol to it.toCol }
        assertTrue(below.toString(), below.containsAll(listOf(0 to 0, 0 to 1)))
        assertEquals(0, log[1].columnIndex)
        assertEquals(1, log[2].columnIndex)
        assertTrue(log[2].branchColorHex != log[1].branchColorHex)
    }

    @Ignore("A stub starts beside a merge: see docs/plans/problems/open/git-log-stray-line-stubs.md")
    @Test
    fun aMergeDrawsOnlyItsTwoLinesBelowIt() {
        commit("base")
        branch("feature")
        commit("on feature")
        checkout("main")
        commit("on main")
        merge("feature")

        val below = log()[0].graphSegments.filter { !it.isTopHalf }.map { it.fromCol to it.toCol }
        assertEquals(setOf(0 to 0, 0 to 1), below.toSet())
    }

    @Ignore("Lanes stay open below a fork point: see docs/plans/problems/open/git-log-lane-never-closes.md")
    @Test
    fun belowAForkPoint_onlyOneLaneContinues() {
        commit("root")
        commit("fork point")
        branch("feature")
        commit("on feature")
        checkout("main")
        commit("on main")
        merge("feature")

        val root = log().last()
        assertEquals("root", root.message)
        assertEquals(setOf(0), root.graphSegments.flatMap { listOf(it.fromCol, it.toCol) }.toSet())
    }
}
