package com.example.codeeditor.git

/** The changes in the output of `git status --porcelain=v1 -z`; [branch] needs `--branch`. */
data class PorcelainChanges(val staged: List<FileChange>, val unstaged: List<FileChange>, val branch: String? = null)

private val conflictCodes = setOf("DD", "AU", "UD", "UA", "DU", "AA", "UU")

/**
    Each entry is `XY PATH\0`; renames and copies add the original path as a second field: `XY NEW\0OLD\0`.
    X is the index (staged), Y the working tree. With `-z`, paths are never quoted.
    With `--branch`, the first entry is a `## ` header naming the branch.
 */
fun parsePorcelainZ(output: String): PorcelainChanges {
    val staged = mutableListOf<FileChange>()
    val unstaged = mutableListOf<FileChange>()
    var branch: String? = null
    val fields = output.split('\u0000').iterator()
    while (fields.hasNext()) {
        val entry = fields.next()
        if (entry.startsWith(BRANCH_HEADER)) {
            branch = branchOf(entry.removePrefix(BRANCH_HEADER))
            continue
        }
        if (entry.length < 4) continue
        val code = entry.substring(0, 2)
        val path = entry.substring(3)
        val x = code[0]
        val y = code[1]
        when {
            code == "??" -> unstaged += FileChange(path, ChangeKind.UNTRACKED)
            code == "!!" -> Unit
            code in conflictCodes -> unstaged += FileChange(path, ChangeKind.CONFLICT)
            else -> {
                val oldPath = if ((x == 'R' || x == 'C') && fields.hasNext()) fields.next() else null
                indexKind(x)?.let { staged += FileChange(path, it, if (x == 'R') oldPath else null) }
                workTreeKind(y)?.let { unstaged += FileChange(path, it) }
            }
        }
    }
    return PorcelainChanges(staged, unstaged, branch)
}

private const val BRANCH_HEADER = "## "

/** `main...origin/main [ahead 1]`, `No commits yet on main` (`Initial commit on` before git 2.24), `HEAD (no branch)`. */
private fun branchOf(header: String): String = when {
    header.startsWith("No commits yet on ") -> header.removePrefix("No commits yet on ")
    header.startsWith("Initial commit on ") -> header.removePrefix("Initial commit on ")
    header == "HEAD (no branch)" -> "HEAD (detached)"
    else -> header.substringBefore("...").substringBefore(" [")
}

private fun indexKind(x: Char): ChangeKind? = when (x) {
    'M', 'T' -> ChangeKind.MODIFIED
    'A', 'C' -> ChangeKind.ADDED
    'D' -> ChangeKind.DELETED
    'R' -> ChangeKind.RENAMED
    else -> null
}

private fun workTreeKind(y: Char): ChangeKind? = when (y) {
    'M', 'T' -> ChangeKind.MODIFIED
    'D' -> ChangeKind.DELETED
    'A' -> ChangeKind.ADDED // `git add -N`
    else -> null
}
