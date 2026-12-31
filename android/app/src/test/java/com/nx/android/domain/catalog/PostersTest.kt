package com.nx.android.domain.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun `a web picture is kept only when it is portrait and a poster's size`() {
        assertTrue(WebImages.good(1000, 1500))
        assertTrue(WebImages.good(600, 900))
        assertFalse(WebImages.good(400, 600))       // too small for a card
        assertFalse(WebImages.good(1080, 2340))     // a phone screenshot
        assertFalse(WebImages.good(1500, 1500))     // square
        assertFalse(WebImages.good(1920, 1080))     // landscape
        assertTrue(WebImages.keep(WebImages.Image("u", "t", "", 0, 0)))   // no size given: the engine's filter stands
        assertEquals("Moonlight game streaming poster", WebImages.query("Moonlight game streaming"))
        assertEquals("Hades box art", WebImages.query("Hades box art"))
    }

    @Test
    fun `Bing's image results give the picture, its thumbnail, title and size`() {
        val html = """
            <ul><li data-idx="1"><div class="iuscp"><div class="imgpt">
            <a class="iusc" style="height:180px" m="{&quot;cid&quot;:&quot;x&quot;,&quot;purl&quot;:&quot;https://site/page&quot;,&quot;murl&quot;:&quot;https://site/hades-poster.jpg&quot;,&quot;turl&quot;:&quot;https://tse1.mm.bing.net/th?id=OIP.a&amp;pid=Api&quot;,&quot;t&quot;:&quot;Hades &amp; poster&quot;}" mad="{}" href="/images/search?view=detailV2">
            <img class="mimg" src="https://tse1.mm.bing.net/th?id=OIP.a"/></a>
            <div class="img_info hon"><span class="nowrap">1000 × 1500 · jpeg</span><div class="lnkw"></div></div></div></div></li>
            <li data-idx="2"><a m="{&quot;murl&quot;:&quot;https://site/b.png&quot;}" class="iusc" href="/x"></a>
            <div class="img_info hon"><span class="nowrap">640 x 960 · png</span></div></li>
            <li data-idx="3"><a class="iusc" m="not json"></a></li></ul>
        """.trimIndent()
        val images = WebImages.parseBing(html)
        assertEquals(2, images.size)
        assertEquals(WebImages.Image("https://site/hades-poster.jpg", "https://tse1.mm.bing.net/th?id=OIP.a&pid=Api", "Hades & poster", 1000, 1500), images[0])
        assertEquals(WebImages.Image("https://site/b.png", "https://site/b.png", "", 640, 960), images[1])
        assertEquals(emptyList<WebImages.Image>(), WebImages.parseBing("<html>nothing</html>"))
        assertTrue(WebImages.bingUrl("Hades").contains("q=Hades%20poster&"))
        assertTrue(WebImages.bingUrl("Hades").endsWith("qft=+filterui:aspect-tall+filterui:imagesize-custom_560_840"))
    }

    @Test
    fun `DuckDuckGo's token and image answer`() {
        assertEquals("4-1234567890123", WebImages.parseDuckToken("""...nrj('/d.js?q=x&vqd=4-1234567890123&p=1')..."""))
        assertEquals("4-99887766", WebImages.parseDuckToken("""<script>vqd="4-99887766";</script>"""))
        assertEquals(null, WebImages.parseDuckToken("<html></html>"))
        val body = """{"results":[{"height":1500,"width":1000,"image":"https://site/a.jpg","thumbnail":"https://tse2.mm.bing.net/th?id=1","title":"A poster"},
            {"height":10,"width":10,"image":"","title":"none"}]}"""
        assertEquals(listOf(WebImages.Image("https://site/a.jpg", "https://tse2.mm.bing.net/th?id=1", "A poster", 1000, 1500)), WebImages.parseDuck(body))
    }

    @Test
    fun `a ROM hack's box art is searched by its exact name and ranked by it`() {
        assertEquals("\"Pokemon Boundless Black 2\" box art", WebImages.boxQuery("Pokémon Boundless Black 2"))
        fun im(title: String) = WebImages.Image("https://x/$title.jpg", "https://x/t.jpg", title, 800, 900)
        val ranked = WebImages.rank(
            listOf(im("Pokémon Black and White 2 poster"), im("Made a box art for Boundless Black 2"), im("Pokemon Black 2")),
            "Pokémon Boundless Black 2",
        )
        assertEquals("Made a box art for Boundless Black 2", ranked.first().title)
        // a DS box is near square: kept for a ROM, not for a poster
        assertTrue(WebImages.goodBox(1000, 1100))
        assertFalse(WebImages.good(1000, 1100))
        assertFalse(WebImages.goodBox(300, 300))
    }

    @Test
    fun `a copied Google result gives the picture's own address`() {
        assertEquals(
            "https://i.redd.it/a b.png",
            WebImages.linkFrom("https://www.google.com/imgres?imgurl=https%3A%2F%2Fi.redd.it%2Fa%20b.png&tbnid=x"),
        )
        assertEquals("https://i.redd.it/x.png", WebImages.linkFrom(" https://i.redd.it/x.png "))
        assertNull(WebImages.linkFrom("Boundless Black 2"))
    }

    @Test
    fun `an icon is looked for as art, and square`() {
        assertTrue(SteamGridPosters.squaresUrl(7).contains("/grids/game/7?dimensions=1024x1024,512x512&"))
        val url = WebImages.bingIconUrl("Pok\u00e9mon Comet")
        assertTrue(url, url.contains("q=%22Pokemon%20Comet%22%20game%20icon&") && url.contains("aspect-square"))
        // the player's own words for it are left alone
        assertTrue(WebImages.bingIconUrl("comet fanart").contains("q=comet%20fanart&"))
        assertTrue(WebImages.googleIconUrl("Comet", square = true).endsWith("q=Comet%20game%20art&tbs=iar:s"))
        assertTrue(WebImages.googleIconUrl("Comet", square = false).endsWith("q=Comet%20game%20art"))
        assertTrue(WebImages.goodIcon(512, 512) && WebImages.goodIcon(1920, 1080))
        assertFalse(WebImages.goodIcon(300, 300) || WebImages.goodIcon(3000, 600))
    }

    @Test
    fun `pictures of a box come after the others for an icon`() {
        fun im(title: String) = WebImages.Image("https://x/$title", "https://x/t", title, 600, 600)
        val found = listOf(im("Comet Courier box art"), im("Comet Courier cover"), im("Comet Courier icon"), im(""), im("Something else"))
        // what is of something else is left out; one that says nothing may be it, and comes last
        assertEquals(
            listOf("Comet Courier icon", "Comet Courier box art", "Comet Courier cover", ""),
            WebImages.rankIcons(found, "Comet Courier").map { it.title },
        )
        // half of a long name is enough: "Pokemon Sun" for "Pokemon Ultra Sun", and not a festival
        val sun = listOf(im("Ultra festival 2019"), im("Pok\u00e9mon Sun"))
        assertEquals(listOf("Pok\u00e9mon Sun"), WebImages.rankIcons(sun, "Pokemon Ultra Sun icon").map { it.title })
    }

    @Test
    fun `the game itself comes before the rest of its series, and a square picture before others of it`() {
        fun im(title: String, w: Int = 600, h: Int = 600) = WebImages.Image("https://x/$title/$w", "https://x/t", title, w, h)
        val name = "Pokemon - Platinum Version"
        val few = listOf(im("Every Pokemon there is"), im("Pokemon Platinum wallpaper", 1920, 1080), im("Pokemon Platinum box art"), im("Pok\u00e9mon Platinum"))
        assertEquals(
            listOf("Pok\u00e9mon Platinum", "Pokemon Platinum wallpaper", "Pokemon Platinum box art", "Every Pokemon there is"),
            WebImages.rankIcons(few, name).map { it.title },
        )
        // from a few with the whole name on the rest of the series is not wanted; and nothing comes twice
        val many = few + (1..3).map { im("Pokemon Platinum $it") } + few
        assertEquals(6, WebImages.rankIcons(many, name).size)
        assertFalse("Every Pokemon there is" in WebImages.rankIcons(many, name).map { it.title })
    }

    @Test
    fun `a picture made for an icon is about as wide as it is tall`() {
        fun im(w: Int, h: Int) = WebImages.Image("https://x/a", "https://x/t", "", w, h)
        assertTrue(WebImages.square(im(512, 512)) && WebImages.square(im(1000, 900)))
        assertFalse(WebImages.square(im(1366, 853)) || WebImages.square(im(600, 900)) || WebImages.square(im(0, 0)))
        assertTrue(WebImages.bingIconUrl("Pokemon - Platinum Version").contains("q=%22Pokemon%20Platinum%20Version%22%20game%20icon&"))
    }

    @Test
    fun `an icon shows its own picture, else the cover as it was found`() {
        assertNull(GameInfo().shown)
        assertEquals(IconPicture("/a.jpg"), GameInfo(art = "/a.jpg").shown)
        assertEquals(IconPicture("/a.jpg.whole"), GameInfo(art = "/a.jpg", whole = true).shown)
        val own = IconPicture("/i.jpg", 1f, picked = true)
        assertEquals(own, GameInfo(art = "/a.jpg", whole = true, icon = own).shown)
    }
}
