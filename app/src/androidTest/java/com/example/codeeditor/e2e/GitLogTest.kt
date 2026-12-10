package com.example.codeeditor.e2e

import android.os.Environment
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.codeeditor.MainActivity
import com.example.codeeditor.R
import com.example.codeeditor.activities.StartActivity
import com.example.codeeditor.git.GitAuthor
import com.example.codeeditor.git.JGitService
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The Git panel's Git Log tab, on a shared-storage project (JGit). */
@RunWith(AndroidJUnit4::class)
class GitLogTest {
    private val name = "e2e-${System.currentTimeMillis()}"
    private val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), name)
    private val author = GitAuthor("E2E", "e2e@example.com")

    @Before
    fun setUp() {
        E2e.prepareDevice()
        check(dir.mkdirs()) { "Can't create $dir" }
        runBlocking {
            JGitService(dir).run {
                init()
                File(dir, "a.txt").writeText("1")
                addAll()
                commit("first", author)
                File(dir, "a.txt").writeText("2")
                addAll()
                commit("second", author)
            }
        }
    }

    @After
    fun tearDown() {
        E2e.finishAll()
        dir.deleteRecursively()
    }

    @Test
    fun theLogTabListsTheCommits_newestFirst_andIncludesANewCommit() {
        ActivityScenario.launch(StartActivity::class.java)
        onView(withId(R.id.newButton)).perform(click())
        FolderPicker.pick(FolderPicker.Root.SHARED_DOCUMENTS, name)
        val main = E2e.resumed(MainActivity::class.java)
        E2e.waitForEditor(main)

        val git = GitPanel(main)
        git.open()
        git.waitForSummary("master · 0 staged, 0 changed")

        onView(withId(R.id.btnTabLog)).perform(click())
        E2e.waitUntil("the log to list both commits") { messages(main) == listOf("second", "first") }
        assertEquals("E2E", rowText(main, 0, R.id.txtAuthorDate).substringBefore(" · "))
        assertFalse("no commit box in the log", shown(main, R.id.gitCommitMessage))
        assertFalse("no change lists in the log", shown(main, R.id.gitChanges))

        // Back to Changes: commit a third change, then the log has it on top.
        onView(withId(R.id.btnTabChanges)).perform(click())
        E2e.waitUntil("the commit box") { shown(main, R.id.gitCommitMessage) }
        File(dir, "a.txt").writeText("3")
        E2e.onMainSync { main.getGit().refresh() }
        git.stageAll()
        git.waitForSummary("master · 1 staged, 0 changed")
        git.commit("third")
        git.waitForSummary("master · 0 staged, 0 changed")

        onView(withId(R.id.btnTabLog)).perform(click())
        E2e.waitUntil("the log to show the new commit") { messages(main) == listOf("third", "second", "first") }
    }

    private fun shown(main: MainActivity, id: Int) = E2e.onMainSync { main.findViewById<View>(id).isShown }

    /** The commit messages the log shows, top to bottom. */
    private fun messages(main: MainActivity): List<String> = E2e.onMainSync {
        val list = main.findViewById<RecyclerView>(R.id.gitLogList)
        if (!list.isShown) return@onMainSync emptyList()
        (0 until list.childCount).map { list.getChildAt(it).findViewById<TextView>(R.id.txtCommitMessage).text.toString() }
    }

    private fun rowText(main: MainActivity, row: Int, id: Int): String = E2e.onMainSync {
        main.findViewById<RecyclerView>(R.id.gitLogList).getChildAt(row).findViewById<TextView>(id).text.toString()
    }
}
