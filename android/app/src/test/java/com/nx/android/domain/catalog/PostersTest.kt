package com.nx.android.domain.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The posters' name matching, the card's crop and the services' answers (org.json: run in Gradle). */
class PostersTest {

    @Test
    fun `the same game matches whatever its case, marks, brackets and edition`() {
        assertTrue(PosterNames.matches("Stardew Valley", "Stardew Valley"))
        assertTrue(PosterNames.matches("stardew valley", "Stardew Valley™"))
        assertTrue(PosterNames.matches("Pokemon Red", "Pokémon Red"))
        assertTrue(PosterNames.matches("Super Mario World (USA)", "Super Mario World"))
        assertTrue(PosterNames.matches("The Witcher 3", "Witcher 3"))
        assertTrue(PosterNames.matches("Dead Cells", "Dead Cells: Definitive Edition"))
        assertTrue(PosterNames.matches("Okami", "Okami HD"))
        assertTrue(PosterNames.matches("Death Stranding", "DEATH STRANDING DIRECTOR'S CUT"))
        assertTrue(PosterNames.matches("Ori & the Blind Forest", "Ori and the Blind Forest"))
    }

    @Test
    fun `a different game does not match`() {
        assertFalse(PosterNames.matches("Minecraft", "Minecraft Dungeons"))
        assertFalse(PosterNames.matches("Hollow Knight", "Hollow Knight: Silksong"))
        assertFalse(PosterNames.matches("DOOM", "DOOM Eternal"))
        assertFalse(PosterNames.matches("", "Anything"))
        assertFalse(PosterNames.matches("Remastered", "HD"))
    }

    @Test
    fun `a 2 by 3 poster loses a little of its width and is kept 1024 tall`() {
        // the art window under the case's banner
        assertEquals(0.6406f, PosterShape.RATIO, 0.0005f)
        assertEquals(656, PosterShape.WIDTH)
        // Steam's large library poster (1200 x 1800): the sides are trimmed, the height kept
        val (cw, ch) = PosterShape.crop(1200, 1800)
        assertEquals(1153, cw)
        assertEquals(1800, ch)
        assertEquals(656 to 1024, PosterShape.kept(cw, ch))
        // SteamGridDB's 600 x 900 grid is smaller than the card: trimmed, never enlarged
        assertEquals(577 to 900, PosterShape.crop(600, 900))
        assertEquals(577 to 900, PosterShape.kept(577, 900))
        // a tall image keeps its width and loses some height
        assertEquals(500 to 781, PosterShape.crop(500, 1000))
    }

    @Test
    fun `the Steam store gives its games, and the library poster's addresses`() {
        val body = """
            {"total":3,"items":[
              {"type":"app","name":"Stardew Valley","id":413150,"tiny_image":"https://x/capsule.jpg"},
              {"type":"sub","name":"A bundle","id":1},
              {"type":"app","name":"Stardew Valley Soundtrack","id":414330}]}
        """.trimIndent()
        assertEquals(
            listOf(SteamStore.App(413150, "Stardew Valley"), SteamStore.App(414330, "Stardew Valley Soundtrack")),
            SteamStore.parseSearch(body),
        )
        assertEquals(emptyList<SteamStore.App>(), SteamStore.parseSearch("not json"))
        assertTrue(SteamStore.posterUrls(413150).first().endsWith("/apps/413150/library_600x900_2x.jpg"))
        assertTrue(SteamStore.thumbUrl(413150).endsWith("/apps/413150/library_600x900.jpg"))
        assertTrue(SteamStore.searchUrl("Ori & the Blind Forest").contains("term=Ori%20%26%20the%20Blind%20Forest&"))
    }

    @Test
    fun `SteamGridDB gives its games and their portrait grids`() {
        assertEquals(
            listOf(SteamGridPosters.Game(5248, "Stardew Valley")),
            SteamGridPosters.parseGames("""{"success":true,"data":[{"id":5248,"name":"Stardew Valley"},{"id":0,"name":""}]}"""),
        )
        assertEquals(
            listOf(
                SteamGridPosters.Grid("https://cdn2.steamgriddb.com/grid/a.png", "https://cdn2.steamgriddb.com/thumb/a.jpg"),
                SteamGridPosters.Grid("https://cdn2.steamgriddb.com/grid/b.png", "https://cdn2.steamgriddb.com/grid/b.png"),
            ),
            SteamGridPosters.parseGrids(
                """{"data":[{"id":1,"url":"https://cdn2.steamgriddb.com/grid/a.png","thumb":"https://cdn2.steamgriddb.com/thumb/a.jpg"},
                   {"id":2,"url":"https://cdn2.steamgriddb.com/grid/b.png"},{"id":3,"url":""}]}""",
            ),
        )
        val url = SteamGridPosters.gridsUrl(5248)
        assertTrue(url.contains("/grids/game/5248?dimensions=600x900&types=static"))
        assertTrue(url.contains("nsfw=false&humor=false"))
    }
}
