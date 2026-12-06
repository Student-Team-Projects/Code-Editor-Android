package com.example.codeeditor.git

/** The changes in the output of `git status --porcelain=v1 -z`. */
data class PorcelainChanges(val staged: List<FileChange>, val unstaged: List<FileChange>)

private val conflictCodes = setOf("DD", "AU", "UD", "UA", "DU", "AA", "UU")

/**
    Each entry is `XY PATH\0`; renames and copies add the original path as a second field: `XY NEW\0OLD\0`.
    X is the index (staged), Y the working tree. With `-z`, paths are never quoted.
 */
fun parsePorcelainZ(output: String): PorcelainChanges {
    val staged = mutableListOf<FileChange>()
    val unstaged = mutableListOf<FileChange>()
    val fields = output.split('\u0000').iterator()
    while (fields.hasNext()) {
        val entry = fields.next()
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
    return PorcelainChanges(staged, unstaged)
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
