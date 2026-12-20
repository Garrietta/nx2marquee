package com.nx.android.domain.catalog

/**
 * How the kept list of ROMs changes when the folders are read again in the background.
 *
 * What the app knew is never thrown away on a guess: a folder that could not be read (a card not mounted, the
 * phone's storage not ready yet after an update or a restart) keeps its games, and a game outside the ROM folders
 * (a whole-phone scan's) goes only when its file is known to be gone, on storage that could be read.
 */
object RomRefresh {

    /**
     * The list after a refresh.
     *
     * @param cached the kept list
     * @param read each ROM folder that was read, with the games found under it
     * @param exists for a game outside every folder that was read: true / false when its storage could be read,
     *   null when it could not (the game stays)
     */
    fun merge(cached: List<RomFile>, read: Map<String, List<RomFile>>, exists: (String) -> Boolean?): List<RomFile> {
        val roots = read.keys.map(::under)
        val kept = cached.filter { rom ->
            when {
                roots.any { rom.path.startsWith(it) } -> false   // its folder was read: the new reading decides
                else -> exists(rom.path) != false
            }
        }
        return (kept + read.values.flatten()).distinctBy { it.path }.sortedBy { it.title.lowercase() }
    }

    /** Whether [next] is worth writing over [cached]: a change, and never an empty list over games on a refresh that read nothing. */
    fun worthWriting(cached: List<RomFile>, next: List<RomFile>, readAnything: Boolean): Boolean {
        if (next == cached) return false
        if (next.isEmpty() && cached.isNotEmpty() && !readAnything) return false
        return true
    }

    /** A folder path as the prefix of the paths under it. */
    fun under(folder: String): String = folder.trimEnd('/') + "/"
}
