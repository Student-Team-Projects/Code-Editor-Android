package com.example.codeeditor.e2e

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.Visibility
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isSelected
import androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.codeeditor.MainActivity
import com.example.codeeditor.R
import org.hamcrest.Matchers.not
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The sidebar icons and the editor/terminal tabs of the main screen. */
@Smoke
@RunWith(AndroidJUnit4::class)
class SidebarTest {
    private val panelsByIcon = mapOf(
        R.id.explorer_toggle to R.id.ExplorerLayout,
        R.id.termux_toggle to R.id.termuxBar,
        R.id.file_toggle to R.id.fileBar,
        R.id.github_toggle to R.id.githubBar,
        R.id.settings_toggle to R.id.settingsBar,
    )

    @Before
    fun setUp() = E2e.grantAllFilesAccess()

    @After
    fun tearDown() = E2e.finishAll()

    @Test
    fun eachIconShowsOnlyItsPanel_andTogglesTheSidePanel() {
        ActivityScenario.launch(MainActivity::class.java)
        // The Explorer starts open, so tap another icon first.
        for ((icon, panel) in panelsByIcon.entries.reversed()) {
            onView(withId(icon)).perform(click())
            onView(withId(R.id.SidePanel)).check(matches(isDisplayed()))
            onView(withId(icon)).check(matches(isSelected()))
            for (other in panelsByIcon.values) {
                val expected = if (other == panel) Visibility.VISIBLE else Visibility.GONE
                onView(withId(other)).check(matches(withEffectiveVisibility(expected)))
            }

            onView(withId(icon)).perform(click())
            onView(withId(R.id.SidePanel)).check(matches(withEffectiveVisibility(Visibility.GONE)))
            onView(withId(icon)).check(matches(not(isSelected())))
            onView(withId(icon)).perform(click())
        }
    }

    @Test
    fun tabsSwitchBetweenEditorAndTerminal() {
        ActivityScenario.launch(MainActivity::class.java)
        onView(withId(R.id.terminal_tab)).perform(click())
        onView(withId(R.id.terminal_tab)).check(matches(isSelected()))
        onView(withId(R.id.editor_tab)).check(matches(not(isSelected())))
        onView(withId(R.id.codeView)).check(matches(withEffectiveVisibility(Visibility.GONE)))

        onView(withId(R.id.editor_tab)).perform(click())
        onView(withId(R.id.editor_tab)).check(matches(isSelected()))
        onView(withId(R.id.codeView)).check(matches(isDisplayed()))
    }
}
