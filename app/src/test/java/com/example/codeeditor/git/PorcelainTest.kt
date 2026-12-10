package com.example.codeeditor.git

import org.junit.Assert.assertEquals
import org.junit.Test

class PorcelainTest {
    private fun z(vararg fields: String) = fields.joinToString("\u0000", postfix = "\u0000")

    @Test
    fun emptyOutputHasNoChanges() {
        assertEquals(PorcelainChanges(emptyList(), emptyList()), parsePorcelainZ(""))
    }

    @Test
    fun splitsIndexAndWorkTree() {
        val changes = parsePorcelainZ(z("M  staged.txt", " M edited.txt", "MM both.txt", "A  new.txt", " D gone.txt", "D  removed.txt"))
        assertEquals(
            listOf(
                FileChange("staged.txt", ChangeKind.MODIFIED),
                FileChange("both.txt", ChangeKind.MODIFIED),
                FileChange("new.txt", ChangeKind.ADDED),
                FileChange("removed.txt", ChangeKind.DELETED),
            ),
            changes.staged
        )
        assertEquals(
            listOf(
                FileChange("edited.txt", ChangeKind.MODIFIED),
                FileChange("both.txt", ChangeKind.MODIFIED),
                FileChange("gone.txt", ChangeKind.DELETED),
            ),
            changes.unstaged
        )
    }

    @Test
    fun renamesCarryTheOldPath_andPathsKeepSpaces() {
        val changes = parsePorcelainZ(z("R  new name.txt", "old name.txt", "?? dir/with space.cpp"))
        assertEquals(listOf(FileChange("new name.txt", ChangeKind.RENAMED, "old name.txt")), changes.staged)
        assertEquals(listOf(FileChange("dir/with space.cpp", ChangeKind.UNTRACKED)), changes.unstaged)
    }

    @Test
    fun conflictsAreUnstagedOnly() {
        val changes = parsePorcelainZ(z("UU both.txt", "AA added.txt", "DU deleted.txt"))
        assertEquals(emptyList<FileChange>(), changes.staged)
        assertEquals(listOf("both.txt", "added.txt", "deleted.txt"), changes.unstaged.map { it.path })
        assertEquals(setOf(ChangeKind.CONFLICT), changes.unstaged.map { it.kind }.toSet())
    }

    @Test
    fun theBranchHeader() {
        assertEquals(null, parsePorcelainZ(z(" M a")).branch)
        assertEquals("main", parsePorcelainZ(z("## main")).branch)
        assertEquals("feat/x", parsePorcelainZ(z("## feat/x...origin/feat/x [ahead 1, behind 2]", " M a")).branch)
        assertEquals("main", parsePorcelainZ(z("## No commits yet on main")).branch)
        assertEquals("main", parsePorcelainZ(z("## Initial commit on main")).branch)
        assertEquals("HEAD (detached)", parsePorcelainZ(z("## HEAD (no branch)")).branch)
        assertEquals(listOf(FileChange("a", ChangeKind.MODIFIED)), parsePorcelainZ(z("## main", " M a")).unstaged)
    }

    @Test
    fun ignoredFilesAreSkipped() {
        assertEquals(PorcelainChanges(emptyList(), emptyList()), parsePorcelainZ(z("!! build/")))
    }
}
