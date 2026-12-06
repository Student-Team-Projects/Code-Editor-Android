package com.example.codeeditor.git

/** What the Git panel shows for the open project. */
sealed class GitPanelState {
    /** Git can't be used: no project, one git can't reach, or status failed. [message] says why. */
    data class Unavailable(val message: String) : GitPanelState()

    /** The project isn't in a repository: the panel offers to create one. */
    object NotARepo : GitPanelState()

    /** [projectPath] is the open project, which may be below [GitStatus.root]. */
    data class Repo(val status: GitStatus, val projectPath: String) : GitPanelState()

    /** One line for the panel's header. */
    val summary: String
        get() = when (this) {
            is Unavailable -> message
            NotARepo -> "Not a Git repository"
            is Repo -> {
                val counts = "${status.staged.size} staged, ${status.unstaged.size} changed"
                status.branch?.let { "$it · $counts" } ?: counts
            }
        }

    /** The rows of the change lists: Staged Changes only when there are some, then Changes. */
    val rows: List<GitRow>
        get() {
            if (this !is Repo) return emptyList()
            val rows = mutableListOf<GitRow>()
            if (status.staged.isNotEmpty()) {
                rows += GitRow.Header(GitSection.STAGED, status.staged.size)
                status.staged.mapTo(rows) { GitRow.File(GitSection.STAGED, it) }
            }
            rows += GitRow.Header(GitSection.CHANGES, status.unstaged.size)
            status.unstaged.mapTo(rows) { GitRow.File(GitSection.CHANGES, it) }
            return rows
        }

    fun canCommit(message: String): Boolean = message.isNotBlank() && this is Repo && status.staged.isNotEmpty()
}

enum class GitSection { STAGED, CHANGES }

sealed class GitRow {
    data class Header(val section: GitSection, val count: Int) : GitRow()

    data class File(val section: GitSection, val change: FileChange) : GitRow() {
        val name: String get() = change.path.substringAfterLast('/')

        /** The folder relative to the repository root; empty for its top level. */
        val folder: String get() = change.path.substringBeforeLast('/', "")

        /** Restoring an untracked file means deleting it, and a conflict is resolved by staging the fixed file. */
        val canDiscard: Boolean get() = section == GitSection.CHANGES && change.kind != ChangeKind.CONFLICT

        /** The paths git should act on: a staged rename is undone on both of its paths. */
        val paths: List<String> get() = listOfNotNull(change.path, change.oldPath)
    }
}

/** The status letter shown next to a changed file. */
val ChangeKind.letter: String
    get() = when (this) {
        ChangeKind.ADDED -> "A"
        ChangeKind.MODIFIED -> "M"
        ChangeKind.DELETED -> "D"
        ChangeKind.RENAMED -> "R"
        ChangeKind.UNTRACKED -> "U"
        ChangeKind.CONFLICT -> "!"
    }

/** For screen readers, so status isn't told by colour and letter alone. */
val ChangeKind.description: String
    get() = when (this) {
        ChangeKind.ADDED -> "added"
        ChangeKind.MODIFIED -> "modified"
        ChangeKind.DELETED -> "deleted"
        ChangeKind.RENAMED -> "renamed"
        ChangeKind.UNTRACKED -> "untracked"
        ChangeKind.CONFLICT -> "conflict"
    }
