package com.nx.android.domain.catalog

/**
 * How the kept list of ROMs changes when folders are read again (a background refresh, or a scan).
 *
 * The list is a union: what a reading found joins, and a game already on the list leaves only when its file is
 * known to be gone (its storage could be read and the file is not there). A folder that could not be read, a
 * storage not ready yet (right after an update or a restart) or a reading that missed a file never takes a game
 * off the list.
 */
object RomRefresh {

    /**
     * The list after a reading.
     *
     * @param cached the kept list
     * @param read each folder that was read, with the games found under it
     * @param exists whether a kept game's file is there: true / false when its storage could be read, null when it
     *   could not (the game stays)
     */
    fun merge(cached: List<RomFile>, read: Map<String, List<RomFile>>, exists: (String) -> Boolean?): List<RomFile> {
        val found = read.values.flatten()
        val foundPaths = found.mapTo(HashSet()) { it.path }
        val kept = cached.filter { it.path !in foundPaths && exists(it.path) != false }
        return (found + kept).distinctBy { it.path }.byTitle { it.title }
    }

    /**
     * Whether a kept game's file is there, asking the phone as little as it can: yes when it is under a folder nothing left
     * ([standing], as [under] writes them); else by its file, when its storage can be read ([volumes]: each storage's prefix,
     * and whether it can); null when it cannot.
     */
    fun there(path: String, standing: List<String>, volumes: Map<String, Boolean>, isFile: (String) -> Boolean): Boolean? = when {
        standing.any(path::startsWith) -> true
        volumes.entries.firstOrNull { path.startsWith(it.key) }?.value == true -> isFile(path)
        else -> null
    }

    /** Whether [next] is worth writing over [cached]: a change, and never an empty list over games on a refresh that read nothing. */
    fun worthWriting(cached: List<RomFile>, next: List<RomFile>, readAnything: Boolean): Boolean {
        if (next == cached) return false
        if (next.isEmpty() && cached.isNotEmpty() && !readAnything) return false
        return true
    }

    /**
     * The folders a refresh reads again to find new games: each kept game's folder, a folder inside another one on
     * the list folded into it, and never a storage's root ([roots]: reading one is a whole-phone scan).
     */
    fun folders(games: List<RomFile>, roots: List<String>): List<String> {
        val rootSet = roots.map { it.trimEnd('/') }.toSet()
        val dirs = games.map { it.path.substringBeforeLast('/') }
            .filter { it.isNotEmpty() && it.trimEnd('/') !in rootSet }
            .distinct()
            .sorted()
        val out = ArrayList<String>()
        for (d in dirs) if (out.none { d == it || d.startsWith(under(it)) }) out += d
        return out
    }

    /** A folder path as the prefix of the paths under it. */
    fun under(folder: String): String = folder.trimEnd('/') + "/"
}
