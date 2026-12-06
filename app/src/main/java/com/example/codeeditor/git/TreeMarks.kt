package com.example.codeeditor.git

/** The colours of changed entries in the project tree, weakest first: a folder takes its strongest. */
enum class MarkColor { ADDED, MODIFIED, CONFLICT }

/** How the project tree shows a changed file or a folder with changes inside. */
data class TreeMark(val color: MarkColor, val letter: String, val description: String)

/**
    The marks of the project tree's entries, keyed by their path relative to [projectPath], with `/` between
    names; unchanged entries have none. Changes outside the project, which may be below the repository root,
    are left out.
 */
fun treeMarks(status: GitStatus, projectPath: String): Map<String, TreeMark> {
    val root = status.root ?: return emptyMap()
    val offset = when {
        projectPath == root -> ""
        projectPath.startsWith("$root/") -> projectPath.removePrefix("$root/") + "/"
        else -> return emptyMap()
    }
    val marks = mutableMapOf<String, TreeMark>()
    fun mark(path: String, mark: TreeMark) {
        val old = marks[path]
        if (old == null || mark.color > old.color) marks[path] = mark
    }
    for (change in status.staged + status.unstaged) {
        if (!change.path.startsWith(offset)) continue
        val path = change.path.removePrefix(offset)
        val file = TreeMark(change.kind.markColor, change.kind.letter, change.kind.description)
        mark(path, file)
        var folder = path.substringBeforeLast('/', "")
        while (folder.isNotEmpty()) {
            mark(folder, TreeMark(file.color, FOLDER_LETTER, "contains changes"))
            folder = folder.substringBeforeLast('/', "")
        }
    }
    return marks
}

private const val FOLDER_LETTER = "•"

val ChangeKind.markColor: MarkColor
    get() = when (this) {
        ChangeKind.ADDED, ChangeKind.UNTRACKED -> MarkColor.ADDED
        ChangeKind.MODIFIED, ChangeKind.DELETED, ChangeKind.RENAMED -> MarkColor.MODIFIED
        ChangeKind.CONFLICT -> MarkColor.CONFLICT
    }
