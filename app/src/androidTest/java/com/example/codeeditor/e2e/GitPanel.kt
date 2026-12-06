package com.example.codeeditor.e2e

import android.view.View
import android.widget.TextView
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import com.example.codeeditor.MainActivity
import com.example.codeeditor.R

/**
    The Git side panel. Its state comes from git in the background, so each step waits for the control it
    needs; tests then wait for the effect on the repository.
 */
class GitPanel(private val main: MainActivity) {
    fun open() = E2e.onMainSync { main.showPanel(main.findViewById(R.id.githubBar)) }

    /** The header line, e.g. "main · 1 staged, 0 changed". */
    fun summary(): String = E2e.onMainSync { main.findViewById<TextView>(R.id.gitSummary).text.toString() }

    fun waitForSummary(expected: String) = E2e.waitUntil("the Git panel to say \"$expected\"") { summary() == expected }

    fun init() {
        open()
        E2e.waitUntil("the Initialize button") { E2e.onMainSync { main.findViewById<View>(R.id.btnGitInit).isShown } }
        onView(withId(R.id.btnGitInit)).perform(click())
    }

    fun stageAll() = tap("Stage all")

    fun stage(path: String) = tap("Stage $path")

    fun unstage(path: String) = tap("Unstage $path")

    /** Restores [path] and confirms. */
    fun restore(path: String) {
        tap("Restore $path")
        onView(withText("Restore")).inRoot(isDialog()).perform(click())
    }

    /** Whether the change lists have a button described as [description], e.g. "Unstage main.cpp". */
    fun shows(description: String): Boolean = E2e.onMainSync {
        val found = ArrayList<View>()
        main.findViewById<View>(R.id.githubBar).findViewsWithText(found, description, View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION)
        found.any { it.isShown }
    }

    /** Commits what's staged with [message] from the message box. */
    fun commit(message: String) {
        open()
        onView(withId(R.id.gitCommitMessage)).perform(replaceText(message))
        E2e.waitUntil("the Commit button enabled") { E2e.onMainSync { main.findViewById<View>(R.id.btnGitCommit).isEnabled } }
        onView(withId(R.id.btnGitCommit)).perform(click())
    }

    private fun tap(description: String) {
        open()
        E2e.waitUntil("\"$description\" in the Git panel") { shows(description) }
        onView(withContentDescription(description)).perform(click())
    }
}
