package com.nx.android.domain.ports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnginePortsTest {

    private val ports = EnginePorts.ports()

    /** The games [name] is tied to, among the two apps' own. */
    private fun of(name: String): List<String> = ports.filter { PortMatcher.matchKind(name, it) == MatchKind.DIRECT }.map { it.game }

    @Test
    fun aDumpIsTiedToItsOwnGameOnly() {
        assertEquals(listOf("Mario Kart World"), of("Mario Kart World.nup"))
        assertEquals(listOf("Donkey Kong Bananza"), of("dump [040074A01BF12000][v0].nx"))
        assertEquals(listOf("Pokémon X"), of("Pokemon X (USA) (En,Ja,Fr,De,Es,It,Ko).3ds"))
        assertEquals(listOf("Pokémon Y"), of("Pokémon Y.cci"))
        assertEquals(listOf("Pokémon Omega Ruby"), of("Pokemon Omega Ruby (Europe).3ds"))
        assertEquals(listOf("Pokémon Ultra Sun"), of("pokemon ultra sun.3ds"))
        assertEquals(listOf("Pokémon Alpha Sapphire"), of("000400000011C500.3ds"))
        assertEquals(listOf("Star Fox"), of("Star Fox.nup"))
    }

    @Test
    fun aGameOfTheFirstSwitchIsNotItsSwitch2Edition() {
        assertEquals(emptyList<String>(), of("Kirby and the Forgotten Land.nup"))
        assertEquals(emptyList<String>(), of("Super Mario Odyssey.nup"))
        assertEquals(emptyList<String>(), of("Sonic Frontiers.nup"))
        assertEquals(listOf("Super Mario Odyssey – Nintendo Switch 2 Edition"), of("Super Mario Odyssey - Nintendo Switch 2 Edition.nup"))
    }

    @Test
    fun anotherGameOrAnotherFormatIsNotTied() {
        assertEquals(emptyList<String>(), of("Pokemon Sun.3ds"))
        assertEquals(emptyList<String>(), of("Pokemon X.cia"))
        assertEquals(emptyList<String>(), of("Mario Kart World.xci"))
        assertEquals(emptyList<String>(), of("Star Fox 64 3D.3ds"))
    }

    @Test
    fun everyGameHasItsOwnIdAndPattern() {
        assertEquals(ports.size, ports.distinctBy { it.id }.size)
        assertEquals(ports.size, ports.distinctBy { gameKey(it.game, it.platformName) }.size)
        for (p in ports) assertTrue(p.id, Regex(p.fileNameRegex!!, RegexOption.IGNORE_CASE).pattern.isNotEmpty())
    }

    @Test
    fun theCatalogsRowOfTheSameGameGivesItsArtAndGoes() {
        fun port(id: String, game: String, platform: String) = Port(
            id = id, title = game, game = game, system = platform, type = "recomp", repo = "", releasesUrl = "",
            requiredDump = "", platformId = platform, coverArtUrl = "cover:$id",
        )
        val merged = EnginePorts.merge(listOf(port("a", "Pokopia", "switch2"), port("b", "Star Fox", "snes"), port("c", "Another", "switch2")))
        assertEquals(ports.size + 2, merged.size)
        assertEquals("cover:a", merged.first { it.game == "Pokémon Pokopia" }.coverArtUrl)
        assertEquals("", merged.first { it.engine == EnginePorts.BANANA && it.game == "Star Fox" }.coverArtUrl)
    }

    @Test
    fun aNewerFulldexIsTheOneOffered() {
        val newer = EnginePorts.FULLDEX_RELEASE.copy(latestTag = "v9")
        assertTrue(EnginePorts.ports(newer).filter { it.engine == EnginePorts.FULLDEX }.all { it.forks.single().latestTag == "v9" })
    }
}
