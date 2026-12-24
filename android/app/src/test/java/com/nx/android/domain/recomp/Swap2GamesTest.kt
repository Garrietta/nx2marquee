package com.nx.android.domain.recomp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Swap2GamesTest {

    private val list = "# a list\n" +
        "040074A01BF12000\tDonkey Kong Bananza\tplays\tupdate v458752\tPlays the first level\tabout 30 fps\n" +
        "040041E0212AE000\tFast Fusion\tuntried\t\t\t\n" +
        "0400000000000000\tSomething\tanother word\n"

    @Test
    fun theListIsRead() {
        val games = Swap2Games.parse(list)
        assertEquals(listOf("Donkey Kong Bananza", "Fast Fusion"), games.map { it.name })
        assertEquals(Swap2Game("040074A01BF12000", "Donkey Kong Bananza", Swap2State.PLAYS, "update v458752", "Plays the first level", "about 30 fps"), games[0])
        assertEquals(Swap2State.UNTRIED, games[1].state)
        assertEquals(games[0], Swap2Games.find(games, "040074a01bf12000"))
        assertNull(Swap2Games.find(games, "0100000000000000"))
    }

    @Test
    fun oneKindOfFileIsRead() {
        assertTrue(Swap2Games.reads("/sdcard/Switch2/Games/Mario Kart World.NUP"))
        assertFalse(Swap2Games.reads("Mario Kart World.nsp"))
        assertFalse(Swap2Games.reads("nup"))
    }
}
