package com.example.codeeditor.e2e

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.withHint
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import com.example.codeeditor.MainActivity
import com.example.codeeditor.R

/** The Git side panel. Its actions run in the background: wait for their effect on the repository. */
class GitPanel(private val main: MainActivity) {
    fun open() = E2e.onMainSync { main.showPanel(main.findViewById(R.id.githubBar)) }

    fun init() = tap(R.id.btnGitInit)

    fun addAll() = tap(R.id.btnGitAddAll)

    fun status() = tap(R.id.btnGitStatus)

    fun commit(message: String) {
        tap(R.id.btnGitCommit)
        onView(withHint("Enter commit message")).inRoot(isDialog()).perform(replaceText(message))
        onView(withText("Commit")).inRoot(isDialog()).perform(click())
    }

    private fun tap(button: Int) {
        open()
        onView(withId(button)).perform(scrollTo(), click())
    }
}
