package com.nx.android.domain.recomp

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FulldexGamesTest {

    private fun ds(code: String) = ByteArray(FulldexGames.HEADER).also { code.toByteArray().copyInto(it, 0x0C) }
    private fun gba(code: String) = ByteArray(FulldexGames.HEADER).also { code.toByteArray().copyInto(it, 0xAC) }

    private val list = """
        # v1.9.3: the games it plays
        nds	CPUE	Pokémon Platinum	platinum.sav	
        nds	IPKD	Pokémon HeartGold	heartgold-de.sav	beta
        nds	ADAE	Pokémon Diamond	diamond.sav	experimental
        gba	BPR	Pokémon FireRed	firered.sav	
        a line that is none
    """.trimIndent()

    @Test
    fun theListIsRead() {
        val games = FulldexGames.parse(list)
        assertEquals(4, games.size)
        assertEquals(FulldexGame("nds", "CPUE", "Pokémon Platinum", "platinum.sav", FulldexState.WELL), games[0])
        assertEquals(listOf(FulldexState.WELL, FulldexState.BETA, FulldexState.EXPERIMENTAL, FulldexState.WELL), games.map { it.state })
    }

    @Test
    fun aFileSaysWhichGameItIs() {
        val games = FulldexGames.parse(list)
        assertEquals("CPUE", FulldexGames.code("nds", ds("CPUE")))
        assertEquals("BPRE", FulldexGames.code("gba", gba("BPRE")))
        assertNull(FulldexGames.code("nds", ByteArray(FulldexGames.HEADER)))
        assertNull(FulldexGames.code("snes", ds("CPUE")))
        assertNull(FulldexGames.code("gba", ByteArray(16)))
        assertEquals("Pokémon Platinum", FulldexGames.find(games, "nds", "CPUE")?.name)
        // a GBA game in any language, and the hacks that keep its code
        assertEquals("Pokémon FireRed", FulldexGames.find(games, "gba", "BPRF")?.name)
        // a DS game only in the languages the list names
        assertNull(FulldexGames.find(games, "nds", "IPKE"))
        assertNull(FulldexGames.find(games, "gba", "AGBE"))
        assertNull(FulldexGames.find(games, "gba", "CPUE"))
    }

    /** The list as it is shipped, where the test runs in the repository. */
    @Test
    fun theShippedListReads() {
        val file = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "fulldex/gen/assets/fulldex/games.tsv") }.firstOrNull { it.isFile } ?: return
        val games = FulldexGames.parse(file.readText())
        assertTrue("${games.size} games", games.size > 50)
        assertTrue(games.all { it.save.endsWith(".sav") && it.name.startsWith("Pok\u00e9mon ") })
        assertEquals("black2.sav", FulldexGames.find(games, "nds", "IREO")?.save)
        assertEquals("emerald.sav", FulldexGames.find(games, "gba", "BPEE")?.save)
    }
}
