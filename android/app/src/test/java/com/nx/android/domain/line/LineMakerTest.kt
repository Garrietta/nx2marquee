package com.nx.android.domain.line

import com.nx.android.domain.catalog.GameItem
import com.nx.android.domain.catalog.RomFile
import com.nx.android.domain.catalog.RommGame
import com.nx.android.domain.discover.CatalogGame
import com.nx.android.domain.discover.ContentKind
import com.nx.android.domain.discover.LinkedFile
import com.nx.android.domain.discover.MatchBy
import com.nx.android.domain.discover.SourceFile
import com.nx.android.domain.discover.SourceKind
import com.nx.android.domain.ports.MatchKind
import com.nx.android.domain.ports.Port
import com.nx.android.domain.ports.PortFileLink
import com.nx.android.domain.ports.PortFork
import com.nx.android.domain.ports.PortGame
import com.nx.android.domain.recomp.RecompState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LineMakerTest {
    private val id = "0100000000010000"
    private val celeste = CatalogGame(id, "Celeste", ported = true, status = "playable", facts = emptyList(), recomp = true)

    private fun file(name: String, kind: SourceKind = SourceKind.LOCAL) = SourceFile(name, kind, "s", "S", "/roms/$name")

    private fun dump(name: String = "Celeste.nsp", kind: SourceKind = SourceKind.LOCAL, content: ContentKind = ContentKind.BASE, archive: Boolean = false) =
        LinkedFile(file(name, kind), id, MatchBy.entries.first(), content, archive)

    private fun port(id: String) = Port(id, id, "Zelda", "N64", "recomp", "", "", requiredDump = "", platformId = "n64", platformName = "Nintendo 64")

    private val zelda = PortGame("Zelda", "Nintendo 64", listOf(port("soh")))
    private val fork = PortFork("a/b", "b", latestTag = "1", latestAssetUrl = "https://x/b.apk")

    private fun line(p: LineParts) = LineMaker.make(p, { fork }, { port, f -> "apk:${port.id}:${f.latestTag}" })
    private fun LineParts.only(): LineGame = line(this).shelves.flatMap { it.second.games }.single()

    @Test
    fun `a Switch game walks the line from no file to built`() {
        val p = LineParts(switchGames = listOf(celeste))
        assertEquals(Stop.ALL to Verb.LOOK, p.only().let { it.stop to it.verb })
        // only an update: still no copy of the game
        assertEquals(Stop.ALL, p.copy(links = mapOf(id to listOf(dump(content = ContentKind.UPDATE)))).only().stop)
        val away = p.copy(links = mapOf(id to listOf(dump(kind = SourceKind.SERVER))))
        assertEquals(Stop.STEP to Verb.GET, away.only().let { it.stop to it.verb })
        val coming = away.copy(moving = setOf(dump(kind = SourceKind.SERVER).file.key)).only()
        assertEquals(Stop.COMING to Verb.STOP, coming.let { it.stop to it.verb })
        assertEquals(Busy.DOWNLOAD + dump(kind = SourceKind.SERVER).file.key, coming.busy)
        val here = p.copy(links = mapOf(id to listOf(dump(kind = SourceKind.SERVER), dump())))
        assertEquals(Shelves.BUILD to Verb.BUILD, here.only().let { it.shelf to it.verb })
        assertEquals(dump(), (here.only().item as LineItem.Switch).link)
        // an archive has to be unpacked first
        assertEquals(Verb.GET, p.copy(links = mapOf(id to listOf(dump("Celeste.zip", archive = true)))).only().verb)
        assertEquals(Verb.STOP, here.copy(builds = listOf(id to RecompState.RUNNING)).only().verb)
        assertEquals(Verb.AGAIN, here.copy(builds = listOf(id to RecompState.STOPPED)).only().verb)
        assertEquals(Verb.OPEN, here.copy(porting = id).only().verb)
        assertEquals(true, line(here.copy(built = setOf(id))).isEmpty)
    }

    @Test
    fun `a port asks for its app when the file is here, and for the file when it is not`() {
        val p = LineParts(portGames = listOf(zelda))
        assertEquals(Stop.ALL, p.only().stop)
        fun link(kind: SourceKind) = PortFileLink(file("zelda.z64", kind), "soh", MatchKind.entries.first())
        assertEquals(Verb.GET, p.copy(portLinks = mapOf(zelda.key to listOf(link(SourceKind.SERVER)))).only().verb)
        val here = p.copy(portLinks = mapOf(zelda.key to listOf(link(SourceKind.LOCAL))))
        assertEquals(Shelves.APPS to Verb.INSTALL, here.only().let { it.shelf to it.verb })
        assertEquals(Busy.DOWNLOAD + "apk:soh:1", here.copy(moving = setOf("apk:soh:1")).only().busy)
        // with the app it is one of the player's games: it is not said twice
        assertEquals(true, line(here.copy(installed = setOf("soh"))).isEmpty)
    }

    @Test
    fun `the server's games stand by console until they are here`() {
        fun game(id: Long, name: String, slug: String) = RommGame(id, name, "$name.$slug", name, 1, slug, slug, slug, null, null, false, null)
        val server = listOf(game(1, "Moss", "gba"), game(2, "Fern", "gba"), game(3, "Ivy", "zzz"))
        val p = LineParts(server = server)
        val shelf = line(p).shelves.single()
        assertEquals(Stop.STEP to (Shelves.SERVER + "gba"), shelf.first to shelf.second.id)
        assertEquals(listOf("Fern", "Moss"), shelf.second.games.map { it.title })
        // found here by its name, or downloaded under another one
        val rom = GameItem.Rom(RomFile("/ROMs/gba/Moss.gba", "gba", 1))
        assertEquals(listOf("romm:2"), line(p.copy(mine = listOf(rom))).stops.last().shelves.single().games.map { it.key })
        val other = GameItem.Rom(RomFile("/ROMs/gba/other.gba", "gba", 1))
        assertEquals(listOf("romm:1"), line(p.copy(mine = listOf(other), fromServer = mapOf(2L to other.rom.path))).stops.last().shelves.single().games.map { it.key })
        assertEquals(listOf("rom:/x"), LineMaker.readyKeys(line(p).shelves[0].second.games[0], mapOf(2L to "/x")))
    }

    @Test
    fun `what the player put away stays off the line, and turned off systems with it`() {
        val rom = GameItem.Rom(RomFile("/ROMs/gba/Moss.gba", "gba", 1))
        assertEquals(true, line(LineParts(mine = listOf(rom), lately = listOf(rom.key), hidden = setOf(rom.key))).isEmpty)
        assertEquals(true, line(LineParts(switchGames = listOf(celeste), portGames = listOf(zelda), systems = mapOf("switch" to false, "n64" to false))).isEmpty)
        // a game with a file is the player's business whatever the systems
        assertEquals(Stop.STEP, LineParts(switchGames = listOf(celeste), links = mapOf(id to listOf(dump())), systems = mapOf("switch" to false)).only().stop)
    }

    @Test
    fun `the engine's own list adds only what is built`() {
        assertEquals(true, line(LineParts(mine = listOf(GameItem.Peanuts(id, "Celeste", ready = false)))).isEmpty)
        val both = line(LineParts(mine = listOf(GameItem.Peanuts(id, "Celeste", ready = true), GameItem.Built("0100000000020000", "Moss")))).shelves.single()
        assertEquals(Shelves.SWITCH, both.second.id)
        assertEquals(2, both.second.games.size)
        assertNull(both.second.games.firstOrNull { it.verb != Verb.PLAY })
    }
}
