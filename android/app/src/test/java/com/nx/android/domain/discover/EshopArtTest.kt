package com.nx.android.domain.discover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EshopArtTest {

    @Test
    fun `the art is taken by title ID, and a game's DLC does not stand in for it`() {
        val body = """
            {"response":{"numFound":3,"docs":[
              {"title":"A pack","application_id_s":"01002b30028f6000"},
              {"title":"Celeste","application_id_s":"01002b30028f6000",
               "image_url_h2x1_s":"https://www.nintendo.com/x/H2x1_NSwitchDS_Celeste_image500w.jpg"},
              {"title":"Old form","application_id_s":"0100000000010000","image_url_h2x1_s":"//cdn.x/a.jpg"},
              {"title":"No ID","image_url_h2x1_s":"https://cdn.x/b.jpg"}]}}
        """.trimIndent()
        assertEquals(
            mapOf(
                "01002B30028F6000" to "https://www.nintendo.com/x/H2x1_NSwitchDS_Celeste_image500w.jpg",
                "0100000000010000" to "https://cdn.x/a.jpg",
            ),
            EshopArt.parse(body),
        )
        assertNull(EshopArt.parse("<html>sign in</html>"))
    }

    @Test
    fun `the larger copy is tried first, and an address of another shape is left alone`() {
        assertEquals(listOf("https://x/A_image1280w.jpg", "https://x/A_image500w.jpg"), EshopArt.sizes("https://x/A_image500w.jpg"))
        assertEquals(listOf("https://x/A.jpg"), EshopArt.sizes("https://x/A.jpg"))
    }

    @Test
    fun `a question names every game and only the art's fields`() {
        val url = EshopArt.searchUrl(listOf("01002B30028F6000", "0100000000010000"))
        assertTrue(url.contains("application_id_s:(01002b30028f6000%20OR%200100000000010000)"))
        assertTrue(url.contains("fl=title,image_url_h2x1_s,application_id_s"))
    }

    @Test
    fun `a game's square picture is its own`() {
        val body = """
            {"response":{"docs":[
              {"title":"Another","application_id_s":"0100000000010000","image_url_sq_s":"//cdn.x/other_image500w.jpg"},
              {"title":"A pack","application_id_s":"01002b30028f6000"},
              {"title":"The game","application_id_s":"01002b30028f6000","image_url_sq_s":"//cdn.x/sq_image500w.jpg"}]}}
        """.trimIndent()
        assertEquals("https://cdn.x/sq_image500w.jpg", EshopArt.parseSquare(body, "01002B30028F6000"))
        assertNull(EshopArt.parseSquare(body, "0100000000000001"))
        assertNull(EshopArt.parseSquare("<html>", "01002B30028F6000"))
        assertTrue(EshopArt.squareUrl("01002B30028F6000").contains("application_id_s:(01002b30028f6000)"))
    }
}
