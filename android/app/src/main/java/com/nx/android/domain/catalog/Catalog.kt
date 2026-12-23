package com.nx.android.domain.catalog

import java.io.File

/** A ROM found on the phone, and the system it is for. */
data class RomFile(val path: String, val systemId: String, val size: Long) {
    val name: String get() = path.substringAfterLast('/')
    val title: String get() = GameSystems.displayName(name)

    /** The key the game's art and info are kept under: the system and the file's name. */
    val artKey: String get() = "rom:$systemId/${name.lowercase()}"
}

/** An Android app the player marked as a game. */
data class AndroidGame(val packageName: String, val label: String) {
    val artKey: String get() = "android:$packageName"
}

/**
 * What the catalog knows about a game beyond its file: the cover it found and the text facts, and which
 * service gave them. [missAt] is when every service was asked and none had it (not asked again for a
 * week, unless the player asks). [picked]: the cover is the player's own pick, not one a service was asked for.
 */
data class GameInfo(
    val art: String? = null,
    val synopsis: String? = null,
    val year: String? = null,
    val genre: String? = null,
    val publisher: String? = null,
    val source: String? = null,
    val missAt: Long = 0L,
    val picked: Boolean = false,
)

/**
 * Finds ROMs under a folder: every file whose extension a system reads, recognised by
 * [GameSystems.identify] from its folders and its extension; hidden folders, Android's own folder and
 * the phone's media folders are not entered. Blocking: run it off the main thread.
 */
object RomScan {

    /** The top folders of a phone's storage that hold no games. */
    val SKIPPED_TOP = setOf(
        "android", "dcim", "pictures", "movies", "music", "ringtones", "notifications", "alarms",
        "podcasts", "audiobooks", "recordings", "screenshots",
    )

    const val MAX_DEPTH = 9
    const val MAX_FILES = 60_000

    /**
     * @param topLevel the folder is a storage root: its media folders are skipped
     * @param cancelled checked between folders
     * @param onFolder called with each folder entered (for progress)
     */
    fun walk(
        root: File,
        topLevel: Boolean,
        cancelled: () -> Boolean = { false },
        onFolder: (File) -> Unit = {},
    ): List<RomFile> {
        val out = ArrayList<RomFile>()
        val stack = ArrayDeque<Pair<File, Int>>()
        stack.addLast(root to 0)
        while (stack.isNotEmpty() && out.size < MAX_FILES && !cancelled()) {
            val (dir, depth) = stack.removeLast()
            onFolder(dir)
            val children = dir.listFiles() ?: continue
            val names = children.filter { it.isFile }.map { it.name }
            val folders = generateSequence(dir) { it.parentFile }.take(GameSystems.FOLDER_LEVELS).map { it.name }.toList()
            for (f in children) {
                val name = f.name
                if (name.startsWith('.')) continue
                if (f.isDirectory) {
                    if (depth + 1 > MAX_DEPTH) continue
                    if (topLevel && depth == 0 && name.lowercase() in SKIPPED_TOP) continue
                    stack.addLast(f to depth + 1)
                    continue
                }
                val ext = name.substringAfterLast('.', "").lowercase()
                if (ext !in GameSystems.EXTENSIONS) continue
                if (GameSystems.isPartOfAnother(name, names)) continue
                val system = GameSystems.identify(name, folders) ?: continue
                out += RomFile(f.path, system.id, f.length())
            }
        }
        return out.sortedBy { it.path.lowercase() }
    }
}
