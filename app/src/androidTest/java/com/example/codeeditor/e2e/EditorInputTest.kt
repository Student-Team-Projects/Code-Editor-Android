package com.example.codeeditor.e2e

import android.content.ClipData
import android.content.ClipboardManager
import android.webkit.WebView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.example.codeeditor.MainActivity
import com.example.codeeditor.R
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Real taps and swipes on the editor page, as a touch-only user makes them. */
@RunWith(AndroidJUnit4::class)
class EditorInputTest {
    private val device get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private lateinit var main: MainActivity

    @Before
    fun setUp() {
        E2e.prepareDevice()
        ActivityScenario.launch(MainActivity::class.java)
        main = E2e.resumed(MainActivity::class.java)
        E2e.waitForEditor(main)
    }

    @After
    fun tearDown() = E2e.finishAll()

    @Test
    fun theToolbarUndoesRedoesAndPastes() {
        E2e.setEditorText(main, "abc")
        // An undoable edit, unlike setValue.
        E2e.evalEditor(main, "editor.executeEdits('e2e', [{ range: new monaco.Range(1, 4, 1, 4), text: 'def' }]); true")
        E2e.waitUntil("the edit") { E2e.editorText(main) == "abcdef" }

        tapToolbar("Undo")
        E2e.waitUntil("the edit undone") { E2e.editorText(main) == "abc" }
        tapToolbar("Redo")
        E2e.waitUntil("the edit redone") { E2e.editorText(main) == "abcdef" }

        E2e.onMainSync {
            main.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("e2e", "XYZ"))
        }
        tapToolbar("Select All")
        tapToolbar("Paste")
        E2e.waitUntil("the clipboard pasted over the selection") { E2e.editorText(main) == "XYZ" }
    }

    @Test
    fun aFingerSwipeScrollsWithoutSelecting() {
        E2e.setEditorText(main, (1..400).joinToString("\n") { "line $it of a long file" })
        E2e.evalEditor(main, "editor.setPosition({ lineNumber: 1, column: 1 }); editor.setScrollTop(0); true")

        val (x, top) = pageToScreen(300.0, 120.0)
        val bottom = pageToScreen(300.0, 420.0).second
        device.swipe(x, bottom, x, top, 20)
        device.swipe(x, bottom, x, top, 20)

        E2e.waitUntil("the editor scrolled") { E2e.evalEditor(main, "editor.getScrollTop() > 0") == "true" }
        Thread.sleep(SETTLE_MS)
        assertEquals("the selection after two swipes", "true", E2e.evalEditor(main, "editor.getSelection().isEmpty()"))
    }

    /** Taps the page's toolbar button labelled [label] where it is on the screen. */
    private fun tapToolbar(label: String) {
        val json = E2e.evalEditor(
            main,
            """(() => {
                const button = [...document.querySelectorAll('#toolbar button')].find(b => b.textContent === '$label');
                if (!button || button.offsetParent === null) return null;
                const r = button.getBoundingClientRect();
                return [r.left + r.width / 2, r.top + r.height / 2];
            })()"""
        )
        check(json != null && json != "null") { "No visible \"$label\" button in the editor's toolbar" }
        val (x, y) = JSONArray(json).let { it.getDouble(0) to it.getDouble(1) }
        val (screenX, screenY) = pageToScreen(x, y)
        device.click(screenX, screenY)
    }

    /** Converts CSS pixels in the editor page to screen pixels. */
    private fun pageToScreen(x: Double, y: Double): Pair<Int, Int> = E2e.onMainSync {
        val webView = main.findViewById<WebView>(R.id.codeView)
        val origin = IntArray(2).also { webView.getLocationOnScreen(it) }
        val density = main.resources.displayMetrics.density
        Pair(origin[0] + (x * density).toInt(), origin[1] + (y * density).toInt())
    }

    private companion object {
        /** Long enough for a late pointermove after the swipe. */
        const val SETTLE_MS = 500L
    }
}
