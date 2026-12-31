package com.nx.android.domain.recomp

import com.nx.android.domain.recomp.FulldexWide.Kind
import com.nx.android.domain.recomp.FulldexWide.Part
import java.io.File
import java.util.zip.CRC32
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FulldexWideTest {

    /** A made-up cartridge: noise, with nothing in its last quarter. */
    private fun cartridge(seed: Int = 1) = ByteArray(8192) { if (it < 6144) ((it * 31 + it / 7 * seed) % 251).toByte() else 0xFF.toByte() }

    private fun ByteArray.changedAt(vararg places: Int) = copyOf().also { for (at in places) it[at] = (it[at] + 1).toByte() }

    private fun crc(bytes: ByteArray) = CRC32().apply { update(bytes) }.value.toInt()

    /** Eight pieces of the cartridge's code the widescreen is put over, two it calls, and a room of 512 bytes. */
    private fun wide(name: String, of: ByteArray, hack: Boolean = false): FulldexWide {
        val same = List(8) { Part(Kind.SAME, 256 + it * 256, 48, crc(of.copyOfRange(256 + it * 256, 304 + it * 256))) }
        val call = List(2) { Part(Kind.CALL, 4096 + it * 64, 2, crc(of.copyOfRange(4096 + it * 64, 4098 + it * 64))) }
        return FulldexWide(name, hack, call + same + Part(Kind.FREE, 7168, 512, 0))
    }

    private fun reader(rom: ByteArray) = { at: Int, size: Int -> rom.copyOfRange(minOf(at, rom.size), minOf(at + size, rom.size)) }

    private fun of(rom: ByteArray, vararg wides: FulldexWide): String? = FulldexWides(emptySet(), wides.toList()).of(reader(rom))?.name

    @Test
    fun aGameAsItWasSoldAndAHackOfIt() {
        val rom = cartridge()
        val list = FulldexWides(setOf("the game"), listOf(wide("a", rom), wide("b", cartridge(2), hack = true)))
        assertEquals(FulldexFit.MADE, list.fit(reader(rom)) { "the game" })
        // the game's widescreen fits it, but it is another file
        assertEquals(FulldexFit.MAYBE, list.fit(reader(rom.changedAt(200))) { "its hack" })
        // a hack with a widescreen of its own needs no more, and one with code of its own is not read to its end
        assertEquals(FulldexFit.MADE, list.fit(reader(cartridge(2))) { error("not asked for") })
        assertEquals(FulldexFit.NONE, list.fit(reader(cartridge(3))) { error("not asked for") })
    }

    @Test
    fun theGameItWasMadeForTakesIt() {
        val rom = cartridge()
        assertEquals("a", of(rom, wide("a", rom)))
        // a hack with another story: nothing is changed where the widescreen goes
        assertEquals("a", of(rom.changedAt(200, 3000, 5000, 6000), wide("a", rom)))
        // the first that fits, whatever else is known
        assertEquals("a", of(rom, wide("b", cartridge(2)), wide("a", rom), wide("c", rom)))
        // one that ends before the room does has room
        assertEquals("a", of(rom.copyOf(7000), wide("a", rom)))
    }

    @Test
    fun aHackWithCodeOfItsOwnDoesNot() {
        val rom = cartridge()
        val wide = wide("a", rom)
        assertNull(of(cartridge(2), wide))                   // built anew: everything is somewhere else
        assertNull(of(rom.changedAt(300), wide))             // its own code where the widescreen goes
        assertNull(of(rom.changedAt(4097), wide))            // where it calls the game's
        assertNull(of(rom.changedAt(7300), wide))            // and where it needs room
        assertNull(of(rom.copyOf(2000), wide))
        assertNull(of(rom))
    }

    @Test
    fun monomythOnAnotherCopyOfItsGameDoesNearly() {
        val rom = cartridge()
        val wide = wide("monomyth12", rom)
        assertEquals("monomyth12", of(rom.changedAt(256, 512), wide))
        assertNull(of(rom.changedAt(256, 512, 768), wide))   // three of eight: another version of it
        assertNull(of(rom.changedAt(256, 4096), wide))
        assertNull(of(rom.changedAt(256, 7200), wide))
        // one that fits whole goes first
        assertEquals("a", of(rom.changedAt(256), wide, wide("a", rom.changedAt(256))))
    }

    @Test
    fun theListReads() {
        val list = FulldexWides.parse(
            "# v1: what it needs\nknown aa01\nknown bb02\n[one]\ncall 0000B4C 2 FAD255FC\nsame 0017DC0 8E 9CF28B89\nfree 0F00000 1ED0\n\n[two] hack\nfree 10 20\n",
        )
        assertEquals(setOf("aa01", "bb02"), list.known)
        assertEquals(listOf("one" to false, "two" to true), list.wides.map { it.name to it.hack })
        val (call, same, free) = list.wides[0].parts
        assertEquals(listOf(Kind.CALL, Kind.SAME, Kind.FREE), list.wides[0].parts.map { it.kind })
        assertEquals(listOf(0xB4C, 2, 0xFAD255FC.toInt()), listOf(call.at, call.size, call.crc))
        assertEquals(listOf(0x17DC0, 0x8E, 0x9CF28B89.toInt()), listOf(same.at, same.size, same.crc))
        assertEquals(listOf(0xF00000, 0x1ED0), listOf(free.at, free.size))
        // half a list is none: a hack must not pass for a game because a line is gone
        for (text in listOf("", "[one]\nsame 0017DC0 8E", "[one]\nsame nowhere 8E 9CF28B89", "[one]\nmore 0017DC0 8E 9CF28B89", "known")) {
            assertTrue(text, FulldexWides.parse(text).wides.isEmpty())
        }
        assertNull(of(cartridge(), FulldexWide("nothing", false, emptyList())))
    }

    /** The list as it is shipped, where the test runs in the repository. */
    @Test
    fun theShippedListReads() {
        val file = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "fulldex/gen/assets/fulldex/gba-wide.txt") }.firstOrNull { it.isFile } ?: return
        val list = FulldexWides.parse(file.readText())
        assertTrue("${list.wides.size} games", list.wides.size >= 40)
        assertTrue("${list.known.size} files", list.known.size >= 35 && list.known.all { it.length == 40 })
        val names = list.wides.associate { it.name to it.hack }
        assertTrue(listOf("emerald", "firered", "leafgreen", "ruby", "sapphire").all { names[it] == false })
        assertTrue(listOf("monomyth", "emeraldlegacy", "radicalred", "unbound").all { names[it] == true })
        for (wide in list.wides) {
            assertTrue("${wide.name}: room", wide.parts.any { it.kind == Kind.FREE && it.size > 0 })
            assertTrue("${wide.name}: code", wide.parts.count { it.kind == Kind.SAME } >= 14)
            // within the largest cartridge there is
            assertTrue(wide.name, wide.parts.all { it.at >= 0 && it.size > 0 && it.at + it.size <= 32 shl 20 })
        }
        // a cartridge with nothing on it is none of them
        assertNull(list.of { _, size -> ByteArray(size) { 0xFF.toByte() } })
        assertNull(list.of { _, size -> ByteArray(size) })
    }
}
