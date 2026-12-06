package com.nx.android.domain.discover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Files from the sources tied to the games the porter knows. */
class DiscoverMatcherTest {

    private fun game(id: String, name: String, ported: Boolean = true, status: String = "playable") =
        CatalogGame(id, name, ported, if (ported) status else "", emptyList())

    private val bayonetta = game("010076F0049A2000", "Bayonetta", ported = false)
    private val bayonetta2 = game("01007960049A0000", "Bayonetta 2", ported = false)
    private val bayonetta3 = game("01004A4010FEA000", "Bayonetta 3", ported = false)
    private val celeste = game("01002B30028F6000", "Celeste")
    private val sentinels = game("01003FC01670C000", "13 Sentinels: Aegis Rim")
    private val sentinelsJp = game("010045C014650000", "13 Sentinels: Aegis Rim (Japan)", ported = false)
    private val games = listOf(sentinels, sentinelsJp, bayonetta, bayonetta2, bayonetta3, celeste)
    private val matcher = DiscoverMatcher(games)

    private fun server(name: String, url: String = "http://nas/$name") =
        SourceFile(name, SourceKind.SERVER, "s1", "json", url)

    private fun local(name: String) =
        SourceFile(name, SourceKind.LOCAL, "/sdcard/Download", "On this phone", "/sdcard/Download/$name")

    private fun cloud(name: String) =
        SourceFile(name, SourceKind.PREMIUMIZE, SourceFile.PREMIUMIZE_ID, "Premiumize", "id-$name")

    @Test
    fun `a title ID ties a base game, an update and a DLC to their game`() {
        val base = matcher.link(server("Celeste [01002B30028F6000][v0].nsp"))
        assertEquals(listOf("01002B30028F6000"), base.map { it.titleId })
        assertEquals(MatchBy.TITLE_ID, base.single().by)
        assertEquals(ContentKind.BASE, base.single().content)
        assertEquals(ContentKind.UPDATE, matcher.link(server("Celeste [01002B30028F6800][v262144].nsp")).single().content)
        assertEquals(ContentKind.DLC, matcher.link(server("Celeste Farewell [01002B30028F7001].nsp")).single().content)
    }

    @Test
    fun `a title ID of a game that is not in the list matches nothing, not even by name`() {
        assertTrue(matcher.link(server("Celeste [0100FFFF00000000][v0].nsp")).isEmpty())
    }

    @Test
    fun `only dumps and zips are files - not videos, not magnets, not folders`() {
        assertTrue(matcher.link(server("Celeste trailer.mkv")).isEmpty())
        assertTrue(matcher.link(server("Celeste")).isEmpty())
        val zipped = matcher.link(server("Celeste (USA).zip")).single()
        assertTrue(zipped.archive)
        // the extension may be on the URL only
        assertEquals(1, matcher.link(server("Celeste (USA)", url = "http://nas/Celeste%20(USA).nsp")).size)
    }

    @Test
    fun `a name without an ID goes to the best-scoring game only`() {
        assertEquals(listOf("01007960049A0000"), matcher.link(server("Bayonetta 2 (USA).nsp")).map { it.titleId })
        assertEquals(listOf("010076F0049A2000"), matcher.link(server("Bayonetta (USA).nsp")).map { it.titleId })
        assertEquals(MatchBy.NAME, matcher.link(server("Bayonetta (USA).nsp")).single().by)
    }

    @Test
    fun `releases nothing tells apart both keep the file - the porter's read tells them apart`() {
        val twin = game("0100AAAA0000A000", "Celeste")
        val links = DiscoverMatcher(listOf(celeste, twin)).link(server("Celeste.nsp"))
        assertEquals(setOf(celeste.titleId, twin.titleId), links.map { it.titleId }.toSet())
    }

    @Test
    fun `the file's region tag picks the regional release when it can`() {
        assertEquals(listOf(sentinels.titleId), matcher.link(server("13 Sentinels Aegis Rim (USA).nsp")).map { it.titleId })
        assertEquals(listOf(sentinelsJp.titleId), matcher.link(server("13 Sentinels Aegis Rim (Japan).nsp")).map { it.titleId })
    }

    @Test
    fun `one word in common is not a match`() {
        assertTrue(matcher.link(server("Celeste Clone Racing Deluxe Turbo.nsp")).isEmpty())
        assertTrue(matcher.link(server("Rim World.nsp")).isEmpty())
        // a subtitle the dump adds is still the game's
        assertEquals(listOf(celeste.titleId), matcher.link(server("Celeste Farewell (DLC).nsp")).map { it.titleId })
        assertEquals(ContentKind.DLC, matcher.link(server("Celeste Farewell (DLC).nsp")).single().content)
    }

    @Test
    fun `the same file in several places is shown once - this phone first`() {
        val links = matcher.linkAll(
            listOf(
                server("Celeste [01002B30028F6000][v0].nsp"),
                cloud("Celeste [01002B30028F6000][v0].nsp"),
                local("Celeste [01002B30028F6000][v0].nsp"),
                server("Celeste [01002B30028F6800][v262144].nsp"),
            ),
        )
        val celesteFiles = links.getValue(celeste.titleId)
        assertEquals(2, celesteFiles.size)
        assertEquals(SourceKind.LOCAL, celesteFiles[0].file.kind)
        assertEquals(ContentKind.BASE, celesteFiles[0].content)
        assertEquals(ContentKind.UPDATE, celesteFiles[1].content)
    }

    @Test
    fun `the filters and the search`() {
        val links = matcher.linkAll(
            listOf(
                server("Celeste [01002B30028F6800][v262144].nsp"),
                server("Bayonetta 3 [01004A4010FEA000][v0].nsp"),
            ),
        )
        assertEquals(games, DiscoverMatcher.filter(games, links, "", DiscoverFilter.ALL))
        assertEquals(listOf(sentinels, celeste), DiscoverMatcher.filter(games, links, "", DiscoverFilter.PORTED))
        assertEquals(listOf(bayonetta3, celeste), DiscoverMatcher.filter(games, links, "", DiscoverFilter.HAS_FILES))
        // Celeste has only an update: not ready to port
        assertTrue(DiscoverMatcher.filter(games, links, "", DiscoverFilter.READY).isEmpty())
        assertEquals(listOf(bayonetta3), DiscoverMatcher.filter(games, links, "bayonetta 3", DiscoverFilter.ALL))
        assertEquals(listOf(celeste), DiscoverMatcher.filter(games, links, "01002b30", DiscoverFilter.ALL))
    }

    @Test
    fun `the source chips come in rank order, each once`() {
        val links = matcher.linkAll(
            listOf(server("Celeste [01002B30028F6800].nsp"), local("Celeste [01002B30028F6000].nsp"), server("Celeste [01002B30028F7001].nsp")),
        ).getValue(celeste.titleId)
        assertEquals(listOf(SourceKind.LOCAL, SourceKind.SERVER), DiscoverMatcher.sources(links).map { it.kind })
        assertEquals("json", DiscoverMatcher.sources(links)[1].sourceName)
    }
}
