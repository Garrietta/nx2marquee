package com.nx.android.domain.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The services' answers, as their documented JSON shapes (org.json: run in Gradle). */
class ArtSourcesTest {

    @Test
    fun `a ScreenScraper game gives its US box, English synopsis, year, genre and publisher`() {
        val body = """
            {"response":{"jeu":{"id":"1234",
              "synopsis":[{"langue":"fr","text":"Le jeu"},{"langue":"en","text":"The game"}],
              "editeur":{"id":"3","text":"Nintendo"},
              "genres":[{"noms":[{"langue":"fr","text":"Plateforme"},{"langue":"en","text":"Platform"}]}],
              "dates":[{"region":"jp","text":"1994-03-19"},{"region":"us","text":"1994-04-18"}],
              "medias":[{"type":"ss","region":"wor","url":"https://x/ss.png"},
                        {"type":"box-2D","region":"jp","url":"https://x/box-jp.png"},
                        {"type":"box-2D","region":"us","url":"https://x/box-us.png"}]}}}
        """.trimIndent()
        val a = ScreenScraper.parse(body)!!
        assertEquals("https://x/box-us.png", a.coverUrl)
        assertEquals("The game", a.synopsis)
        assertEquals("1994", a.year)
        assertEquals("Platform", a.genre)
        assertEquals("Nintendo", a.publisher)
        assertNull(ScreenScraper.parse("""{"response":{}}"""))
        assertNull(ScreenScraper.parse("Erreur : Rom/Iso/Dossier non trouvée !"))
    }

    @Test
    fun `the ScreenScraper address carries the developer and the player`() {
        val url = ScreenScraper.jeuInfosUrl(ScreenScraper.Auth("dev", "pw", "me", "p&ss"), 4, "Super Metroid (USA).sfc", 3145728)
        assertTrue(url.contains("devid=dev&devpassword=pw&softname=nx2marquee"))
        assertTrue(url.contains("&ssid=me&sspassword=p%26ss"))
        assertTrue(url.contains("&systemeid=4&romnom=Super%20Metroid%20%28USA%29.sfc&romtaille=3145728"))
    }

    @Test
    fun `a TheGamesDB answer gives the front box with its base address`() {
        val body = """
            {"data":{"count":1,"games":[{"id":136,"game_title":"Super Metroid","release_date":"1994-03-19","overview":"Samus returns."}]},
             "include":{"boxart":{"base_url":{"original":"https://cdn.thegamesdb.net/images/original/"},
               "data":{"136":[{"type":"boxart","side":"back","filename":"boxart/back/136-1.jpg"},
                              {"type":"boxart","side":"front","filename":"boxart/front/136-1.jpg"}]}}}}
        """.trimIndent()
        val a = TheGamesDb.parse(body)!!
        assertEquals("https://cdn.thegamesdb.net/images/original/boxart/front/136-1.jpg", a.coverUrl)
        assertEquals("1994", a.year)
        assertEquals("Samus returns.", a.synopsis)
        assertNull(TheGamesDb.parse("""{"data":{"count":0,"games":[]}}"""))
    }

    @Test
    fun `SteamGridDB gives a game id, then a grid`() {
        assertEquals(5248, SteamGridDb.parseSearch("""{"success":true,"data":[{"id":5248,"name":"Stardew Valley"}]}"""))
        assertNull(SteamGridDb.parseSearch("""{"success":true,"data":[]}"""))
        assertEquals("https://cdn2.steamgriddb.com/grid/a.png", SteamGridDb.parseGrid("""{"data":[{"id":1,"url":"https://cdn2.steamgriddb.com/grid/a.png"}]}"""))
    }
}
