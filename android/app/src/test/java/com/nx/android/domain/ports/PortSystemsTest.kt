package com.nx.android.domain.ports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PortSystemsTest {

    @Test
    fun `the makers are told apart by id and by name`() {
        assertEquals(SystemFamily.NINTENDO, PortSystems.family("n64", "Nintendo 64"))
        assertEquals(SystemFamily.NINTENDO, PortSystems.family("switch"))
        assertEquals(SystemFamily.NINTENDO, PortSystems.family("gba", "Game Boy Advance"))
        assertEquals(SystemFamily.NINTENDO, PortSystems.family("odd-id", "Nintendo GameCube"))
        assertEquals(SystemFamily.PLAYSTATION, PortSystems.family("ps2", "PlayStation 2"))
        assertEquals(SystemFamily.PLAYSTATION, PortSystems.family("psx", "Sony PlayStation"))
        assertEquals(SystemFamily.PLAYSTATION, PortSystems.family("psp", "PlayStation Portable"))
        assertEquals(SystemFamily.XBOX, PortSystems.family("xbox", "Xbox"))
        assertEquals(SystemFamily.XBOX, PortSystems.family("x360", "Xbox 360"))
        assertEquals(SystemFamily.OTHER, PortSystems.family("pc", "PC"))
        assertEquals(SystemFamily.OTHER, PortSystems.family("genesis", "Sega Genesis"))
        assertEquals(SystemFamily.OTHER, PortSystems.family("dos", "MS-DOS"))
    }

    @Test
    fun `by default Nintendo, the PlayStation consoles and Xbox are shown, nothing else`() {
        for ((id, name) in listOf("n64" to "Nintendo 64", "3ds" to "Nintendo 3DS", "wiiu" to "Wii U", "switch" to "Switch",
            "ps1" to "PlayStation", "ps2" to "PlayStation 2", "ps3" to "PlayStation 3", "ps4" to "PlayStation 4",
            "ps5" to "PlayStation 5", "xbox" to "Xbox", "x360" to "Xbox 360")) {
            assertTrue("$id shown", PortSystems.shownByDefault(id, name))
        }
        for ((id, name) in listOf("psp" to "PlayStation Portable", "vita" to "PlayStation Vita", "pc" to "PC",
            "dreamcast" to "Sega Dreamcast", "dos" to "MS-DOS")) {
            assertFalse("$id hidden", PortSystems.shownByDefault(id, name))
        }
    }

    @Test
    fun `the player's choice wins over the default, both ways`() {
        val choices = mapOf("n64" to false, "pc" to true)
        assertFalse(PortSystems.shown("n64", "Nintendo 64", choices))
        assertTrue(PortSystems.shown("pc", "PC", choices))
        assertTrue(PortSystems.shown("xbox", "Xbox", choices))
        assertFalse(PortSystems.shown("psp", "PlayStation Portable", choices))
    }

    @Test
    fun `a game is listed under its first word, not its marks or its article`() {
        assertEquals("splosion man", PortSystems.sortName("'Splosion Man"))
        assertEquals("legend of zelda: majora's mask", PortSystems.sortName("The Legend of Zelda: Majora's Mask"))
        assertEquals("007: nightfire", PortSystems.sortName("007: NightFire"))
        assertEquals("...", PortSystems.sortName("..."))
    }

    @Test
    fun `short names for the cards' bands`() {
        assertEquals("N64", PortSystems.shortName("n64", "Nintendo 64"))
        assertEquals("PS2", PortSystems.shortName("ps2", "PlayStation 2"))
        assertEquals("XBOX", PortSystems.shortName("xbox", "Xbox"))
        assertEquals("ATARI 2600", PortSystems.shortName("a2600", "Atari 2600"))
        assertEquals("SEGACD", PortSystems.shortName("segacd", "Sega Mega-CD and Sega CD"))
    }

    @Test
    fun `settings lists Nintendo, then PlayStation, then Xbox, then the rest`() {
        val systems = listOf("pc" to "PC", "xbox" to "Xbox", "ps2" to "PlayStation 2", "n64" to "Nintendo 64", "3ds" to "Nintendo 3DS")
        assertEquals(listOf("3ds", "n64", "ps2", "xbox", "pc"), PortSystems.ordered(systems, { it.first }, { it.second }).map { it.first })
    }

    private fun port(id: String, hero: String = "", logo: String = "", shot: String = "", cover: String = "") = Port(
        id = id, title = id, game = id, system = "N64", type = "recomp", repo = "o/$id", releasesUrl = "",
        requiredDump = "", heroArtUrl = hero, logoArtUrl = logo, screenshotUrl = shot, coverArtUrl = cover,
    )

    @Test
    fun `SteamGridDB images have small copies`() {
        assertEquals(
            "https://cdn2.steamgriddb.com/hero_thumb/25fa2d39.jpg",
            StoreArt.thumb("https://cdn2.steamgriddb.com/hero/25fa2d39.png"),
        )
        assertEquals("https://cdn2.steamgriddb.com/thumb/958c6e52.jpg", StoreArt.thumb("https://cdn2.steamgriddb.com/grid/958c6e52.png"))
        assertEquals("https://cdn2.steamgriddb.com/logo_thumb/abc.png", StoreArt.thumb("https://cdn2.steamgriddb.com/logo/abc.png"))
        assertNull(StoreArt.thumb("https://images.igdb.com/igdb/image/upload/t_screenshot_big/sckeb7.jpg"))
        assertNull(StoreArt.thumb("https://cdn2.steamgriddb.com/icon/abc.png"))
    }

    @Test
    fun `a card takes the key art with its logo, else a screenshot, else the box`() {
        val hero = "https://cdn2.steamgriddb.com/hero/h.png"
        val logo = "https://cdn2.steamgriddb.com/logo/l.png"
        val shot = "https://images.igdb.com/igdb/image/upload/t_screenshot_big/s.jpg"
        val cover = "https://cdn2.steamgriddb.com/grid/c.png"
        val full = StoreArt.forGame(PortGame("G", "N64", listOf(port("a"), port("b", hero, logo, shot, cover))))
        assertEquals("https://cdn2.steamgriddb.com/hero_thumb/h.jpg", full.pictureKey)
        assertEquals(listOf("https://cdn2.steamgriddb.com/hero_thumb/h.jpg", hero, shot, "https://cdn2.steamgriddb.com/thumb/c.jpg", cover), full.picture)
        assertEquals(listOf("https://cdn2.steamgriddb.com/logo_thumb/l.png", logo), full.logo)

        val shotOnly = StoreArt.forGame(PortGame("G", "N64", listOf(port("a", shot = shot, logo = logo))))
        assertEquals(listOf(shot), shotOnly.picture)
        assertEquals(logo, shotOnly.logo.last())

        val box = StoreArt.forGame(PortGame("G", "N64", listOf(port("a", cover = cover, logo = logo))))
        assertEquals(cover, box.picture.last())
        assertTrue(box.logo.isEmpty())

        val none = StoreArt.forGame(PortGame("G", "N64", listOf(port("a"))))
        assertEquals("", none.pictureKey)
    }
}
