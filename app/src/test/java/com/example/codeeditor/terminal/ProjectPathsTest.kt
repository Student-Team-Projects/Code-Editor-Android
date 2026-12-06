package com.example.codeeditor.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProjectPathsTest {
    private val storage = "com.android.externalstorage.documents"
    private val termux = "com.termux.documents"

    @Test
    fun mapsSharedStorage() {
        assertEquals("/storage/emulated/0/Documents/proj", filesystemPath(storage, "primary:Documents/proj"))
        assertEquals("/storage/emulated/0", filesystemPath(storage, "primary:"))
        assertEquals("/storage/1A2B-3C4D/code", filesystemPath(storage, "1A2B-3C4D:code"))
        assertNull(filesystemPath(storage, "no-volume"))
    }

    @Test
    fun mapsTermuxHome() {
        assertEquals(TERMUX_HOME, filesystemPath(termux, TERMUX_HOME))
        assertEquals("$TERMUX_HOME/My Project", filesystemPath(termux, "$TERMUX_HOME/My Project/"))
        assertNull(filesystemPath(termux, "relative/id"))
    }

    @Test
    fun otherProvidersHaveNoPath() {
        assertNull(filesystemPath("com.google.android.apps.docs.storage", "primary:x"))
        assertNull(filesystemPath(null, "primary:x"))
    }
}
