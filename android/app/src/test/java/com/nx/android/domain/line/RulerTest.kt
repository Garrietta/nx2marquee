package com.nx.android.domain.line

import org.junit.Assert.assertEquals
import org.junit.Test

class RulerTest {
    // 16 before, then 100, 50, 100 with 10 between
    private val r = Ruler(listOf(100f, 50f, 100f), 10f, 16f)

    @Test
    fun `things stand one after the other`() {
        assertEquals(66f, r.centre(0), 0f)
        assertEquals(151f, r.centre(1), 0f)
        assertEquals(236f, r.centre(2), 0f)
        assertEquals(286f, r.end, 0f)
        assertEquals(0f, r.scrolled(0, 0f), 0f)
        assertEquals(125f, r.scrolled(1, 15f), 0f)
    }

    @Test
    fun `the nearest is found from any point`() {
        assertEquals(0, r.nearest(-50f))
        assertEquals(0, r.nearest(108f))
        assertEquals(1, r.nearest(109f))
        assertEquals(1, r.nearest(190f))
        assertEquals(2, r.nearest(9999f))
        assertEquals(0, Ruler(listOf(10f), 0f, 0f).nearest(3f))
    }

    @Test
    fun `it scrolls to the middle and no further than the ends`() {
        assertEquals(0f, r.toCentre(0, 200f, 16f), 0f)
        assertEquals(51f, r.toCentre(1, 200f, 16f), 0f)
        assertEquals(102f, r.toCentre(2, 200f, 16f), 0f)
        // all of it in sight
        assertEquals(0f, r.toCentre(2, 900f, 16f), 0f)
    }
}
