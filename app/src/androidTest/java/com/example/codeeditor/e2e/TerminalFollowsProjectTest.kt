package com.example.codeeditor.e2e

import android.os.Environment
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.doubleClick
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.codeeditor.MainActivity
import com.example.codeeditor.R
import com.example.codeeditor.activities.StartActivity
import com.example.codeeditor.terminal.TERMUX_HOME
import com.example.codeeditor.termux.q
import org.hamcrest.Matchers.endsWith
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The terminal enters each project the user opens, in shared storage and in Termux's home. */
@RunWith(AndroidJUnit4::class)
class TerminalFollowsProjectTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val terminal = TerminalScreen(compose)
    private val name = "e2e-${System.currentTimeMillis()}"
    private val sharedDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), name)
    private val termuxPath = "$TERMUX_HOME/$name"

    @Before
    fun setUp() {
        E2e.grantAllFilesAccess()
        E2e.connectTermux()
        check(sharedDir.mkdirs()) { "Can't create $sharedDir" }
        E2e.termux("mkdir ${q(termuxPath)} && echo old > ${q("$termuxPath/notes.txt")}")
    }

    @After
    fun tearDown() {
        E2e.finishAll()
        sharedDir.deleteRecursively()
        E2e.termux("rm -rf ${q(termuxPath)}")
    }

    @Test
    fun terminalEntersOpenedProjects_alsoAfterContinue() {
        ActivityScenario.launch(StartActivity::class.java)
        onView(withId(R.id.newButton)).perform(click())
        FolderPicker.pick(FolderPicker.Root.SHARED_DOCUMENTS, name)
        val main = E2e.resumed(MainActivity::class.java)
        E2e.waitForEditor(main)
        terminal.open()
        assertPwd(sharedDir.path)

        onView(withId(R.id.editor_tab)).perform(click())
        E2e.onMainSync { main.showPanel(main.findViewById(R.id.fileBar)) }
        onView(withId(R.id.btnOpenFolder)).perform(click())
        FolderPicker.pick(FolderPicker.Root.TERMUX, name)
        terminal.open()
        assertPwd(termuxPath)

        E2e.finishAll()
        ActivityScenario.launch(StartActivity::class.java)
        onView(withId(R.id.continueButton)).perform(click())
        val resumed = E2e.resumed(MainActivity::class.java)
        E2e.waitForEditor(resumed)
        terminal.open()
        assertPwd(termuxPath)

        // Saving still works in the continued project.
        onView(withId(R.id.editor_tab)).perform(click())
        E2e.onMainSync { resumed.showPanel(resumed.findViewById(R.id.ExplorerLayout)) }
        onView(withText(endsWith(name))).perform(click())
        onView(withText(endsWith("notes.txt"))).perform(doubleClick())
        E2e.waitUntil("notes.txt open") { E2e.editorText(resumed) == "old\n" }
        E2e.setEditorText(resumed, "new\n")
        E2e.onMainSync { resumed.showPanel(resumed.findViewById(R.id.fileBar)) }
        onView(withId(R.id.btnSaveFile)).perform(click())
        E2e.waitUntil("notes.txt saved") { E2e.termux("cat ${q("$termuxPath/notes.txt")}") == "new\n" }
    }

    private fun assertPwd(expected: String) {
        terminal.run("pwd") { it.substringAfterLast("\$ pwd\n").lineSequence().first() == expected }
    }
}
