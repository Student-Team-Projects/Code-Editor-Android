package com.example.codeeditor.git

import org.junit.Assert.assertEquals
import org.junit.Test

class GitDiffTest {
    private fun plan(section: GitSection, kind: ChangeKind, oldPath: String? = null) =
        diffPlan(GitRow.File(section, FileChange("f", kind, oldPath)))

    private fun head(path: String = "f") = DiffSource(DiffSide.HEAD, path)
    private fun index(path: String = "f") = DiffSource(DiffSide.INDEX, path)
    private fun worktree(path: String = "f") = DiffSource(DiffSide.WORKTREE, path)

    @Test
    fun stagedRowsCompareHeadWithTheIndex() {
        assertEquals(DiffPlan(head(), index()), plan(GitSection.STAGED, ChangeKind.MODIFIED))
        assertEquals(DiffPlan(null, index()), plan(GitSection.STAGED, ChangeKind.ADDED))
        assertEquals(DiffPlan(head(), null), plan(GitSection.STAGED, ChangeKind.DELETED))
        assertEquals(DiffPlan(head("old"), index()), plan(GitSection.STAGED, ChangeKind.RENAMED, oldPath = "old"))
    }

    @Test
    fun changesCompareTheIndexWithTheWorkingTree() {
        assertEquals(DiffPlan(index(), worktree()), plan(GitSection.CHANGES, ChangeKind.MODIFIED))
        assertEquals(DiffPlan(index(), worktree()), plan(GitSection.CHANGES, ChangeKind.ADDED))
        assertEquals(DiffPlan(null, worktree()), plan(GitSection.CHANGES, ChangeKind.UNTRACKED))
        assertEquals(DiffPlan(index(), null), plan(GitSection.CHANGES, ChangeKind.DELETED))
        assertEquals(DiffPlan(head(), worktree()), plan(GitSection.CHANGES, ChangeKind.CONFLICT))
    }

    @Test
    fun textBinaryOrTooLarge() {
        assertEquals(DiffText.Text(""), DiffText.of(null))
        assertEquals(DiffText.Text("żółw\n"), DiffText.of("żółw\n".toByteArray()))
        assertEquals(DiffText.Binary, DiffText.of(byteArrayOf(0x50, 0x4b, 0, 3)))
        assertEquals(DiffText.Text("x".repeat(DiffText.MAX_BYTES)), DiffText.of(ByteArray(DiffText.MAX_BYTES) { 'x'.code.toByte() }))
        assertEquals(DiffText.TooLarge, DiffText.of(ByteArray(DiffText.READ_LIMIT) { 'x'.code.toByte() }))
    }

    @Test
    fun theDiffTab() {
        val row = GitRow.File(GitSection.STAGED, FileChange("src/main.cpp", ChangeKind.MODIFIED))
        val diff = GitDiff.of(row, DiffText.Text("a"), DiffText.Text("b"), "src/main.cpp")
        assertEquals("main.cpp (staged)", diff.title)
        assertEquals("cpp", diff.extension)
        assertEquals(null, diff.message)
        assertEquals("main.cpp (changes)", diff.copy(row = row.copy(section = GitSection.CHANGES)).title)
        assertEquals("Binary file", GitDiff.of(row, DiffText.Text("a"), DiffText.Binary, null).message)
        assertEquals("File too large to diff", GitDiff.of(row, DiffText.TooLarge, DiffText.Text(""), null).message)
    }

    @Test
    fun pathsRelativeToTheProject() {
        assertEquals("a.c", projectRelative("a.c", "/r", "/r"))
        assertEquals("src/a.c", projectRelative("app/src/a.c", "/r", "/r/app"))
        assertEquals(null, projectRelative("lib/a.c", "/r", "/r/app"))
        assertEquals(null, projectRelative("a.c", "/r", "/other"))
    }
}
