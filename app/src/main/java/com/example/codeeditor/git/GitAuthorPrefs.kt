package com.example.codeeditor.git

import android.content.Context

/** The commit author from the Settings panel, used when the repository has no identity of its own. */
object GitAuthorPrefs {
    const val DEFAULT_NAME = "Code Editor User"
    const val DEFAULT_EMAIL = "user@codeeditor.app"

    private const val FILE = "git"
    private const val NAME = "author_name"
    private const val EMAIL = "author_email"

    /** Empty fields fall back to the defaults. */
    @JvmStatic
    fun get(context: Context): GitAuthor {
        return GitAuthor(savedName(context).ifBlank { DEFAULT_NAME }, savedEmail(context).ifBlank { DEFAULT_EMAIL })
    }

    /** The saved values as typed, empty when unset. */
    @JvmStatic
    fun savedName(context: Context): String = prefs(context).getString(NAME, null).orEmpty()

    @JvmStatic
    fun savedEmail(context: Context): String = prefs(context).getString(EMAIL, null).orEmpty()

    @JvmStatic
    fun save(context: Context, name: String, email: String) {
        prefs(context).edit().putString(NAME, name.trim()).putString(EMAIL, email.trim()).apply()
    }

    /** Forgets the saved author, writing synchronously: a test's process may end right after. */
    @JvmStatic
    fun clear(context: Context) {
        prefs(context).edit().clear().commit()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
