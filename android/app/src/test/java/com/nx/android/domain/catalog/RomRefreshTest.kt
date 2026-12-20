package com.nx.android.domain.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The kept ROM list across background refreshes: nothing dropped on a guess. */
class RomRefreshTest {

    private fun rom(path: String) = RomFile(path, "gba", 1L)

    @Test
    fun `a folder read again replaces its own games and keeps the rest`() {
        val cached = listOf(rom("/s/ROMs/gba/A.gba"), rom("/s/ROMs/gba/Gone.gba"), rom("/s/Download/B.gba"))
        val read = mapOf("/s/ROMs/gba" to listOf(rom("/s/ROMs/gba/A.gba"), rom("/s/ROMs/gba/New.gba")))
        val out = RomRefresh.merge(cached, read) { true }
        assertEquals(listOf("A.gba", "B.gba", "New.gba"), out.map { it.name })
    }

    @Test
    fun `games stay when their storage cannot be read`() {
        val cached = listOf(rom("/card/ROMs/A.gba"), rom("/s/B.gba"))
        // the folder on the card was not read (not in the map), and nothing can tell whether the files are there
        val out = RomRefresh.merge(cached, emptyMap()) { null }
        assertEquals(cached.map { it.path }.sorted(), out.map { it.path }.sorted())
    }

    @Test
    fun `a game outside the folders goes only when its file is known gone`() {
        val cached = listOf(rom("/s/Download/B.gba"), rom("/s/Download/C.gba"))
        val out = RomRefresh.merge(cached, emptyMap()) { p -> !p.endsWith("C.gba") }
        assertEquals(listOf("B.gba"), out.map { it.name })
    }

    @Test
    fun `a folder prefix does not catch a sibling folder`() {
        val cached = listOf(rom("/s/ROMs/gba2/X.gba"))
        val out = RomRefresh.merge(cached, mapOf("/s/ROMs/gba" to emptyList())) { true }
        assertEquals(listOf("X.gba"), out.map { it.name })
    }

    @Test
    fun `an empty list never replaces games on a refresh that read nothing`() {
        val cached = listOf(rom("/s/A.gba"))
        assertFalse(RomRefresh.worthWriting(cached, emptyList(), readAnything = false))
        assertTrue(RomRefresh.worthWriting(cached, emptyList(), readAnything = true))
        assertFalse(RomRefresh.worthWriting(cached, cached, readAnything = true))
    }
}
