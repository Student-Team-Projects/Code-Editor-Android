package com.example.codeeditor.e2e

import android.app.Activity
import android.view.View
import android.webkit.WebView
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.doubleClick
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.example.codeeditor.MainActivity
import com.example.codeeditor.R
import com.example.codeeditor.termux.ConnectionState
import com.example.codeeditor.termux.ExecRequest
import com.example.codeeditor.termux.OutputStream
import com.example.codeeditor.termux.TermuxSession
import com.example.codeeditor.termux.ssh.HostKeyStore
import com.example.codeeditor.termux.ssh.SshConfig
import com.example.codeeditor.termux.ssh.SshTermuxConnection
import kotlinx.coroutines.runBlocking
import org.hamcrest.Matcher
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.endsWith
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Helpers shared by the E2E tests. */
object E2e {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    /** Polls [condition] until it holds; fails with [what] after [timeoutMs]. */
    fun waitUntil(what: String, timeoutMs: Long = 10_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (runCatching(condition).getOrDefault(false)) return
            Thread.sleep(POLL_MS)
        }
        throw AssertionError("Timed out after $timeoutMs ms waiting for: $what")
    }

    fun <T> onMainSync(block: () -> T): T {
        var result: Result<T>? = null
        instrumentation.runOnMainSync { result = runCatching(block) }
        return result!!.getOrThrow()
    }

    /** The resumed activity of type [type], waiting for it to appear. */
    fun <T : Activity> resumed(type: Class<T>, timeoutMs: Long = 10_000): T {
        var found: T? = null
        waitUntil("${type.simpleName} resumed", timeoutMs) {
            found = onMainSync {
                ActivityLifecycleMonitorRegistry.getInstance()
                    .getActivitiesInStage(Stage.RESUMED)
                    .filterIsInstance(type)
                    .firstOrNull()
            }
            found != null
        }
        return found!!
    }

    /** Finishes every activity still open and waits until they're destroyed. */
    fun finishAll() {
        onMainSync {
            val monitor = ActivityLifecycleMonitorRegistry.getInstance()
            listOf(Stage.RESUMED, Stage.PAUSED, Stage.STOPPED, Stage.CREATED, Stage.STARTED)
                .flatMap { monitor.getActivitiesInStage(it) }
                .forEach { it.finish() }
        }
        waitUntil("all activities destroyed") {
            onMainSync {
                val monitor = ActivityLifecycleMonitorRegistry.getInstance()
                listOf(Stage.RESUMED, Stage.PAUSED, Stage.STOPPED, Stage.CREATED, Stage.STARTED)
                    .all { monitor.getActivitiesInStage(it).isEmpty() }
            }
        }
    }

    /** Runs [script] in the Monaco editor's WebView and returns the JSON-encoded result. */
    fun evalEditor(activity: MainActivity, script: String, timeoutMs: Long = 5_000): String? {
        val latch = CountDownLatch(1)
        var result: String? = null
        onMainSync {
            activity.findViewById<WebView>(R.id.codeView).evaluateJavascript(script) {
                result = it
                latch.countDown()
            }
        }
        latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        return result
    }

    fun waitForEditor(activity: MainActivity) =
        waitUntil("the editor loaded", 20_000) { evalEditor(activity, "!!window.editor") == "true" }

    fun setEditorText(activity: MainActivity, text: String) {
        evalEditor(activity, "window.editor.setValue(${JSONObject.quote(text)}); true")
        waitUntil("the editor shows the new text") { editorText(activity) == text }
    }

    fun editorText(activity: MainActivity): String? {
        val json = evalEditor(activity, "window.editor ? window.editor.getValue() : null") ?: return null
        if (json == "null") return null
        return JSONArray("[$json]").getString(0)
    }

    /** The project tree's entry for [name]: the Git panel's rows show file names too. */
    fun treeEntry(name: String): Matcher<View> =
        allOf(withText(endsWith(name)), isDescendantOfA(withId(R.id.ExplorerScrollLayout)))

    /**
        Opens [name] from the project tree, waiting until [opened]. The tree tells a double click by the time
        between two taps, which a busy device sometimes stretches, so it tries again.
     */
    fun openFromTree(name: String, opened: () -> Boolean) {
        repeat(OPEN_ATTEMPTS - 1) {
            onView(treeEntry(name)).perform(doubleClick())
            if (runCatching { waitUntil("$name open", OPEN_WAIT_MS, opened) }.isSuccess) return
        }
        onView(treeEntry(name)).perform(doubleClick())
        waitUntil("$name open", OPEN_WAIT_MS, opened)
    }

    /** Every test's first step: [grantAllFilesAccess] and [disableAnimations]. */
    fun prepareDevice() {
        grantAllFilesAccess()
        disableAnimations()
    }

    /**
        Grants the app all-files access, as a user would in Settings. Without it the main screen opens Settings,
        and installing the app (e.g. by connectedAndroidTest) resets it.
     */
    private fun grantAllFilesAccess() {
        val pkg = instrumentation.targetContext.packageName
        shell("appops set $pkg MANAGE_EXTERNAL_STORAGE allow")
        waitUntil("all-files access granted") { android.os.Environment.isExternalStorageManager() }
    }

    /**
        While another app's window fades out over ours (e.g. the folder picker closing), Android drops taps on our
        window as untrusted ("occlusion" in logcat), so Espresso's clicks get lost. Persists on the test emulator.
     */
    private fun disableAnimations() {
        for (scale in listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")) {
            shell("settings put global $scale 0")
        }
    }

    /** A file from `androidTest/assets/fixtures`. */
    fun fixture(path: String): String =
        instrumentation.context.assets.open("fixtures/$path").bufferedReader().use { it.readText() }

    /** An instrumentation argument (`-e name value`); fails with a hint if it's missing. */
    fun argument(name: String): String =
        InstrumentationRegistry.getArguments().getString(name)
            ?: throw AssertionError("Missing instrumentation argument $name: run scripts/test-all.sh, see docs/testing")

    /** Connects the app's shared Termux session with the credentials from scripts/e2e-setup.sh. */
    fun connectTermux() {
        val session = TermuxSession.shared
        if (session.state.value is ConnectionState.Connected) return
        val user = InstrumentationRegistry.getArguments().getString("termuxUser") ?: termuxUser()
        val config = SshConfig(username = user, password = argument("termuxPassword"))
        val hostKeys = HostKeyStore(instrumentation.targetContext)
        // Rerunning scripts/e2e-setup.sh gives sshd new host keys; checking them isn't this test's job.
        hostKeys.reset(config.host, config.port)
        val connection = SshTermuxConnection(config, hostKeys)
        runBlocking { session.connect(connection).join() }
        val state = connection.state.value
        if (state !is ConnectionState.Connected) {
            val reason = (state as? ConnectionState.Failed)?.error?.message ?: state.toString()
            throw AssertionError("Can't connect to Termux ($reason). See docs/testing/running.md")
        }
    }

    /** Runs [command] in Termux over the connection from [connectTermux]; fails unless it succeeds. Returns stdout. */
    fun termux(command: String): String {
        val connection = TermuxSession.shared.connection.value
            ?: throw AssertionError("Call connectTermux() first")
        val stdout = StringBuilder()
        val stderr = StringBuilder()
        val result = runBlocking {
            connection.exec(ExecRequest(command)) { stream, text ->
                synchronized(this@E2e) { (if (stream == OutputStream.STDOUT) stdout else stderr).append(text) }
            }
        }
        synchronized(this) {
            if (result.exitCode != 0) throw AssertionError("`$command` failed in Termux ($result): $stderr")
            return stdout.toString()
        }
    }

    /** Termux's Linux user, e.g. `u0_a192`, from its app uid. */
    private fun termuxUser(): String {
        val line = shell("pm list packages -U com.termux")
        val uid = Regex("""uid:(\d+)""").find(line)?.groupValues?.get(1)?.toInt()
            ?: throw AssertionError("Termux isn't installed: see docs/testing/termux-setup.md")
        return "u0_a${uid % 100_000 - 10_000}"
    }

    private fun shell(command: String): String =
        android.os.ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .bufferedReader().use { it.readText() }

    private const val POLL_MS = 100L
    private const val OPEN_ATTEMPTS = 3
    private const val OPEN_WAIT_MS = 5_000L
}
