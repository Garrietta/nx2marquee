package com.nx.android.data.recomp

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SaveBridgeTest {

    private lateinit var top: File
    private lateinit var srm: File
    private lateinit var folder: File

    @Before
    fun folders() {
        top = Files.createTempDirectory("saves").toFile()
        srm = File(top, "Saves/nds/Platinum.srm")
        folder = File(top, "Fulldex/saves/Platinum")
    }

    @After
    fun away() {
        top.deleteRecursively()
    }

    private fun save(seed: Int) = ByteArray(524288) { ((it * 31 + seed) % 251).toByte() }

    private fun File.put(bytes: ByteArray, at: Long): File {
        parentFile!!.mkdirs()
        writeBytes(bytes)
        setLastModified(at)
        return this
    }

    @Test
    fun aGameThatWasNeverPlayedStaysSo() {
        assertNull(SaveBridge.toFulldex(folder, "platinum.sav", srm))
        assertFalse(SaveBridge.toPlayer(srm, folder))
        assertFalse(srm.exists())
    }

    @Test
    fun fulldexGoesOnWhereThePlayerWas() {
        srm.put(save(1), 1_000_000)
        assertEquals(srm, SaveBridge.toFulldex(folder, "platinum.sav", srm))
        val there = File(folder, "platinum.sav")
        assertArrayEquals(save(1), there.readBytes())
        assertEquals(1_000_000L, there.lastModified())
        // and nothing moves again until one of them is played
        assertNull(SaveBridge.toFulldex(folder, "platinum.sav", srm))
        assertFalse(SaveBridge.toPlayer(srm, folder))
    }

    @Test
    fun theNewerOneWinsAndTheOlderIsKept() {
        srm.put(save(1), 1_000_000)
        File(folder, "platinum.sav").put(save(2), 2_000_000)
        assertTrue(SaveBridge.toPlayer(srm, folder))
        assertArrayEquals(save(2), srm.readBytes())
        val kept = File(folder, "replaced").listFiles()!!.single()
        assertTrue(kept.name, kept.name.startsWith("Platinum-") && kept.name.endsWith(".srm"))
        assertArrayEquals(save(1), kept.readBytes())
        // the player goes on, and Fulldex gets it back into the file it plays
        srm.put(save(3), 3_000_000)
        assertEquals(srm, SaveBridge.toFulldex(folder, "another-name.sav", srm))
        assertArrayEquals(save(3), File(folder, "platinum.sav").readBytes())
        assertFalse(File(folder, "another-name.sav").exists())
    }

    @Test
    fun aSaveNothingWasSavedInNeverTakesProgressAway() {
        srm.put(save(1), 1_000_000)
        val blank = File(folder, "emerald.sav").put(ByteArray(524288) { 0xFF.toByte() }, 2_000_000)
        assertFalse(SaveBridge.toPlayer(srm, folder))
        assertArrayEquals(save(1), srm.readBytes())
        // newer or not, it takes the progress there is
        assertEquals(srm, SaveBridge.toFulldex(folder, "Emerald.sav", srm))
        assertArrayEquals(save(1), blank.readBytes())
        assertFalse(File(folder, "replaced").exists())
    }

    @Test
    fun theFirstStartTakesTheNewestSaveThereIs() {
        srm.put(save(1), 1_000_000)
        val beside = File(top, "ROMs/nds/Platinum.sav").put(save(4), 4_000_000)
        val app = File(top, "ROMs/FullDex/saves/platinum.sav").put(save(5), 3_000_000)
        val broken = File(top, "ROMs/saves/platinum.sav").put(ByteArray(12345) { 5 }, 9_000_000)
        assertEquals(beside, SaveBridge.toFulldex(folder, "platinum.sav", srm, listOf(beside, app, broken)))
        assertArrayEquals(save(4), File(folder, "platinum.sav").readBytes())
        // afterwards only the app's own two are compared
        beside.put(save(6), 8_000_000)
        assertNull(SaveBridge.toFulldex(folder, "platinum.sav", srm, listOf(beside, app)))
    }

    @Test
    fun onlyTheLastFewReplacedOnesAreKept() {
        for (n in 1..30) {
            File(folder, "platinum.sav").put(save(n * 2), n * 2_000_000L)
            assertTrue(SaveBridge.toPlayer(srm, folder))
        }
        assertEquals(12, File(folder, "replaced").listFiles()!!.size)
    }
}
