package com.nx.android.domain.ports

import com.nx.android.domain.recomp.PocketGames
import com.nx.android.domain.recomp.Swap2Games
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnginePortsTest {

    private val ports = EnginePorts.ports()

    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "pocket/gen/assets/pocket").isDirectory }

    /** The games the engines in the app have on their own lists, as they are shipped. */
    private val here = EnginePorts.here(
        Swap2Games.parse(File(root, "swap2/gen/assets/swap2/games.tsv").readText()),
        PocketGames.parse(File(root, "pocket/gen/assets/pocket/games.tsv").readText()),
    )

    /** The games [name] is tied to, among those built in the app. */
    private fun ofHere(name: String): List<String> = here.filter { PortMatcher.matchKind(name, it) == MatchKind.DIRECT }.map { it.game }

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
    fun aDumpIsTiedToTheGameBuiltInTheApp() {
        assertEquals(listOf("Pokémon Sun"), ofHere("Pokemon Sun (USA) (En,Ja,Fr,De,Es,It,Ko).3ds"))
        assertEquals(listOf("Pokémon Ultra Sun"), ofHere("Pokemon Ultra Sun (Europe).cci"))
        assertEquals(listOf("The Legend of Zelda: Majora's Mask 3D"), ofHere("Legend of Zelda, The - Majora's Mask 3D (USA).cia"))
        assertEquals(listOf("The Legend of Zelda: Ocarina of Time 3D"), ofHere("Legend of Zelda, The - Ocarina of Time 3D (Europe) (Rev 1).3ds"))
        assertEquals(
            listOf("Mario & Luigi: Bowser's Inside Story + Bowser Jr.'s Journey"),
            ofHere("Mario & Luigi - Bowsers Inside Story + Bowser Jrs Journey (USA).3ds").ifEmpty { ofHere("Mario & Luigi - Bowser's Inside Story + Bowser Jr.'s Journey (USA).3ds") },
        )
        assertEquals(listOf("Mario Kart 7"), ofHere("0004000000030800 Mario Kart 7 (CTR-P-AMKE) (U).3ds"))
        assertEquals(listOf("Animal Crossing: New Leaf"), ofHere("0004000000086300.cia"))
        assertEquals(listOf("Super Smash Bros. for Nintendo 3DS"), ofHere("Super Smash Bros. for 3DS (USA).3ds"))
        assertEquals(listOf("Mario Kart World"), ofHere("Mario Kart World.nup"))
        assertEquals(listOf("The Duskbloods Network Test"), ofHere("The Duskbloods Network Test [0400D1D02399A000].nup"))
    }

    @Test
    fun aSequelOrAnUpdateIsNotTheGame() {
        assertEquals(listOf("Yo-kai Watch"), ofHere("Yo-kai Watch (USA) (Rev 2).3ds"))
        assertEquals(listOf("Yo-kai Watch 2: Fleshy Souls"), ofHere("Yo-kai Watch 2 - Fleshy Souls (USA).3ds"))
        assertEquals(emptyList<String>(), ofHere("Yo-kai Watch 3 (USA).3ds"))
        assertEquals(listOf("Project X Zone 2"), ofHere("Project X Zone 2 (USA).3ds"))
        assertEquals(listOf("BoxBoy!"), ofHere("BoxBoy! (USA) (eShop).cia"))
        assertEquals(emptyList<String>(), ofHere("Mario Kart 7 (USA) (Update).cia"))
        assertEquals(emptyList<String>(), ofHere("Pokemon X.zip"))
    }

    @Test
    fun everyGameOfTheListsIsFoundByItsOwnName() {
        assertTrue("${here.size}", here.size > 150)
        for (port in here) {
            val extension = if (port.engine == EnginePorts.N3DS) ".3ds" else ".nup"
            assertEquals(port.game, listOf(port.game), ofHere(port.game.replace(": ", " - ") + " (USA)" + extension))
        }
    }

    @Test
    fun theGameBuiltInTheAppComesFirstAndIsOneWithTheOtherApps() {
        val games = groupPortsByGame(EnginePorts.merge(emptyList(), here = here))
        assertEquals(games.size, games.distinctBy { it.key }.size)
        assertEquals(here.size, here.distinctBy { it.id }.size)
        fun titles(game: String) = games.single { it.title == game }.ports.map { it.title }
        assertEquals(listOf("Marquee", "Pokémon FullDex"), titles("Pokémon X"))
        assertEquals(listOf("Marquee", "Banana Native"), titles("Donkey Kong Bananza"))
        assertEquals(listOf("Marquee", "Banana Native"), titles("Pokémon Pokopia"))
        assertEquals(listOf("Marquee"), titles("Animal Crossing: New Leaf"))
        // every game Banana Native has under an ID of the engine's list is one with ours, not a second row
        val ids = here.filter { it.engine == EnginePorts.SWITCH2 }.map { it.engineGame }.toSet()
        for (g in games) if (g.ports.any { it.engine == EnginePorts.BANANA && it.engineGame in ids }) assertEquals(g.title, 2, g.ports.size)
    }

    @Test
    fun aFileIsPairedWithTheGameBuiltInTheApp() {
        val games = groupPortsByGame(EnginePorts.merge(emptyList(), here = here))
        fun file(name: String) = com.nx.android.domain.discover.SourceFile(
            name = name, location = "/sdcard/ROMs/3ds/$name", kind = com.nx.android.domain.discover.SourceKind.LOCAL, sourceId = "local", sourceName = "", sizeBytes = 1,
        )
        val links = PortGames.linkAll(listOf(file("Kirby - Triple Deluxe (USA).3ds"), file("0004000000086300.cia"), file("Notes.txt")), games)
        assertEquals(setOf(gameKey("Kirby: Triple Deluxe", "Nintendo 3DS"), gameKey("Animal Crossing: New Leaf", "Nintendo 3DS")), links.keys)
    }

    @Test
    fun aNewerFulldexIsTheOneOffered() {
        val newer = EnginePorts.FULLDEX_RELEASE.copy(latestTag = "v9")
        assertTrue(EnginePorts.ports(newer).filter { it.engine == EnginePorts.FULLDEX }.all { it.forks.single().latestTag == "v9" })
    }
}
