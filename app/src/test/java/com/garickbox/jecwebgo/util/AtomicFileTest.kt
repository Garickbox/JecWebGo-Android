package com.garickbox.jecwebgo.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AtomicFileTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `writes new file and leaves no tmp`() {
        val dir = tempFolder.newFolder("atomic-new")
        val target = File(dir, "state.json")
        val tmp = File(dir, "state.json.tmp")

        writeAtomicText(target, "{\"ok\":true}\n")

        assertTrue(target.exists())
        assertEquals("{\"ok\":true}\n", target.readText())
        assertFalse(tmp.exists())
    }

    @Test
    fun `overwrites existing file atomically and leaves no tmp`() {
        val dir = tempFolder.newFolder("atomic-overwrite")
        val target = File(dir, "data.json")
        val tmp = File(dir, "data.json.tmp")
        target.writeText("old content")

        writeAtomicText(target, "новая строка")

        assertEquals("новая строка", target.readText())
        assertFalse(tmp.exists())
    }
}
