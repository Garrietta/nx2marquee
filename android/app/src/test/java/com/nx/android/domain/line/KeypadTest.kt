package com.nx.android.domain.line

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeypadTest {
    private val titles = listOf("Copper Comet", "Pocket Parade", "Pearl Diver 88", "The Salt Road", "Récif des Lanternes", "Night Tram to Osmanthus", "Harbor-Lights")
    private val pad = Keypad(titles, { it })

    @Test
    fun `letters are on the keys of a phone`() {
        assertEquals('2', Keypad.keyOf('c'))
        assertEquals('7', Keypad.keyOf('S'))
        assertEquals('9', Keypad.keyOf('z'))
        assertEquals('8', Keypad.keyOf('8'))
        assertEquals(listOf("Game 007"), Keypad(listOf("Game 007", "Game 7"), { it }).find("117"))
        assertEquals(null, Keypad.keyOf('-'))
        assertEquals("pqrs", Keypad.letters('7'))
        assertEquals("", Keypad.letters('1'))
    }

    @Test
    fun `the title's start comes before a later word's, and that before the initials`() {
        // 26: "co" of Copper Comet; nothing else starts so
        assertEquals(listOf("Copper Comet"), pad.find("26"))
        // 7: Pocket, Pearl and Récif start with it, then the later words Parade, Salt, Road
        assertEquals(listOf("Pearl Diver 88", "Pocket Parade", "Récif des Lanternes", "The Salt Road"), pad.find("7"))
        // 672: "Osmanthus" is a later word
        assertEquals(listOf("Night Tram to Osmanthus"), pad.find("676"))
        // initials: n t t o
        assertEquals(listOf("Night Tram to Osmanthus"), pad.find("6886"))
    }

    @Test
    fun `accents, signs and the space between words do not count`() {
        assertEquals(listOf("Récif des Lanternes"), pad.find("73243"))
        assertEquals(listOf("Harbor-Lights"), pad.find("4272675"))
        assertEquals(listOf("Pearl Diver 88"), pad.find("88"))
    }

    @Test
    fun `the keys that lead nowhere are known`() {
        val pad = Keypad(listOf("Kiln", "Kite 9"), { it })
        assertEquals(setOf('5', '9'), pad.next(""))
        // k i l|t: 5 4 5 and 5 4 8; the initials of Kite 9 are k 9
        assertEquals(setOf('4', '9'), pad.next("5"))
        assertEquals(setOf('5', '8'), pad.next("54"))
        assertTrue(pad.next("5456").isEmpty())
        for (typed in listOf("", "5", "54", "545")) for (key in pad.next(typed)) assertTrue(pad.find(typed + key).isNotEmpty())
    }

    @Test
    fun `what can be played comes first among equals`() {
        val pad = Keypad(listOf("Alpha" to 3, "Alpine" to 0), { it.first }, { it.second })
        assertEquals(listOf("Alpine", "Alpha"), pad.find("25").map { it.first })
    }
}
