package com.example.codeeditor.git

import com.example.codeeditor.termux.ExecRequest
import com.example.codeeditor.termux.ExecResult
import com.example.codeeditor.termux.FakeTermuxConnection
import com.example.codeeditor.termux.OutputSink
import com.example.codeeditor.termux.OutputStream
import com.example.codeeditor.termux.testSession
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

class TermuxGitServiceTest {
    private val project = "/data/data/com.termux/files/home/proj"

    private fun TestScope.service(script: suspend (ExecRequest, OutputSink) -> ExecResult): Pair<TermuxGitService, FakeTermuxConnection> {
        val session = testSession()
        val conn = FakeTermuxConnection(script = script)
        session.connect(conn)
        advanceUntilIdle()
        return TermuxGitService(project, session) to conn
    }

    private fun ok() = ExecResult(0, null, false)

    @Test
    fun statusParsesRootAndChanges_inTheProject() = runTest {
        val (git, conn) = service { _, out ->
            out.onOutput(OutputStream.STDOUT, "/data/data/com.termux/files/home\n M proj/a.c\u0000?? proj/b.c\u0000")
            ok()
        }
        val status = git.status()
        assertEquals("/data/data/com.termux/files/home", status.root)
        assertEquals(listOf(FileChange("proj/a.c", ChangeKind.MODIFIED), FileChange("proj/b.c", ChangeKind.UNTRACKED)), status.unstaged)
        assertEquals(project, conn.requests.single().cwd)
    }

    @Test
    fun statusOutsideARepository() = runTest {
        val (git, _) = service { _, out ->
            out.onOutput(OutputStream.STDERR, "fatal: not a git repository (or any of the parent directories): .git\n")
            ExecResult(128, null, false)
        }
        assertEquals(GitStatus.NOT_A_REPO, git.status())
    }

    @Test
    fun missingGitTellsHowToInstallIt() = runTest {
        val (git, _) = service { _, _ -> ExecResult(127, null, false) }
        val error = runCatching { git.addAll() }.exceptionOrNull()
        assertEquals(TermuxGitService.INSTALL_GIT, error?.message)
    }

    @Test
    fun notConnected() = runTest {
        val git = TermuxGitService(project, testSession())
        assertEquals(TermuxGitService.NOT_CONNECTED, runCatching { git.status() }.exceptionOrNull()?.message)
    }

    @Test
    fun gitErrorsAreShown() = runTest {
        val (git, _) = service { _, out ->
            out.onOutput(OutputStream.STDERR, "fatal: pathspec 'x' did not match any files\n")
            ExecResult(128, null, false)
        }
        assertEquals("fatal: pathspec 'x' did not match any files", runCatching { git.add(listOf("x")) }.exceptionOrNull()?.message)
    }

    @Test
    fun addQuotesPathsRelativeToTheRoot() = runTest {
        val (git, conn) = service { _, _ -> ok() }
        git.add(listOf("a b.c", "it's.c"))
        val command = conn.requests.single().command
        assertTrue(command, command.startsWith("cd \"\$(git rev-parse --show-toplevel)\" && "))
        assertTrue(command, command.endsWith("add -A -- 'a b.c' 'it'\\''s.c'"))
    }

    @Test
    fun statusReadsTheBranch_andListsFilesInUntrackedFolders() = runTest {
        val (git, conn) = service { _, out ->
            out.onOutput(OutputStream.STDOUT, "/r\n## main...origin/main [ahead 1]\u0000?? d/x\u0000")
            ok()
        }
        val status = git.status()
        assertEquals("main", status.branch)
        assertEquals(listOf(FileChange("d/x", ChangeKind.UNTRACKED)), status.unstaged)
        assertTrue(conn.requests.single().command.endsWith("--branch -uall"))
    }

    @Test
    fun unstageWorksWithAndWithoutHead() = runTest {
        val (git, conn) = service { _, _ -> ok() }
        git.unstage(listOf("a.c", "old.c"))
        val command = conn.requests.single().command
        assertTrue(command, command.startsWith("cd \"\$(git rev-parse --show-toplevel)\" && if git rev-parse -q --verify HEAD"))
        assertTrue(command, command.contains("then git --literal-pathspecs restore --staged -- 'a.c' 'old.c';"))
        assertTrue(command, command.contains("else git --literal-pathspecs rm -q --cached -- 'a.c' 'old.c'; fi"))
    }

    @Test
    fun restoreAndDeleteUntracked() = runTest {
        val (git, conn) = service { _, _ -> ok() }
        git.restore(listOf("a.c"))
        git.deleteUntracked(listOf("n.c"))
        val (restore, clean) = conn.requests.map { it.command }
        assertTrue(restore, restore.endsWith("&& git --literal-pathspecs restore -- 'a.c'"))
        assertTrue(clean, clean.endsWith("&& git --literal-pathspecs clean -f -q -- 'n.c'"))
    }

    @Test
    fun readBlob_absentSidesAreNull() = runTest {
        val (git, conn) = service { req, out ->
            if (req.command.contains("HEAD:")) return@service ExecResult(3, null, false)
            out.onOutput(OutputStream.STDOUT, "text")
            ok()
        }
        assertEquals(null, git.readBlob("a b.c", DiffSide.HEAD, 10))
        assertEquals("text", git.readBlob("a b.c", DiffSide.INDEX, 10)?.toString(Charsets.UTF_8))
        assertTrue(conn.requests.first().command.startsWith("cd \"\$(git rev-parse --show-toplevel)\" && "))
    }

    @Test
    fun readCommands() {
        assertEquals(
            "if git cat-file -e 'HEAD:a b.c' 2>/dev/null; then git cat-file blob 'HEAD:a b.c' | head -c 9; else exit 3; fi",
            TermuxGitService.readCommand("a b.c", DiffSide.HEAD, 9)
        )
        assertEquals(
            "if git cat-file -e ':x' 2>/dev/null; then git cat-file blob ':x' | head -c 9; else exit 3; fi",
            TermuxGitService.readCommand("x", DiffSide.INDEX, 9)
        )
        assertEquals(
            "if test -f 'x' 2>/dev/null; then cat -- 'x' | head -c 9; else exit 3; fi",
            TermuxGitService.readCommand("x", DiffSide.WORKTREE, 9)
        )
    }

    @Test
    fun commitFillsInOnlyAMissingIdentity() = runTest {
        val (git, conn) = service { req, out ->
            if (req.command.startsWith("printf")) out.onOutput(OutputStream.STDOUT, "Repo Owner\n\n")
            ok()
        }
        git.commit("fix: it's done", GitAuthor("Fallback", "f@example.com"))
        assertEquals("git -c user.email='f@example.com' commit -m 'fix: it'\\''s done'", conn.requests.last().command)
    }

    @Test
    fun commitCommandWithAFullIdentity() {
        assertEquals(
            "git commit -m 'msg'",
            TermuxGitService.commitCommand("msg", GitAuthor("n", "e"), hasName = true, hasEmail = true)
        )
        assertEquals(
            "git -c user.name='A B' -c user.email='e' commit -m 'msg'",
            TermuxGitService.commitCommand("msg", GitAuthor("A B", "e"), hasName = false, hasEmail = false)
        )
    }

    @Test
    fun logParsesEachLine_fromEveryBranch() = runTest {
        val (git, conn) = service { _, out ->
            out.onOutput(
                OutputStream.STDOUT,
                "b2c3d4e|b2c3d4e0000|merge it|Bob|2 hours ago|a1b2c3d f6e5d4c| (HEAD -> main, tag: v1)\n" +
                    "a1b2c3d|a1b2c3d0000|first|Ann|3 days ago||"
            )
            ok()
        }
        val log = git.log(50)
        assertTrue(conn.requests.single().command, conn.requests.single().command.contains("git log --all --max-count=50 "))
        assertEquals(listOf("b2c3d4e", "a1b2c3d"), log.map { it.hash })
        assertEquals(listOf("b2c3d4e0000", "a1b2c3d0000"), log.map { it.fullHash })
        assertEquals(listOf("merge it", "first"), log.map { it.message })
        assertEquals(listOf("Bob", "Ann"), log.map { it.author })
        assertEquals(listOf("2 hours ago", "3 days ago"), log.map { it.date })
        assertEquals(listOf(listOf("a1b2c3d", "f6e5d4c"), emptyList()), log.map { it.parentHashes })
        assertEquals(listOf(listOf("HEAD -> main", "tag: v1"), emptyList()), log.map { it.refs })
    }

    @Test
    fun logIsEmptyWhenGitFails_beforeTheFirstCommit() = runTest {
        val (git, _) = service { _, out ->
            out.onOutput(OutputStream.STDERR, "fatal: your current branch 'main' does not have any commits yet\n")
            ExecResult(128, null, false)
        }
        assertEquals(emptyList<GitLogCommit>(), git.log(100))
    }

    @Test
    fun logNeedsAConnection() = runTest {
        val git = TermuxGitService(project, testSession())
        assertEquals(TermuxGitService.NOT_CONNECTED, runCatching { git.log(100) }.exceptionOrNull()?.message)
    }

    @Ignore("A '|' in a subject cuts it: see docs/plans/problems/open/git-log-termux-pipe-in-subject.md")
    @Test
    fun logKeepsAPipeInTheSubject() = runTest {
        val (git, _) = service { _, out ->
            out.onOutput(OutputStream.STDOUT, "a1b2c3d|a1b2c3d0000|fix a | b|Ann|now||")
            ok()
        }
        val commit = git.log(100).single()
        assertEquals("fix a | b", commit.message)
        assertEquals("Ann", commit.author)
    }
}
