package com.example.codeeditor.e2e

import android.os.Environment
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.doubleClick
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.codeeditor.MainActivity
import com.example.codeeditor.R
import com.example.codeeditor.activities.StartActivity
import com.example.codeeditor.git.GitAuthorPrefs
import com.example.codeeditor.git.GitStatus
import com.example.codeeditor.git.JGitService
import kotlinx.coroutines.runBlocking
import org.eclipse.jgit.api.Git
import org.hamcrest.Matchers.endsWith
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
        E2e.grantAllFilesAccess()
        check(dir.mkdirs()) { "Can't create $dir" }
        File(dir, "main.cpp").writeText("int main() {}\n")
    }

    @After
    fun tearDown() {
        E2e.finishAll()
        dir.deleteRecursively()
        GitAuthorPrefs.save(context, "", "")
    }

    @Test
    fun gitActionsNeedAProject() {
        ActivityScenario.launch(MainActivity::class.java)
        val main = E2e.resumed(MainActivity::class.java)
        GitPanel(main).open()
        onView(withId(R.id.btnGitInit)).check(matches(not(isEnabled())))
        onView(withId(R.id.btnGitClone)).perform(scrollTo()).check(matches(isEnabled()))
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
        onView(withText(endsWith(name))).perform(click())
        onView(withText(endsWith("main.cpp"))).check(matches(isDisplayed()))
        onView(withText(endsWith(".git"))).check(doesNotExist())

        git.addAll()
        E2e.waitUntil("main.cpp staged") { status().staged.map { it.path } == listOf("main.cpp") }
        git.commit("first")
        E2e.waitUntil("the first commit") { status().isClean }

        // Edit without saving: the commit still gets the edit.
        E2e.onMainSync { main.showPanel(main.findViewById(R.id.ExplorerLayout)) }
        onView(withText(endsWith("main.cpp"))).perform(doubleClick())
        E2e.waitUntil("main.cpp open") { E2e.editorText(main) == "int main() {}\n" }
        val edited = "int main() { return 0; }\n"
        E2e.setEditorText(main, edited)
        git.addAll()
        E2e.waitUntil("the edit staged") { status().staged.map { it.path } == listOf("main.cpp") }
        git.commit("second")
        E2e.waitUntil("the second commit") { status().isClean && lastCommit().fullMessage == "second" }
        assertEquals(edited, File(dir, "main.cpp").readText())
        assertEquals("E2E Author", lastCommit().authorIdent.name)
    }

    private fun status(): GitStatus = runBlocking { JGitService(dir).status() }

    private fun lastCommit() = Git.open(dir).use { it.log().setMaxCount(1).call().single() }
}
