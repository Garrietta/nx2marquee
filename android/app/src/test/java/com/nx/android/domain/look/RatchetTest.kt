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
    fun `a short pull is a game, and each notch after it one more`() {
        val row = Ratchet(100f)
        row.pull(-60f, step)
        assertEquals(0, at)
        assertEquals(-60f, row.slack)
        row.pull(-10f, step)
        assertEquals(1, at)
        assertEquals(30f, row.slack)
        row.pull(-90f, step)
        assertEquals(1, at)
        row.pull(-10f, step)
        assertEquals(2, at)
        // a fast finger passes several in one move
        row.pull(-200f, step)
        assertEquals(4, at)
    }

    @Test
    fun `it goes back the same way, but not for a tremble`() {
        val row = Ratchet(100f)
        row.pull(-170f, step)
        assertEquals(2, at)
        row.pull(20f, step)
        row.pull(-20f, step)
        assertEquals(2, at)
        row.pull(40f, step)
        assertEquals(1, at)
        row.pull(100f, step)
        assertEquals(0, at)
    }

    @Test
    fun `at the end it holds, and is soon back`() {
        val row = Ratchet(100f)
        row.pull(-900f, step)
        assertEquals(last, at)
        assertEquals(-65f, row.slack)
        row.pull(-400f, step)
        assertEquals(-65f, row.slack)
        row.pull(135f, step)
        assertEquals(last - 1, at)
    }

    @Test
    fun `a finger that has stopped flicks nothing`() {
        val row = Ratchet(100f)
        row.pull(-60f, step)
        assertTrue(row.letGo(-300f).isEmpty())
        assertEquals(0f, row.slack)
    }

    @Test
    fun `a flick runs on for a few games, slower and slower`() {
        val row = Ratchet(115f)
        // a quick short one is a game, whichever way the finger went
        row.pull(60f, step)
        assertEquals(1, row.letGo(900f).size)
        assertEquals(1, row.letGo(-900f).size)
        val times = row.letGo(-6_000f)
        assertEquals(7, times.size)
        val waits = (listOf(0L) + times).zipWithNext { a, b -> b - a }
        assertTrue(waits.drop(1).zipWithNext().all { (a, b) -> b >= a })
        assertTrue(times.last() < 600)
        assertEquals(16, row.letGo(60_000f).size)
    }
}
