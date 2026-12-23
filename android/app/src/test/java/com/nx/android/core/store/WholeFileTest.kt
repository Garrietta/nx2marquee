package com.nx.android.core.store

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WholeFileTest {
    private fun folder(): File = File.createTempFile("whole", "").let { f -> f.delete(); f.mkdirs(); f }

    private fun parse(text: String): String? = text.takeIf { it.startsWith("ok") }

    @Test
    fun `a file that cannot be read is put aside and its backup read`() {
        val dir = folder()
        val file = File(dir, "list")
        val whole = WholeFile(file)
        assertNull(whole.read(::parse))
        assertTrue(whole.write { "ok 1" })
        assertTrue(whole.write { "ok 2" })
        assertEquals("ok 2", WholeFile(file).read(::parse))
        file.writeText("half a li")
        val after = WholeFile(file)
        assertEquals("ok 1", after.read(::parse))
        assertTrue(File(dir, "list.broken").isFile)
        // the broken file never becomes the backup
        after.write { "ok 3" }
        assertEquals("ok 1", File(dir, "list.bak").readText())
        assertEquals("ok 3", file.readText())
        dir.deleteRecursively()
    }

    @Test
    fun `a file nobody can write says so and keeps what was there`() {
        val dir = folder()
        val file = File(dir, "list")
        val whole = WholeFile(file)
        whole.write { "ok 1" }
        assertFalse(whole.write { error("no text") })
        assertEquals("ok 1", file.readText())
        dir.deleteRecursively()
    }
}
