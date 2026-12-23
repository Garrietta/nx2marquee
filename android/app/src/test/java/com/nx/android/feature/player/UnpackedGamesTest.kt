package com.nx.android.feature.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class UnpackedGamesTest {
    private val root: File = Files.createTempDirectory("unpacked").toFile()

    private fun game(name: String, played: Long): File = File(root, name).apply {
        mkdirs()
        File(this, "$name.gba").writeText(name)
        setLastModified(played)
    }

    @Test
    fun theGamesPlayedLastStay() {
        for (i in 1..6) game("g$i", i * 100_000L)
        // the oldest is played again: it stays, and the two oldest of the others go with what was in them
        keepRecent(File(root, "g1"), kept = 4, now = 900_000L)
        assertEquals(setOf("g1", "g4", "g5", "g6"), root.list()!!.toSet())
        assertTrue(File(root, "g1/g1.gba").exists())
        root.deleteRecursively()
    }

    @Test
    fun aFewGamesAllStay() {
        for (i in 1..3) game("g$i", i * 100_000L)
        keepRecent(File(root, "g3"))
        assertEquals(3, root.list()!!.size)
        root.deleteRecursively()
    }
}
