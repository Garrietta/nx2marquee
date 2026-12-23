package com.nx.android.domain.emulation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveWatchTest {

    private fun save(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }
    private fun SaveWatch.see(vararg b: Int, last: Boolean = false) = look(begin(), save(*b), last)

    @Test
    fun `a save is written once it has stopped changing, and only then`() {
        val w = SaveWatch(save(0, 0))
        assertFalse(w.see(0, 0))
        assertFalse(w.see(1, 0))   // the game is in the middle of it
        assertFalse(w.see(1, 2))
        assertTrue(w.see(1, 2))
        assertFalse(w.see(1, 2))
    }

    @Test
    fun `leaving the game writes what there is`() {
        val w = SaveWatch(null)
        assertTrue(w.see(5, last = true))
        assertFalse(w.see(5, last = true))
    }

    @Test
    fun `a look that comes in late does not go over a newer one`() {
        val w = SaveWatch(null)
        val early = w.begin()
        assertTrue(w.see(2, last = true))
        assertFalse(w.look(early, save(1), last = true))
    }

    @Test
    fun `a write that failed is tried again`() {
        val w = SaveWatch(null)
        assertFalse(w.see(7))
        assertTrue(w.see(7))
        w.failed()
        assertTrue(w.see(7))
    }

    @Test
    fun `a console without a battery writes nothing`() {
        val w = SaveWatch(null)
        assertFalse(w.see(last = true))
    }
}
