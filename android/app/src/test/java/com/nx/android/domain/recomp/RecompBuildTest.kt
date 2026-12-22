package com.nx.android.domain.recomp

import com.nx.android.domain.discover.CatalogGame
import com.nx.android.domain.discover.ContentKind
import com.nx.android.domain.discover.DiscoverCatalog
import com.nx.android.domain.discover.LinkedFile
import com.nx.android.domain.discover.MatchBy
import com.nx.android.domain.discover.Readiness
import com.nx.android.domain.discover.SourceFile
import com.nx.android.domain.discover.SourceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecompBuildTest {

    private val id = "0100000000010000"

    private fun file(name: String, content: ContentKind, kind: SourceKind = SourceKind.LOCAL) =
        LinkedFile(SourceFile(name = name, kind = kind, sourceId = "s", sourceName = "s", location = "/roms/$name", sizeBytes = 1L), id, MatchBy.TITLE_ID, content, archive = false)

    @Test
    fun aBuildTakesTheBaseTheNewestUpdateAndEveryDlcOnThisPhone() {
        val r = RecompFiles.request(
            id, "Game",
            listOf(
                file("far.nsp", ContentKind.BASE, SourceKind.SERVER),
                file("game.nsp", ContentKind.BASE),
                file("game [v65536].nsp", ContentKind.UPDATE),
                file("game [v131072].nsp", ContentKind.UPDATE),
                file("game [v262144].nsp", ContentKind.UPDATE, SourceKind.SERVER),
                file("dlc 1.nsp", ContentKind.DLC),
                file("dlc 2.nsp", ContentKind.DLC),
            ),
        )!!
        assertEquals("/roms/game.nsp", r.base)
        assertEquals("/roms/game [v131072].nsp", r.update)
        assertEquals(listOf("/roms/dlc 1.nsp", "/roms/dlc 2.nsp"), r.dlc)
    }

    @Test
    fun noBaseOnThisPhoneNoBuild() {
        assertNull(RecompFiles.request(id, "Game", listOf(file("far.nsp", ContentKind.BASE, SourceKind.SERVER), file("u.nsp", ContentKind.UPDATE))))
    }

    @Test
    fun aStoppedBuildSaysWhatHelps() {
        fun fix(code: String) = RecompBuild(1, id, "Game", RecompState.STOPPED, code = code).fix
        assertEquals(RecompFix.ANYWAY, fix("wrong_version"))
        assertEquals(RecompFix.ANYWAY, fix("addon_missing"))
        assertEquals(RecompFix.OTHER_FILE, fix("file_damaged"))
        assertEquals(RecompFix.AGAIN, fix("cancelled"))
        assertEquals(RecompFix.AGAIN, fix("a code of a later release"))
    }

    @Test
    fun theTimeLeftIsRoundedUpToAMinute() {
        fun left(ms: Long) = RecompBuild(1, id, "Game", RecompState.RUNNING, leftMs = ms).minutesLeft
        assertNull(left(-1))
        assertEquals(1, left(5_000))
        assertEquals(12, left(12 * 60_000L))
        assertEquals(13, left(12 * 60_000L + 1))
    }

    @Test
    fun theEnginesGamesJoinTheChecklist() {
        val both = CatalogGame("0100000000010000", "Both", true, "experimental", listOf("60 fps"))
        val profileOnly = CatalogGame("0100000000020000", "Profile", false, "", emptyList())
        val porterOnly = CatalogGame("0100000000030000", "Porter", true, "playable", emptyList())
        val merged = DiscoverCatalog.withRecomp(
            listOf(both, profileOnly, porterOnly),
            listOf(RecompTitle(both.titleId, "x"), RecompTitle(profileOnly.titleId, "x"), RecompTitle("010000000004000a", "New", early = true)),
        )
        assertEquals(4, merged.size)
        assertTrue(merged[0].recomp && merged[0].porter)
        assertEquals(Readiness.EXPERIMENTAL, merged[0].readiness)
        assertTrue(merged[1].recomp && merged[1].ported && !merged[1].porter)
        assertTrue(!merged[2].recomp && merged[2].porter)
        assertEquals("010000000004000A", merged[3].titleId)
        assertEquals(Readiness.IN_PROGRESS, merged[3].readiness)
        assertEquals(merged.size, merged.distinctBy { it.titleId }.size)
    }
}
