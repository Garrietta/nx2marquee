package com.nx.android.domain.discover

/** Where a file is: on this phone, in the player's Premiumize cloud, or on the player's own server. */
enum class SourceKind { LOCAL, PREMIUMIZE, SERVER }

/**
 * One file a source lists.
 *
 * @property sourceId which source listed it (a server's id, [PREMIUMIZE_ID], or the local folder)
 * @property sourceName the label the page shows (a server's own name, "Premiumize", "On this phone")
 * @property location where it is: the absolute path (local), the URL (server), the item id (Premiumize)
 */
data class SourceFile(
    val name: String,
    val kind: SourceKind,
    val sourceId: String,
    val sourceName: String,
    val location: String,
    val sizeBytes: Long? = null,
    /**
     * A magnet link from the player's server list: [location] is the magnet URI. It is matched to games
     * like a file, but it is a link to copy into a torrent app, never a download - the app is not a
     * torrent client.
     */
    val magnet: Boolean = false,
) {
    /** The key a download and a link are known by: one per place a file is. */
    val key: String get() = "${kind.name}|$sourceId|$location"

    companion object {
        const val PREMIUMIZE_ID = "premiumize"
    }
}

/** How a file was tied to a game. */
enum class MatchBy {
    /** The file name carries the game's title ID (or its update's, or a DLC's). */
    TITLE_ID,

    /** The file name's words are the game's title: likely, not certain - the page says "by name". */
    NAME,
}

/**
 * A file tied to one game.
 *
 * @property archive the file is a .zip: the app unpacks the dump out of it after the download
 */
data class LinkedFile(
    val file: SourceFile,
    val titleId: String,
    val by: MatchBy,
    val content: ContentKind,
    val archive: Boolean,
)

/** The page's filters: every game, the ones ported to Android, the ones with files, the ones ready to port. */
enum class DiscoverFilter { ALL, PORTED, HAS_FILES, READY }

/**
 * Ties the files the sources list to the games the porter knows.
 *
 * A file has to be a dump first: its extension (from the name or from the URL - a server's entry
 * name may lack it) is one the porter reads, or a .zip. Then the title ID in its name decides; a
 * name without one is matched by its title's words ([SwitchTitles.similarity] at 0.9, the guard and
 * [NAME_MIN_JACCARD]), and only the best-scoring games keep it - "Bayonetta 2.nsp" belongs to Bayonetta 2, not to
 * Bayonetta as well. Nothing here touches a file: it reads names.
 */
class DiscoverMatcher(games: List<CatalogGame>) {

    private val byId: Map<String, CatalogGame> = games.associateBy { it.titleId }
    private val words: Map<String, Set<String>> = games.associate { it.titleId to SwitchTitles.titleWords(it.name) }
    private val gamesByWord: Map<String, List<String>> = buildMap<String, MutableList<String>> {
        for ((titleId, ws) in words) for (w in ws) getOrPut(w) { ArrayList() }.add(titleId)
    }

    /** The games a file belongs to (empty when it is not a dump, or no game is its own). */
    fun link(file: SourceFile): List<LinkedFile> {
        val ext = SwitchTitles.extensionOf(file.name).ifEmpty { SwitchTitles.extensionOf(file.location) }
        val archive = ext in SwitchTitles.ARCHIVE_EXTENSIONS
        if (ext !in SwitchTitles.GAME_EXTENSIONS && !archive) return emptyList()

        // The title ID: the strong match. A name that carries an ID no game of the list has is not
        // matched by its words either - the ID says which game it is, and it is not one of these.
        val ids = SwitchTitles.titleIdsIn(file.name)
        if (ids.isNotEmpty()) {
            return ids.mapNotNull { id ->
                val base = SwitchTitles.baseOf(id)
                if (base !in byId) null
                else LinkedFile(file, base, MatchBy.TITLE_ID, SwitchTitles.kindOf(id), archive)
            }.distinctBy { it.titleId }
        }

        // The words: candidates share a word with the file, then the gate, the guard and the best score.
        val fileWords = SwitchTitles.titleWords(file.name)
        if (fileWords.isEmpty()) return emptyList()
        val candidates = fileWords.flatMap { gamesByWord[it].orEmpty() }.toSet()
        val scored = candidates.mapNotNull { titleId ->
            val gameWords = words[titleId].orEmpty()
            if (SwitchTitles.similarity(fileWords, gameWords) < NAME_MIN_SIMILARITY) return@mapNotNull null
            if (!SwitchTitles.passesGuard(fileWords, gameWords)) return@mapNotNull null
            val score = SwitchTitles.jaccard(fileWords, gameWords)
            if (score < NAME_MIN_JACCARD) return@mapNotNull null
            titleId to score
        }
        val best = scored.maxOfOrNull { it.second } ?: return emptyList()
        val tied = scored.filter { it.second == best }.map { it.first }
        // Regional releases share a title: "Unicorn Overlord" and "Unicorn Overlord (Asia)". The
        // file's own tags pick one when they can; when they cannot, every one of them keeps the file
        // (the porter's read of the dump tells them apart).
        val fileTags = SwitchTitles.tagWords(file.name)
        val region = tied.associateWith { regionAgreement(SwitchTitles.tagWords(byId.getValue(it).name), fileTags) }
        val bestRegion = region.values.maxOrNull() ?: 0
        val kind = SwitchTitles.kindByName(file.name)
        return tied.filter { region[it] == bestRegion }.map { titleId ->
            LinkedFile(file, titleId, MatchBy.NAME, kind, archive)
        }
    }

    /**
     * How well a game's own tag ("(Asia)", "(Japanese release)") agrees with the file's tags: 1 when
     * they share a word, -1 when the game has a tag the file does not carry, 0 for an untagged game.
     */
    private fun regionAgreement(gameTags: Set<String>, fileTags: Set<String>): Int = when {
        gameTags.isEmpty() -> 0
        gameTags.any { it in fileTags } -> 1
        else -> -1
    }

    /** Every file of every source, grouped by game: each game's files deduplicated and in [order]. */
    fun linkAll(files: Iterable<SourceFile>): Map<String, List<LinkedFile>> {
        val byGame = HashMap<String, MutableList<LinkedFile>>()
        for (file in files) for (link in link(file)) byGame.getOrPut(link.titleId) { ArrayList() }.add(link)
        return byGame.mapValues { (_, links) -> dedupe(links) }
    }

    companion object {
        /** A name match needs 90% of the smaller title explained (Marquee's NAME_ONLY gate). */
        const val NAME_MIN_SIMILARITY = 0.90

        /**
         * And the two titles have to be mostly the same words: "Celeste Farewell" is Celeste's, a
         * five-word title that only starts with "Celeste" is not. A short game title is explained by
         * any file that contains it, so the share of both together is the second gate.
         */
        const val NAME_MIN_JACCARD = 0.5

        /** On this phone first, then the cloud, then the server: a file already here beats one to fetch. */
        private fun rank(kind: SourceKind): Int = when (kind) {
            SourceKind.LOCAL -> 0
            SourceKind.PREMIUMIZE -> 1
            SourceKind.SERVER -> 2
        }

        /** The order a game's files are shown in: base game, update, DLC; then where; then by-ID first. */
        val order: Comparator<LinkedFile> = compareBy<LinkedFile> { it.content.ordinal }
            .thenBy { rank(it.file.kind) }
            .thenBy { it.by.ordinal }
            .thenBy { it.file.name.lowercase() }

        /**
         * One game's files with the same file in several places shown once: the copy on this phone
         * wins, then the cloud's, then the server's (a by-ID match beats a by-name one at a tie).
         */
        fun dedupe(links: List<LinkedFile>): List<LinkedFile> =
            links.groupBy { it.file.name.lowercase() }
                .values
                .map { same -> same.minWith(compareBy<LinkedFile> { rank(it.file.kind) }.thenBy { it.by.ordinal }) }
                .sortedWith(order)

        /** The game has a base game file somewhere (or a file that may be one). */
        fun hasBase(links: List<LinkedFile>): Boolean = links.any { it.content == ContentKind.BASE }

        /**
         * The page's list: the games that pass the filter and whose name or title ID holds the
         * query, in the catalog's order.
         */
        fun filter(
            games: List<CatalogGame>,
            links: Map<String, List<LinkedFile>>,
            query: String,
            filter: DiscoverFilter,
        ): List<CatalogGame> {
            val q = query.trim()
            val qFolded = SwitchTitles.fold(q)
            return games.filter { game ->
                val files = links[game.titleId].orEmpty()
                val passes = when (filter) {
                    DiscoverFilter.ALL -> true
                    DiscoverFilter.PORTED -> game.ported
                    DiscoverFilter.HAS_FILES -> files.isNotEmpty()
                    DiscoverFilter.READY -> game.ported && hasBase(files)
                }
                passes && (q.isEmpty() ||
                    game.titleId.contains(q, ignoreCase = true) ||
                    SwitchTitles.fold(game.name).contains(qFolded))
            }
        }

        /**
         * The sources a game's files come from, in rank order, each once (the row's chips): one file
         * of each source stands for it - the page names it by kind (this phone, Premiumize) or by the
         * server's own name.
         */
        fun sources(links: List<LinkedFile>): List<SourceFile> =
            links.map { it.file }.sortedBy { rank(it.kind) }.distinctBy { it.kind to it.sourceId }
    }
}
