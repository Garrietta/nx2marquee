package com.nx.android.domain.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** NX Redux's library paths for a ROM, as its own shortcuts carry them. */
class NxReduxTest {

    @Test
    fun `the folder id is NX Redux's own`() {
        assertEquals("811c9dc5", NxRedux.fnv1a32(""))
        assertEquals("e40c292c", NxRedux.fnv1a32("a"))
        assertEquals("bf9cf968", NxRedux.fnv1a32("foobar"))
        assertEquals("ROMs-1f2f4eb2", NxRedux.extraId("/storage/emulated/0/ROMs/"))
        // a space is not kept: it becomes '_'
        assertEquals("My_Games-003c3684", NxRedux.extraId("/storage/emulated/0/My Games"))
        assertEquals("folder-811c9dc5", NxRedux.idFor("***", ""))
    }

    @Test
    fun `a game in NX Redux's home is its Roms path`() {
        val home = { dir: String -> dir == "/storage/emulated/0/NXRedux" }
        assertEquals(
            "/Roms/Game Boy Advance (GBA)/monomyth.gba",
            NxRedux.gamePath("/storage/emulated/0/NXRedux/Roms/Game Boy Advance (GBA)/monomyth.gba", home, null),
        )
        // a disc folder's sheet
        assertEquals(
            "/Roms/PlayStation (PS)/FF7/FF7.m3u",
            NxRedux.gamePath("/storage/emulated/0/NXRedux/Roms/PlayStation (PS)/FF7/FF7.m3u", home, null),
        )
        // straight in Roms/: no system folder, no game
        assertNull(NxRedux.gamePath("/storage/emulated/0/NXRedux/Roms/loose.gba", home, null))
    }

    @Test
    fun `a game in a folder added to NX Redux is its Extra path`() {
        val noHome = { _: String -> false }
        assertEquals(
            "/Extra/ROMs-1f2f4eb2/gba/monomyth v1.0.gba",
            NxRedux.gamePath("/storage/emulated/0/ROMs/gba/monomyth v1.0.gba", noHome, "/storage/emulated/0/ROMs"),
        )
        // a Roms folder that is not NX Redux's home is an added folder like any other
        assertEquals(
            "/Extra/ROMs-1f2f4eb2/Roms/x.gba",
            NxRedux.gamePath("/storage/emulated/0/ROMs/Roms/x.gba", noHome, "/storage/emulated/0/ROMs"),
        )
        assertNull(NxRedux.gamePath("/storage/emulated/0/Other/x.gba", noHome, "/storage/emulated/0/ROMs"))
        assertNull(NxRedux.gamePath("/storage/emulated/0/ROMs/x.gba", noHome, null))
    }

    @Test
    fun `the top folder of a ROM's storage`() {
        assertEquals("/storage/emulated/0/ROMs", NxRedux.topFolder("/storage/emulated/0/ROMs/gba/x.gba"))
        assertEquals("/storage/1234-ABCD/Games", NxRedux.topFolder("/storage/1234-ABCD/Games/snes/y.sfc"))
        assertNull(NxRedux.topFolder("/storage/emulated/0/x.gba"))
        assertNull(NxRedux.topFolder("/data/x.gba"))
    }

    @Test
    fun `NX Redux is offered for the systems it plays`() {
        assertTrue("gba" in NxRedux.SYSTEMS)
        assertTrue("wiiu" in NxRedux.SYSTEMS)
        assertFalse("switch" in NxRedux.SYSTEMS)
        val gba = GameSystems.byId("gba")!!
        assertTrue(EmulatorRecipes.forSystem(gba).any { it.id == NxRedux.ID })
        assertFalse(EmulatorRecipes.forSystem(GameSystems.byId("switch")!!).any { it.id == NxRedux.ID })
    }

    @Test
    fun `NX Redux's lists give its games' paths`() {
        val recent = "/Extra/Roms-9a8b7c6d/GBA/Pokemon Emerald.gba\tEmerald\n/Roms/Super Nintendo (SFC)/smw.sfc\n\n# not a path\n"
        assertEquals(
            listOf("/Extra/Roms-9a8b7c6d/GBA/Pokemon Emerald.gba", "/Roms/Super Nintendo (SFC)/smw.sfc"),
            NxRedux.parseList(recent),
        )
    }

    @Test
    fun `an added folder's id is learnt from a game NX Redux lists in it`() {
        val files = setOf(
            "/storage/emulated/0/Games/Roms/GBA/Pokemon Emerald.gba",
            "/storage/emulated/0/Games/Roms/GBA/monomyth v1.0.gba",
        )
        val listed = listOf("/Extra/Roms-9a8b7c6d/GBA/Pokemon Emerald.gba", "/Roms/Super Nintendo (SFC)/smw.sfc")
        val learnt = NxRedux.learnRoot("/storage/emulated/0/Games/Roms/GBA/monomyth v1.0.gba", listed) { it in files }
        assertEquals("/storage/emulated/0/Games/Roms" to "Roms-9a8b7c6d", learnt)
        // the learnt id wins over the worked-out one, and over the top folder
        assertEquals(
            "/Extra/Roms-9a8b7c6d/GBA/monomyth v1.0.gba",
            NxRedux.gamePath("/storage/emulated/0/Games/Roms/GBA/monomyth v1.0.gba", { false }, "/storage/emulated/0/Games", learnt),
        )
        // no listed game under the ROM's folders: nothing learnt
        assertNull(NxRedux.learnRoot("/storage/emulated/0/Other/x.gba", listed) { it in files })
        assertNull(NxRedux.learnRoot("/storage/emulated/0/Games/Roms/GBA/x.gba", emptyList()) { true })
    }
}
