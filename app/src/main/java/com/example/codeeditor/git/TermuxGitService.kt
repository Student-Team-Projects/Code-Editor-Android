package com.example.codeeditor.git

import com.example.codeeditor.termux.ExecRequest
import com.example.codeeditor.termux.ExecResult
import com.example.codeeditor.termux.OutputStream
import com.example.codeeditor.termux.TermuxException
import com.example.codeeditor.termux.TermuxSession
import com.example.codeeditor.termux.q

/**
    Git through the `git` CLI in Termux, for projects in Termux's own files: the app reaches those only through
    Termux's document provider, which JGit can't use.
 */
class TermuxGitService(private val projectPath: String, private val session: TermuxSession) : GitService {

    override suspend fun init() {
        run("git init")
    }

    override suspend fun status(): GitStatus {
        // -uall lists the files in untracked folders, rather than the folders, like JGit does.
        val result = exec("git rev-parse --show-toplevel && git status --porcelain=v1 -z --branch -uall")
        if (result.exitCode == NOT_A_REPO_EXIT && result.stderr.contains("not a git repository")) return GitStatus.NOT_A_REPO
        result.requireSuccess()
        val root = result.stdout.substringBefore('\n')
        val changes = parsePorcelainZ(result.stdout.substringAfter('\n'))
        return GitStatus(true, root, changes.staged, changes.unstaged, changes.branch)
    }

    override suspend fun add(paths: List<String>) {
        if (paths.isEmpty()) return
        // Paths are relative to the repository root, and taken literally (no globs). -A stages deletions too.
        run(inRoot("git --literal-pathspecs add -A -- ${quote(paths)}"))
    }

    override suspend fun addAll() {
        run("git add -A")
    }

    override suspend fun unstage(paths: List<String>) {
        if (paths.isEmpty()) return
        val quoted = quote(paths)
        // `restore --staged` needs HEAD; before the first commit, everything staged is new, so it leaves the index.
        run(inRoot(
            "if git rev-parse -q --verify HEAD >/dev/null; then git --literal-pathspecs restore --staged -- $quoted; " +
                "else git --literal-pathspecs rm -q --cached -- $quoted; fi"
        ))
    }

    override suspend fun restore(paths: List<String>) {
        if (paths.isEmpty()) return
        run(inRoot("git --literal-pathspecs restore -- ${quote(paths)}"))
    }

    override suspend fun deleteUntracked(paths: List<String>) {
        if (paths.isEmpty()) return
        // clean leaves tracked files alone.
        run(inRoot("git --literal-pathspecs clean -f -q -- ${quote(paths)}"))
    }

    override suspend fun readBlob(path: String, side: DiffSide, limit: Int): ByteArray? {
        val result = exec(inRoot(readCommand(path, side, limit)))
        if (result.exitCode == ABSENT_EXIT) return null
        return result.requireSuccess().stdout.toByteArray()
    }

    override suspend fun commit(message: String, fallbackAuthor: GitAuthor) {
        val identity = run("""printf '%s\n%s\n' "$(git config --get user.name)" "$(git config --get user.email)"""").lines()
        run(commitCommand(message, fallbackAuthor, hasName = identity[0].isNotEmpty(), hasEmail = identity[1].isNotEmpty()))
    }

    override suspend fun log(limit: Int): List<GitLogCommit> {
        val result = exec(inRoot("git log --all --max-count=$limit --pretty=format:'%h|%H|%s|%an|%cr|%p|%d'"))
        if (result.exitCode != 0) return emptyList()
        val colors = listOf("#4FC3F7", "#81C784", "#FFB74D", "#BA68C8", "#FF8A65")
        val lines = result.stdout.lines().filter { it.isNotBlank() }
        return lines.mapIndexed { index, line ->
            val parts = line.split('|')
            val hash = parts.getOrNull(0) ?: ""
            val fullHash = parts.getOrNull(1) ?: ""
            val message = parts.getOrNull(2) ?: ""
            val author = parts.getOrNull(3) ?: ""
            val date = parts.getOrNull(4) ?: ""
            val parents = parts.getOrNull(5)?.split(' ')?.filter { it.isNotBlank() } ?: emptyList()
            val refsStr = parts.getOrNull(6)?.trim()?.removePrefix("(")?.removeSuffix(")") ?: ""
            val refs = refsStr.split(',').map { it.trim() }.filter { it.isNotBlank() }

            GitLogCommit(
                hash = hash,
                fullHash = fullHash,
                message = message,
                author = author,
                date = date,
                parentHashes = parents,
                refs = refs,
                columnIndex = 0,
                branchColorHex = colors[index % colors.size],
                graphSegments = listOf(
                    GitGraphSegment(0, 0, colors[index % colors.size], 0xFF4FC3F7.toInt(), true),
                    GitGraphSegment(0, 0, colors[index % colors.size], 0xFF4FC3F7.toInt(), false)
                )
            )
        }
    }

    private suspend fun run(command: String): String = exec(command).requireSuccess().stdout

    private suspend fun exec(command: String): Output {
        val connection = session.ensureConnected() ?: throw GitException(NOT_CONNECTED)
        val stdout = StringBuilder()
        val stderr = StringBuilder()
        val result = try {
            connection.exec(ExecRequest(command, projectPath, TIMEOUT_SEC)) { stream, text ->
                synchronized(stdout) { (if (stream == OutputStream.STDOUT) stdout else stderr).append(text) }
            }
        } catch (e: TermuxException) {
            throw GitException("Termux: ${e.message}", e)
        }
        return synchronized(stdout) { Output(result, stdout.toString(), stderr.toString()) }
    }

    private class Output(result: ExecResult, val stdout: String, val stderr: String) {
        val exitCode = result.exitCode
        private val timedOut = result.timedOut

        fun requireSuccess(): Output {
            when {
                exitCode == 0 -> return this
                exitCode == COMMAND_NOT_FOUND_EXIT -> throw GitException(INSTALL_GIT)
                timedOut -> throw GitException("Git timed out in Termux")
                else -> throw GitException(stderr.trim().ifEmpty { "Git failed in Termux (exit $exitCode)" })
            }
        }
    }

    companion object {
        const val NOT_CONNECTED = "Connect to Termux to use git in this project."
        const val INSTALL_GIT = "Git isn't installed in Termux. Run `pkg install git` there."
        private const val NOT_A_REPO_EXIT = 128
        private const val COMMAND_NOT_FOUND_EXIT = 127
        private const val TIMEOUT_SEC = 120L
        private const val ABSENT_EXIT = 3

        /** Prints at most [limit] bytes of the file on [side], or exits with [ABSENT_EXIT] if it isn't there. */
        fun readCommand(path: String, side: DiffSide, limit: Int): String {
            val (exists, read) = when (side) {
                DiffSide.HEAD -> "git cat-file -e ${q("HEAD:$path")}" to "git cat-file blob ${q("HEAD:$path")}"
                DiffSide.INDEX -> "git cat-file -e ${q(":$path")}" to "git cat-file blob ${q(":$path")}"
                DiffSide.WORKTREE -> "test -f ${q(path)}" to "cat -- ${q(path)}"
            }
            return "if $exists 2>/dev/null; then $read | head -c $limit; else exit $ABSENT_EXIT; fi"
        }

        /** `git commit` has no stdin here, so the message is an argument. Only a missing identity is filled in. */
        fun commitCommand(message: String, author: GitAuthor, hasName: Boolean, hasEmail: Boolean): String {
            val identity = buildString {
                if (!hasName) append("-c user.name=${q(author.name)} ")
                if (!hasEmail) append("-c user.email=${q(author.email)} ")
            }
            return "git ${identity}commit -m ${q(message)}"
        }

        private fun quote(paths: List<String>) = paths.joinToString(" ") { q(it) }

        private fun inRoot(command: String) = "cd \"\$(git rev-parse --show-toplevel)\" && $command"
    }
}
