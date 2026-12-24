package com.nx.android.domain.recomp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class N3dsFileTest {

    private fun ByteArray.put(at: Int, text: String) = text.forEachIndexed { i, c -> this[at + i] = c.code.toByte() }
    private fun ByteArray.le(at: Int, value: Long, size: Int) = repeat(size) { this[at + it] = (value shr (8 * it)).toByte() }
    private fun ByteArray.be(at: Int, value: Long, size: Int) = repeat(size) { this[at + it] = (value shr (8 * (size - 1 - it))).toByte() }
    private fun read(file: ByteArray) = N3dsFiles.read { at, size -> if (at + size > file.size) null else file.copyOfRange(at.toInt(), at.toInt() + size) }

    /** A card's image with one partition at 0x4000. */
    private fun card(title: Long, unlocked: Boolean, program: String = ""): ByteArray = ByteArray(0x6000).apply {
        put(0x100, "NCSD"); le(0x108, title, 8); le(0x120, 0x20, 4)
        put(0x4100, "NCCH"); if (unlocked) this[0x418F] = 4
        if (program.isNotEmpty()) put(0x4200, program) else for (i in 0..7) this[0x4200 + i] = (0x91 + i).toByte()
    }

    @Test
    fun aCardSaysItsTitleAndWhetherItIsLocked() {
        assertEquals(N3dsFile("0004000000033500", N3dsKind.GAME, encrypted = false), read(card(0x0004000000033500, unlocked = true)))
        assertEquals(N3dsFile("0004000000033500", N3dsKind.GAME, encrypted = true), read(card(0x0004000000033500, unlocked = false)))
    }

    @Test
    fun aDumpAnOlderToolUnlockedNeedsNoKeys() {
        assertEquals(false, read(card(0x0004000000033500, unlocked = false, program = "zelda3d"))!!.encrypted)
    }

    @Test
    fun anUpdateIsNotTheGame() {
        assertEquals(N3dsKind.UPDATE, read(card(0x0004000E00033500, unlocked = true))!!.kind)
        assertEquals(N3dsKind.DLC, read(card(0x0004008C00033500, unlocked = true))!!.kind)
    }

    /** An installable: header, certificates (0xA00), ticket (0x350), title metadata (0xB34), then the content. */
    private fun installable(title: Long, locked: Boolean): ByteArray {
        val ticket = 0x2040 + 0xA00
        val tmd = ticket + 0x380
        val content = tmd + 0xB40
        return ByteArray(content + 0x400).apply {
            le(0, 0x2020, 4); le(8, 0xA00, 4); le(12, 0x350, 4); le(16, 0xB34, 4)
            be(tmd, 0x10004, 4); be(tmd + 0x140 + 0x4C, title, 8)
            if (!locked) { put(content + 0x100, "NCCH"); this[content + 0x18F] = 4 }
        }
    }

    @Test
    fun anInstallableSaysItsTitleToo() {
        assertEquals(N3dsFile("00040000001B5000", N3dsKind.GAME, encrypted = false), read(installable(0x00040000001B5000, locked = false)))
        assertEquals(N3dsFile("0004000E001B5000", N3dsKind.UPDATE, encrypted = true), read(installable(0x0004000E001B5000, locked = true)))
    }

    @Test
    fun aCompressedGameIsOneWhoseTitleIsNotKnownYet() {
        assertEquals("", read(ByteArray(0x400).apply { put(0, "Z3DS") })!!.titleId)
    }

    @Test
    fun otherFilesAreNone() {
        assertNull(read(ByteArray(0x400)))
        assertNull(read(ByteArray(20)))
        assertTrue(N3dsFiles.buildable("Game (USA).CCI") && N3dsFiles.buildable("x.zcia") && !N3dsFiles.buildable("x.3dsx") && !N3dsFiles.buildable("x"))
    }

    @Test
    fun theListIsFoundByTitleOrByName() {
        val games = PocketGames.parse(
            "# a comment\n" +
                "Animal Crossing: New Leaf\tPlayable\t\tFull speed\n" +
                "Pokémon X\tPlayable\t0004000000055D00\t\n" +
                "The Legend of Zelda: Majora's Mask 3D\tPlays well\t0004000000125500,0004000000125600\tGood\n" +
                "Odd\tUnheard of\t\t\n",
        )
        assertEquals(3, games.size)
        assertEquals("The Legend of Zelda: Majora's Mask 3D", PocketGames.find(games, "0004000000125600", "whatever")!!.name)
        assertEquals("Good", PocketGames.find(games, "", "Legend of Zelda, The - Majora's Mask 3D")!!.note)
        assertEquals(PocketStatus.PLAYABLE, PocketGames.find(games, "0004000000086300", "Animal Crossing - New Leaf")!!.status)
        assertEquals("Pokémon X", PocketGames.find(games, "", "Pokemon X")!!.name)
        assertNull(PocketGames.find(games, "", "Pokemon Y"))
    }
}
