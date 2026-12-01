package com.nx.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 模组导入与 overlay 解析的测试（纯 JVM）：ZIP 的各路防护、romfs 的定位规则、启动时的三态决定。
 * 压缩包在临时目录里现做，尺寸上限用小值注入，不真解几百 MB 的包。
 */
class ModsTest {

    @get:Rule
    val tmp = TemporaryFolder()

    // ---- 工具：现做一个 ZIP ----

    private fun zipOf(vararg entries: Pair<String, ByteArray>): File {
        val f = tmp.newFile("mod.zip")
        ZipOutputStream(FileOutputStream(f)).use { z ->
            for ((name, bytes) in entries) {
                z.putNextEntry(ZipEntry(name))
                if (bytes.isNotEmpty()) z.write(bytes)
                z.closeEntry()
            }
        }
        return f
    }

    private fun gameDir(): File = File(tmp.newFolder("mods"), "010015100b514000").apply { mkdirs() }

    /**
     * 手工拼一个带重复条目的 ZIP：ZipOutputStream 自己拒绝重名，而防的正是解压端（ZipInputStream
     * 逐个读本地头，不读中央目录），所以直接写两份 STORED 的本地头就够。
     */
    private fun duplicateEntryZip(): File {
        val f = tmp.newFile("dup.zip")
        val name = "romfs/a.bin".toByteArray()
        val data = "1".toByteArray()
        val crc = java.util.zip.CRC32().apply { update(data) }.value
        FileOutputStream(f).use { out ->
            fun entry() {
                out.write(byteArrayOf(0x50, 0x4b, 0x03, 0x04))          // local file header
                out.write(byteArrayOf(20, 0, 0, 0, 0, 0, 0, 0, 0, 0))   // version, flags, method=0 (stored), time, date
                val crcBytes = java.nio.ByteBuffer.allocate(12)
                    .order(java.nio.ByteOrder.LITTLE_ENDIAN)              // ZIP 的多字节整数是小端
                    .putInt(crc.toInt()).putInt(data.size).putInt(data.size).array()
                out.write(crcBytes)                                     // crc32, csize, usize
                out.write(byteArrayOf(name.size.toByte(), 0, 0, 0))     // name length, extra length
                out.write(name)
                out.write(data)
            }
            entry()
            entry()
        }
        return f
    }

    private fun leftover(gameDir: File): List<File> =
        gameDir.listFiles()?.filter { it.isDirectory } ?: emptyList()

    private fun ByteArray.text(): String = String(this, Charsets.UTF_8)

    // ---- 导入：顺的路 ----

    @Test
    fun `import unpacks and publishes one romfs at the root`() {
        val game = gameDir()
        val zip = zipOf("romfs/" to ByteArray(0), "romfs/Layout/archive.arc" to "a".toByteArray())
        val imported = ModImport().import(zip, game)
        val published = File(game, imported.id)
        assertTrue(published.isDirectory)
        assertEquals("romfs", imported.rel)
        assertEquals("a", File(published, "romfs/Layout/archive.arc").readText())
        assertFalse(File(game, ".${imported.id}.part").exists())
    }

    @Test
    fun `import keeps the author's folder nesting when locating romfs`() {
        val game = gameDir()
        val zip = zipOf("wheel-less/" to ByteArray(0), "wheel-less/romfs/x/y.bin" to "b".toByteArray())
        val imported = ModImport().import(zip, game)
        assertEquals("wheel-less/romfs", imported.rel)
        assertTrue(File(File(game, imported.id), "wheel-less/romfs/x/y.bin").isFile)
    }

    // ---- 导入：各路拒绝，且不留半个模组 ----

    private fun rejected(zip: File, message: String) {
        val game = gameDir()
        try {
            ModImport().import(zip, game)
            fail("expected rejection: $message")
        } catch (e: Exception) {
            assertTrue("wrong failure: $e", e.message?.contains(message) == true || message.isEmpty())
            assertEquals("a rejected import leaves no mod behind", 0, leftover(game).size)
        }
    }

    @Test
    fun `a zip slip path is rejected`() = rejected(zipOf("../evil.txt" to "x".toByteArray()), "unsafe path")

    @Test
    fun `an absolute path is rejected`() = rejected(zipOf("/etc/passwd" to "x".toByteArray()), "unsafe path")

    @Test
    fun `a backslash path is rejected`() = rejected(zipOf("a\\b.txt" to "x".toByteArray()), "unsafe path")

    @Test
    fun `a dot-dot path part is rejected`() = rejected(zipOf("a/../b.txt" to "x".toByteArray()), "unsafe path")

    @Test
    fun `an archive without romfs is rejected`() = rejected(zipOf("data/x.bin" to "x".toByteArray()), "no romfs")

    @Test
    fun `an archive with two romfs folders is rejected`() =
        rejected(zipOf("a/romfs/" to ByteArray(0), "b/romfs/" to ByteArray(0)), "more than one romfs")

    @Test
    fun `a romfs deeper than the scan reaches is rejected`() =
        rejected(zipOf("a/b/c/d/romfs/x.bin" to "x".toByteArray()), "no romfs")

    @Test
    fun `a duplicate entry is rejected`() = rejected(duplicateEntryZip(), "duplicate")

    @Test
    fun `a file and a folder sharing one path is rejected`() =
        rejected(zipOf("romfs/a/" to ByteArray(0), "romfs/a" to "x".toByteArray()), "share a path")

    @Test
    fun `a folder entry carrying data is rejected`() =
        rejected(zipOf("romfs/" to "junk".toByteArray()), "folder entry with data")

    @Test
    fun `an empty archive is rejected`() = rejected(zipOf(), "no entries")

    // ---- 尺寸上限（注入小值） ----

    @Test
    fun `a file over the per-file limit is rejected`() {
        val game = gameDir()
        val zip = zipOf("romfs/big.bin" to ByteArray(200))
        try {
            ModImport(fileLimit = 100, totalLimit = 10_000).import(zip, game)
            fail("expected the per-file limit to trip")
        } catch (e: Exception) {
            assertEquals(0, leftover(game).size)
        }
    }

    @Test
    fun `a total over the total limit is rejected`() {
        val game = gameDir()
        val zip = zipOf("romfs/a.bin" to ByteArray(600), "romfs/b.bin" to ByteArray(600))
        try {
            ModImport(fileLimit = 1_000, totalLimit = 1_000).import(zip, game)
            fail("expected the total limit to trip")
        } catch (e: Exception) {
            assertEquals(0, leftover(game).size)
        }
    }

    // ---- romfs 定位的深度边界（三层内找得到） ----

    @Test
    fun `a romfs three levels down is found`() {
        val root = tmp.newFolder("unpacked")
        File(root, "a/b/c/romfs").mkdirs()
        // 生产路径上 import 已把目录规范化，这里同样传规范路径
        assertEquals("a/b/c/romfs", ModStore.findRomfs(root.canonicalFile))
    }

    @Test
    fun `a symlink in the mod tree is rejected`() {
        val root = tmp.newFolder("unpacked")
        val target = tmp.newFolder("elsewhere")
        try {
            java.nio.file.Files.createSymbolicLink(root.toPath().resolve("romfs"), target.toPath())
        } catch (e: UnsupportedOperationException) {
            assumeTrue("symbolic links are not supported here", false)
        } catch (e: java.io.IOException) {
            assumeTrue("symbolic links are not supported here", false)
        }
        try {
            ModStore.findRomfs(root)
            fail("expected the symlink to be rejected")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("link"))
        }
    }

    // ---- 启动时的三态决定 ----

    private fun envTxt(content: String?): File? = content?.let { tmp.newFile("env.txt").apply { writeText(it) } }

    @Test
    fun `no selection resolves to off`() {
        val choice = ModStore.resolveOverlay(null, { File("romfs") }, envTxt("DM_FPS_PIN=60"))
        assertNull(choice.romfs)
        assertEquals("off", choice.reason)
        assertFalse(choice.ok)
    }

    @Test
    fun `a selected mod resolves to its romfs`() {
        val romfs = tmp.newFolder("romfs")
        val choice = ModStore.resolveOverlay("m1", { if (it == "m1") romfs else null }, null)
        assertEquals(romfs, choice.romfs)
        assertTrue(choice.ok)
    }

    @Test
    fun `a pack with its own overlay wins and the mod stays off`() {
        val env = envTxt("# a comment\nDM_LANG=zh\nDM_ROMFS_OVERLAY=/sdcard/other\n")
        val choice = ModStore.resolveOverlay("m1", { tmp.newFolder("romfs") }, env)
        assertNull(choice.romfs)
        assertEquals("conflict", choice.reason)
    }

    @Test
    fun `a pack without its own overlay does not conflict`() {
        val env = envTxt("DM_LANG=zh")
        val choice = ModStore.resolveOverlay("m1", { null }, env)
        assertEquals("missing", choice.reason)
    }

    @Test
    fun `a gone mod resolves to missing`() {
        val choice = ModStore.resolveOverlay("m1", { null }, null)
        assertNull(choice.romfs)
        assertEquals("missing", choice.reason)
    }

    // ---- env.txt 的行读取 ----

    @Test
    fun `env rows read through comments and crlf`() {
        val env = envTxt("# DM_ROMFS_OVERLAY=decoy\r\nDM_LANG=zh\r\nDM_ROMFS_OVERLAY=/real\r\n")
        assertEquals("/real", ModStore.envRow(env!!, "DM_ROMFS_OVERLAY"))
        assertNull(ModStore.envRow(env, "DM_VK_DRIVER"))
    }

    @Test
    fun `a missing env file reads as no rows`() {
        assertNull(ModStore.envRow(File(tmp.root, "not-there.txt"), "DM_ROMFS_OVERLAY"))
    }
}
