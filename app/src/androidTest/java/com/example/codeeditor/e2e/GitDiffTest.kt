package com.example.codeeditor.e2e

import android.os.Environment
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.codeeditor.MainActivity
import com.example.codeeditor.R
import com.example.codeeditor.activities.StartActivity
import com.example.codeeditor.git.GitAuthor
import com.example.codeeditor.git.JGitService
import kotlinx.coroutines.runBlocking
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.not
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The diff of a change in the Git panel, on a shared-storage project (JGit). */
@RunWith(AndroidJUnit4::class)
class GitDiffTest {
    private val name = "e2e-${System.currentTimeMillis()}"
    private val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), name)

    @Before
    fun setUp() {
        E2e.prepareDevice()
        check(dir.mkdirs()) { "Can't create $dir" }
        File(dir, "main.cpp").writeText(ORIGINAL)
        runBlocking {
            JGitService(dir).run {
                init()
                addAll()
                commit("first", GitAuthor("E2E", "e2e@example.com"))
            }
        }
    }

    @After
    fun tearDown() {
        E2e.finishAll()
        dir.deleteRecursively()
    }

    @Test
    fun theDiffOfAChange_isReadOnly_andLeavesTheEditorAndItsUndoAlone() {
        ActivityScenario.launch(StartActivity::class.java)
        onView(withId(R.id.newButton)).perform(click())
        FolderPicker.pick(FolderPicker.Root.SHARED_DOCUMENTS, name)
        val main = E2e.resumed(MainActivity::class.java)
        E2e.waitForEditor(main)
        onView(E2e.treeEntry(name)).perform(click())
        E2e.openFromTree("main.cpp") { E2e.editorText(main) == ORIGINAL }
        // An undoable edit, unlike setValue; not saved yet.
        E2e.evalEditor(main, "editor.executeEdits('e2e', [{ range: editor.getModel().getFullModelRange(), text: ${JSONObject.quote(EDITED)} }]); true")

        val git = GitPanel(main)
        git.open()
        E2e.waitUntil("main.cpp under Changes") { git.shows("Stage main.cpp") }
        onView(allOf(withText("main.cpp"), isDescendantOfA(withId(R.id.gitChanges)))).perform(click())

        onView(withId(R.id.diff_tab)).check(matches(allOf(isDisplayed(), withText("main.cpp (changes)"))))
        E2e.waitUntil("the diff of the saved edit") { diffTexts(main) == Pair(ORIGINAL, EDITED) }
        // Monaco computes the changes in a web worker: without one, both sides show but nothing is highlighted.
        E2e.waitUntil("the changed line highlighted") { changeCount(main) == 1 }

        // Read-only: typing changes neither side.
        E2e.evalEditor(main, "diffEditor.getModifiedEditor().trigger('keyboard', 'type', { text: 'x' }); diffEditor.getOriginalEditor().trigger('keyboard', 'type', { text: 'x' }); true")
        assertEquals(Pair(ORIGINAL, EDITED), diffTexts(main))

        onView(withContentDescription("Close diff")).perform(click())
        onView(withId(R.id.diff_tab_group)).check(matches(not(isDisplayed())))
        E2e.waitUntil("the diff closed") { E2e.evalEditor(main, "diffTexts()") == "null" }
        assertEquals(EDITED, E2e.editorText(main))
        E2e.evalEditor(main, "editor.trigger('keyboard', 'undo', null); true")
        E2e.waitUntil("the edit undone") { E2e.editorText(main) == ORIGINAL }
    }

    /** The texts the diff compares, from the page's test hook. */
    private fun diffTexts(main: MainActivity): Pair<String, String>? {
        val json = E2e.evalEditor(main, "JSON.stringify(diffTexts())") ?: return null
        val texts = JSONObject(JSONArray("[$json]").getString(0).takeIf { it != "null" } ?: return null)
        return Pair(texts.getString("original"), texts.getString("modified"))
    }

    /** How many changed regions the diff found; -1 until it has computed them. */
    private fun changeCount(main: MainActivity): Int {
        val json = E2e.evalEditor(main, "JSON.stringify(diffTexts())") ?: return -1
        val texts = JSONArray("[$json]").getString(0).takeIf { it != "null" } ?: return -1
        return JSONObject(texts).getInt("changes")
    }

    private companion object {
        const val ORIGINAL = "int main() {}\n"
        const val EDITED = "int main() { return 3; }\n"
    }
}
