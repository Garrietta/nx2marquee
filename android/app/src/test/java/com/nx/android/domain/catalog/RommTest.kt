package com.nx.android.domain.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** RomM's addresses, answers, platforms and the phone's matching ROMs (org.json: run in Gradle). */
class RommTest {

    @Test
    fun `an address is the server's origin, with a scheme`() {
        assertEquals("https://romm.example.com", RommApi.origin(" https://romm.example.com/ "))
        assertEquals("https://romm.example.com", RommApi.origin("https://romm.example.com/api/docs"))
        assertEquals("https://romm.example.com", RommApi.origin("romm.example.com"))
        assertEquals("http://192.168.1.20:8080", RommApi.origin("192.168.1.20:8080"))
        assertEquals("http://nas.local", RommApi.origin("nas.local/"))
        assertEquals("http://romm.lan:3000", RommApi.origin("http://romm.lan:3000/api"))
        assertEquals("https://api.example.com", RommApi.origin("https://api.example.com"))
        assertEquals("", RommApi.origin("  "))
    }

    @Test
    fun `the API's paths`() {
        val game = RommApi.parseGame(org.json.JSONObject("""{"id":12,"fs_name":"Super Mario World (USA).sfc"}"""))!!
        assertEquals("https://r.x/api/roms/12/content/Super%20Mario%20World%20%28USA%29.sfc", RommApi.contentUrl("https://r.x", game))
        assertTrue(RommApi.romsUrl("https://r.x", 500).startsWith("https://r.x/api/roms?limit=500&offset=500&order_by=name"))
        assertTrue(RommApi.romsUrl("https://r.x", 0).contains("with_provider_metadata=false"))
        assertEquals("https://r.x/api/client-tokens/exchange", RommApi.exchangeUrl("https://r.x"))
        assertEquals("https://r.x/assets/romm/resources/roms/1/12/cover/big.png?ts=1", RommApi.coverUrl("https://r.x", "/assets/romm/resources/roms/1/12/cover/big.png?ts=1"))
        assertEquals("https://images.igdb.com/a.jpg", RommApi.coverUrl("https://r.x", "https://images.igdb.com/a.jpg"))
        assertNull(RommApi.coverUrl("https://r.x", ""))
        assertEquals("12345678", RommApi.pairCode("1234-5678 "))
        assertTrue(RommApi.isToken(" rmm_abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789"))
        assertFalse(RommApi.isToken("12345678"))
        assertFalse(RommApi.isToken("rmm_"))
    }

    @Test
    fun `a page of the ROM list`() {
        val body = """
            {"items":[
              {"id":12,"name":"Super Mario World","fs_name":"Super Mario World (USA).sfc","fs_name_no_ext":"Super Mario World (USA)",
               "fs_size_bytes":524288,"platform_id":3,"platform_slug":"snes","platform_fs_slug":"snes","platform_display_name":"Super Nintendo",
               "path_cover_small":"/assets/romm/resources/roms/3/12/cover/small.png","path_cover_large":"/assets/romm/resources/roms/3/12/cover/big.png",
               "url_cover":"https://images.igdb.com/x.jpg","has_multiple_files":false,"summary":"Mario's back."},
              {"id":40,"name":null,"fs_name":"Final Fantasy VII","fs_name_no_ext":"Final Fantasy VII","fs_size_bytes":2000000000,
               "platform_slug":"psx","platform_fs_slug":"psx","platform_display_name":"PlayStation","path_cover_large":"",
               "url_cover":null,"has_multiple_files":true},
              {"id":0,"fs_name":"bad.bin"}
            ],"total":1203,"limit":500,"offset":0,"char_index":{}}
        """.trimIndent()
        val page = RommApi.parsePage(body)!!
        assertEquals(1203, page.total)
        assertEquals(2, page.games.size)
        val smw = page.games[0]
        assertEquals("Super Mario World", smw.name)
        assertEquals("Super Mario World (USA)", smw.baseName)
        assertEquals(524288L, smw.size)
        assertEquals("/assets/romm/resources/roms/3/12/cover/big.png", smw.cover)
        assertEquals("/assets/romm/resources/roms/3/12/cover/small.png", smw.coverSmall)
        assertFalse(smw.multi)
        assertEquals("snes", smw.systemId)
        val ff7 = page.games[1]
        assertEquals("Final Fantasy VII", ff7.name) // no name: the file's
        assertNull(ff7.cover)
        assertTrue(ff7.multi)
        assertEquals("psx", ff7.systemId)
        // an older server's plain list
        assertEquals(1, RommApi.parsePage("""[{"id":5,"fs_name":"a.gba","platform_slug":"gba"}]""")!!.games.size)
        assertNull(RommApi.parsePage("<html>login</html>"))
    }

    @Test
    fun `a pairing code's token`() {
        assertEquals("rmm_abc", RommApi.parseToken("""{"id":3,"name":"Phone","scopes":["roms.read"],"raw_token":"rmm_abc","user_id":1}"""))
        assertNull(RommApi.parseToken("""{"detail":"Not Found"}"""))
    }

    private fun game(slug: String, folder: String = slug, name: String = "", file: String = "x.bin") =
        RommGame(1, "x", file, file.substringBeforeLast('.'), 0, slug, folder, name, null, null, false, null)

    @Test
    fun `RomM's platforms are the app's systems`() {
        assertEquals("md", game("genesis-slash-megadrive").systemId)
        assertEquals("gc", game("ngc").systemId)
        assertEquals("pce", game("tg16").systemId)
        assertEquals("ngpc", game("neo-geo-pocket-color").systemId)
        assertEquals("gba", game("gba").systemId)
        assertEquals("snes", game("custom", folder = "custom", name = "Super Nintendo").systemId) // by its name
        assertEquals("nds", game("unknown", folder = "", name = "", file = "Pokemon.nds").systemId) // by the extension
        assertNull(game("win", folder = "win", name = "PC (Microsoft Windows)", file = "setup.exe").systemId)
    }

    @Test
    fun `a game on the phone is found by its system and file name`() {
        val roms = listOf(
            RomFile("/sdcard/ROMs/snes/Super Mario World (USA).sfc", "snes", 1),
            RomFile("/sdcard/ROMs/psx/Final Fantasy VII/Final Fantasy VII.m3u", "psx", 1),
        )
        val index = RommMatch.index(roms)
        val smw = RommApi.parsePage("""[{"id":1,"fs_name":"super mario world (usa).sfc","platform_slug":"snes"}]""")!!.games[0]
        assertEquals(roms[0], RommMatch.localOf(smw, index))
        val ff7 = RommApi.parsePage("""[{"id":2,"fs_name":"Final Fantasy VII","platform_slug":"psx","has_multiple_files":true}]""")!!.games[0]
        assertEquals(roms[1], RommMatch.localOf(ff7, index))
        val other = RommApi.parsePage("""[{"id":3,"fs_name":"Super Mario World (USA).sfc","platform_slug":"gba"}]""")!!.games[0]
        assertNull(RommMatch.localOf(other, index)) // the same name on another system
    }

    @Test
    fun `the sign-in goes to the player's own server only`() {
        val origin = "https://romm.home:8080"
        assertTrue(RommApi.onServer(origin, "https://romm.home:8080/assets/romm/cover.png"))
        assertFalse(RommApi.onServer(origin, "https://images.igdb.com/cover.png"))
        assertFalse(RommApi.onServer(origin, "https://romm.home:80801/cover.png"))
        assertFalse(RommApi.onServer(origin, "http://romm.home:8080/cover.png"))
        assertFalse(RommApi.onServer("", "https://romm.home/cover.png"))
    }
}
