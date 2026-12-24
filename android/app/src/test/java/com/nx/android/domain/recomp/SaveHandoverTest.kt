package com.nx.android.domain.recomp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveHandoverTest {

    private fun save(size: Int, seed: Int) = ByteArray(size) { ((it * 31 + seed) % 251).toByte() }
    private fun erased(size: Int) = ByteArray(size) { 0xFF.toByte() }

    @Test
    fun aSaveIsItsChipAndAFewBytesMore() {
        assertEquals(131072, SaveHandover.chip(131072))
        assertEquals(131072, SaveHandover.chip(131072 + 16))   // mGBA's clock
        assertEquals(524288, SaveHandover.chip(524288 + 122))  // DeSmuME's footer
        assertNull(SaveHandover.chip(200_000))
        assertNull(SaveHandover.chip(0))
        assertNull(SaveHandover.chip(100))
    }

    @Test
    fun anErasedChipHoldsNothing() {
        assertTrue(SaveHandover.empty(erased(524288)))
        assertTrue(SaveHandover.empty(ByteArray(131072)))
        assertTrue(SaveHandover.empty(ByteArray(0)))
        // a clock behind an erased chip is no progress
        assertTrue(SaveHandover.empty(erased(131072) + save(16, 3)))
        assertFalse(SaveHandover.empty(erased(131072).also { it[4096] = 1 }))
    }

    @Test
    fun aGameBeginsFromAnotherProgramsSave() {
        val from = save(524288, 1)
        assertArrayEquals(from, SaveHandover.give(from, null))
        assertArrayEquals(from, SaveHandover.give(from, erased(524288)))
        // what the other program wrote behind the chip's bytes stays there
        assertArrayEquals(from, SaveHandover.give(from + save(122, 9), null))
        // an erased save of another size is no reason to keep the game from beginning
        assertArrayEquals(from, SaveHandover.give(from, erased(65536)))
    }

    @Test
    fun theClockBehindTheOtherSaveStays() {
        val from = save(131072, 1)
        val clock = save(16, 7)
        assertArrayEquals(from + clock, SaveHandover.give(from, save(131072, 2) + clock))
        assertArrayEquals(from, SaveHandover.give(from + clock, save(131072, 2)))
    }

    @Test
    fun nothingIsGivenWhereThereIsNothingToGive() {
        val there = save(131072, 2)
        assertNull(SaveHandover.give(erased(131072), there))
        assertNull(SaveHandover.give(ByteArray(0), there))
        assertNull(SaveHandover.give(there, there.copyOf()))
        assertNull(SaveHandover.give(there, there + save(16, 5)))
        assertNull(SaveHandover.give(save(65536, 1), there))
        assertNull(SaveHandover.give(save(200_000, 1), null))
    }
}
