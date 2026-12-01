package com.nx.android.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

/**
 * 构建配置的 App 侧读法（纯 JVM）：列出、包记录、漂移、删除。
 * 配置文件夹在临时目录里现做，清单的算法与 porter 的 config_store 对齐（同一套 sha256 口径）。
 */
class ConfigsTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val tid = "0100AAAA00000000"

    // ---- 工具：现做一个配置文件夹 ----

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun configsDir(): File = File(tmp.root, "configs").apply { mkdirs() }

    private fun aConfig(label: String, title: String, files: Map<String, String>,
                        baseRefs: Map<String, String> = emptyMap()): File {
        val folder = File(configsDir(), "$tid--$label")
        val entries = JSONObject()
        for ((rel, body) in files) {
            val f = File(folder, rel)
            f.parentFile?.mkdirs()
            f.writeText(body)
            entries.put(rel, sha256(body))
        }
        val refs = JSONObject()
        for ((path, digest) in baseRefs) refs.put(path, digest)
        File(folder, "manifest.json").writeText(JSONObject()
            .put("schema", "nx2a.config.v1")
            .put("game", tid)
            .put("title", title)
            .put("description", "")
            .put("files", entries)
            .put("base_refs", refs)
            .toString())
        return folder
    }

    private fun aPack(builtFrom: JSONObject?): File {
        val pack = tmp.newFolder("pack")
        val man = JSONObject().put("title_id", tid)
        if (builtFrom != null) man.put("built_from", builtFrom)
        File(pack, "nx2a-data.json").writeText(man.toString())
        return pack
    }

    // ---- 列出 ----

    @Test
    fun `list returns the game's configs newest first with titles`() {
        val configs = configsDir()
        aConfig("20261120-090000", "旧的那版", mapOf("profile/$tid/game.tsv" to "a\n"))
        aConfig("20261201-153000", "攻关 2026-12-01", mapOf("profile/$tid/game.tsv" to "b\n"))
        File(configs, "0100BBBB00000000--20261202-000000").mkdirs()   // 别的游戏：不出现

        val found = Configs.list(configs, tid)
        assertEquals(listOf("攻关 2026-12-01", "旧的那版"), found.map { it.title })
        assertTrue(found.all { it.digest.isNotEmpty() })
    }

    @Test
    fun `list skips folders without a readable manifest`() {
        val configs = configsDir()
        File(configs, "$tid--broken").mkdirs()
        assertTrue(Configs.list(configs, tid).isEmpty())
    }

    @Test
    fun `a config patching the porter is flagged`() {
        val configs = configsDir()
        aConfig("20261201-153000", "纯引擎", mapOf("overlay/nxnative/dm/android/gfx.c" to "x\n"))
        aConfig("20261202-101010", "改了移植器", mapOf("overlay/porter/pipeline.py" to "# patched\n"))
        val found = Configs.list(configs, tid)
        assertEquals(listOf("改了移植器", "纯引擎"), found.map { it.title })
        assertTrue(found[0].porter)
        assertFalse(found[1].porter)
    }

    // ---- 包记录 ----

    @Test
    fun `builtFrom reads the pack's record`() {
        val pack = aPack(JSONObject()
            .put("kind", "config").put("folder", "$tid--20261201-153000").put("title", "攻关"))
        val built = Configs.builtFrom(pack)
        assertEquals("config", built.kind)
        assertEquals("$tid--20261201-153000", built.folder)
        assertEquals("攻关", built.title)
    }

    @Test
    fun `builtFrom of an old pack is empty`() {
        assertEquals("", Configs.builtFrom(aPack(null)).kind)
    }

    // ---- 漂移 ----

    @Test
    fun `drift flags an overlay file the code update touched`() {
        val tool = tmp.newFolder("tool")
        File(tool, "nxnative/dm/android").mkdirs()
        File(tool, "nxnative/dm/android/gfx.c").writeText("int gfx; // v2\n")
        val config = aConfig("20261201-153000", "攻关",
            mapOf("overlay/nxnative/dm/android/gfx.c" to "int gfx; // fixed\n"),
            baseRefs = mapOf("nxnative/dm/android/gfx.c" to sha256("int gfx; // v1\n")))

        assertEquals(listOf("nxnative/dm/android/gfx.c"), Configs.drift(config, tool))
    }

    @Test
    fun `no drift when the tool file still matches the base ref`() {
        val tool = tmp.newFolder("tool")
        File(tool, "nxnative/dm/android").mkdirs()
        File(tool, "nxnative/dm/android/gfx.c").writeText("int gfx; // v1\n")
        val config = aConfig("20261201-153000", "攻关",
            mapOf("overlay/nxnative/dm/android/gfx.c" to "int gfx; // fixed\n"),
            baseRefs = mapOf("nxnative/dm/android/gfx.c" to sha256("int gfx; // v1\n")))

        assertTrue(Configs.drift(config, tool).isEmpty())
    }

    @Test
    fun `a profile-only config never drifts`() {
        val tool = tmp.newFolder("tool")
        val config = aConfig("20261201-153000", "攻关", mapOf("profile/$tid/game.tsv" to "a\n"))
        assertTrue(Configs.drift(config, tool).isEmpty())
    }

    // ---- 删除 ----

    @Test
    fun `delete removes only that folder`() {
        val configs = configsDir()
        val keep = aConfig("20261120-090000", "留着", mapOf("profile/$tid/game.tsv" to "a\n"))
        val gone = aConfig("20261201-153000", "删掉", mapOf("profile/$tid/game.tsv" to "b\n"))

        assertTrue(Configs.delete(gone))
        assertFalse(gone.exists())
        assertTrue(keep.isDirectory)
        assertEquals(listOf("留着"), Configs.list(configs, tid).map { it.title })
    }
}
