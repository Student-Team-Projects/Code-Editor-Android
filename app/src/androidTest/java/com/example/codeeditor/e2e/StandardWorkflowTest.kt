package com.example.codeeditor.e2e

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.doubleClick
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
    The workflow from Testing/Strategy.md: a new project in Termux's home, a C++ app with a Makefile,
    compiling and running it in the terminal, committing it with git, then opening the project again.
    Needs the emulator from docs/testing/emulator.md, set up by scripts/e2e-setup.sh.
 */
@Smoke
@RunWith(AndroidJUnit4::class)
class StandardWorkflowTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val terminal = TerminalScreen(compose)
    private val projectName = "e2e-${System.currentTimeMillis()}"
    private val projectPath = "$TERMUX_HOME/$projectName"

    private val source = E2e.fixture("hello/main.cpp")
    private val makefile = E2e.fixture("hello/Makefile")

    @Before
    fun setUp() {
        E2e.prepareDevice()
        E2e.connectTermux()
        // The picker's own "New folder" is flaky and isn't the app's code; picking the folder is.
        E2e.termux("mkdir ${q(projectPath)}")
    }

    @After
    fun tearDown() {
        E2e.finishAll()
        E2e.termux("rm -rf ${q(projectPath)}")
    }

    @Test
    fun newProject_writeCompileRun_reopen() {
        ActivityScenario.launch(StartActivity::class.java)
        onView(withId(R.id.newButton)).perform(click())
        FolderPicker.pick(FolderPicker.Root.TERMUX, projectName)

        val main = E2e.resumed(MainActivity::class.java)
        onView(withText(endsWith(projectName))).check(matches(isDisplayed()))
        E2e.waitForEditor(main)

        createFile(main, "main.cpp", source)
        createFile(main, "Makefile", makefile)

        terminal.open()
        val transcript = terminal.run("make && ./main") { it.contains(PROGRAM_OUTPUT) }
        assertTrue("Program output missing:\n$transcript", transcript.contains(PROGRAM_OUTPUT))

        commitEverything(main)
        reopenProject()
    }

    /** Termux's files go through the git CLI in Termux. */
    private fun commitEverything(main: MainActivity) {
        val git = GitPanel(main)
        val inProject = "cd ${q(projectPath)} &&"
        git.init()
        E2e.waitUntil("the repository created") { E2e.termux("$inProject git rev-parse --show-toplevel").trim() == projectPath }
        git.addAll()
        E2e.waitUntil("main.cpp staged") { E2e.termux("$inProject git diff --cached --name-only").lines().contains("main.cpp") }
        git.commit(COMMIT_MESSAGE)
        E2e.waitUntil("the commit made") { E2e.termux("$inProject git log -1 --format=%s").trim() == COMMIT_MESSAGE }
        assertEquals("", E2e.termux("$inProject git status --porcelain"))
    }

    private fun createFile(main: MainActivity, name: String, content: String) {
        E2e.onMainSync { main.showPanel(main.findViewById(R.id.fileBar)) }
        onView(withId(R.id.btnNewFile)).perform(click())
        onView(withId(R.id.NewFileEnterField)).perform(replaceText(name))
        onView(withId(R.id.NewFileButtonSubmit)).perform(click())
        E2e.waitUntil("$name open in the editor") { E2e.onMainSync { main.currentFileName } == name }

        E2e.setEditorText(main, content)
        onView(withId(R.id.btnSaveFile)).perform(click())
        E2e.waitUntil("$name saved") { E2e.termux("cat ${q("$projectPath/$name")}") == content }
    }

    /** Leaves the app, continues the project from the start screen and opens main.cpp again. */
    private fun reopenProject() {
        E2e.finishAll()
        ActivityScenario.launch(StartActivity::class.java)
        onView(withId(R.id.continueButton)).perform(click())
        val main = E2e.resumed(MainActivity::class.java)
        E2e.waitForEditor(main)
        // The project folder starts collapsed.
        onView(withText(endsWith(projectName))).perform(click())
        onView(withText(endsWith("main.cpp"))).perform(doubleClick())
        E2e.waitUntil("main.cpp reopened") { E2e.editorText(main) == source }
        assertEquals("main.cpp", E2e.onMainSync { main.currentFileName })
    }

    private companion object {
        const val PROGRAM_OUTPUT = "Hello from the E2E test"
        const val COMMIT_MESSAGE = "Add the hello app"
    }
}
