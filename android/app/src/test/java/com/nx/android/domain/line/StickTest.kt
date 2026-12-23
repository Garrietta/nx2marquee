package com.nx.android.domain.line

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StickTest {
    private fun stick() = Stick(detent = 27f, slack = 13f, far = 82f).apply { down(0f, 0f) }

    @Test
    fun `a press that did not slide is a push`() {
        val s = stick()
        assertEquals(emptyList<Click>(), s.move(8f, 6f))
        assertTrue(s.up())
    }

    @Test
    fun `a slide counts one game for each detent, and back again`() {
        val s = stick()
        assertEquals(emptyList<Click>(), s.move(20f, 2f))
        assertEquals(listOf(Click(1, 0)), s.move(30f, 2f))
        assertEquals(listOf(Click(1, 0)), s.move(60f, 2f))
        assertEquals(listOf(Click(-1, 0)), s.move(40f, 2f))
        assertEquals(listOf(Click(-1, 0), Click(-1, 0)), s.move(-30f, 2f))
        assertFalse(s.up())
    }

    @Test
    fun `a shelf is further than a game`() {
        val s = stick()
        assertEquals(emptyList<Click>(), s.move(1f, 40f))
        assertEquals(listOf(Click(0, 1)), s.move(1f, 45f))
        assertEquals(Click(0, 1), s.lean)
    }

    @Test
    fun `a slow slide along one axis never clicks the other`() {
        val s = stick()
        var clicks = emptyList<Click>()
        for (i in 1..70) clicks = clicks + s.move(i.toFloat(), i * 0.8f)
        assertEquals(listOf(Click(1, 0), Click(1, 0)), clicks)
    }

    @Test
    fun `a thumb that turns the corner goes on along the other axis`() {
        val s = stick()
        s.move(30f, 0f)
        val down = s.move(30f, 60f)
        assertEquals(listOf(Click(0, 1)), down)
    }

    @Test
    fun `held far out it goes on by itself, faster and faster`() {
        val s = stick()
        s.move(90f, 0f)
        assertNull(s.tick(1000))
        assertNull(s.tick(1200))
        assertEquals(Click(1, 0), s.tick(1260))
        assertNull(s.tick(1300))
        var now = 1260L
        val gaps = ArrayList<Long>()
        repeat(20) {
            val from = now
            while (s.tick(++now) == null) { // not yet
            }
            gaps += now - from
        }
        assertTrue(gaps.first() > gaps.last())
        assertEquals(62L, gaps.last())
        // brought back in, it stops
        s.move(40f, 0f)
        assertNull(s.tick(now + 1000))
    }
}
