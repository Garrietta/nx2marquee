package com.nx.android.domain.line

/**
 * How far a game is from being played: the stops of the home's one line, nearest first.
 *
 * - [NOW]: played lately.
 * - [READY]: on this phone; one push plays it.
 * - [COMING]: on its way here - being downloaded, built or installed.
 * - [STEP]: one push gets it here.
 * - [ALL]: the player needs a copy first.
 */
enum class Stop { NOW, READY, COMING, STEP, ALL }

/** What a push of the stick does with a game: the one thing that brings it nearer to being played. */
enum class Verb {
    PLAY,

    /** Downloads it (or the file it needs). */
    GET,
    BUILD,

    /** Gets the app that plays it. */
    INSTALL,
    STOP,

    /** Goes on with a build that stopped. */
    AGAIN,

    /** Opens the page that is busy with it. */
    OPEN,

    /** Says what it needs. */
    LOOK,
}

/** The shelves that are not a console's: [LineShelf.id] is one of these, or a system's id. */
object Shelves {
    const val LATELY = "lately"
    const val COMING = "coming"

    /** The player's own files, not built yet. */
    const val BUILD = "build"

    /** Ports whose file is here and whose app is not. */
    const val APPS = "apps"

    /** Files in one of the player's sources. */
    const val SOURCES = "sources"

    /** Prefix of the RomM server's shelves, one for each system. */
    const val SERVER = "server:"

    /** Every Switch game on this phone, whichever way it was built. */
    const val SWITCH = "switch"
    const val ANDROID = "android"
}

/**
 * One game on the line.
 *
 * @property key the game's own, the same wherever on the line it stands
 * @property systemId its console, for the box it is drawn as; [system] is that console's name
 * @property stop where it belongs ([Stop.NOW] is never a game's own stop: the games played lately stand there again)
 * @property busy the key its progress goes by while it is [Stop.COMING]
 * @property item what it is, for whoever draws it and acts on it
 */
data class LineGame(
    val key: String,
    val title: String,
    val systemId: String,
    val system: String,
    val shelf: String,
    val stop: Stop,
    val verb: Verb,
    val item: LineItem,
    val busy: String = "",
)

data class LineShelf(val id: String, val games: List<LineGame>)

data class LineStop(val stop: Stop, val shelves: List<LineShelf>) {
    val count: Int get() = shelves.sumOf { it.games.size }
}

/** A game a push was just given for: it stays where it stands until the stick leaves it, so that the player sees it fill. */
data class Hold(val key: String, val stop: Stop, val shelf: String)

/** Where the stick is: a stop, one of its shelves and a game on it. */
data class Spot(val stop: Stop, val shelf: String, val key: String)

/** The home's one line: every game the app knows, ordered by how far it is from being played. */
data class Line(val stops: List<LineStop>) {

    val isEmpty: Boolean get() = stops.isEmpty()

    /** Every shelf from the top, with the stop it is of. */
    val shelves: List<Pair<Stop, LineShelf>> = stops.flatMap { s -> s.shelves.map { s.stop to it } }

    private val places: Map<Pair<Stop, String>, Int> = shelves.withIndex().associate { (i, s) -> (s.first to s.second.id) to i }

    fun shelfIndex(spot: Spot): Int = places[spot.stop to spot.shelf] ?: -1

    fun shelf(spot: Spot): LineShelf? = shelves.getOrNull(shelfIndex(spot))?.second

    fun game(spot: Spot?): LineGame? = spot?.let { s -> shelf(s)?.games?.firstOrNull { it.key == s.key } }

    fun first(): Spot? = shelves.firstOrNull()?.let { (stop, shelf) -> Spot(stop, shelf.id, shelf.games.first().key) }

    fun first(stop: Stop): Spot? = stops.firstOrNull { it.stop == stop }?.shelves?.firstOrNull()?.let { Spot(stop, it.id, it.games.first().key) }

    /** The game [by] places along the shelf, or null when the shelf ends before it. */
    fun along(spot: Spot, by: Int): Spot? {
        val games = shelf(spot)?.games ?: return null
        val at = games.indexOfFirst { it.key == spot.key }
        return games.getOrNull(at + by)?.takeIf { at >= 0 }?.let { spot.copy(key = it.key) }
    }

    /** The shelf [by] places down the line, at the game [pick] chooses on it (its index); null past either end. */
    fun down(spot: Spot, by: Int, pick: (Stop, LineShelf) -> Int): Spot? {
        val at = shelfIndex(spot)
        if (at < 0) return first()
        val (stop, shelf) = shelves.getOrNull(at + by) ?: return null
        return Spot(stop, shelf.id, shelf.games[pick(stop, shelf).coerceIn(0, shelf.games.lastIndex)].key)
    }

    /** Where a game stands, on [near] first when it is there. */
    fun find(key: String, near: Stop? = null): Spot? {
        val order = if (near == null) shelves else shelves.sortedBy { if (it.first == near) 0 else 1 }
        return order.firstOrNull { (_, shelf) -> shelf.games.any { it.key == key } }?.let { (stop, shelf) -> Spot(stop, shelf.id, key) }
    }

    /**
     * Where the stick is after the line changed from [old]: on the same game in the same place; else with it on [Stop.READY], when
     * it has just become playable under the stick (it may go by another key then, one of [ready]); else on the game that took its
     * place there (it moved on to another shelf, and the player is still at this one); else at the top.
     */
    fun after(old: Line, spot: Spot?, ready: List<String> = emptyList()): Spot? {
        if (spot == null) return first()
        if (game(spot) != null) return spot
        for (key in ready + spot.key) find(key, Stop.READY)?.takeIf { it.stop == Stop.READY }?.let { return it }
        val shelf = shelf(spot) ?: return find(spot.key, spot.stop) ?: first(spot.stop) ?: first()
        val at = old.shelf(spot)?.games?.indexOfFirst { it.key == spot.key } ?: 0
        return spot.copy(key = shelf.games[at.coerceIn(0, shelf.games.lastIndex)].key)
    }

    companion object {
        val EMPTY = Line(emptyList())

        /**
         * Puts [games] on the line. A shelf of consoles stands with the fullest first, the others in the order their games come.
         *
         * @param lately the keys of the games played lately, the last one first; they stand on [Stop.NOW] as well
         * @param hold the game that stays where it is for now
         */
        fun of(games: List<LineGame>, lately: List<String> = emptyList(), hold: Hold? = null): Line {
            val placed = if (hold == null) games else games.map { if (it.key == hold.key) it.copy(stop = hold.stop, shelf = hold.shelf) else it }
            val byStop = placed.groupBy { it.stop }
            val stops = ArrayList<LineStop>(Stop.entries.size)
            if (lately.isNotEmpty()) {
                val wanted = lately.toHashSet()
                val found = byStop[Stop.READY].orEmpty().filter { it.key in wanted }.associateBy { it.key }
                val row = lately.mapNotNull { found[it] }
                if (row.isNotEmpty()) stops += LineStop(Stop.NOW, listOf(LineShelf(Shelves.LATELY, row)))
            }
            for (stop in Stop.entries) {
                val here = byStop[stop].orEmpty()
                if (stop == Stop.NOW || here.isEmpty()) continue
                val shelves = here.groupBy { it.shelf }.map { (id, list) -> LineShelf(id, list) }
                stops += LineStop(stop, if (stop == Stop.READY || stop == Stop.ALL) shelves.sortedByDescending { it.games.size } else shelves)
            }
            return Line(stops)
        }
    }
}
