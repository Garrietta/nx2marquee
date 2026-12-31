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

    private fun group(name: String, from: Int, n: Int, system: String = "switch") =
        ShelfGroup(name, List(n) { ShelfGame(from + it, ShelfMedias.of(system).box) })

    @Test
    fun everyGameStandsOnceAndNoShelfOverflows() {
        for (scale in listOf(1f, 1.15f, 1.25f)) for (width in listOf(300f, 372f, 545f, 900f)) {
            val sizes = ShelfSizes(scale)
            val groups = listOf(
                group("Switch", 0, 40), group("DS", 40, 3, "nds"), group("GBA", 43, 6, "gba"),
                group("NES", 49, 90, "nes"), group("Wii", 139, 1, "wii"), group("SNES", 140, 2, "snes"),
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
    fun aGroupStandsTogetherAndItsRoomShowsFronts() {
        val sizes = ShelfSizes()
        // nine Game Boy Advance games: one shelf, the last one played front out, no room for a second
        val gba = ShelfPlan.rows(listOf(group("GBA", 0, 9, "gba")), 431f, sizes)
        assertEquals(1, gba.size)
        assertEquals(listOf(1), gba[0].runs.map { it.fronts })
        // three Wii games: as many fronts as the shelf holds
        val wii = ShelfPlan.rows(listOf(group("Wii", 0, 3, "wii")), 431f, sizes)
        assertEquals(1, wii.size)
        assertEquals(3, wii[0].runs[0].fronts)
        // ninety: the first front out, the rest on a few shelves
        val many = ShelfPlan.rows(listOf(group("NES", 0, 90, "nes")), 431f, sizes)
        assertEquals(1, many[0].runs[0].fronts)
        assertEquals(90, many[0].runs[0].count)
        assertTrue(many.drop(1).all { it.runs[0].count == 0 })
        assertTrue("${many.size} shelves", many.size in 5..8)
        // a turned shelf has no room left for one more front
        for (rows in listOf(gba, wii, many)) for (row in rows) for (run in row.runs) {
            if (run.fronts < run.boxes.size) assertTrue(sizes.run(run.boxes, run.fronts + 1) > 431f)
        }
        // by name everything is a spine
        val az = ShelfPlan.rows(listOf(ShelfGroup("A", List(4) { ShelfGame(it, ShelfMedias.of("gba").box) }, spinesOnly = true)), 431f, sizes)
        assertEquals(0, az[0].runs[0].fronts)
        assertEquals(ShelfPose.SPINE, az[0].runs[0].pose(0))
    }

    @Test
    fun smallGroupsShareAShelf() {
        val rows = ShelfPlan.rows(listOf(group("Switch", 0, 2), group("DS", 2, 1, "nds"), group("GBA", 3, 9, "gba")), 431f) { 90f }
        assertEquals(listOf(listOf("Switch", "DS"), listOf("GBA")), rows.map { r -> r.runs.map { it.label } })
    }

    @Test
    fun theBoxesKeepTheirRealSizesBesideEachOther() {
        fun box(id: String) = ShelfMedias.of(id).box
        // a Switch case is narrower and thinner than a Wii one, a Super Nintendo box lies on its side, a Game Boy one is square
        assertTrue(box("switch").width < box("wii").width && box("switch").height < box("wii").height && box("switch").depth < box("wii").depth)
        assertTrue(box("snes").width > box("snes").height && box("n64").width > box("n64").height)
        assertTrue(box("3ds").width > box("3ds").height && box("ds").width > box("ds").height)
        assertEquals(box("gba").width, box("gba").height)
        val sizes = ShelfSizes()
        assertEquals(31f / 10f, sizes.item(ShelfPose.SPINE, box("snes")) / sizes.item(ShelfPose.SPINE, box("switch")), 0.001f)
        // the shapes of real scans (the middle one of a dozen for each system)
        val scans = mapOf(
            "nes" to 0.731f, "snes" to 1.407f, "n64" to 1.369f, "nds" to 1.113f, "3ds" to 1.13f, "gb" to 0.997f, "gbc" to 1.002f, "gba" to 1f,
            "vb" to 1.012f, "gc" to 0.703f, "wii" to 0.712f, "wiiu" to 0.714f, "psx" to 1f, "ps2" to 0.705f, "ps3" to 0.869f, "ps4" to 0.808f,
            "psp" to 0.58f, "vita" to 0.756f, "md" to 0.704f, "sms" to 0.706f, "gg" to 0.71f, "dc" to 1f, "32x" to 0.725f, "saturn" to 0.65f,
            "xbox" to 0.714f, "xbox360" to 0.708f, "a2600" to 0.735f, "a7800" to 0.725f, "3do" to 0.518f, "jaguar" to 0.711f, "lynx" to 0.815f,
        )
        for ((id, ratio) in scans) assertTrue("$id: $ratio", box(id).isFront(ratio))
        // a poster is not a scan of a 3DS box
        assertTrue(!box("3ds").isFront(0.667f))
        // the shape many scans are kept in, whatever the box's: the whole of it goes on a square box, a scan of a DS one stays as it is
        val kept = 256f / 229f
        assertEquals(kept, BoxFit.stretch(box("gba").over(kept)), 0.0001f)
        assertEquals(1f, BoxFit.stretch(box("nds").over(kept)), 0.02f)
        assertEquals(1.125f, BoxFit.stretch(1.24f), 0.0001f)
        assertTrue(BoxFit.near(box("gba").over(kept)) && !BoxFit.near(box("gba").over(0.667f)) && !BoxFit.near(box("gba").over(1.5f)))
        assertEquals(BoxFit.UPRIGHT, BoxFit.of(0.64f / (133f / 109f)))
        assertEquals(BoxFit.ACROSS, BoxFit.of(1.78f / (105f / 158f)))
        assertEquals(BoxFit.FILL, BoxFit.of(0.64f / (105f / 158f)))
    }

    @Test
    fun aScanIsFoundByTheGamesName() {
        fun same(a: String, b: String) = assertEquals(BoxNames.key(a), BoxNames.key(b))
        same("The Legend of Zelda: Ocarina of Time", "Legend of Zelda, The - Ocarina of Time (USA)")
        same("Pok\u00E9mon Ultra Sun", "Pokemon Ultra Sun (USA) (En,Ja,Fr,De,Es,It,Zh,Ko)")
        same("Pok\u00E9mon Emerald", "Pokemon - Emerald Version (USA, Europe)")
        same("Mario & Luigi: Superstar Saga", "Mario _ Luigi - Superstar Saga (USA)")
        same("Kirby's Dream Land", "Kirby\u2019s Dream Land (USA, Europe)")
        assertTrue(BoxNames.key("Super Mario Galaxy") != BoxNames.key("Super Mario Galaxy 2"))
        assertTrue(BoxNames.key("A") == "a")
    }

    @Test
    fun theArrowsWalkTheShelves() {
        val rows = ShelfPlan.rows(listOf(group("a", 0, 90).copy(spinesOnly = true)), 372f)
        val first = rows[0].games
        assertEquals(rows[1].games[3], ShelfPlan.step(rows, first[3], down = true))
        assertNull(ShelfPlan.step(rows, first[3], down = false))
        assertEquals(1, ShelfPlan.beside(rows, 0, forward = true))
        assertNull(ShelfPlan.beside(rows, 0, forward = false))
        assertNull(ShelfPlan.beside(rows, 89, forward = true))
        // under a front lies the spine closest to its middle
        val mixed = ShelfPlan.rows(listOf(group("a", 0, 90)), 372f)
        val under = ShelfPlan.step(mixed, 0, down = true)!!
        assertTrue("$under", mixed[1].games.indexOf(under) in 2..5)
    }

    @Test
    fun theLooksAndTheSystems() {
        assertEquals(AppLook.SPOTLIGHT, AppLook.fromString(null))
        assertEquals(AppLook.SHELF, AppLook.fromString("shelf"))
        assertEquals("DS", ShelfMedias.of("ds").code)
        assertEquals(0xFF107C10.toInt(), ShelfMedias.of("xbox360", "Xbox 360").color)
        val gba = ShelfMedias.of("gba")
        assertEquals(ShelfMedias.tinted(gba, "Moss"), ShelfMedias.tinted(gba, "Moss"))
        for (id in listOf("switch", "nds", "gc", "psx", "ps2", "nes", "fds", "snes", "n64", "gb", "gbc", "gba", "vb", "android", "pc", "wiiu", "ps4", "ps5", "md", "sms", "segacd", "pce", "a2600", "a7800", "lynx", "jaguar", "3do", "ngp", "ws", "xbox", "xboxone")) {
            val m = ShelfMedias.of(id)
            assertTrue("$id is readable", LookColors.contrast(m.ink, m.color) >= 4.5)
        }
        for (t in 0..40) {
            val m = ShelfMedias.tinted(gba, "game $t")
            assertTrue(LookColors.contrast(m.ink, m.color) >= 4.5)
        }
    }

    private fun cover(size: Int = 48, at: (Int, Int) -> Long) = IntArray(size * size) { at(it % size, it / size).toInt() }

    @Test
    fun aBoxTakesTheColourOfItsCover() {
        val gba = ShelfMedias.of("gba").sheet
        // a silver strip down the left, then red art with a white name in the middle
        val red = cover { x, y -> if (x < 11) 0xFFC8CBD0 else if (x in 20..40 && y in 8..16) 0xFFFFFFFF else 0xFFD8532A }
        assertTrue(gba.printedOn(red, 48))
        val p = LookColors.paint(red, 48, gba, printed = true)!!
        assertEquals(LookColors.WHITE, p.ink)
        val r = (p.color shr 16) and 0xFF
        assertTrue("red leads", r > 2 * ((p.color shr 8) and 0xFF) && r > 2 * (p.color and 0xFF))
        // yellow stays yellow, with dark words
        val yellow = LookColors.paint(cover { _, _ -> 0xFFF8E400 }, 48, ShelfMedias.of("nes").sheet, printed = false)!!
        assertTrue(yellow.ink != LookColors.WHITE)
        // whatever the cover, the words are readable all the way down
        for (h in 0..11) for (v in listOf(0x30, 0x80, 0xD0, 0xFF)) {
            val a = cover { x, y -> if ((x + y * h) % 5 < 3) 0xFF000000L or ((v * (h % 3) / 2).toLong() shl 16) or ((v * (h % 4) / 3).toLong() shl 8) or (v * (h % 5) / 4).toLong() else if (y < 20) 0xFFFFFFFF else 0xFF000000 }
            val q = LookColors.paint(a, 48, gba, printed = false)!!
            assertTrue("$h $v", LookColors.contrast(q.ink, q.color) >= 4.4)
            for (b in q.bands) assertTrue("$h $v band", LookColors.contrast(q.ink, b) >= 3.4)
        }
        assertNull(LookColors.paint(IntArray(48 * 48), 48, gba, printed = false))
    }

    @Test
    fun aWholeFrontHasItsSystemsStrip() {
        val ps4 = ShelfMedias.of("ps4").sheet
        assertTrue(ps4.printedOn(cover { _, y -> if (y < 6) 0xFF0060B0 else 0xFF802010 }, 48))
        assertTrue(!ps4.printedOn(cover { _, _ -> 0xFF802010 }, 48))
        // a Game Boy Advance's is known by where it ends, for a cover may be as grey as it is: space in black, white and navy
        val gba = ShelfMedias.of("gba").sheet
        fun space(x: Int, y: Int) = when (((x + y) / 9 + 2) % 4) { 0 -> 0xFF101014; 1 -> 0xFFE8E8F0; 2 -> 0xFF26262E; else -> 0xFF50508C }
        fun silver(x: Int, y: Int) = if (x in 3..5 && y in 4..42 && y % 3 > 0) 0xFF202024 else 0xFFE4E6EA - 0x010101L * (y * 2)
        assertTrue(gba.printedOn(cover { x, y -> if (x < 9) silver(x, y) else space(x, y) }, 48))
        assertTrue(!gba.printedOn(cover(at = ::space), 48))
        // grey all over, its edge somewhere else; and a cover that is plain where the strip would be
        assertTrue(!gba.printedOn(cover { x, y -> if (x < 24) silver(x, y) else space(x, y) }, 48))
        assertTrue(!gba.printedOn(cover { x, y -> if (x < 10) 0xFF808488 else if (y < 24) 0xFF84888C else 0xFFC03018 }, 48))
        val n3ds = ShelfMedias.of("3ds").sheet
        assertTrue(n3ds.printedOn(cover { x, _ -> if (x >= 43) 0xFFFFFFFF else 0xFF802010 }, 48))
        assertTrue(!n3ds.printedOn(cover { x, _ -> if (x < 5) 0xFFFFFFFF else 0xFF802010 }, 48))
        for (id in listOf("switch", "switch2", "gb", "gbc", "gba", "nds", "3ds", "gc", "wii", "wiiu", "psx", "ps2", "ps3", "ps4", "ps5", "psp", "vita", "xbox", "xbox360", "xboxone", "snes", "n64")) {
            val w = ShelfMedias.of(id).sheet
            assertTrue("$id is readable", LookColors.contrast(w.color, w.ink) >= 4.5)
        }
    }
}
