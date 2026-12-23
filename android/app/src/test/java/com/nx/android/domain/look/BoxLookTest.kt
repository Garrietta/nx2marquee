package com.nx.android.domain.look

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        assertNull(BoxLookText.parse("box looks 1\nF 1 zz 3\tk"))
    }
}
