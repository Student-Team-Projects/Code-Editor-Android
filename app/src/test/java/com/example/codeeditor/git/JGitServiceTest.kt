package com.example.codeeditor.git

import kotlinx.coroutines.runBlocking
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.Config
import org.eclipse.jgit.storage.file.FileBasedConfig
import org.eclipse.jgit.util.FS
import org.eclipse.jgit.util.SystemReader
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class JGitServiceTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val author = GitAuthor("Fallback", "fallback@example.com")

    /** Hides the developer's own git config (e.g. signing settings JGit can't parse), as on Android. */
    @Before
    fun isolateFromUserConfig() {
        val empty = tmp.newFolder("config")
        SystemReader.setInstance(object : SystemReader.Delegate(SystemReader.getInstance()) {
            override fun openUserConfig(parent: Config?, fs: FS) = FileBasedConfig(parent, File(empty, "user"), fs)
            override fun openSystemConfig(parent: Config?, fs: FS) = FileBasedConfig(parent, File(empty, "system"), fs)
            override fun openJGitConfig(parent: Config?, fs: FS) = FileBasedConfig(parent, File(empty, "jgit"), fs)
        })
    }

    @After
    fun restoreSystemReader() = SystemReader.setInstance(null)

    private fun repo(): Pair<File, JGitService> {
        val dir = tmp.newFolder("proj")
        val git = JGitService(dir)
        runBlocking { git.init() }
        return dir to git
    }

    private fun File.write(path: String, text: String) = File(this, path).apply { parentFile!!.mkdirs() }.writeText(text)

    private fun lastCommit(dir: File) = Git.open(dir).use { it.log().setMaxCount(1).call().single() }

    @Test
    fun aFolderWithoutRepositoryIsNotARepo() = runBlocking {
        assertEquals(GitStatus.NOT_A_REPO, JGitService(tmp.newFolder()).status())
    }

    @Test
    fun initThenStatusIsClean() = runBlocking {
        val (dir, git) = repo()
        val status = git.status()
        assertTrue(status.isRepo)
        assertEquals(dir.path, status.root)
        assertTrue(status.isClean)
    }

    @Test
    fun statusReportsEveryKind_includingDeleted() = runBlocking {
        val (dir, git) = repo()
        dir.write("kept.txt", "1")
        dir.write("gone.txt", "1")
        dir.write("staged.txt", "1")
        git.addAll()
        git.commit("first", author)

        dir.write("kept.txt", "2")
        File(dir, "gone.txt").delete()
        dir.write("staged.txt", "2")
        dir.write("sub/new file.txt", "1")
        dir.write("added.txt", "1")
        git.add(listOf("staged.txt", "added.txt"))

        val status = git.status()
        assertEquals(
            listOf(FileChange("added.txt", ChangeKind.ADDED), FileChange("staged.txt", ChangeKind.MODIFIED)),
            status.staged
        )
        assertEquals(
            listOf(
                FileChange("gone.txt", ChangeKind.DELETED),
                FileChange("kept.txt", ChangeKind.MODIFIED),
                FileChange("sub/new file.txt", ChangeKind.UNTRACKED),
            ),
            status.unstaged
        )
        assertFalse(status.isClean)
    }

    @Test
    fun addStagesDeletions() = runBlocking {
        val (dir, git) = repo()
        dir.write("a.txt", "1")
        git.addAll()
        git.commit("first", author)
        File(dir, "a.txt").delete()

        git.add(listOf("a.txt"))
        assertEquals(listOf(FileChange("a.txt", ChangeKind.DELETED)), git.status().staged)
    }

    @Test
    fun addAllStagesEverything_andCommitUsesTheFallbackAuthor() = runBlocking {
        val (dir, git) = repo()
        dir.write("a.txt", "1")
        dir.write("b/c.txt", "1")
        git.addAll()
        assertEquals(2, git.status().staged.size)

        git.commit("first", author)
        assertTrue(git.status().isClean)
        val commit = lastCommit(dir)
        assertEquals("first", commit.fullMessage)
        assertEquals("Fallback", commit.authorIdent.name)
        assertEquals("fallback@example.com", commit.committerIdent.emailAddress)
    }

    @Test
    fun commitPrefersTheRepositorysOwnIdentity() = runBlocking {
        val (dir, git) = repo()
        Git.open(dir).use {
            it.repository.config.apply { setString("user", null, "name", "Repo Owner") }.save()
        }
        dir.write("a.txt", "1")
        git.addAll()
        git.commit("first", author)
        val ident = lastCommit(dir).authorIdent
        assertEquals("Repo Owner", ident.name)
        assertEquals("fallback@example.com", ident.emailAddress)
    }

    @Test
    fun unstageKeepsTheWorkingTree() = runBlocking {
        val (dir, git) = repo()
        dir.write("a.txt", "1")
        git.addAll()
        git.commit("first", author)
        dir.write("a.txt", "2")
        git.add(listOf("a.txt"))

        git.unstage(listOf("a.txt"))
        val status = git.status()
        assertEquals(emptyList<FileChange>(), status.staged)
        assertEquals(listOf(FileChange("a.txt", ChangeKind.MODIFIED)), status.unstaged)
        assertEquals("2", File(dir, "a.txt").readText())
    }

    @Test
    fun unstageBeforeTheFirstCommit() = runBlocking {
        val (dir, git) = repo()
        dir.write("a.txt", "1")
        git.addAll()

        git.unstage(listOf("a.txt"))
        assertEquals(listOf(FileChange("a.txt", ChangeKind.UNTRACKED)), git.status().unstaged)
        assertTrue(File(dir, "a.txt").exists())
    }

    @Test
    fun restoreBringsBackTheStagedVersion_ofModifiedAndDeletedFiles() = runBlocking {
        val (dir, git) = repo()
        dir.write("a.txt", "1")
        dir.write("b.txt", "1")
        git.addAll()
        git.commit("first", author)
        dir.write("a.txt", "staged")
        git.add(listOf("a.txt"))
        dir.write("a.txt", "unstaged")
        File(dir, "b.txt").delete()

        git.restore(listOf("a.txt", "b.txt"))
        assertEquals("staged", File(dir, "a.txt").readText())
        assertEquals("1", File(dir, "b.txt").readText())
        assertEquals(emptyList<FileChange>(), git.status().unstaged)
    }

    @Test
    fun deleteUntracked_refusesTrackedFiles() = runBlocking {
        val (dir, git) = repo()
        dir.write("tracked.txt", "1")
        git.addAll()
        git.commit("first", author)
        dir.write("sub/new.txt", "1")

        git.deleteUntracked(listOf("sub/new.txt"))
        assertFalse(File(dir, "sub/new.txt").exists())
        assertTrue(runCatching { git.deleteUntracked(listOf("tracked.txt")) }.exceptionOrNull() is GitException)
        assertTrue(File(dir, "tracked.txt").exists())
    }

    @Test
    fun statusNamesTheBranch_evenBeforeTheFirstCommit() = runBlocking {
        val (dir, git) = repo()
        assertEquals("master", git.status().branch)
        dir.write("a.txt", "1")
        git.addAll()
        git.commit("first", author)
        val id = Git.open(dir).use { g -> g.checkout().setName(g.repository.resolve("HEAD").name).call(); g.repository.resolve("HEAD").name }
        assertEquals(id.take(7), git.status().branch)
    }

    @Test
    fun readBlobFromEachSide() = runBlocking {
        val (dir, git) = repo()
        fun read(path: String, side: DiffSide, limit: Int = 100) = runBlocking { git.readBlob(path, side, limit)?.toString(Charsets.UTF_8) }
        dir.write("a.txt", "head")
        assertEquals("no HEAD yet", null, read("a.txt", DiffSide.HEAD))
        git.addAll()
        git.commit("first", author)
        dir.write("a.txt", "index")
        git.add(listOf("a.txt"))
        dir.write("a.txt", "worktree")
        dir.write("new.txt", "untracked")
        dir.write("sub/b.txt", "in a folder")
        git.add(listOf("sub/b.txt"))

        assertEquals("head", read("a.txt", DiffSide.HEAD))
        assertEquals("index", read("a.txt", DiffSide.INDEX))
        assertEquals("worktree", read("a.txt", DiffSide.WORKTREE))
        assertEquals("work", read("a.txt", DiffSide.WORKTREE, limit = 4))
        assertEquals("in a folder", read("sub/b.txt", DiffSide.INDEX))
        assertEquals(null, read("new.txt", DiffSide.INDEX))
        assertEquals("untracked", read("new.txt", DiffSide.WORKTREE))

        File(dir, "a.txt").delete()
        assertEquals(null, read("a.txt", DiffSide.WORKTREE))
        assertEquals("index", read("a.txt", DiffSide.INDEX))
    }

    @Test
    fun aProjectInsideARepositoryUsesIt_butNotPastTheCeiling() = runBlocking {
        val (dir, _) = repo()
        val sub = File(dir, "sub").apply { mkdirs() }
        assertEquals(dir.path, JGitService(sub).status().root)
        assertFalse(JGitService(sub, ceiling = dir).status().isRepo)
    }

    @Test
    fun actionsOutsideARepositoryFailWithAMessage() = runBlocking {
        val git = JGitService(tmp.newFolder())
        val error = runCatching { git.addAll() }.exceptionOrNull()
        assertTrue(error is GitException)
        assertEquals(JGitService.NOT_A_REPO, error!!.message)
    }

    @Test
    fun picksTheBackendByPath() {
        assertEquals(GitService.Backend.TERMUX, GitService.backendFor("/data/data/com.termux/files/home/p"))
        assertEquals(GitService.Backend.JGIT, GitService.backendFor("/storage/emulated/0/Documents/p"))
        assertEquals(GitService.Backend.JGIT, GitService.backendFor("/data/data/com.example.codeeditor/files/Projects/p"))
        assertEquals(GitService.Backend.JGIT, GitService.backendFor("/data/data/com.termuxlike/p"))
    }
}
