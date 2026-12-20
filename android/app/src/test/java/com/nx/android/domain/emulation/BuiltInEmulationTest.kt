package com.nx.android.domain.emulation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The built-in player's cores per system and the touch pad's layouts. */
class BuiltInEmulationTest {

    @Test
    fun `every Nintendo system the cores job builds has its core`() {
        val expected = mapOf(
            "nes" to "fceumm", "fds" to "fceumm", "snes" to "snes9x", "gb" to "gambatte", "gbc" to "gambatte",
            "gba" to "mgba", "nds" to "melondsds", "n64" to "mupen64plus_next", "vb" to "mednafen_vb",
            "pokemini" to "pokemini", "3ds" to "azahar", "gc" to "dolphin", "wii" to "dolphin",
        )
        assertEquals(expected.keys, BuiltInCores.SYSTEM_IDS)
        for ((system, core) in expected) assertEquals(system, core, BuiltInCores.forSystem(system)!!.core.id)
        assertNull(BuiltInCores.forSystem("switch"))
        assertNull(BuiltInCores.forSystem("psx"))
        // the files are the workflow's outputs, lib-prefixed
        for (c in BuiltInCores.CORES) assertTrue(c.library, c.library.startsWith("lib") && c.library.endsWith("_libretro_android.so"))
        assertEquals("libmupen64plus_next_gles3_libretro_android.so", BuiltInCores.MUPEN64PLUS_NEXT.library)
    }

    @Test
    fun `Dolphin gets a GameCube pad or a sideways Wii Remote`() {
        assertEquals(1, BuiltInCores.forSystem("gc")!!.port0Device)
        assertEquals(0x201, BuiltInCores.forSystem("wii")!!.port0Device)
        assertNull(BuiltInCores.forSystem("snes")!!.port0Device)
        // the big cores keep their own saves rather than a resume state
        assertTrue(!BuiltInCores.forSystem("wii")!!.core.resume)
        assertTrue(BuiltInCores.forSystem("gba")!!.core.resume)
    }

    @Test
    fun `the game inside a zip is the largest file the core opens`() {
        val entries = listOf("readme.txt" to 900L, "Game (USA).sfc" to 1_048_576L, "Game (Europe).sfc" to 2_097_152L, "dir/" to 0L)
        assertEquals("Game (Europe).sfc", BuiltInCores.zipEntry(entries, BuiltInCores.SNES9X))
        assertNull(BuiltInCores.zipEntry(listOf("readme.txt" to 1L), BuiltInCores.SNES9X))
        assertEquals("gb", BuiltInCores.extensionOf("roms/Tetris.GB"))
        assertEquals("Tetris (World)", BuiltInCores.saveStem("/sdcard/ROMs/gb/Tetris (World).gb"))
        assertEquals("game", BuiltInCores.saveStem(".gb"))
    }

    @Test
    fun `the touch pad fits the screen without controls on top of each other`() {
        // the Fold's cover screen and inner screen, both ways round, and a plain phone
        val screens = listOf(411f to 920f, 920f to 411f, 840f to 760f, 760f to 840f, 360f to 780f, 780f to 360f)
        for (kind in PadKind.entries) for ((w, h) in screens) {
            val controls = PadLayouts.layout(kind, w, h)
            assertTrue("$kind has a menu", controls.any { it is PadControl.Menu })
            for (c in controls) {
                val b = bounds(c)
                assertTrue("$kind ${w}x$h: $c leaves the screen", b[0] >= 0f && b[1] >= 0f && b[2] <= w && b[3] <= h)
            }
            for (i in controls.indices) for (j in i + 1 until controls.size) {
                val a = bounds(controls[i])
                val b = bounds(controls[j])
                val overlap = a[0] < b[2] - 2f && b[0] < a[2] - 2f && a[1] < b[3] - 2f && b[1] < a[3] - 2f
                if (overlap) {
                    // two round controls only clash when the circles meet, not their boxes
                    val ra = radius(controls[i])
                    val rb = radius(controls[j])
                    if (ra != null && rb != null) {
                        val dx = controls[i].x - controls[j].x
                        val dy = controls[i].y - controls[j].y
                        assertTrue("$kind ${w}x$h: ${controls[i]} meets ${controls[j]}", dx * dx + dy * dy >= (ra + rb) * (ra + rb))
                    } else {
                        throw AssertionError("$kind ${w}x$h: ${controls[i]} is on ${controls[j]}")
                    }
                }
            }
        }
    }

    @Test
    fun `portrait keeps a band under the picture`() {
        val band = PadLayouts.bandHeight(411f, 920f)
        assertTrue(band in 250f..380f)
        // every control but the menu sits in the band
        for (c in PadLayouts.layout(PadKind.SNES, 411f, 920f)) assertTrue("$c", c.y >= 920f - band - 1f)
        assertNotNull(PadLayouts.layout(PadKind.N3DS, 411f, 920f).firstOrNull { it is PadControl.Stick })
    }

    private fun radius(c: PadControl): Float? = when (c) {
        is PadControl.Dpad -> c.radius
        is PadControl.Button -> c.radius
        is PadControl.Stick -> c.radius
        is PadControl.StickButton -> c.radius
        is PadControl.Menu -> c.radius
        is PadControl.Bar -> null
    }

    private fun bounds(c: PadControl): FloatArray {
        val r = radius(c)
        return if (r != null) floatArrayOf(c.x - r, c.y - r, c.x + r, c.y + r)
        else (c as PadControl.Bar).let { floatArrayOf(it.x - it.width / 2, it.y - it.height / 2, it.x + it.width / 2, it.y + it.height / 2) }
    }
}
