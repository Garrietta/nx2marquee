package com.nx.android.domain.emulation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun `every skin fits the screen with its controls apart and off the picture`() {
        // the Fold's cover screen and inner screen, both ways round, a wide phone, and a plain phone
        val screens = listOf(
            445f to 704f, 704f to 445f, 411f to 920f, 920f to 411f, 840f to 760f, 760f to 840f, 360f to 780f, 780f to 360f,
        )
        // a two-screen console also shows one screen large, the top one or the touch screen
        val shown = BuiltInCores.SYSTEM_IDS.mapNotNull { BuiltInCores.forSystem(it) }.flatMap { s ->
            listOf(Triple(s, false, false)) + if (s.dual == null) emptyList() else listOf(Triple(s, true, false), Triple(s, true, true))
        }
        for ((system, one, swapped) in shown) for ((w, h) in screens) {
            val kind = system.pad
            val skin = PadLayouts.skin(kind, system.aspect, w, h, system.dual, one, swapped)
            val where = "${system.systemId} ${w}x$h (${if (skin.wings) "wings" else "band"}${if (one) ", one screen" else ""})"
            val controls = skin.controls
            val pic = skin.screen
            assertTrue("$where has a menu", controls.any { it is PadControl.Menu })
            val screens = listOfNotNull(pic, skin.second)
            for (p in screens) assertTrue("$where: $p is on the screen", p.left >= 0f && p.top >= 0f && p.right <= w && p.bottom <= h)
            val dual = system.dual
            assertEquals("$where: what swaps the screens", one, controls.any { it is PadControl.Swap })
            if (dual != null && one) {
                val inset = skin.inset!!
                assertEquals("$where: the large screen's shape", if (swapped) dual.bottomAspect else dual.topAspect, pic.width / pic.height, 0.01f)
                assertEquals("$where: the small screen's shape", if (swapped) dual.topAspect else dual.bottomAspect, inset.width / inset.height, 0.01f)
                assertTrue("$where: the small one is in the large one's corner", inset.right == pic.right && inset.top == pic.top && inset.width < pic.width / 3f)
                val apart = PadLayouts.skin(kind, system.aspect, w, h, dual).screen
                if (!swapped) assertTrue("$where: no smaller than beside the other", pic.width * pic.height >= apart.width * apart.height * 0.98f)
            } else if (dual == null) {
                assertEquals("$where keeps the picture's shape", system.aspect, pic.width / pic.height, 0.01f)
                assertTrue("$where: the picture is not tiny ($pic)", pic.width * pic.height >= w * h * 0.14f)
            } else {
                val second = skin.second
                assertNotNull("$where shows the touch screen apart", second)
                second!!
                assertEquals("$where: the top screen's shape", dual.topAspect, pic.width / pic.height, 0.01f)
                assertEquals("$where: the touch screen's shape", dual.bottomAspect, second.width / second.height, 0.01f)
                assertTrue("$where: the touch screen is the smaller", second.width < pic.width)
                assertTrue("$where: the touch screen is under the top one", second.top > pic.bottom)
                assertFalse("$where: the screens' bezels meet", pic.inflate(PadLayouts.BEZEL).intersects(second.inflate(PadLayouts.BEZEL)))
                assertTrue("$where: the top screen is not tiny ($pic)", pic.width * pic.height >= w * h * 0.12f)
            }
            for (c in controls) {
                val b = PadLayouts.boundsOf(c)
                assertTrue("$where: $c leaves the screen", b.left >= 0f && b.top >= 0f && b.right <= w && b.bottom <= h)
                for (p in screens) assertFalse("$where: $c is on a screen", b.intersects(p.inflate(PadLayouts.BEZEL)))
            }
            skin.grille?.let { g -> for (c in controls) assertFalse("$where: the grille is under $c", g.intersects(PadLayouts.boundsOf(c))) }
            for (i in controls.indices) for (j in i + 1 until controls.size) {
                val a = PadLayouts.boundsOf(controls[i])
                val b = PadLayouts.boundsOf(controls[j])
                val overlap = a.left < b.right - 2f && b.left < a.right - 2f && a.top < b.bottom - 2f && b.top < a.bottom - 2f
                if (overlap) {
                    // two round controls only clash when the circles meet, not their boxes
                    val ra = radius(controls[i])
                    val rb = radius(controls[j])
                    if (ra != null && rb != null) {
                        val dx = controls[i].x - controls[j].x
                        val dy = controls[i].y - controls[j].y
                        assertTrue("$where: ${controls[i]} meets ${controls[j]}", dx * dx + dy * dy >= (ra + rb) * (ra + rb))
                    } else {
                        throw AssertionError("$where: ${controls[i]} is on ${controls[j]}")
                    }
                }
            }
        }
    }

    @Test
    fun `the folded phone held upright puts the controls under the picture, sideways beside it`() {
        val upright = PadLayouts.skin(PadKind.SNES, 4f / 3f, 445f, 704f)
        assertFalse(upright.wings)
        for (c in upright.controls) assertTrue("$c", c.y > upright.screen.bottom)
        val sideways = PadLayouts.skin(PadKind.SNES, 4f / 3f, 920f, 411f)
        assertTrue(sideways.wings)
        val ds = BuiltInCores.forSystem("nds")!!
        // the folded phone upright: the DS's top screen across the top, its touch screen small in the band under it
        val upright2 = PadLayouts.skin(PadKind.DS, ds.aspect, 445f, 704f, ds.dual)
        assertFalse(upright2.wings)
        assertTrue(upright2.second!!.width <= upright2.screen.width * 0.55f)
        val n3ds = BuiltInCores.forSystem("3ds")!!
        assertNotNull(PadLayouts.skin(PadKind.N3DS, n3ds.aspect, 445f, 704f, n3ds.dual).controls.firstOrNull { it is PadControl.Stick })
    }

    @Test
    fun `with a controller one of two screens fills the phone, and the other is beside it, under it or over its corner`() {
        val ds = BuiltInCores.forSystem("nds")!!.dual!!
        val n3ds = BuiltInCores.forSystem("3ds")!!.dual!!
        fun apart(a: Box, b: Box) = a.right <= b.left + 0.5f || b.right <= a.left + 0.5f || a.bottom <= b.top + 0.5f || b.bottom <= a.top + 0.5f
        // (the shape, the screen, whether the small one has a place of its own)
        val cases = listOf(
            Triple(ds, 2520f to 1080f, true), Triple(ds, 1864f to 1408f, false), Triple(ds, 1408f to 1864f, true),
            Triple(n3ds, 2520f to 1080f, true), Triple(n3ds, 1864f to 1408f, true), Triple(n3ds, 1080f to 2520f, true),
            Triple(ds, 1502f to 950f, false), Triple(n3ds, 1502f to 950f, false),
        )
        for ((dual, size, room) in cases) for (swapped in listOf(false, true)) {
            val (w, h) = size
            val large = if (swapped) dual.bottomAspect else dual.topAspect
            val small = if (swapped) dual.topAspect else dual.bottomAspect
            val (a, b) = DualView.one(large, small, w, h)
            val where = "${w}x$h $large: $a $b"
            assertTrue(where, kotlin.math.abs(a.width - w) < 1f || kotlin.math.abs(a.height - h) < 1f)
            assertEquals(where, large, a.width / a.height, 0.01f)
            assertEquals(where, small, b.width / b.height, 0.01f)
            for (each in listOf(a, b)) assertTrue(where, each.left >= -0.5f && each.top >= -0.5f && each.right <= w + 0.5f && each.bottom <= h + 0.5f)
            assertTrue("$where: the small one can be read", b.width >= w * 0.14f)
            if (!swapped) assertEquals(where, room, apart(a, b))
            // the foot of the large one, where games have their text, is free
            val foot = Box(a.left, a.bottom - a.height / 4f, a.right, a.bottom)
            assertTrue("$where: the small one is not over the text", apart(foot, b))
        }
    }

    @Test
    fun `the two screens are cut out of the core's frame with nothing of the other`() {
        val ds = BuiltInCores.forSystem("nds")!!.dual!!
        assertEquals(Box(0.5f / 256, 0.5f / 384, 255.5f / 256, 191.5f / 384), ds.topSrc)
        assertEquals(Box(0.5f / 256, 192.5f / 384, 255.5f / 256, 383.5f / 384), ds.bottomSrc)
        val n3ds = BuiltInCores.forSystem("3ds")!!.dual!!
        assertEquals(Box(0.5f / 400, 0.5f / 480, 399.5f / 400, 239.5f / 480), n3ds.topSrc)
        assertEquals(Box(40.5f / 400, 240.5f / 480, 359.5f / 400, 479.5f / 480), n3ds.bottomSrc)
        assertEquals(listOf(4f / 3f, 4f / 3f, 5f / 3f, 4f / 3f), listOf(ds.topAspect, ds.bottomAspect, n3ds.topAspect, n3ds.bottomAspect))
    }

    @Test
    fun `both screens are side by side on a wide phone and one over the other on a tall one`() {
        val ds = BuiltInCores.forSystem("nds")!!.dual!!
        val (a, b) = DualView.both(ds.topAspect, ds.bottomAspect, 2520f, 1080f)
        assertTrue("$a $b", a.right <= b.left + 0.5f && a.height > 900f && kotlin.math.abs(a.height - b.height) < 1f)
        val (c, d) = DualView.both(ds.topAspect, ds.bottomAspect, 1080f, 2520f)
        assertTrue("$c $d", c.bottom <= d.top + 0.5f && c.width > 1000f)
    }

    private fun radius(c: PadControl): Float? = when (c) {
        is PadControl.Dpad -> c.radius
        is PadControl.Button -> c.radius
        is PadControl.Stick -> c.radius
        is PadControl.StickButton -> c.radius
        is PadControl.Menu -> c.radius
        is PadControl.Swap -> c.radius
        is PadControl.Bar -> null
    }

}
