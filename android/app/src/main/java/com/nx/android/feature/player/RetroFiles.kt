package com.nx.android.feature.player

import android.content.Context
import android.content.res.AssetManager
import android.os.Environment
import com.nx.android.domain.emulation.BuiltInCores
import com.nx.android.domain.emulation.BuiltInSystem
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/**
 * The built-in player's files: the cores' system folder (unpacked from the APK, BIOS files copied in), the battery
 * saves and save states, and a zipped game unpacked for a core that cannot read zips.
 *
 * Saves, states and BIOS live in a Marquee folder at the top of the phone's storage, where they survive the app's
 * removal and are easy to back up; the app's own external folder takes over when that one cannot be written.
 */
class RetroFiles(private val ctx: Context, private val system: BuiltInSystem) {

    val root: File = run {
        val shared = File(Environment.getExternalStorageDirectory(), "Marquee")
        if ((shared.isDirectory || shared.mkdirs()) && shared.canWrite()) shared
        else File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "Marquee").apply { mkdirs() }
    }

    /** The core's system folder: inside the app (cores load data files from it by real path). */
    val systemDir: File = File(ctx.filesDir, "retro/system").apply { mkdirs() }

    /** Where the core keeps the files it writes itself (Dolphin's memory cards and NAND, Azahar's data). */
    val savesDir: File = File(root, "Saves/${system.systemId}").apply { mkdirs() }

    val statesDir: File = File(root, "States/${system.systemId}").apply { mkdirs() }

    val biosDir: File = File(root, "BIOS").apply { mkdirs() }

    fun sramFile(stem: String) = File(savesDir, "$stem.srm")

    /** The state written on exit and loaded at the next start. */
    fun resumeFile(stem: String) = File(statesDir, "$stem.resume.state")

    /** The state the menu's Save state / Load state use. */
    fun slotFile(stem: String) = File(statesDir, "$stem.state")

    /**
     * Unpacks the cores' files shipped in the APK (assets/emulation/system: Dolphin's Sys) once per app build,
     * and copies the BIOS files the player put in Marquee/BIOS (or a bios folder beside the ROMs) next to them.
     */
    fun prepareSystem(romFile: File) {
        val stamp = File(systemDir, ".marquee-assets")
        val build = runCatching {
            @Suppress("DEPRECATION")
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime.toString()
        }.getOrDefault("0")
        if (stamp.readTextOrNull() != build) {
            copyAssets(ctx.assets, "emulation/system", systemDir)
            stamp.writeText(build)
        }
        val wanted = system.core.bios.map { it.lowercase() }.toSet()
        if (wanted.isEmpty()) return
        val places = listOfNotNull(
            biosDir,
            romFile.parentFile?.let { File(it, "bios") },
            romFile.parentFile?.parentFile?.let { File(it, "bios") },
            romFile.parentFile?.parentFile?.let { File(it, "BIOS") },
        )
        for (dir in places) {
            val files = dir.listFiles() ?: continue
            for (f in files) {
                if (!f.isFile || f.name.lowercase() !in wanted) continue
                val dest = File(systemDir, f.name)
                if (!dest.exists() || dest.length() != f.length()) runCatching { f.copyTo(dest, overwrite = true) }
            }
        }
    }

    /**
     * The file the core opens: the ROM itself, or for a .zip of a cartridge system the game inside it, unpacked
     * once into the app's cache. Throws with a message for the player when the file cannot be played.
     */
    fun gameFile(rom: File): File {
        val ext = BuiltInCores.extensionOf(rom.name)
        if (ext in system.core.extensions) return rom
        when (ext) {
            "zip" -> {
                if (system.core.bigContent) throw IOException("Unzip this game first: ${system.core.name} plays it unpacked.")
                ZipFile(rom).use { zip ->
                    val entries = zip.entries().toList().map { it.name to it.size }
                    val name = BuiltInCores.zipEntry(entries, system.core)
                        ?: throw IOException("There is no ${system.systemId.uppercase()} game in this zip.")
                    val entry = zip.getEntry(name)
                    val dir = File(ctx.cacheDir, "retro-rom/${BuiltInCores.saveStem(rom.name)}").apply { mkdirs() }
                    val out = File(dir, name.substringAfterLast('/'))
                    if (!out.exists() || out.length() != entry.size) {
                        dir.listFiles()?.forEach { it.delete() }
                        zip.getInputStream(entry).use { input -> out.outputStream().use { input.copyTo(it) } }
                    }
                    keepRecent(dir)
                    return out
                }
            }
            "7z", "rar" -> throw IOException("Unpack this game first: the built-in player opens .zip files, not .$ext.")
            else -> return rom   // a file the core may still take (its list is NX Redux's)
        }
    }

    private fun copyAssets(assets: AssetManager, from: String, to: File) {
        val names = runCatching { assets.list(from) }.getOrNull() ?: return
        if (names.isEmpty()) {
            // a file (an empty folder has no entries either, and then the open fails quietly)
            runCatching {
                to.parentFile?.mkdirs()
                assets.open(from).use { input -> to.outputStream().use { input.copyTo(it) } }
            }
            return
        }
        to.mkdirs()
        for (n in names) copyAssets(assets, "$from/$n", File(to, n))
    }

    private fun File.readTextOrNull(): String? = runCatching { readText() }.getOrNull()
}

/** How many unpacked games stay for the next time. */
private const val UNPACKED_KEPT = 4

/**
 * Of the games unpacked beside [current], the ones played last stay and the others go: every zip that was ever played would
 * fill the phone otherwise. (The folders' own dates say when: playing a game touches its.)
 */
internal fun keepRecent(current: File, kept: Int = UNPACKED_KEPT, now: Long = System.currentTimeMillis()) {
    current.setLastModified(now)
    current.parentFile?.listFiles { f -> f.isDirectory && f != current }.orEmpty()
        .sortedByDescending { it.lastModified() }
        .drop((kept - 1).coerceAtLeast(0))
        .forEach { it.deleteRecursively() }
}

/** Writes [bytes] to [file] through a temporary file, so a crash mid-write never leaves half a save. */
internal fun writeAtomically(file: File, bytes: ByteArray) {
    file.parentFile?.mkdirs()
    val tmp = File(file.parentFile, file.name + ".tmp")
    tmp.writeBytes(bytes)
    if (!tmp.renameTo(file)) {
        file.delete()
        tmp.renameTo(file)
    }
}
