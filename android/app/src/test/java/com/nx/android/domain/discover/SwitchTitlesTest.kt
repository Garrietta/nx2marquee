package com.nx.android.domain.discover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Title IDs and title words, as dump file names carry them. */
class SwitchTitlesTest {

    @Test
    fun `a search looks past case and accents`() {
        assertTrue(SwitchTitles.found("Pokémon X", "pokemon x"))
        assertTrue(SwitchTitles.found("Pokemon Omega Ruby", "POKÉMON"))
        assertTrue(SwitchTitles.found("Mario Kart World", " kart "))
        assertTrue(SwitchTitles.found("Anything", ""))
        assertFalse(SwitchTitles.found("Pokémon X", "pokemon y"))
        assertFalse(SwitchTitles.found("Celeste", "!"))
    }

    @Test
    fun `the title ID in brackets is found, upper-cased`() {
        assertEquals(listOf("01002B30028F6000"), SwitchTitles.titleIdsIn("Celeste [01002b30028f6000][v0].nsp"))
        assertEquals(listOf("01002B30028F6800"), SwitchTitles.titleIdsIn("Celeste [01002B30028F6800][v262144] (UPD).nsp"))
        assertTrue(SwitchTitles.titleIdsIn("Celeste (USA).nsp").isEmpty())
        // a longer hex run is not a title ID
        assertTrue(SwitchTitles.titleIdsIn("abc0100000000010000ff.nsp").isEmpty())
    }

    @Test
    fun `an update and a DLC lead back to the base game`() {
        assertEquals("01007EF00011E000", SwitchTitles.baseOf("01007EF00011E000"))
        assertEquals("01007EF00011E000", SwitchTitles.baseOf("01007EF00011E800"))
        assertEquals("01007EF00011E000", SwitchTitles.baseOf("01007EF00011F001"))
        assertEquals("01007EF00011E000", SwitchTitles.baseOf("01007EF00011F0FF"))
        assertEquals(ContentKind.BASE, SwitchTitles.kindOf("01007EF00011E000"))
        assertEquals(ContentKind.UPDATE, SwitchTitles.kindOf("01007EF00011E800"))
        assertEquals(ContentKind.DLC, SwitchTitles.kindOf("01007EF00011F001"))
    }

    @Test
    fun `a name without an ID says update or DLC in words`() {
        assertEquals(ContentKind.UPDATE, SwitchTitles.kindByName("Celeste Update v1.4.nsp"))
        assertEquals(ContentKind.DLC, SwitchTitles.kindByName("Celeste (DLC) Farewell.nsp"))
        assertEquals(ContentKind.BASE, SwitchTitles.kindByName("Celeste (USA).nsp"))
    }

    @Test
    fun `the extension comes from the name or a URL`() {
        assertEquals("nsp", SwitchTitles.extensionOf("Game.NSP"))
        assertEquals("xci", SwitchTitles.extensionOf("http://host/files/Game%20Name.xci?x=1"))
        assertEquals("", SwitchTitles.extensionOf("Game Name"))
        assertEquals("", SwitchTitles.extensionOf("S.T.A.L.K.E.R Legends of the Zone"))
    }

    @Test
    fun `the version tag is read`() {
        assertEquals(65536L, SwitchTitles.versionIn("Game [0100AAAA0000A800][v65536].nsp"))
        assertNull(SwitchTitles.versionIn("Game.nsp"))
    }

    @Test
    fun `title words keep numbers and drop tags, noise and accents`() {
        assertEquals(setOf("bayonetta", "2"), SwitchTitles.titleWords("Bayonetta 2 [01007960049A0000][v0] (USA).nsp"))
        assertEquals(setOf("pokemon", "legends", "arceus"), SwitchTitles.titleWords("Pokémon Legends: Arceus"))
        assertEquals(setOf("advance", "wars", "1", "2", "boot", "camp"), SwitchTitles.titleWords("Advance Wars 1+2: Re-Boot Camp"))
        assertEquals(setOf("celeste"), SwitchTitles.titleWords("Celeste NSW eShop Update.nsz"))
        assertEquals(setOf("final", "fantasy", "vii"), SwitchTitles.titleWords("Final Fantasy VII"))
    }

    @Test
    fun `the guard wants two shared words or the whole game title`() {
        val djHero = SwitchTitles.titleWords("DJ Hero")
        val guitarHero = SwitchTitles.titleWords("Guitar Hero Series")
        assertFalse(SwitchTitles.passesGuard(djHero, guitarHero))
        assertTrue(SwitchTitles.passesGuard(setOf("celeste", "farewell"), setOf("celeste")))
        assertTrue(SwitchTitles.passesGuard(setOf("mario", "kart", "8"), setOf("mario", "kart", "8", "deluxe")))
    }
}
