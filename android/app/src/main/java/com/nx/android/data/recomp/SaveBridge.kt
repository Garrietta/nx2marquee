package com.nx.android.data.recomp

import com.nx.android.domain.recomp.SaveHandover
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A DS or GBA game's progress, whichever of Marquee's two ways it is played: its built-in player keeps it in Marquee/Saves, Fulldex
 * in the game's own folder of Marquee/Fulldex/saves. The newer of the two takes the other's place as the game starts; what was there
 * stays in the folder's "replaced", the last few of them. Files only: never on the main thread.
 */
object SaveBridge {
    private const val KEPT = 12

    /** No cartridge saves more. */
    private const val MOST = 16L shl 20

    /** The built-in player starts the game: its save [srm] is brought up to date from Fulldex's [folder]. True when it changed. */
    fun toPlayer(srm: File, folder: File): Boolean = newest(folder)?.let { give(it, srm, folder) } ?: false

    /**
     * Fulldex starts the game: its save in [folder] is brought up to date from the built-in player's [srm]. While nothing was saved in
     * it yet it begins, as [name], from the newest of that one and [elsewhere] (where other programs keep the game's). The file the
     * progress came from, or null.
     */
    fun toFulldex(folder: File, name: String, srm: File, elsewhere: List<File> = emptyList()): File? {
        val own = newest(folder)
        val from = if (own != null && !SaveHandover.empty(own.readBytes())) listOf(srm) else elsewhere + srm
        return from.filter { it.isFile }.sortedByDescending { it.lastModified() }.firstOrNull { give(it, own ?: File(folder, name), folder) }
    }

    /** The save Fulldex plays: of the game's own folder, the one written last. */
    fun newest(folder: File): File? =
        folder.listFiles { f -> f.isFile && f.extension.equals("sav", ignoreCase = true) && f.length() <= MOST }?.maxByOrNull { it.lastModified() }

    private fun give(from: File, to: File, folder: File): Boolean {
        if (!from.isFile || from.length() > MOST || to.length() > MOST) return false
        val before = if (to.isFile) to.readBytes().takeUnless(SaveHandover::empty) else null
        if (before != null && from.lastModified() <= to.lastModified()) return false
        val after = SaveHandover.give(from.readBytes(), before) ?: return false
        if (before != null) keep(to, folder)
        to.parentFile?.mkdirs()
        val part = File(to.path + ".part")
        part.writeBytes(after)
        if (!part.renameTo(to)) {
            part.delete()
            return false
        }
        // as old as the progress in it: neither looks newer than the other until it is played
        to.setLastModified(from.lastModified())
        return true
    }

    private fun keep(file: File, folder: File) {
        val dir = File(folder, "replaced").apply { mkdirs() }
        val day = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date(file.lastModified()))
        file.copyTo(File(dir, "${file.nameWithoutExtension}-$day.${file.extension}"), overwrite = true)
        dir.listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(KEPT).forEach { it.delete() }
    }
}
