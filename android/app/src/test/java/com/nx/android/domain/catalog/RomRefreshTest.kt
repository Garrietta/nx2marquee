package com.nx.android.domain.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The kept ROM list across refreshes and scans: a union, nothing dropped on a guess. */
class RomRefreshTest {

    private fun rom(path: String) = RomFile(path, "gba", 1L)

    @Test
    fun `a folder read again adds its new games and drops only the ones known gone`() {
        val cached = listOf(rom("/s/ROMs/gba/A.gba"), rom("/s/ROMs/gba/Gone.gba"), rom("/s/Download/B.gba"))
        val read = mapOf("/s/ROMs/gba" to listOf(rom("/s/ROMs/gba/A.gba"), rom("/s/ROMs/gba/New.gba")))
        val out = RomRefresh.merge(cached, read) { p -> !p.endsWith("Gone.gba") }
        assertEquals(listOf("A.gba", "B.gba", "New.gba"), out.map { it.name })
    }

    @Test
    fun `a reading that missed a file keeps the game while its file is there`() {
        val cached = listOf(rom("/s/ROMs/gba/A.gba"), rom("/s/ROMs/gba/B.gba"))
        val out = RomRefresh.merge(cached, mapOf("/s/ROMs/gba" to emptyList())) { true }
        assertEquals(listOf("A.gba", "B.gba"), out.map { it.name })
    }

    @Test
    fun `games stay when their storage cannot be read`() {
        val cached = listOf(rom("/card/ROMs/A.gba"), rom("/s/B.gba"))
        val out = RomRefresh.merge(cached, emptyMap()) { null }
        assertEquals(cached.map { it.path }.sorted(), out.map { it.path }.sorted())
    }

    @Test
    fun `a kept game goes only when its file is known gone`() {
        val cached = listOf(rom("/s/Download/B.gba"), rom("/s/Download/C.gba"))
        val out = RomRefresh.merge(cached, emptyMap()) { p -> !p.endsWith("C.gba") }
        assertEquals(listOf("B.gba"), out.map { it.name })
    }

    @Test
    fun `a game read again takes the reading's system`() {
        val cached = listOf(RomFile("/s/ROMs/x.bin", "gb", 1L))
        val out = RomRefresh.merge(cached, mapOf("/s/ROMs" to listOf(RomFile("/s/ROMs/x.bin", "gbc", 1L)))) { true }
        assertEquals(listOf("gbc"), out.map { it.systemId })
    }

    @Test
    fun `an empty list never replaces games on a refresh that read nothing`() {
        val cached = listOf(rom("/s/A.gba"))
        assertFalse(RomRefresh.worthWriting(cached, emptyList(), readAnything = false))
        assertTrue(RomRefresh.worthWriting(cached, emptyList(), readAnything = true))
        assertFalse(RomRefresh.worthWriting(cached, cached, readAnything = true))
    }

    @Test
    fun `the folders to read again fold nested ones and skip storage roots`() {
        val games = listOf(
            rom("/s/ROMs/A.gba"), rom("/s/ROMs/gba/B.gba"), rom("/s/ROMs/nds/C.nds"),
            rom("/s/Download/D.gba"), rom("/s/E.gba"), rom("/card/F.gba"), rom("/card/Games/G.gba"),
            rom("/s/ROMs2/H.gba"),
        )
        assertEquals(
            listOf("/card/Games", "/s/Download", "/s/ROMs", "/s/ROMs2"),
            RomRefresh.folders(games, listOf("/s/", "/card")),
        )
    }

    @Test
    fun `a file under a folder nothing left is not asked for`() {
        val asked = ArrayList<String>()
        val volumes = mapOf("/storage/emulated/0/" to true, "/storage/CARD/" to false)
        fun there(path: String) = RomRefresh.there(path, listOf("/storage/emulated/0/ROMs/gba/"), volumes) { asked += it; it.endsWith("here.gba") }
        assertEquals(true, there("/storage/emulated/0/ROMs/gba/a.gba"))
        assertEquals(emptyList<String>(), asked)
        assertEquals(true, there("/storage/emulated/0/ROMs/snes/here.gba"))
        assertEquals(false, there("/storage/emulated/0/ROMs/snes/gone.gba"))
        // a card that cannot be read, or is not there: not known, so the game stays
        assertEquals(null, there("/storage/CARD/ROMs/x.gba"))
        assertEquals(null, there("/storage/OTHER/x.gba"))
        assertEquals(2, asked.size)
    }

    @Test
    fun `the home puts the games played lately first and leaves out the ones put away`() {
        val items = listOf("a", "b", "c", "d")
        assertEquals(listOf("c", "a", "b"), arranged(items, { it }, listOf("c", "gone", "a"), setOf("d")))
        assertEquals(items, arranged(items, { it }, emptyList(), emptySet()))
        assertEquals(listOf("alpha", "Beta", "gamma"), listOf("gamma", "Beta", "alpha").byTitle { it })
    }
}
