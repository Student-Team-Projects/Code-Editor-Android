package com.example.codeeditor.e2e

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.matcher.ViewMatchers.withId
import com.example.codeeditor.R
import com.example.codeeditor.composables.TerminalTestTags
import org.junit.Assert.assertFalse

/** Drives the app's terminal tab. */
class TerminalScreen(private val compose: ComposeTestRule) {
    fun open() {
        onView(withId(R.id.terminal_tab)).perform(click())
        // The terminal's ComposeView is created on first use and needs a moment to register with the rule.
        E2e.waitUntil("the terminal shown") {
            compose.onAllNodesWithTag(TerminalTestTags.INPUT).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /**
        Runs [command] and waits until it has finished with [done] or a failure.
        Fails on a failure; returns the whole transcript.
     */
    fun run(command: String, timeoutMs: Long = 60_000, done: (String) -> Boolean): String {
        compose.onNodeWithTag(TerminalTestTags.INPUT).performTextInput(command)
        compose.onNodeWithTag(TerminalTestTags.RUN).performClick()
        E2e.waitUntil("`$command` to finish", timeoutMs) {
            val idle = compose.onAllNodesWithTag(TerminalTestTags.RUN).fetchSemanticsNodes().isNotEmpty()
            val text = transcript()
            idle && (done(text) || FAILURE.containsMatchIn(text))
        }
        val transcript = transcript()
        assertFalse("`$command` failed:\n$transcript", FAILURE.containsMatchIn(transcript))
        return transcript
    }

    fun transcript(): String =
        compose.onNodeWithTag(TerminalTestTags.TRANSCRIPT).fetchSemanticsNode()
            .config[SemanticsProperties.Text].joinToString("") { it.text }

    private companion object {
        /** What the terminal prints when a command fails or can't run. */
        val FAILURE = Regex("""^(exit \d+|killed by|timed out|error:|Not connected|Can't open)""", RegexOption.MULTILINE)
    }
}
