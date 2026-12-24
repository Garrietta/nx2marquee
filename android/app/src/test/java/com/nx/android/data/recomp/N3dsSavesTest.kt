package com.nx.android.data.recomp

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class N3dsSavesTest {

    private val marquee = Files.createTempDirectory("marquee").toFile()
    private val id = "0004000000055D00"
    private val player = N3dsSaves.player(marquee, id)
    private val build = N3dsSaves.build(marquee, id)

    @After
    fun away() {
        marquee.deleteRecursively()
    }

    private fun save(place: N3dsSaves.Place, main: String, at: Long = 1_700_000_000_000L) {
        File(place.files, "sub").mkdirs()
        for ((name, text) in listOf("main" to main, "sub/more" to "$main and more")) File(place.files, name).apply { writeText(text); setLastModified(at) }
        place.note.writeText("0123456789abcdef")
    }

    private fun main(place: N3dsSaves.Place): String = File(place.files, "main").readText()

    @Test
    fun theFoldersAreTheTwoProgramsOwn() {
        assertTrue(player.files.path, player.files.path.endsWith("/title/00040000/00055d00/data/00000001"))
        assertTrue(build.files.path, build.files.path.endsWith("3DS/saves/$id/user/savedata/$id"))
    }

    @Test
    fun aNewBuildGoesOnFromTheEmulatorsSaveAndBackAgain() {
        save(player, "eight badges")
        assertTrue(N3dsSaves.toBuild(marquee, id))
        assertEquals("eight badges", main(build))
        assertEquals("eight badges and more", File(build.files, "sub/more").readText())
        assertEquals("0123456789abcdef", build.note.readText())
        // nothing new: nothing is moved
        assertFalse(N3dsSaves.toBuild(marquee, id))
        assertFalse(N3dsSaves.toPlayer(marquee, id))
        // played on in the build, then in the emulator, then in the build
        save(build, "the champion")
        assertTrue(N3dsSaves.toPlayer(marquee, id))
        assertEquals("the champion", main(player))
        save(player, "all of them")
        assertTrue(N3dsSaves.toBuild(marquee, id))
        assertEquals("all of them", main(build))
        assertNull(N3dsSaves.other(marquee, id))
    }

    @Test
    fun twoSavesThatWentTheirOwnWaysStayApart() {
        save(player, "eight badges", at = 1_700_000_000_000L)
        save(build, "a new game", at = 1_700_000_900_000L)
        assertFalse(N3dsSaves.toPlayer(marquee, id))
        assertFalse(N3dsSaves.toBuild(marquee, id))
        assertEquals("eight badges", main(player))
        assertEquals("a new game", main(build))
        assertEquals(1_700_000_000_000L, N3dsSaves.other(marquee, id))
    }

    @Test
    fun thePlayerSaysWhichOneCounts() {
        save(player, "eight badges")
        save(build, "a new game")
        assertTrue(N3dsSaves.take(marquee, id))
        assertEquals("eight badges", main(build))
        assertNull(N3dsSaves.other(marquee, id))
        val aside = File(marquee, "3DS/saves/$id/replaced").listFiles()!!.single()
        assertEquals("a new game", File(aside, "main").readText())
        // from here on it follows
        save(build, "the champion")
        assertTrue(N3dsSaves.toPlayer(marquee, id))
        assertEquals("the champion", main(player))
    }

    @Test
    fun changedOnBothSidesSinceItIsTwoSavesAgain() {
        save(player, "eight badges")
        N3dsSaves.toBuild(marquee, id)
        save(player, "one way")
        save(build, "the other way")
        assertFalse(N3dsSaves.toPlayer(marquee, id))
        assertFalse(N3dsSaves.toBuild(marquee, id))
        assertNotNull(N3dsSaves.other(marquee, id))
    }

    @Test
    fun noSaveIsNothingToGive() {
        assertFalse(N3dsSaves.toBuild(marquee, id))
        File(player.files, "sub").mkdirs()
        player.note.writeText("0123456789abcdef")
        File(player.files, "main").writeText("")
        assertFalse(N3dsSaves.toBuild(marquee, id))
        assertFalse(build.files.exists())
        assertFalse(N3dsSaves.take(marquee, id))
        assertNull(N3dsSaves.other(marquee, id))
    }
}
