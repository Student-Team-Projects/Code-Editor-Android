package com.example.codeeditor.git

/** A version of a file: [path] (relative to the repository root) on [side]. */
data class DiffSource(val side: DiffSide, val path: String)

/** The two versions a diff compares; null for an empty side, e.g. the original of a new file. */
data class DiffPlan(val original: DiffSource?, val modified: DiffSource?)

/**
    Staged rows compare HEAD with the index, unstaged ones the index with the working tree, so each diff shows
    exactly the changes of its list.
 */
fun diffPlan(row: GitRow.File): DiffPlan {
    val path = row.change.path
    return when (row.section) {
        GitSection.STAGED -> when (row.change.kind) {
            ChangeKind.ADDED -> DiffPlan(null, DiffSource(DiffSide.INDEX, path))
            ChangeKind.DELETED -> DiffPlan(DiffSource(DiffSide.HEAD, path), null)
            ChangeKind.RENAMED -> DiffPlan(DiffSource(DiffSide.HEAD, row.change.oldPath ?: path), DiffSource(DiffSide.INDEX, path))
            else -> DiffPlan(DiffSource(DiffSide.HEAD, path), DiffSource(DiffSide.INDEX, path))
        }
        GitSection.CHANGES -> when (row.change.kind) {
            ChangeKind.UNTRACKED -> DiffPlan(null, DiffSource(DiffSide.WORKTREE, path))
            ChangeKind.DELETED -> DiffPlan(DiffSource(DiffSide.INDEX, path), null)
            // A conflicted file has no single staged version: compare with the last commit.
            ChangeKind.CONFLICT -> DiffPlan(DiffSource(DiffSide.HEAD, path), DiffSource(DiffSide.WORKTREE, path))
            else -> DiffPlan(DiffSource(DiffSide.INDEX, path), DiffSource(DiffSide.WORKTREE, path))
        }
    }
}

/** One side of a diff, ready to show or not. */
sealed class DiffText {
    data class Text(val text: String) : DiffText()
    object Binary : DiffText()
    object TooLarge : DiffText()

    companion object {
        /** Bigger files make the editor slow, and passing them to it costs memory. */
        const val MAX_BYTES = 1 shl 20

        /** Read this much to tell that a file is too large. */
        const val READ_LIMIT = MAX_BYTES + 1

        /** As git does, a NUL byte early in the file means binary. */
        private const val BINARY_PROBE = 8000

        /** [bytes] read with [READ_LIMIT]; null for an empty side. */
        fun of(bytes: ByteArray?): DiffText = when {
            bytes == null -> Text("")
            bytes.size > MAX_BYTES -> TooLarge
            (0 until minOf(bytes.size, BINARY_PROBE)).any { bytes[it] == 0.toByte() } -> Binary
            else -> Text(String(bytes, Charsets.UTF_8))
        }
    }
}

/** What the diff tab shows for [row]: the two texts, or [message] when they can't be shown. */
data class GitDiff(
    val row: GitRow.File,
    val original: String,
    val modified: String,
    val message: String?,
    /** The file relative to the open project, to open it in the editor; null if it's outside the project. */
    val projectPath: String?,
) {
    val title: String get() = "${row.name} (${if (row.section == GitSection.STAGED) "staged" else "changes"})"

    /** For the editor's syntax colours. */
    val extension: String get() = row.name.substringAfterLast('.', "").lowercase()

    companion object {
        fun of(row: GitRow.File, original: DiffText, modified: DiffText, projectPath: String?): GitDiff {
            val sides = listOf(original, modified)
            val message = when {
                DiffText.Binary in sides -> "Binary file"
                DiffText.TooLarge in sides -> "File too large to diff"
                else -> null
            }
            fun text(side: DiffText) = (side as? DiffText.Text)?.text ?: ""
            return GitDiff(row, text(original), text(modified), message, projectPath)
        }
    }
}
