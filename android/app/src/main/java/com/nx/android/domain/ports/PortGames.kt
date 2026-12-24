package com.nx.android.domain.ports

import com.nx.android.domain.discover.SourceFile
import com.nx.android.domain.discover.SourceKind

/**
 * One game another Android port plays (an N64 recompilation, a decompilation, a PC source port...):
 * a title on a platform, and the ports that play it. Grouped the way Marquee's library groups them
 * (`GameEntry`, data/GameLibrary.kt), so the two apps list the same games.
 */
data class PortGame(
    val title: String,
    val platform: String,
    /** The ports for this game, in fallback order (catalog downloads, then title). */
    val ports: List<Port>,
) {
    /** Stable id: slug(title) + "--" + slug(platform); the Discover page prefixes it ([PortGames.ENTRY_PREFIX]). */
    val key: String get() = gameKey(title, platform)

    /** The catalog's platform id ("n64", "pc", "switch"), "" when no port carries one. */
    val platformId: String get() = ports.firstOrNull { it.platformId.isNotBlank() }?.platformId.orEmpty()

    /** "recomp", "decomp", "source-port"... of the first port. */
    val type: String get() = ports.firstOrNull()?.type.orEmpty()

    val description: String get() = ports.firstOrNull { it.description.isNotBlank() }?.description.orEmpty()
}

/** URL-safe key for a game: slug(title) + "--" + slug(platform). */
fun gameKey(title: String, platform: String): String = slugify(title) + "--" + slugify(platform)

private fun slugify(text: String): String = text.lowercase().replace(NON_ALNUM_REGEX, "-").trim('-')

/** True when a port is an emulator - excluded from the game view (Marquee does the same). */
fun isEmulator(port: Port): Boolean = port.type.equals("emulator", ignoreCase = true)

/**
 * Group ports into games by (game title, platform), as Marquee's `groupPortsByGame`: a port with no
 * game title falls back to its own title; the platform is the catalog's platform name, falling back to
 * the port's system name. Games sort by title, then platform; ports within a game with the one built in the app
 * first, then by catalog downloads (descending, none last), then title.
 */
fun groupPortsByGame(ports: List<Port>): List<PortGame> {
    val groups = linkedMapOf<Pair<String, String>, MutableList<Port>>()
    for (port in ports) {
        if (isEmulator(port)) continue
        val title = port.game.ifBlank { port.title }
        val platform = port.platformName.ifBlank { port.system }
        groups.getOrPut(title to platform) { mutableListOf() }.add(port)
    }
    return groups.entries
        .map { (key, gamePorts) ->
            PortGame(
                title = key.first,
                platform = key.second,
                ports = gamePorts.sortedWith(
                    compareByDescending<Port> { EnginePorts.inApp(it) }.thenByDescending { it.catalogDownloads ?: -1L }.thenBy { it.title.lowercase() },
                ),
            )
        }
        .sortedWith(compareBy<PortGame> { it.title.lowercase() }.thenBy { it.platform.lowercase() })
}

/**
 * A file of the player's that one of a game's ports reads.
 *
 * @property portId the first of the game's ports (in its fallback order) the file matched
 * @property kind how it matched ([MatchKind.NAME_ONLY]: by name alone - the catalog lists no format)
 */
data class PortFileLink(val file: SourceFile, val portId: String, val kind: MatchKind) {
    /** The file is an archive (.zip, .7z, .rar): the port's file is inside it. */
    val archive: Boolean
        get() = PortMatcher.isArchive(file.name) ||
            (file.kind == SourceKind.SERVER && extensionOf(file.location)?.let(::isArchiveExtension) == true)
}

/** Ties the sources' files to the port games. */
object PortGames {

    /** The Discover page's key for a port game (Switch games are keyed by their title ID). */
    const val ENTRY_PREFIX = "port:"

    /**
     * Every game's files: each file is matched with Marquee's [PortMatcher] against the ports that share
     * a word with it ([PortIndex]); a game keeps the file once, under the first of its ports that reads
     * it. A file may belong to several games (an ambiguous name) - the page shows it under each, as
     * Marquee does. Then the same file in several places is shown once ([dedupe]).
     */
    fun linkAll(files: List<SourceFile>, games: List<PortGame>): Map<String, List<PortFileLink>> {
        if (files.isEmpty() || games.isEmpty()) return emptyMap()
        val ports = games.flatMap { it.ports }
        val index = PortIndex(ports)
        val gameOf = HashMap<String, PortGame>()
        for (game in games) for (port in game.ports) gameOf.putIfAbsent(port.id, game)
        val rank = HashMap<String, Int>()
        ports.forEachIndexed { i, port -> rank.putIfAbsent(port.id, i) }
        val out = LinkedHashMap<String, MutableList<PortFileLink>>()
        for (file in files) {
            // a server's file is known by its URL too: either side may carry the extension (a magnet's
            // URI is not a file's address: it is matched by its name alone, as Marquee does)
            val url = file.location.takeIf { file.kind == SourceKind.SERVER && !file.magnet }
            val byGame = LinkedHashMap<String, PortFileLink>()
            for (port in index.candidatesFor(file.name, url)) {
                val game = gameOf[port.id] ?: continue
                val kind = PortMatcher.matchKind(file.name, port, url) ?: continue
                val held = byGame[game.key]
                if (held == null || rank.getValue(port.id) < rank.getValue(held.portId)) {
                    byGame[game.key] = PortFileLink(file, port.id, kind)
                }
            }
            for ((key, link) in byGame) out.getOrPut(key) { mutableListOf() }.add(link)
        }
        return out.mapValues { (_, links) -> dedupe(links) }
    }

    /**
     * One game's files with the same file in several places shown once: this phone's copy, then the
     * cloud's, then a server's; then the surest match first (a file in the port's own format, then an
     * archive, then a name-only one), then by name.
     */
    fun dedupe(links: List<PortFileLink>): List<PortFileLink> =
        links.groupBy { it.file.name.lowercase() }
            .values
            .map { same -> same.minWith(compareBy<PortFileLink> { rank(it.file.kind) }.thenBy { it.kind.ordinal }) }
            .sortedWith(
                compareBy<PortFileLink> { rank(it.file.kind) }
                    .thenBy { it.kind.ordinal }
                    .thenBy { it.file.name.lowercase() },
            )

    private fun rank(kind: SourceKind) = when (kind) {
        SourceKind.LOCAL -> 0
        SourceKind.PREMIUMIZE -> 1
        SourceKind.SERVER -> 2
    }

    /** A folder name for a game's downloads: "<title> (<platform>)". */
    fun folderName(game: PortGame): String = "${game.title.take(80)} (${game.platform.take(40)})"
}
