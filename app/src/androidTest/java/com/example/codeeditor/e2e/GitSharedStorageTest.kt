package com.example.codeeditor.e2e

import android.os.Environment
import android.widget.Button
import android.widget.LinearLayout
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.doubleClick
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.matcher.RootMatchers.isPlatformPopup
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.codeeditor.MainActivity
import com.example.codeeditor.R
import com.example.codeeditor.activities.StartActivity
import com.example.codeeditor.git.GitActions
import com.example.codeeditor.git.GitAuthor
import com.example.codeeditor.git.GitAuthorPrefs
import com.example.codeeditor.git.GitStatus
import com.example.codeeditor.git.JGitService
import kotlinx.coroutines.runBlocking
import org.eclipse.jgit.api.Git
import org.hamcrest.Matchers.not
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Git on a shared-storage project, which goes through JGit. Needs no Termux. */
@RunWith(AndroidJUnit4::class)
class GitSharedStorageTest {
    private val name = "e2e-${System.currentTimeMillis()}"
    private val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), name)
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun setUp() {
        E2e.prepareDevice()
        check(dir.mkdirs()) { "Can't create $dir" }
        File(dir, "main.cpp").writeText("int main() {}\n")
    }

    @After
    fun tearDown() {
        E2e.finishAll()
        dir.deleteRecursively()
        GitAuthorPrefs.clear(context)
    }

    @Test
    fun gitActionsNeedAProject_butCloneDoesnt() {
        ActivityScenario.launch(MainActivity::class.java)
        val main = E2e.resumed(MainActivity::class.java)
        val git = GitPanel(main)
        git.open()
        git.waitForSummary(GitActions.NO_PROJECT)
        onView(withId(R.id.gitCommitMessage)).check(matches(not(isDisplayed())))
        onView(withId(R.id.btnGitInit)).check(matches(not(isDisplayed())))
        onView(withId(R.id.btnGitMore)).perform(click())
        onView(withText("Clone repository")).inRoot(isPlatformPopup()).perform(click())
        onView(withId(R.id.GitCloneLayout)).check(matches(isDisplayed()))
    }

    @Test
    fun initAddCommit_includingUnsavedEdits_withTheAuthorFromSettings() {
        ActivityScenario.launch(StartActivity::class.java)
        onView(withId(R.id.newButton)).perform(click())
        FolderPicker.pick(FolderPicker.Root.SHARED_DOCUMENTS, name)
        val main = E2e.resumed(MainActivity::class.java)
        E2e.waitForEditor(main)
        val git = GitPanel(main)

        E2e.onMainSync { main.showPanel(main.findViewById(R.id.settingsBar)) }
        onView(withId(R.id.gitAuthorName)).perform(scrollTo(), replaceText("E2E Author"))

        git.init()
        E2e.waitUntil("the repository created") { status().isRepo }
        // .git stays out of the tree.
        E2e.onMainSync { main.showPanel(main.findViewById(R.id.ExplorerLayout)) }
        onView(E2e.treeEntry(name)).perform(click())
        onView(E2e.treeEntry("main.cpp")).check(matches(isDisplayed()))
        onView(E2e.treeEntry(".git")).check(doesNotExist())

        git.stageAll()
        E2e.waitUntil("main.cpp staged") { status().staged.map { it.path } == listOf("main.cpp") }
        git.commit("first")
        E2e.waitUntil("the first commit") { status().isClean }

        // Edit without saving: the commit still gets the edit.
        E2e.onMainSync { main.showPanel(main.findViewById(R.id.ExplorerLayout)) }
        onView(E2e.treeEntry("main.cpp")).perform(doubleClick())
        E2e.waitUntil("main.cpp open") { E2e.editorText(main) == "int main() {}\n" }
        val edited = "int main() { return 0; }\n"
        E2e.setEditorText(main, edited)
        git.stageAll()
        E2e.waitUntil("the edit staged") { status().staged.map { it.path } == listOf("main.cpp") }
        git.commit("second")
        E2e.waitUntil("the second commit") { status().isClean && lastCommit().fullMessage == "second" }
        assertEquals(edited, File(dir, "main.cpp").readText())
        assertEquals("E2E Author", lastCommit().authorIdent.name)
    }

    @Test
    fun stageUnstageRestoreCommit_fromThePanel_withTheTreeMarked() {
        runBlocking {
            JGitService(dir).run {
                init()
                addAll()
                commit("first", GitAuthor("E2E", "e2e@example.com"))
            }
        }
        ActivityScenario.launch(StartActivity::class.java)
        onView(withId(R.id.newButton)).perform(click())
        FolderPicker.pick(FolderPicker.Root.SHARED_DOCUMENTS, name)
        val main = E2e.resumed(MainActivity::class.java)
        E2e.waitForEditor(main)
        val git = GitPanel(main)
        val original = "int main() {}\n"

        onView(E2e.treeEntry(name)).perform(click())
        onView(E2e.treeEntry("main.cpp")).perform(doubleClick())
        E2e.waitUntil("main.cpp open") { E2e.editorText(main) == original }
        E2e.setEditorText(main, "int main() { return 1; }\n")

        // Opening the panel saves the edit, so it shows up as a change, and in the tree.
        git.open()
        E2e.waitUntil("main.cpp under Changes") { git.shows("Stage main.cpp") }
        git.waitForSummary("master · 0 staged, 1 changed")
        E2e.waitUntil("main.cpp marked modified in the tree") {
            val entry = treeEntry(main, "main.cpp")
            E2e.onMainSync { entry.contentDescription == "main.cpp, modified" && entry.currentTextColor == main.getColor(R.color.git_modified) }
        }

        git.stage("main.cpp")
        E2e.waitUntil("main.cpp staged") { status().staged.map { it.path } == listOf("main.cpp") && git.shows("Unstage main.cpp") }
        git.unstage("main.cpp")
        E2e.waitUntil("main.cpp unstaged") { status().unstaged.map { it.path } == listOf("main.cpp") && git.shows("Stage main.cpp") }

        git.restore("main.cpp")
        E2e.waitUntil("main.cpp restored") { File(dir, "main.cpp").readText() == original }
        E2e.waitUntil("the editor reloaded") { E2e.editorText(main) == original }
        git.waitForSummary("master · 0 staged, 0 changed")

        E2e.setEditorText(main, "int main() { return 2; }\n")
        git.stage("main.cpp")
        E2e.waitUntil("the edit staged") { status().staged.map { it.path } == listOf("main.cpp") }
        git.commit("from the box")
        E2e.waitUntil("the commit") { status().isClean && lastCommit().fullMessage == "from the box" }
        git.waitForSummary("master · 0 staged, 0 changed")
        onView(withId(R.id.gitCommitMessage)).check(matches(withText("")))
        val entry = treeEntry(main, "main.cpp")
        E2e.waitUntil("the tree mark gone") { E2e.onMainSync { entry.contentDescription == null } }
    }

    private fun treeEntry(main: MainActivity, name: String): Button = E2e.onMainSync {
        val tree = main.findViewById<LinearLayout>(R.id.ExplorerScrollLayout)
        (0 until tree.childCount).map { tree.getChildAt(it) }.filterIsInstance<Button>().single { it.text.endsWith(name) }
    }

    private fun status(): GitStatus = runBlocking { JGitService(dir).status() }

    private fun lastCommit() = Git.open(dir).use { it.log().setMaxCount(1).call().single() }
}
