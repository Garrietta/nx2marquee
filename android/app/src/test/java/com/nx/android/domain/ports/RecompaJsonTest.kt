package com.nx.android.domain.ports

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The org.json reader; RecompaCatalogTest (Marquee's own) covers the index's fields through it too. */
class RecompaJsonTest {

    @Test
    fun `the curated ports the app ships are read`() {
        val text = File("src/main/assets/discover/ports_curated.json").readText()
        val ports = RecompaJson.parseCurated(text)
        assertEquals(listOf("soh", "2ship", "starship", "zelda64recomp", "zelda3"), ports.map { it.id })
        val soh = ports.first()
        assertEquals(listOf(".z64", ".n64", ".v64"), soh.fileExtensions)
        assertTrue(soh.packageNames.contains("com.linkzenic.soh"))
    }

    @Test
    fun `a fork's package, release asset and checksum are read`() {
        val index = RecompaJson.parseIndex(
            """
            {"schema_version":1,"generated_at":"2026-12-07T00:00:00Z",
             "platforms":[{"id":"n64","name":"Nintendo 64"}],
             "ports":[{"id":"sm64","name":"SM64 Port","game":"Super Mario 64","original_platform":"n64",
               "type":"decomp","downloads":12,"art":{"cover":null},
               "forks":[{"repo":"a/b","name":null,"package":"com.a.b","verified":true,
                 "release":{"tag":"v1","asset":{"name":"b.apk","url":"https://x/b.apk","size":42,"sha256":"ab"}}}],
               "assets":[{"id":"rom","label":"Super Mario 64 ROM","accepted":[{"format":"z64"}],"zip_ok":true,
                 "instructions_md":"Pick the ROM on first launch."}]}]}
            """.trimIndent(),
        )!!
        val port = index.ports.single()
        val fork = port.forks.single()
        assertEquals("com.a.b", fork.packageName)
        assertNull(fork.name)
        assertEquals(42L, fork.release!!.asset!!.size)
        assertEquals("ab", fork.release!!.asset!!.sha256)
        assertNull(port.art!!.cover)
        val mapped = mapCatalogPort(port, "Nintendo 64")
        assertEquals(listOf(".z64"), mapped.fileExtensions)
        assertTrue(mapped.archiveOk)
        assertEquals("Pick the ROM on first launch.", mapped.fileInstructions)
    }

    @Test
    fun `the key art, the logo and the first screenshot are read`() {
        val index = RecompaJson.parseIndex(
            """
            {"schema_version":1,"ports":[{"id":"mm","game":"Majora's Mask","original_platform":"n64",
              "art":{"steamgriddb_id":1,"cover":"https://cdn2.steamgriddb.com/grid/c.png",
                "hero":"https://cdn2.steamgriddb.com/hero/h.png","logo":"https://cdn2.steamgriddb.com/logo/l.png",
                "igdb_id":2,"igdb_cover":null,"genres":["Adventure"],
                "screenshots":["https://images.igdb.com/s1.jpg","https://images.igdb.com/s2.jpg"]}}]}
            """.trimIndent(),
        )!!
        val mapped = mapCatalogPort(index.ports.single(), "Nintendo 64")
        assertEquals("https://cdn2.steamgriddb.com/grid/c.png", mapped.coverArtUrl)
        assertEquals("https://cdn2.steamgriddb.com/hero/h.png", mapped.heroArtUrl)
        assertEquals("https://cdn2.steamgriddb.com/logo/l.png", mapped.logoArtUrl)
        assertEquals("https://images.igdb.com/s1.jpg", mapped.screenshotUrl)
        assertNull(index.ports.single().art!!.igdbCover)
    }

    @Test
    fun `no assets array is no file info, an empty one is file info without formats`() {
        val index = RecompaJson.parseIndex(
            """{"schema_version":1,"ports":[{"id":"a","game":"A"},{"id":"b","game":"B","assets":[]}]}""",
        )!!
        assertNull(index.ports[0].assets)
        assertEquals(emptyList<RecompaAsset>(), index.ports[1].assets)
    }

    @Test
    fun `another schema or a text that is not JSON gives nothing`() {
        assertNull(RecompaJson.parseIndex("""{"schema_version":2,"ports":[]}"""))
        assertNull(RecompaJson.parseIndex("<html>"))
        assertEquals(emptyList<Port>(), RecompaJson.parseCurated("nope"))
    }
}
