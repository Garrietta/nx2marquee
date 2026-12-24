package com.nx.android.data.recomp

import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A 3DS game's progress, whichever of Marquee's two ways it is played: the built-in player's core keeps it in Marquee/Saves/3ds, a build
 * of the game in Marquee/3DS/saves. In both it is a folder with the files the game writes, and beside it a note of how the console's
 * card was formatted for it.
 *
 * Every 3DS game writes a save of its own as it first starts, so the newer one is not the one with the progress. The save follows the
 * player only where that is certain: to where there is none yet, and to one that was the same when it last changed hands and has not
 * been written since. Two saves that went their own ways stay apart until the player says which one counts ([take]).
 *
 * Files only: never on the main thread.
 */
object N3dsSaves {
    private const val KEPT = 6
    private const val ZEROS = "00000000000000000000000000000000"

    /** Where one of the two has a game's save: its [files], the [note] on its format, and a folder of ours for what is put aside. */
    class Place(val files: File, val note: File, val aside: File)

    /** The built-in player's, under Marquee's folder [marquee] (Azahar's own layout of a console's SD card). */
    fun player(marquee: File, titleId: String): Place {
        val id = titleId.lowercase(Locale.ROOT)
        val data = File(marquee, "Saves/3ds/Azahar/sdmc/Nintendo 3DS/$ZEROS/$ZEROS/title/${id.take(8)}/${id.drop(8)}/data")
        return Place(File(data, "00000001"), File(data, "00000001.metadata"), File(marquee, "Saves/3ds/replaced/$titleId"))
    }

    /** A build's (pocket/README.md). */
    fun build(marquee: File, titleId: String): Place {
        val game = File(marquee, "3DS/saves/$titleId")
        val saves = File(game, "user/savedata")
        return Place(File(saves, titleId), File(saves, "$titleId.format"), File(game, "replaced"))
    }

    /** What both were when the save last changed hands. */
    private fun record(marquee: File, titleId: String) = File(marquee, "3DS/saves/$titleId/handover.txt")

    /** The game starts in a build: true when it goes on from the built-in player's save. */
    fun toBuild(marquee: File, titleId: String): Boolean = follow(marquee, titleId, player(marquee, titleId), build(marquee, titleId))

    /** The game starts in the built-in player: true when it goes on from the build's. */
    fun toPlayer(marquee: File, titleId: String): Boolean = follow(marquee, titleId, build(marquee, titleId), player(marquee, titleId))

    private fun follow(marquee: File, titleId: String, from: Place, to: Place): Boolean {
        val theirs = print(from) ?: return false
        val ours = print(to)
        val record = record(marquee, titleId)
        val last = runCatching { record.readText().trim() }.getOrDefault("")
        if (theirs == ours) {
            if (last != theirs) write(record, theirs)
            return false
        }
        if (ours != null && ours != last) return false
        return give(from, to).also { if (it) write(record, theirs) }
    }

    /** When the built-in player's save was last written, while it is another than the build's and does not follow by itself; null else. */
    fun other(marquee: File, titleId: String): Long? {
        val player = player(marquee, titleId)
        val theirs = print(player) ?: return null
        val ours = print(build(marquee, titleId)) ?: return null
        val last = runCatching { record(marquee, titleId).readText().trim() }.getOrDefault("")
        return if (theirs == ours || ours == last || theirs == last) null else newest(player)
    }

    /** The player's word: the build goes on from the built-in player's save. The build's own is put aside. */
    fun take(marquee: File, titleId: String): Boolean {
        val player = player(marquee, titleId)
        val theirs = print(player) ?: return false
        return give(player, build(marquee, titleId)).also { if (it) write(record(marquee, titleId), theirs) }
    }

    /** The save's files and what is in them as one word; null when there is no save. */
    private fun print(place: Place): String? {
        if (!place.note.isFile) return null
        val files = files(place)
        if (files.none { it.length() > 0 }) return null
        val sha = MessageDigest.getInstance("SHA-1")
        for (file in files.sortedBy { it.path }) {
            sha.update("${file.relativeTo(place.files).path}\u0000${file.length()}\u0000".toByteArray())
            file.inputStream().use { input ->
                val part = ByteArray(1 shl 16)
                while (true) {
                    val n = input.read(part)
                    if (n < 0) break
                    sha.update(part, 0, n)
                }
            }
        }
        return sha.digest().joinToString("") { "%02x".format(it) }
    }

    private fun files(place: Place): List<File> = place.files.walkTopDown().filter { it.isFile }.toList()

    private fun newest(place: Place): Long = files(place).maxOf { it.lastModified() }

    /** [from]'s save in [to]'s place, whole or not at all; what was there is put aside. */
    private fun give(from: Place, to: Place): Boolean {
        val part = File(to.files.path + ".part")
        part.deleteRecursively()
        try {
            to.files.parentFile?.mkdirs()
            if (!from.files.copyRecursively(part, overwrite = true)) return false
            for (file in from.files.walkTopDown()) if (file.isFile) File(part, file.relativeTo(from.files).path).setLastModified(file.lastModified())
            if (to.files.exists() && !aside(to)) return false
            if (!part.renameTo(to.files)) return false
            from.note.copyTo(to.note, overwrite = true)
            return true
        } catch (_: java.io.IOException) {
            return false
        } finally {
            part.deleteRecursively()
        }
    }

    private fun aside(place: Place): Boolean {
        val at = if (files(place).isEmpty()) 0L else newest(place)
        val name = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date(at))
        place.aside.mkdirs()
        val to = generateSequence(1) { it + 1 }.map { File(place.aside, if (it == 1) name else "$name-$it") }.first { !it.exists() }
        if (!place.files.renameTo(to)) return false
        place.aside.listFiles { f -> f.isDirectory }.orEmpty().sortedByDescending { it.name }.drop(KEPT).forEach { it.deleteRecursively() }
        return true
    }

    private fun write(file: File, text: String) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(text)
        }
    }
}
