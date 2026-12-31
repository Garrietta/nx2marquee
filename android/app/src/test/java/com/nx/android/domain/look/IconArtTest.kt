package com.nx.android.domain.look

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** How a picture goes on an icon. The pictures are made up here: plain grounds, a strip where a system's boxes have one, and a "name". */
class IconArtTest {
    private val silver = 0xFFC8CBD0.toInt()
    private val blue = 0xFF2050B0.toInt()

    /** A picture of [w] by [h], each pixel from its place (both as parts of the picture). */
    private fun picture(w: Int, h: Int, at: (Float, Float) -> Int) = IntArray(w * h) { at((it % w + 0.5f) / w, (it / w + 0.5f) / h) }

    /** Letters: light and dark by turns, as a name on a cover is. */
    private fun name(x: Float) = if ((x * 24).toInt() % 2 == 0) 0xFFFFE040.toInt() else 0xFF102040.toInt()

    private fun look(system: String, w: Int, h: Int, at: (Float, Float) -> Int) =
        IconArt.look(picture(w, h, at), w, h, w.toFloat() / h, system, ShelfMedias.of(system).sheet)

    private fun near(expected: Float, found: Float, by: Float = 0.03f) = assertEquals(expected, found, by)

    @Test
    fun `the system's strip is left out and the name is on the icon whole`() {
        // a Game Boy Advance front: the strip down the left ends in a dark line, the name is near the top
        val look = look("gba", 106, 96) { x, y ->
            when {
                x < 0.215f -> silver
                x < 0.225f -> 0xFF14141A.toInt()
                y in 0.06f..0.30f && x in 0.4f..0.8f -> name(x)
                else -> blue
            }
        }
        near(0.24f, look.art.left)
        assertEquals(1f, look.art.right, 0.001f)
        val shown = look.window()
        assertTrue("$shown", shown.left >= 0.215f && shown.top <= 0.05f && shown.bottom >= 0.30f)
        near(1f, shown.right)
        // it fills the place an icon has for its art
        near(SystemHead.ART, shown.wide / shown.tall * look.shape)
    }

    @Test
    fun `a name at the foot is shown there`() {
        val look = look("3ds", 105, 96) { x, y -> if (x > 0.89f) 0xFFF6F7F9.toInt() else if (y in 0.52f..0.76f) name(x) else blue }
        near(0.88f, look.art.right)
        val shown = look.window()
        assertTrue("$shown", shown.top <= 0.52f && shown.bottom >= 0.76f && shown.right <= 0.89f)
    }

    @Test
    fun `a strip across the top goes too, and art without one stays whole`() {
        val case = look("ps2", 96, 135) { x, y -> if (y < 0.095f) 0xFF0C0D10.toInt() else if (y < 0.4f) name(x) else blue }
        near(0.105f, case.art.top)
        assertEquals(Cut.ALL, look("gba", 96, 96) { x, y -> if (((x + y / 3) * 20).toInt() % 2 == 0) 0xFFE04030.toInt() else 0xFFF0C040.toInt() }.art)
        // a tab in the corner of a Switch case, and none on a poster
        val tab = { x: Float, y: Float -> if (x < 0.15f && y < 0.09f) 0xFFE10010.toInt() else name(x + y) }
        near(0.10f, look("switch", 96, 155, tab).art.top, 0.02f)
        assertEquals(0f, look("switch", 96, 155) { x, y -> name(x + y) }.art.top, 0.001f)
    }

    @Test
    fun `the plain edges of a scan are cut`() {
        val look = look("nes", 96, 134) { x, y -> if (x < 0.05f || x > 0.95f || y < 0.04f || y > 0.97f) 0xFFFFFFFF.toInt() else name(x + y) }
        near(0.05f, look.art.left)
        near(0.95f, look.art.right)
        near(0.04f, look.art.top)
        near(0.97f, look.art.bottom)
        // a plain ground with the name on it is no frame: the name keeps the room it has
        val plain = look("nes", 96, 134) { x, y -> if (y in 0.07f..0.2f && x in 0.1f..0.7f) name(x) else blue }
        assertEquals(Cut.ALL, plain.art)
        assertEquals(0f, plain.window().top, 0.001f)
    }

    @Test
    fun `a wide picture is shown about what there is to see in it`() {
        val look = look("switch", 200, 100) { x, y -> if (x in 0.55f..0.85f) name(x * 3 + y) else blue }
        val shown = look.window()
        assertTrue("$shown", shown.left <= 0.56f && shown.right >= 0.84f)
        near(0f, shown.top)
        near(1f, shown.bottom)
        // and one with nothing in it about its middle
        near(0.5f, look("switch", 200, 100) { _, _ -> blue }.frame.x, 0.12f)
    }

    @Test
    fun `a frame stays on its picture however it is moved`() {
        for (shape in listOf(0.5f, 0.785f, 1f, SystemHead.ART, 1.78f, 2.4f)) {
            val most = IconArt.widest(shape)
            for (x in listOf(-3f, 0f, 0.4f, 1f, 9f)) for (y in listOf(-1f, 0.5f, 2f)) for (wide in listOf(0.001f, 0.3f, 1f, 5f)) {
                val kept = IconArt.kept(IconFrame(x, y, wide), shape)
                val shown = IconArt.window(kept, shape)
                assertTrue("$shape $kept", kept.wide <= most + 1e-4f && kept.wide >= most / IconArt.MOST - 1e-4f)
                assertTrue("$shape $shown", shown.left > -1e-3f && shown.top > -1e-3f && shown.right < 1.001f && shown.bottom < 1.001f)
                assertEquals(SystemHead.ART, shown.wide / shown.tall * shape, 0.01f)
                // what is kept is kept as it is
                val again = IconArt.kept(kept, shape)
                assertEquals(kept.x, again.x, 1e-4f); assertEquals(kept.y, again.y, 1e-4f); assertEquals(kept.wide, again.wide, 1e-4f)
            }
        }
    }

    @Test
    fun `another place gets a part of the same art`() {
        val art = Cut(0.22f, 0f, 1f, 1f)
        val look = IconLook(1.118f, art, IconArt.whole(1.118f, art))
        for (over in listOf(0.6f, 0.9f, 1.2f, 2f)) {
            val shown = look.window(over)
            assertEquals(over, shown.wide / shown.tall * look.shape, 0.01f)
            assertTrue("$over $shown", shown.left >= art.left - 1e-4f && shown.right <= 1.001f && shown.top > -1e-4f && shown.bottom < 1.001f)
        }
    }

    @Test
    fun `a cut-out picture stands on its system's colour, or on one it shows on`() {
        val purple = 0xFF4A3F9E.toInt()
        val white = -1
        fun ground(low: Int, at: (Float, Float) -> Int) = IconArt.ground(picture(60, 40, at), 60, 40, low)
        fun logo(color: Int) = { x: Float, y: Float -> if (x in 0.2f..0.8f && y in 0.3f..0.7f) color else 0 }

        // white letters on a Game Boy Advance's purple
        val own = ground(purple, logo(white)) ?: error("no ground")
        assertTrue(Integer.toHexString(own), own ushr 24 == 0xFF && (own and 0xFF) > ((own shr 16) and 0xFF) && ((own shr 16) and 0xFF) > ((own shr 8) and 0xFF))
        // letters as dark as that stand on near white, white ones on a white system on near black
        assertEquals(0xFFF3F5F7.toInt(), ground(purple, logo(0xFF2A2F66.toInt())))
        assertEquals(0xFF22252B.toInt(), ground(0xFFF2F4F6.toInt(), logo(white)))
        // a picture that lacks its corners goes on into them
        val corners = ground(purple) { x, y -> if ((x < 0.1f || x > 0.9f) && (y < 0.1f || y > 0.9f)) 0 else blue }
        assertEquals(blue, corners)
        // nothing is clear, or nothing is there
        assertNull(ground(purple) { _, _ -> blue })
        assertNull(ground(purple) { _, _ -> 0 })
        assertNull(IconArt.ground(IntArray(4), 60, 40, purple))
    }

    @Test
    fun `frames and looks come back as they were kept`() {
        val frame = IconFrame(0.5123f, 0.25f, 0.785f)
        assertEquals(frame, IconFrame.parse(frame.toString()))
        for (text in listOf(null, "", "1,2", "a,b,c", "0.5,0.5,0", "0.5,0.5,NaN", "1,2,3,4")) assertNull("$text", IconFrame.parse(text))
        val looks = mapOf("/a b/c\u00e9.jpg|gba" to IconLook(1.118f, Cut(0.22f, 0f, 1f, 0.95f), frame.copy(x = 0.5123f)))
        assertEquals(looks, IconLookText.parse(IconLookText.write(looks)))
        assertEquals(emptyMap<String, IconLook>(), IconLookText.parse(IconLookText.write(emptyMap())))
        for (text in listOf("", "icon looks 0\n1 2\tk", "icon looks 1\n1 2 3\tk", "icon looks 1\n1 2 3 4 5 6 7 x\tk")) assertNull(text, IconLookText.parse(text))
    }
}
