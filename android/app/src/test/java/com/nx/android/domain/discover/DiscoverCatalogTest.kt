package com.nx.android.domain.discover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The checklist's rows become the games the Discover page lists. */
class DiscoverCatalogTest {

    private val doc = """
        # Port checklist

        **116 / 217 ported**

        - [x] 13 Sentinels: Aegis Rim · `01003FC01670C000` · playable · update 1.10 · 60 fps · ported by @shirai91
        - [ ] 13 Sentinels: Aegis Rim (Japan) · `010045C014650000` · 1.00
        - [x] Crash™ Team Racing Nitro-Fueled · `0100F9F00C696000` · boots · v983040 Samsung Galaxy S23+
        - [x] Odd · Name · `0100aaaa0000a000` · experimental
        - [x] 13 Sentinels again · `01003FC01670C000` · wip
        - [ ] Broken row without an id
    """.trimIndent()

    @Test
    fun `each row is a game with its title ID, name, mark and status`() {
        val games = DiscoverCatalog.parse(doc)
        assertEquals(4, games.size)
        val first = games[0]
        assertEquals("01003FC01670C000", first.titleId)
        assertEquals("13 Sentinels: Aegis Rim", first.name)
        assertTrue(first.ported)
        assertEquals("playable", first.status)
        assertEquals(listOf("update 1.10", "60 fps", "ported by @shirai91"), first.facts)
        assertEquals(Readiness.PLAYABLE, first.readiness)
    }

    @Test
    fun `an unchecked row is a profile only, its first fact the version`() {
        val japan = DiscoverCatalog.parse(doc)[1]
        assertFalse(japan.ported)
        assertEquals("", japan.status)
        assertEquals(listOf("1.00"), japan.facts)
        assertEquals(Readiness.PROFILE_ONLY, japan.readiness)
    }

    @Test
    fun `a name may hold a middle dot and the id is upper-cased`() {
        val odd = DiscoverCatalog.parse(doc)[3]
        assertEquals("Odd · Name", odd.name)
        assertEquals("0100AAAA0000A000", odd.titleId)
        assertEquals(Readiness.EXPERIMENTAL, odd.readiness)
    }

    @Test
    fun `a title ID that comes twice keeps its first row, and boots is in progress`() {
        val games = DiscoverCatalog.parse(doc)
        assertEquals(1, games.count { it.titleId == "01003FC01670C000" })
        assertEquals(Readiness.IN_PROGRESS, games[2].readiness)
    }

    @Test
    fun `an empty list gives no games`() {
        assertTrue(DiscoverCatalog.parse("").isEmpty())
    }
}
