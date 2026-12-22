package com.nx.android.domain.look

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {

    private fun solid(argb: Long, n: Int = 400) = IntArray(n) { argb.toInt() }

    @Test
    fun everyTintLeavesWhiteTextReadable() {
        for (r in 0..255 step 51) for (g in 0..255 step 51) for (b in 0..255 step 51) {
            val t = LookColors.of(IntArray(100) { (0xFF shl 24) or (r shl 16) or (g shl 8) or b })
            assertTrue("ground of $r,$g,$b", LookColors.contrast(LookColors.WHITE, t.ground) >= 10.9)
            assertTrue("raised of $r,$g,$b", LookColors.contrast(LookColors.WHITE, t.raised) >= 7.4)
            assertTrue("glow of $r,$g,$b", LookColors.contrast(t.glow, t.ground) >= 6.0)
        }
    }

    @Test
    fun theTintFollowsTheArt() {
        val teal = LookColors.of(solid(0xFF0B7A75))
        assertTrue((teal.ground and 0xFF) > ((teal.ground shr 16) and 0xFF))
        val red = LookColors.of(solid(0xFFC21807))
        assertTrue(((red.ground shr 16) and 0xFF) > (red.ground and 0xFF))
        // black, white and transparent pictures have no colour of their own
        assertEquals(LookColors.DEFAULT, LookColors.of(solid(0xFF000000)))
        assertEquals(LookColors.DEFAULT, LookColors.of(solid(0xFFFFFFFF)))
        assertEquals(LookColors.DEFAULT, LookColors.of(solid(0x00FF0000)))
        assertEquals(LookColors.DEFAULT, LookColors.of(IntArray(0)))
    }

    @Test
    fun aSmallPatchOfColourOnGreyIsItsColour() {
        val px = solid(0xFF808080, 1000)
        for (i in 0 until 120) px[i] = 0xFF1133EE.toInt()
        val t = LookColors.of(px)
        assertTrue((t.ground and 0xFF) > ((t.ground shr 16) and 0xFF))
    }

    private fun group(name: String, from: Int, n: Int, form: ShelfForm = ShelfForm.CASE) =
        ShelfGroup(name, List(n) { ShelfGame(from + it, form) })

    @Test
    fun everyGameStandsOnceAndNoShelfOverflows() {
        val sizes = ShelfSizes()
        for (width in listOf(300f, 427f, 545f, 900f)) {
            val groups = listOf(
                group("Switch", 0, 40), group("DS", 40, 3), group("GBA", 43, 6, ShelfForm.CART),
                group("NES", 49, 90, ShelfForm.CART), group("Wii", 139, 1), group("PS2", 140, 2),
            )
            val rows = ShelfPlan.rows(groups, width, sizes) { 84f }
            assertEquals((0 until 142).toList(), rows.flatMap { it.games })
            for (row in rows) {
                val w = row.runs.sumOf { it.width.toDouble() } + (row.runs.size - 1) * sizes.groupGap
                assertTrue("$w on $width", w <= width + 0.01)
            }
        }
    }

    @Test
    fun aFewShowTheirFrontsAndManyTheirSpines() {
        assertEquals(ShelfPose.FRONT, ShelfPlan.poseOf(group("a", 0, 3), 427f))
        assertEquals(ShelfPose.SPINE, ShelfPlan.poseOf(group("a", 0, 12), 427f))
        assertEquals(ShelfPose.CART, ShelfPlan.poseOf(group("a", 0, 7, ShelfForm.CART), 427f))
        assertEquals(ShelfPose.SPINE, ShelfPlan.poseOf(group("a", 0, 30, ShelfForm.CART), 427f))
    }

    @Test
    fun theArrowsWalkTheShelves() {
        val rows = ShelfPlan.rows(listOf(group("a", 0, 40)), 427f)
        val first = rows[0].games
        assertEquals(rows[1].games[3], ShelfPlan.step(rows, first[3], down = true))
        assertNull(ShelfPlan.step(rows, first[3], down = false))
        assertEquals(1, ShelfPlan.beside(rows, 0, forward = true))
        assertNull(ShelfPlan.beside(rows, 0, forward = false))
        assertNull(ShelfPlan.beside(rows, 39, forward = true))
    }

    @Test
    fun theLooksAndTheSystems() {
        assertEquals(AppLook.SPOTLIGHT, AppLook.fromString(null))
        assertEquals(AppLook.SHELF, AppLook.fromString("shelf"))
        assertEquals("DS", ShelfMedias.of("ds").code)
        assertEquals(0xFF107C10.toInt(), ShelfMedias.of("xbox360", "Xbox 360").color)
        val gba = ShelfMedias.of("gba")
        assertEquals(ShelfMedias.tinted(gba, "Moss"), ShelfMedias.tinted(gba, "Moss"))
        for (id in listOf("switch", "nds", "gc", "psx", "ps2", "nes", "fds", "snes", "n64", "gb", "gbc", "gba", "vb", "android", "pc", "wiiu")) {
            val m = ShelfMedias.of(id)
            assertTrue("$id is readable", LookColors.contrast(m.ink, m.color) >= 4.5)
        }
        for (t in 0..40) {
            val m = ShelfMedias.tinted(gba, "game $t")
            assertTrue(LookColors.contrast(m.ink, m.color) >= 4.5)
        }
    }
}
