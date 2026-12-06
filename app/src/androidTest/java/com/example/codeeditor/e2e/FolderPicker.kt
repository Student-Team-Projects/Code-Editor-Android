package com.example.codeeditor.e2e

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import java.util.regex.Pattern

/** The system folder picker (DocumentsUI), opened by the app. */
object FolderPicker {
    enum class Root { SHARED_DOCUMENTS, TERMUX }

    private val device get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    /** Picks [folder], a direct child of [root]: opens it, then "Use this folder" and "Allow". */
    fun pick(root: Root, folder: String) {
        check(device.wait(Until.hasObject(By.pkg(PICKER)), TIMEOUT_MS)) { "The folder picker didn't open" }
        // It opens where it was last used, which may already show the folder.
        if (!device.wait(Until.hasObject(inList(folder)), 1_500)) openRoot(root)
        click(inList(folder))
        click(By.text(Pattern.compile("(?i)use this folder")))
        click(By.text(Pattern.compile("(?i)allow")))
        // Our next tap would go to whatever is still on screen.
        check(device.wait(Until.gone(By.pkg(PICKER)), TIMEOUT_MS)) { "The folder picker didn't close" }
    }

    private fun openRoot(root: Root) {
        click(By.desc("Show roots"))
        val roots = By.res(PICKER, "roots_list")
        when (root) {
            Root.TERMUX -> click(By.text("Termux").hasAncestor(roots))
            Root.SHARED_DOCUMENTS -> {
                // Internal storage is named after the device model.
                click(By.text(Pattern.compile(INTERNAL_STORAGE)).hasAncestor(roots))
                click(inList("Documents"))
            }
        }
    }

    private fun inList(name: String) = By.text(name).hasAncestor(By.res(PICKER, "dir_list"))

    /** Clicks [selector] once it's there; retries while the picker's animations replace it. */
    private fun click(selector: BySelector) {
        val deadline = System.currentTimeMillis() + TIMEOUT_MS
        while (true) {
            val found = device.wait(Until.findObject(selector), TIMEOUT_MS)
                ?: throw AssertionError("Not in the folder picker: $selector")
            try {
                found.click()
                return
            } catch (e: StaleObjectException) {
                if (System.currentTimeMillis() > deadline) throw e
            }
        }
    }

    private const val PICKER = "com.google.android.documentsui"
    private const val TIMEOUT_MS = 10_000L
    private const val INTERNAL_STORAGE = "(?i)(internal storage|sdk_gphone.*)"
}
