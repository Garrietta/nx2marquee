package com.nx.android.domain.discover

import org.junit.Assert.assertEquals
import org.junit.Test

/** The names the downloads are written under. */
class DiscoverFilesTest {

    @Test
    fun `a name loses what a phone's storage refuses`() {
        assertEquals("Celeste Farewell.nsp", DiscoverFiles.safeName("Celeste: Farewell?.nsp"))
        assertEquals("game.nsp", DiscoverFiles.safeName("../../etc/game.nsp"))
        assertEquals("file", DiscoverFiles.safeName("..."))
    }

    @Test
    fun `a game's folder carries its name and title ID`() {
        val game = CatalogGame("01003FC01670C000", "13 Sentinels: Aegis Rim", true, "playable", emptyList())
        assertEquals("13 Sentinels Aegis Rim [01003FC01670C000]", DiscoverFiles.gameFolderName(game))
    }

    @Test
    fun `only the dumps of a zip are taken, by their own names`() {
        val picked = DiscoverFiles.dumpsInZip(
            listOf("readme.txt", "Game/", "Game/Game [0100AAAA0000A000].nsp", "../evil.xci", "Game/game [0100aaaa0000a000].NSP"),
        )
        assertEquals(listOf("Game/Game [0100AAAA0000A000].nsp" to "Game [0100AAAA0000A000].nsp", "../evil.xci" to "evil.xci"), picked)
    }
}
