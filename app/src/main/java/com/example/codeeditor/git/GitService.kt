package com.example.codeeditor.git

import com.example.codeeditor.termux.TermuxSession
import java.io.File

/**
    Offline git for one project folder. Paths in and out are relative to the repository root, which may be
    above the project folder. Implementations pick their own threads, so callers may call from the main dispatcher.
    Every failure is a [GitException] whose message can be shown to the user.
 */
interface GitService {
    suspend fun init()
    suspend fun status(): GitStatus
    suspend fun add(paths: List<String>)
    suspend fun addAll()

    /** Takes [paths] out of the next commit, keeping the working tree as it is. */
    suspend fun unstage(paths: List<String>)

    /** Discards the unstaged changes to [paths]: the working tree gets the staged version back. */
    suspend fun restore(paths: List<String>)

    /** Deletes untracked files; refuses tracked ones. */
    suspend fun deleteUntracked(paths: List<String>)

    /**
        The file's content on [side], or null if it isn't there (e.g. a new file in HEAD). At most [limit] bytes
        are read. Through Termux, the content passes as UTF-8 text, so binary files come back altered.
     */
    suspend fun readBlob(path: String, side: DiffSide, limit: Int): ByteArray?

    /** Commits with the repository's own identity if git has one configured, otherwise with [fallbackAuthor]. */
    suspend fun commit(message: String, fallbackAuthor: GitAuthor)

    /** Returns the commit history log for graph visualization. */
    suspend fun log(limit: Int = 100): List<GitLogCommit>

    companion object {
        /**
            The backend that can reach [path]: the git CLI in Termux for Termux's own files, which the app can't
            open directly, and JGit for everything else. JGit doesn't look for a repository in [ceiling] or above it.
         */
        fun forProject(path: String, session: TermuxSession, ceiling: File?): GitService = when (backendFor(path)) {
            Backend.TERMUX -> TermuxGitService(path, session)
            Backend.JGIT -> JGitService(File(path), ceiling)
        }

        fun backendFor(path: String): Backend =
            if (path == TERMUX_DATA || path.startsWith("$TERMUX_DATA/")) Backend.TERMUX else Backend.JGIT

        private const val TERMUX_DATA = "/data/data/com.termux"
    }

    enum class Backend { JGIT, TERMUX }
}

data class GitGraphSegment(
    val fromCol: Int,
    val toCol: Int,
    val colorHex: String,
    val colorInt: Int = 0xFF4FC3F7.toInt(),
    val isTopHalf: Boolean
)

data class GitLogCommit(
    val hash: String,
    val fullHash: String,
    val message: String,
    val author: String,
    val date: String,
    val parentHashes: List<String>,
    val refs: List<String>,
    val columnIndex: Int,
    val branchColorHex: String,
    val branchColorInt: Int = 0xFF4FC3F7.toInt(),
    val graphSegments: List<GitGraphSegment>
)

data class GitStatus(
    val isRepo: Boolean,
    /** The repository's working tree; null when [isRepo] is false. */
    val root: String?,
    val staged: List<FileChange>,
    /** Changes not staged yet, untracked files and conflicts. */
    val unstaged: List<FileChange>,
    /** The checked-out branch, or a short commit ID when no branch is; null when [isRepo] is false. */
    val branch: String? = null,
) {
    val isClean: Boolean get() = staged.isEmpty() && unstaged.isEmpty()

    companion object {
        val NOT_A_REPO = GitStatus(isRepo = false, root = null, staged = emptyList(), unstaged = emptyList())
    }
}

/** [oldPath] is set for renames. */
data class FileChange(val path: String, val kind: ChangeKind, val oldPath: String? = null)

/** Where a version of a file comes from: the last commit, the index (staged) or the working tree. */
enum class DiffSide { HEAD, INDEX, WORKTREE }

enum class ChangeKind { ADDED, MODIFIED, DELETED, RENAMED, UNTRACKED, CONFLICT }

data class GitAuthor(val name: String, val email: String)

class GitException(message: String, cause: Throwable? = null) : Exception(message, cause)
