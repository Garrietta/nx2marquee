package com.nx.android.domain

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForkBuildTest {

    @Test
    fun `the build number comes from the notes, or else the name`() {
        assertEquals(42, ForkBuilds.buildNumber("Build: 42\nCommit: abc", "nx2marquee build 41"))
        assertEquals(41, ForkBuilds.buildNumber("no number here", "nx2marquee build 41"))
        assertNull(ForkBuilds.buildNumber("", "Latest"))
    }

    @Test
    fun `a release from the API gives the APK, its size and its digest`() {
        val release = JSONObject(
            """
            {"name":"nx2marquee build 42","html_url":"https://github.com/Garrietta/nx2marquee/releases/tag/nx2marquee-build",
             "body":"Build: 42\nCommit: abc1234 fix the shelf",
             "assets":[{"name":"notes.txt","browser_download_url":"x"},
                       {"name":"nx2marquee-build-42.apk","size":1234,"digest":"sha256:ABCD",
                        "browser_download_url":"https://github.com/Garrietta/nx2marquee/releases/download/nx2marquee-build/nx2marquee-build-42.apk"}]}
            """.trimIndent(),
        )
        val build = ForkBuilds.parseRelease(release)!!
        assertEquals(42, build.build)
        assertEquals(1234L, build.apkSize)
        assertEquals("ABCD", build.sha256)
        assertEquals("Commit: abc1234 fix the shelf", build.notes)
        assertTrue(build.apkUrl.endsWith("nx2marquee-build-42.apk"))
    }

    @Test
    fun `a release without an APK or a number is not a build`() {
        assertNull(ForkBuilds.parseRelease(JSONObject("""{"name":"x","body":"Build: 3","assets":[]}""")))
        assertNull(ForkBuilds.parseRelease(JSONObject("""{"name":"x","body":"","assets":[{"name":"a.apk"}]}""")))
    }

    @Test
    fun `the asset page gives the build when the API is rate limited`() {
        val html = """<a href="/Garrietta/nx2marquee/releases/download/nx2marquee-build/nx2marquee-build-57.apk" rel="nofollow">"""
        val build = ForkBuilds.parseAssetsPage(html)!!
        assertEquals(57, build.build)
        assertEquals("https://github.com/Garrietta/nx2marquee/releases/download/nx2marquee-build/nx2marquee-build-57.apk", build.apkUrl)
        assertNull(ForkBuilds.parseAssetsPage("<html>nothing</html>"))
    }

    @Test
    fun `only a higher number is newer, and a local build takes any CI build`() {
        val b = ForkBuild(10, "", "", "", 0, "", "")
        assertTrue(ForkBuilds.isNewer(b, 9))
        assertFalse(ForkBuilds.isNewer(b, 10))
        assertTrue(ForkBuilds.isNewer(b, 0))
    }

    @Test
    fun `a branch follows its own builds, then the fork's`() {
        assertEquals(listOf("nx2marquee-build"), ForkBuilds.tagsOf(""))
        assertEquals(listOf("nx2marquee-build"), ForkBuilds.tagsOf("nx2marquee"))
        assertEquals(listOf("nx2marquee-next-build", "nx2marquee-build"), ForkBuilds.tagsOf("nx2marquee-next"))
        val html = """<a href="/Garrietta/nx2marquee/releases/download/nx2marquee-next-build/nx2marquee-next-build-58.apk">"""
        val tried = ForkBuilds.parseAssetsPage(html, "nx2marquee-next-build")!!
        assertEquals(58, tried.build)
        assertNull(ForkBuilds.parseAssetsPage(html))
        // whichever is newer: the branch's while it is tried out, the fork's once it was merged and built there
        assertEquals(58, ForkBuilds.newest(listOf(tried, tried.copy(build = 55)))!!.build)
        assertEquals(61, ForkBuilds.newest(listOf(tried, tried.copy(build = 61)))!!.build)
        assertEquals(58, ForkBuilds.newest(listOf(null, tried))!!.build)
        assertNull(ForkBuilds.newest(listOf(null, null)))
    }
}
