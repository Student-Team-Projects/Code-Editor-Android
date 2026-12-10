package com.example.codeeditor.git

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitPanelStateTest {
    private val added = FileChange("src/new.c", ChangeKind.ADDED)
    private val modified = FileChange("main.c", ChangeKind.MODIFIED)
    private val untracked = FileChange("notes.txt", ChangeKind.UNTRACKED)
    private val conflict = FileChange("both.c", ChangeKind.CONFLICT)
    private val status = GitStatus(true, "/r", listOf(added), listOf(modified, untracked, conflict), branch = "main")

    @Test
    fun rows_stagedSectionOnlyWhenNotEmpty() {
        assertEquals(
            listOf(
                GitRow.Header(GitSection.STAGED, 1),
                GitRow.File(GitSection.STAGED, added),
                GitRow.Header(GitSection.CHANGES, 3),
                GitRow.File(GitSection.CHANGES, modified),
                GitRow.File(GitSection.CHANGES, untracked),
                GitRow.File(GitSection.CHANGES, conflict),
            ),
            GitPanelState.Repo(status, "/r").rows
        )
        val clean = GitStatus(true, "/r", emptyList(), emptyList())
        assertEquals(listOf(GitRow.Header(GitSection.CHANGES, 0)), GitPanelState.Repo(clean, "/r").rows)
    }

    @Test
    fun withoutARepositoryThereAreNoRows() {
        assertEquals(emptyList<GitRow>(), GitPanelState.NotARepo.rows)
        assertEquals(emptyList<GitRow>(), GitPanelState.Unavailable("x").rows)
    }

    @Test
    fun summary() {
        assertEquals("main · 1 staged, 3 changed", GitPanelState.Repo(status, "/r").summary)
        assertEquals("1 staged, 3 changed", GitPanelState.Repo(status.copy(branch = null), "/r").summary)
        assertEquals("Not a Git repository", GitPanelState.NotARepo.summary)
        assertEquals(GitActions.NO_PROJECT, GitPanelState.Unavailable(GitActions.NO_PROJECT).summary)
    }

    @Test
    fun commitNeedsAMessageAndStagedChanges() {
        val repo = GitPanelState.Repo(status, "/r")
        assertTrue(repo.canCommit("fix"))
        assertFalse(repo.canCommit(" \n"))
        assertFalse(GitPanelState.Repo(status.copy(staged = emptyList()), "/r").canCommit("fix"))
        assertFalse(GitPanelState.NotARepo.canCommit("fix"))
    }

    @Test
    fun fileRows() {
        val row = GitRow.File(GitSection.STAGED, added)
        assertEquals("new.c", row.name)
        assertEquals("src", row.folder)
        assertEquals("", GitRow.File(GitSection.CHANGES, modified).folder)
        assertFalse("staged rows are unstaged, not discarded", row.canDiscard)
        assertTrue(GitRow.File(GitSection.CHANGES, untracked).canDiscard)
        assertFalse(GitRow.File(GitSection.CHANGES, conflict).canDiscard)
        val rename = GitRow.File(GitSection.STAGED, FileChange("b", ChangeKind.RENAMED, oldPath = "a"))
        assertEquals(listOf("b", "a"), rename.paths)
    }
}
