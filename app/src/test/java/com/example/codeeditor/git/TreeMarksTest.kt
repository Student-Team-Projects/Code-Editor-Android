package com.example.codeeditor.git

import org.junit.Assert.assertEquals
import org.junit.Test

class TreeMarksTest {
    private fun status(root: String, staged: List<FileChange> = emptyList(), unstaged: List<FileChange> = emptyList()) =
        GitStatus(true, root, staged, unstaged)

    @Test
    fun filesGetTheirLetter_foldersTheStrongestColourInside() {
        val marks = treeMarks(
            status(
                "/r",
                staged = listOf(FileChange("src/new.c", ChangeKind.ADDED)),
                unstaged = listOf(
                    FileChange("src/lib/a.c", ChangeKind.MODIFIED),
                    FileChange("src/lib/b.c", ChangeKind.CONFLICT),
                    FileChange("docs/n.md", ChangeKind.UNTRACKED),
                ),
            ),
            "/r",
        )
        assertEquals(TreeMark(MarkColor.ADDED, "A", "added"), marks["src/new.c"])
        assertEquals(TreeMark(MarkColor.MODIFIED, "M", "modified"), marks["src/lib/a.c"])
        assertEquals(TreeMark(MarkColor.CONFLICT, "!", "conflict"), marks["src/lib/b.c"])
        assertEquals(TreeMark(MarkColor.ADDED, "U", "untracked"), marks["docs/n.md"])
        assertEquals(MarkColor.CONFLICT, marks["src"]?.color)
        assertEquals(MarkColor.CONFLICT, marks["src/lib"]?.color)
        assertEquals(MarkColor.ADDED, marks["docs"]?.color)
        assertEquals(setOf("src/new.c", "src/lib/a.c", "src/lib/b.c", "docs/n.md", "src", "src/lib", "docs"), marks.keys)
    }

    @Test
    fun aFileChangedAfterStagingShowsTheStrongerMark() {
        val marks = treeMarks(
            status("/r", staged = listOf(FileChange("a", ChangeKind.ADDED)), unstaged = listOf(FileChange("a", ChangeKind.MODIFIED))),
            "/r",
        )
        assertEquals("M", marks["a"]?.letter)
    }

    @Test
    fun aDeletedFileStillMarksItsFolder() {
        assertEquals(MarkColor.MODIFIED, treeMarks(status("/r", unstaged = listOf(FileChange("d/x", ChangeKind.DELETED))), "/r")["d"]?.color)
    }

    @Test
    fun aProjectBelowTheRootSeesOnlyItsOwnChanges_relativeToItself() {
        val marks = treeMarks(
            status("/r", unstaged = listOf(FileChange("app/src/a.c", ChangeKind.MODIFIED), FileChange("other/b.c", ChangeKind.MODIFIED))),
            "/r/app",
        )
        assertEquals(setOf("src/a.c", "src"), marks.keys)
    }

    @Test
    fun noMarksOutsideTheRepository() {
        assertEquals(emptyMap<String, TreeMark>(), treeMarks(GitStatus.NOT_A_REPO, "/r"))
        assertEquals(emptyMap<String, TreeMark>(), treeMarks(status("/r", unstaged = listOf(FileChange("a", ChangeKind.MODIFIED))), "/rx"))
    }
}
