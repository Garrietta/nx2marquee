package com.nx.android.domain.look

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Shelf's first shelf moves a game a notch. */
class RatchetTest {
    private var at = 0
    private val last = 5
    private val step = { by: Int -> (at + by in 0..last).also { if (it) at += by } }

    @Test
    fun `it moves a game for each notch and not before`() {
        val row = Ratchet(100f)
        row.pull(-60f, step)
        assertEquals(0, at)
        assertEquals(-60f, row.slack)
        row.pull(-60f, step)
        assertEquals(1, at)
        assertEquals(-20f, row.slack)
        // a fast finger passes several in one move
        row.pull(-230f, step)
        assertEquals(3, at)
        assertEquals(-50f, row.slack)
    }

    @Test
    fun `it goes back the same way`() {
        val row = Ratchet(100f)
        row.pull(-250f, step)
        row.pull(110f, step)
        assertEquals(2, at)
        row.pull(100f, step)
        assertEquals(1, at)
    }

    @Test
    fun `at the end it holds, and the way back starts at once`() {
        val row = Ratchet(100f)
        row.pull(-900f, step)
        assertEquals(last, at)
        assertEquals(-100f, row.slack)
        row.pull(-400f, step)
        assertEquals(-100f, row.slack)
        row.pull(205f, step)
        assertEquals(last - 1, at)
    }

    @Test
    fun `a flick runs on for a few games, slower and slower`() {
        val row = Ratchet(115f)
        assertTrue(row.flick(300f).isEmpty())
        val times = row.flick(-4_000f)
        assertEquals(7, times.size)
        val waits = (listOf(0L) + times).zipWithNext { a, b -> b - a }
        assertTrue(waits.zipWithNext().all { (a, b) -> b >= a })
        assertTrue(times.last() < 700)
        assertEquals(16, row.flick(60_000f).size)
    }
}
