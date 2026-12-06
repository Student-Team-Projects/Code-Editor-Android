package com.example.codeeditor.e2e

import android.os.Environment
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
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
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.example.codeeditor.MainActivity
import com.example.codeeditor.R
import com.example.codeeditor.activities.StartActivity
import com.example.codeeditor.composables.TerminalTestTags
import org.hamcrest.Matchers.endsWith
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.regex.Pattern

/**
    The workflow from Testing/Strategy.md: a new project, a C++ app with a Makefile,
    compiling and running it in Termux, then opening the project again.
    Needs the emulator from docs/testing/emulator.md, set up by scripts/e2e-setup.sh.
 */
@Smoke
@RunWith(AndroidJUnit4::class)
class StandardWorkflowTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val projectName = "e2e-${System.currentTimeMillis()}"
    private val projectDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), projectName)

    private val source = E2e.fixture("hello/main.cpp")
    private val makefile = E2e.fixture("hello/Makefile")

    @Before
    fun setUp() {
        E2e.grantAllFilesAccess()
        E2e.connectTermux()
        // The picker's own "New folder" is flaky and isn't the app's code; picking the folder is.
        check(projectDir.mkdirs()) { "Can't create $projectDir: does the app have all-files access?" }
    }

    @After
    fun tearDown() {
        E2e.finishAll()
        projectDir.deleteRecursively()
    }

    @Test
    fun newProject_writeCompileRun_reopen() {
        ActivityScenario.launch(StartActivity::class.java)
        onView(withId(R.id.newButton)).perform(click())
        pickProjectFolder()

        val main = E2e.resumed(MainActivity::class.java)
        onView(withText(endsWith(projectName))).check(matches(isDisplayed()))
        E2e.waitForEditor(main)

        createFile(main, "main.cpp", source)
        createFile(main, "Makefile", makefile)

        onView(withId(R.id.terminal_tab)).perform(click())
        compose.onNodeWithTag(TerminalTestTags.INPUT).performTextInput("make run")
        compose.onNodeWithTag(TerminalTestTags.RUN).performClick()
        val transcript = waitForCommand { it.contains(PROGRAM_OUTPUT) }
        assertFalse("The command failed:\n$transcript", FAILURE.containsMatchIn(transcript))
        assertTrue("Program output missing:\n$transcript", transcript.contains(PROGRAM_OUTPUT))

        reopenProject()
    }

    /** Documents → the project folder → Use this folder → Allow, in the system picker. */
    private fun pickProjectFolder() {
        val picker = "com.google.android.documentsui"
        check(device.wait(Until.hasObject(By.pkg(picker)), PICKER_TIMEOUT_MS)) { "The folder picker didn't open" }
        // It opens where it was last used: in the storage root, Documents, or an older project.
        if (!device.wait(Until.hasObject(By.text(projectName)), 1_500)) {
            device.findObject(By.text("Documents")).click()
        }
        device.wait(Until.findObject(By.text(projectName)), PICKER_TIMEOUT_MS).click()
        device.wait(Until.findObject(By.text(Pattern.compile("(?i)use this folder"))), PICKER_TIMEOUT_MS).click()
        device.wait(Until.findObject(By.text(Pattern.compile("(?i)allow"))), PICKER_TIMEOUT_MS).click()
    }

    private fun createFile(main: MainActivity, name: String, content: String) {
        E2e.onMainSync { main.showPanel(main.findViewById(R.id.fileBar)) }
        onView(withId(R.id.btnNewFile)).perform(click())
        onView(withId(R.id.NewFileEnterField)).perform(replaceText(name))
        onView(withId(R.id.NewFileButtonSubmit)).perform(click())
        E2e.waitUntil("$name open in the editor") { E2e.onMainSync { main.currentFileName } == name }

        E2e.setEditorText(main, content)
        onView(withId(R.id.btnSaveFile)).perform(click())
        val file = File(projectDir, name)
        E2e.waitUntil("$name saved") { file.readText() == content }
    }

    /** Waits until the command has finished with [done] or a failure, and returns the transcript. */
    private fun waitForCommand(done: (String) -> Boolean): String {
        E2e.waitUntil("the command to finish", COMMAND_TIMEOUT_MS) {
            val idle = compose.onAllNodesWithTag(TerminalTestTags.RUN).fetchSemanticsNodes().isNotEmpty()
            val text = transcript()
            idle && (done(text) || FAILURE.containsMatchIn(text))
        }
        return transcript()
    }

    private fun transcript(): String =
        compose.onNodeWithTag(TerminalTestTags.TRANSCRIPT).fetchSemanticsNode()
            .config[SemanticsProperties.Text].joinToString("") { it.text }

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
        const val PICKER_TIMEOUT_MS = 10_000L
        const val COMMAND_TIMEOUT_MS = 60_000L
        const val PROGRAM_OUTPUT = "Hello from the E2E test"
        /** What the terminal prints when a command fails or can't run. */
        val FAILURE = Regex("""^(exit \d+|killed by|timed out|error:|Not connected)""", RegexOption.MULTILINE)
    }
}
