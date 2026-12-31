package com.nx.android.domain.look

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoxLookTest {
    @Test
    fun `the kept looks come back as they were`() {
        val looks = mapOf(
            "scan|/a b/c\u00e9.jpg" to BoxLook(true, BoxPaint(0xFF0F5E78.toInt(), -1, listOf(1, -2, 0x7FFFFFFF))),
            "art|x" to BoxLook(false, null),
        )
        assertEquals(looks, BoxLookText.parse(BoxLookText.write(looks)))
        assertEquals(emptyMap<String, BoxLook>(), BoxLookText.parse(BoxLookText.write(emptyMap())))
    }

    @Test
    fun `another file or a damaged one is no list`() {
        assertNull(BoxLookText.parse(""))
        assertNull(BoxLookText.parse("something else\nF 1 2 3\tk"))
        assertNull(BoxLookText.parse("box looks 2\nF 1 zz 3\tk"))
        // what an older version made of the pictures
        assertNull(BoxLookText.parse("box looks 1\nf\tk"))
    }

    /** Game Boy Advance pictures, 48 by 48: a silver strip down the left and blue beside it, or blue all over. */
    private val strip = IntArray(48 * 48) { (if (it % 48 < 10) 0xFFC8CBD0 else 0xFF2050B0).toInt() }
    private val plain = IntArray(48 * 48) { 0xFF2050B0.toInt() }
    private fun front(pixels: IntArray, shape: Float, source: BoxSource, system: String = "gba") =
        BoxLook.of(pixels, 48, shape, ShelfMedias.of(system), source).front

    @Test
    fun `a front with the strip on it covers the box whatever its picture's shape`() {
        for (source in BoxSource.entries) {
            for (shape in listOf(0.85f, 1f, 1.1f, 256f / 229f, 1.24f)) assertTrue("$source $shape", front(strip, shape, source))
            // a strip along the side of something else
            for (shape in listOf(0.667f, 1.5f, 1.78f)) assertFalse("$source $shape", front(strip, shape, source))
        }
    }

    @Test
    fun `art without the strip goes beside it where it fits there`() {
        // square: it does, and a scan or the player's own pick covers the box
        assertFalse(front(plain, 1f, BoxSource.ART))
        assertTrue(front(plain, 1f, BoxSource.PICKED) && front(plain, 1f, BoxSource.SCAN))
        // a little wider: it would be small beside the strip, and fits the whole front
        for (source in BoxSource.entries) assertTrue("$source", front(plain, 1.12f, source))
        // a poster, and a title screen
        for (source in BoxSource.entries) for (shape in listOf(0.667f, 1.5f)) assertFalse("$source $shape", front(plain, shape, source))
        // a system without a strip has nothing to go beside
        assertFalse(front(plain, 0.7f, BoxSource.ART, "switch"))
        assertTrue(front(plain, 0.63f, BoxSource.PICKED, "switch"))
    }
}
