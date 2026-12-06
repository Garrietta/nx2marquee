package com.nx.android.domain.discover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The two listing shapes a server may answer with, and nothing else. */
class ServerListingsTest {

    @Test
    fun `a typed URL is made usable`() {
        assertEquals("http://192.168.1.20:8080/games/", ServerListings.normalizeUrl(" 192.168.1.20:8080/games/ "))
        assertEquals("https://nas.local/list.json", ServerListings.normalizeUrl("https://nas.local/list.json"))
        assertNull(ServerListings.normalizeUrl("ftp://nas/games"))
        assertNull(ServerListings.normalizeUrl("javascript:alert(1)"))
        assertNull(ServerListings.normalizeUrl("   "))
    }

    @Test
    fun `a JSON list keeps its usable rows and resolves relative URLs`() {
        val rows = listOf(
            JsonRow("Celeste [01002B30028F6000].nsp", "files/celeste.nsp", null, 123L),
            JsonRow("Magnet thing", "magnet:?xt=urn:btih:abc", "magnet", null),
            JsonRow("", "x", null, null),
            JsonRow("No url", null, null, null),
            JsonRow("Neg size", "http://other/x.nsp", null, -5L),
        )
        val entries = ServerListings.fromJsonRows("http://nas/list/remote.json", rows)!!
        assertEquals(3, entries.size)
        assertEquals("http://nas/list/files/celeste.nsp", entries[0].url)
        assertEquals(123L, entries[0].sizeBytes)
        assertTrue(entries[1].magnet)
        assertEquals("magnet:?xt=urn:btih:abc", entries[1].url)
        assertNull(entries[2].sizeBytes)
    }

    @Test
    fun `an array of something else is not a file list, an empty one is an empty list`() {
        assertNull(ServerListings.fromJsonRows("http://nas/x.json", listOf(JsonRow(null, null, null, null))))
        assertEquals(emptyList<ServerEntry>(), ServerListings.fromJsonRows("http://nas/x.json", emptyList()))
    }

    private val apache = """
        <html><head><title>Index of /switch</title></head><body><h1>Index of /switch</h1>
        <table><tr><th><a href="?C=N;O=D">Name</a></th></tr>
        <tr><td><a href="/">Parent Directory</a></td></tr>
        <tr><td><a href="Updates/">Updates/</a></td></tr>
        <tr><td><a href="Celeste%20%5B01002B30028F6000%5D.nsp">Celeste [01002B30028F6000].nsp</a></td></tr>
        <tr><td><a href="Advance%20Wars%201+2%20Re-Boot%20Camp%20%5B0100300012F2A000%5D%5Bv0%5D.n..&gt;">Advance Wars 1+2 Re-Boot Camp [0100300012F2A..&gt;</a></td></tr>
        <tr><td><a href="http://elsewhere/x.nsp">x.nsp</a></td></tr>
        </table></body></html>
    """.trimIndent()

    @Test
    fun `a directory listing gives its folders and files, without the chrome`() {
        assertTrue(ServerListings.looksLikeDirectoryListing(apache))
        val entries = ServerListings.parseDirectoryListing("http://nas/switch/", apache)
        assertEquals(3, entries.size)
        assertTrue(entries[0].isFolder)
        assertEquals("Updates", entries[0].name)
        val celeste = entries.first { it.name.startsWith("Celeste") }
        assertEquals("http://nas/switch/Celeste%20%5B01002B30028F6000%5D.nsp", celeste.url)
        assertFalse(celeste.isFolder)
    }

    @Test
    fun `a truncated nginx name falls back to the URL's own name`() {
        val entries = ServerListings.parseDirectoryListing("http://nas/switch/", apache)
        val wars = entries.first { it.name.startsWith("Advance") }
        assertTrue(wars.name, wars.name.contains("1+2"))
        assertTrue(wars.name, wars.name.contains("0100300012F2A000"))
    }

    @Test
    fun `a web page that is not a listing is refused`() {
        val app = """<html><head><title>My NAS</title></head><body><nav><a href="/games/">Games</a></nav></body></html>"""
        assertFalse(ServerListings.looksLikeDirectoryListing(app))
    }

    @Test
    fun `magnets are told apart by kind or by scheme`() {
        assertTrue(ServerListings.isMagnet("magnet:?xt=1"))
        assertTrue(ServerListings.isMagnet("http://x", "Magnet"))
        assertFalse(ServerListings.isMagnet("http://x/y.nsp", "file"))
    }
}
