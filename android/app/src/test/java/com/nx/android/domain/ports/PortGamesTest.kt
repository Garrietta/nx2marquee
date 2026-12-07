package com.nx.android.domain.ports

import com.nx.android.domain.discover.SourceFile
import com.nx.android.domain.discover.SourceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PortGamesTest {

    private fun port(
        id: String,
        game: String,
        platformId: String,
        platformName: String,
        formats: List<String> = emptyList(),
        type: String = "decomp",
        downloads: Long? = null,
    ) = Port(
        id = id, title = id, game = game, system = platformName, type = type, repo = "o/$id",
        releasesUrl = "", fileExtensions = formats, fileNameHints = hintsFromGameTitle(game, id),
        requiredDump = "", catalogId = id, catalogDownloads = downloads, platformId = platformId,
        platformName = platformName,
    )

    private val soh = port("soh", "The Legend of Zelda: Ocarina of Time", "n64", "Nintendo 64", listOf(".z64", ".n64", ".v64"), downloads = 900)
    private val sm64 = port("sm64ex", "Super Mario 64", "n64", "Nintendo 64", listOf(".z64"), downloads = 500)
    private val sm64coop = port("sm64coopdx", "Super Mario 64", "n64", "Nintendo 64", listOf(".z64"), downloads = 800)
    private val emu = port("someemu", "Some Emulator", "n64", "Nintendo 64", type = "emulator")
    private val games = groupPortsByGame(withDistinctiveHints(listOf(soh, sm64, sm64coop, emu)))

    private fun local(name: String) = SourceFile(name, SourceKind.LOCAL, "/sdcard/Download", "", "/sdcard/Download/$name", 10)
    private fun server(name: String) = SourceFile(name, SourceKind.SERVER, "s1", "Home", "http://h/files/$name", 10)

    @Test
    fun `ports of one game on one platform are one game, emulators are left out`() {
        assertEquals(listOf("Super Mario 64", "The Legend of Zelda: Ocarina of Time"), games.map { it.title })
        val mario = games.first { it.title == "Super Mario 64" }
        // the most downloaded port first
        assertEquals(listOf("sm64coopdx", "sm64ex"), mario.ports.map { it.id })
        assertEquals("n64", mario.platformId)
    }

    @Test
    fun `a rom in the port's format links to its game`() {
        val links = PortGames.linkAll(listOf(local("Legend of Zelda, The - Ocarina of Time (USA).z64")), games)
        val oot = games.first { it.title.contains("Ocarina") }
        val link = links.getValue(oot.key).single()
        assertEquals("soh", link.portId)
        assertEquals(MatchKind.DIRECT, link.kind)
    }

    @Test
    fun `a game keeps the file once, under its first port`() {
        val links = PortGames.linkAll(listOf(local("Super Mario 64 (USA).z64")), games)
        val mario = games.first { it.title == "Super Mario 64" }
        assertEquals("sm64coopdx", links.getValue(mario.key).single().portId)
    }

    @Test
    fun `the same file in two places is shown once, the phone's copy`() {
        val name = "Super Mario 64 (USA).z64"
        val links = PortGames.linkAll(listOf(server(name), local(name)), games)
        val mario = games.first { it.title == "Super Mario 64" }
        val only = links.getValue(mario.key).single()
        assertEquals(SourceKind.LOCAL, only.file.kind)
    }

    @Test
    fun `files that are not games, or are for another system, link to nothing`() {
        val links = PortGames.linkAll(
            listOf(
                local("Super Mario 64 - The Movie.mkv"),
                local("Super Mario 64 DS (USA).nds"),
                local("Super Mario 64 (GameCube).iso"),
            ),
            games,
        )
        assertTrue(links.toString(), links.isEmpty())
    }

    @Test
    fun `an archive named after the game links as an archive`() {
        val links = PortGames.linkAll(listOf(server("Super Mario 64 (USA).zip")), games)
        val mario = games.first { it.title == "Super Mario 64" }
        val link = links.getValue(mario.key).single()
        assertEquals(MatchKind.ARCHIVE_PROVISIONAL, link.kind)
        assertTrue(link.archive)
    }

    @Test
    fun `a magnet link is matched by its name alone, as Marquee does`() {
        val magnet = SourceFile(
            "Super Mario 64 (USA).zip", SourceKind.SERVER, "s1", "Home",
            "magnet:?xt=urn:btih:0123456789abcdef&dn=Super+Mario+64", null, magnet = true,
        )
        val links = PortGames.linkAll(listOf(magnet), games)
        val mario = games.first { it.title == "Super Mario 64" }
        val link = links.getValue(mario.key).single()
        assertEquals(MatchKind.ARCHIVE_PROVISIONAL, link.kind)
        assertTrue(link.file.magnet)
    }

    @Test
    fun `download folders name the game and its platform`() {
        val mario = games.first { it.title == "Super Mario 64" }
        assertEquals("Super Mario 64 (Nintendo 64)", PortGames.folderName(mario))
        assertEquals("super-mario-64--nintendo-64", mario.key)
    }
}
