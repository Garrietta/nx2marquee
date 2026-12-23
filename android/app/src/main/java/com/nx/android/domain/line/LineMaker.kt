package com.nx.android.domain.line

import com.nx.android.domain.catalog.GameItem
import com.nx.android.domain.catalog.GameSystems
import com.nx.android.domain.catalog.RomFile
import com.nx.android.domain.catalog.RommGame
import com.nx.android.domain.catalog.RommMatch
import com.nx.android.domain.catalog.byTitle
import com.nx.android.domain.discover.CatalogGame
import com.nx.android.domain.discover.ContentKind
import com.nx.android.domain.discover.LinkedFile
import com.nx.android.domain.discover.SourceKind
import com.nx.android.domain.ports.Port
import com.nx.android.domain.ports.PortFileLink
import com.nx.android.domain.ports.PortFork
import com.nx.android.domain.ports.PortGame
import com.nx.android.domain.ports.PortGames
import com.nx.android.domain.ports.PortSystems
import com.nx.android.domain.recomp.RecompState

/** What a game on the line is. */
sealed interface LineItem {
    /** A game on this phone. */
    data class Mine(val game: GameItem) : LineItem

    /** A game on the player's RomM server. */
    data class Server(val game: RommGame) : LineItem

    /** A Switch game the app can build, and the file its next step takes ([link]). */
    data class Switch(val game: CatalogGame, val link: LinkedFile? = null) : LineItem

    /** A game an Android port plays; [link] is the player's file for it, [port] and [fork] the app to get. */
    data class Ported(val game: PortGame, val link: PortFileLink? = null, val port: Port? = null, val fork: PortFork? = null) : LineItem
}

/** The keys a game's progress goes by ([LineGame.busy]): the kind, then the kind's own key. */
object Busy {
    const val DOWNLOAD = "dl:"
    const val BUILD = "rc:"

    /** nx2arm's own porter, which builds one game at a time. */
    const val PORTER = "porter"
}

/** Everything the line is made of, as it is at one moment. */
data class LineParts(
    /** The player's games, by title. */
    val mine: List<GameItem> = emptyList(),
    val lately: List<String> = emptyList(),
    /** Taken off the home by the player. */
    val hidden: Set<String> = emptySet(),
    val switchGames: List<CatalogGame> = emptyList(),
    val portGames: List<PortGame> = emptyList(),
    val links: Map<String, List<LinkedFile>> = emptyMap(),
    val portLinks: Map<String, List<PortFileLink>> = emptyMap(),
    /** The ports whose app is on this phone. */
    val installed: Set<String> = emptySet(),
    val server: List<RommGame> = emptyList(),
    /** The server's games that were downloaded here: the file each one is. */
    val fromServer: Map<Long, String> = emptyMap(),
    /** The keys of the downloads on their way. */
    val moving: Set<String> = emptySet(),
    /** The Switch engine's queue: a title ID and what its build is doing. */
    val builds: List<Pair<String, RecompState>> = emptyList(),
    /** The Switch games that are built, whichever engine built them. */
    val built: Set<String> = emptySet(),
    /** The title ID nx2arm's porter is building, "" when it is not known, null when it is idle. */
    val porting: String? = null,
    /** The systems the player turned on or off (Settings > Ports). */
    val systems: Map<String, Boolean> = emptyMap(),
    val hold: Hold? = null,
)

/** Says for every game the app knows how far it is from being played, and what the next step is. */
object LineMaker {

    /**
     * @param fork the build of a port the app offers first (null: none that installs)
     * @param apkKey the key that build's download goes by
     */
    fun make(p: LineParts, fork: (Port) -> PortFork?, apkKey: (Port, PortFork) -> String): Line {
        val out = ArrayList<LineGame>(p.mine.size + p.switchGames.size + p.portGames.size + p.server.size)
        p.mine.filter { it.key !in p.hidden }.mapNotNullTo(out, ::mine)
        val busyBuilds = p.builds.filter { it.second != RecompState.READY }.associate { it.first.uppercase() to it.second }
        val switchShown = PortSystems.shown(Shelves.SWITCH, SWITCH, p.systems)
        p.switchGames.mapNotNullTo(out) { switch(p, it, busyBuilds[it.titleId.uppercase()], switchShown) }
        for (g in p.portGames) {
            // its app is here and it is on the player's own list already
            if (g.ports.any { it.id in p.installed && it.engine.isEmpty() }) continue
            ported(p, g, fork, apkKey)?.let(out::add)
        }
        out += server(p)
        return Line.of(out.distinctBy { it.key }.sortedBy { ORDER.indexOf(it.shelf.substringBefore(':')) }, p.lately.filter { it !in p.hidden }, p.hold)
    }

    /** The shelves of [Stop.STEP] in their order: the nearest to playing first (a console's shelf has no place here). */
    private val ORDER = listOf(Shelves.COMING, Shelves.BUILD, Shelves.APPS, Shelves.SOURCES, "server")

    private const val SWITCH = "Nintendo Switch"

    private fun mine(game: GameItem): LineGame? {
        // the engine lists games it could build too: those stand with the games to build
        if (game is GameItem.Peanuts && !game.ready) return null
        val (id, name) = systemOf(game)
        return LineGame(game.key, game.title, id, name, id, Stop.READY, Verb.PLAY, LineItem.Mine(game))
    }

    /** A game's system: its id and its name as the player says it. */
    fun systemOf(game: GameItem): Pair<String, String> = when (game) {
        is GameItem.Built, is GameItem.Peanuts -> Shelves.SWITCH to SWITCH
        is GameItem.Rom -> game.rom.systemId to (GameSystems.byId(game.rom.systemId)?.name ?: game.rom.systemId)
        is GameItem.App -> Shelves.ANDROID to "Android"
        is GameItem.Ported -> game.game.platformId.ifEmpty { Shelves.ANDROID } to game.game.platform.ifBlank { "Android" }
    }

    private fun switch(p: LineParts, game: CatalogGame, build: RecompState?, shown: Boolean): LineGame? {
        val id = game.titleId.uppercase()
        if (!game.ported || id in p.built && build == null) return null
        val links = p.links[game.titleId].orEmpty()
        val moving = links.firstOrNull { it.file.key in p.moving }
        fun at(stop: Stop, shelf: String, verb: Verb, link: LinkedFile? = null, busy: String = "") =
            LineGame("switch:$id", game.name, Shelves.SWITCH, SWITCH, shelf, stop, verb, LineItem.Switch(game, link), busy)
        if (build != null) return at(Stop.COMING, Shelves.COMING, if (build == RecompState.STOPPED) Verb.AGAIN else Verb.STOP, busy = Busy.BUILD + id)
        if (p.porting != null && p.porting.equals(id, ignoreCase = true)) return at(Stop.COMING, Shelves.COMING, Verb.OPEN, busy = Busy.PORTER)
        if (moving != null) return at(Stop.COMING, Shelves.COMING, Verb.STOP, moving, Busy.DOWNLOAD + moving.file.key)
        val bases = links.filter { it.content == ContentKind.BASE }
        val here = bases.filter { it.file.kind == SourceKind.LOCAL }
        here.firstOrNull { !it.archive }?.let { return at(Stop.STEP, Shelves.BUILD, Verb.BUILD, it) }
        // an archive on the phone is unpacked by the same push that would download it
        (here.firstOrNull() ?: bases.firstOrNull())?.let { return at(Stop.STEP, Shelves.SOURCES, Verb.GET, it) }
        return if (shown) at(Stop.ALL, Shelves.SWITCH, Verb.LOOK) else null
    }

    private fun ported(p: LineParts, game: PortGame, fork: (Port) -> PortFork?, apkKey: (Port, PortFork) -> String): LineGame? {
        val systemId = game.platformId.ifEmpty { OTHER }
        val system = game.platform.ifBlank { "Android" }
        val links = p.portLinks[game.key].orEmpty()
        fun at(stop: Stop, shelf: String, verb: Verb, link: PortFileLink?, app: Pair<Port, PortFork>?, busy: String = "") = LineGame(
            PortGames.ENTRY_PREFIX + game.key, game.title, systemId, system, shelf, stop, verb, LineItem.Ported(game, link, app?.first, app?.second), busy,
        )
        val apps = game.ports.mapNotNull { port -> fork(port)?.let { port to it } }
        if (p.moving.isNotEmpty()) {
            apps.firstOrNull { (port, f) -> apkKey(port, f) in p.moving }?.let { return at(Stop.COMING, Shelves.COMING, Verb.STOP, null, it, Busy.DOWNLOAD + apkKey(it.first, it.second)) }
            links.firstOrNull { it.file.key in p.moving }?.let { return at(Stop.COMING, Shelves.COMING, Verb.STOP, it, null, Busy.DOWNLOAD + it.file.key) }
        }
        val here = links.firstOrNull { it.file.kind == SourceKind.LOCAL && !it.archive }
        if (here != null) {
            // the app of the port this file is for, else the first that installs
            val app = apps.firstOrNull { it.first.id == here.portId } ?: apps.firstOrNull()
            return at(Stop.STEP, Shelves.APPS, Verb.INSTALL, here, app).takeIf { app != null } ?: at(Stop.ALL, systemId, Verb.LOOK, here, null)
        }
        links.firstOrNull()?.let { return at(Stop.STEP, Shelves.SOURCES, Verb.GET, it, null) }
        return if (PortSystems.shown(systemId, system, p.systems)) at(Stop.ALL, systemId, Verb.LOOK, null, null) else null
    }

    /** The server's games that are not on the phone, by title, those of a system the app plays. */
    private fun server(p: LineParts): List<LineGame> {
        if (p.server.isEmpty()) return emptyList()
        val roms: List<RomFile> = p.mine.mapNotNull { (it as? GameItem.Rom)?.rom }
        val index = RommMatch.index(roms)
        val paths = roms.mapTo(HashSet()) { it.path }
        val away = p.server.filter { g -> g.systemId != null && p.fromServer[g.id] !in paths && RommMatch.localOf(g, index) == null }
        return away.byTitle { it.name }.mapNotNull { g ->
            val system = g.systemId ?: return@mapNotNull null
            val name = GameSystems.byId(system)?.name ?: g.platformName
            val key = "romm:${g.id}"
            if (key in p.moving) LineGame(key, g.name, system, name, Shelves.COMING, Stop.COMING, Verb.STOP, LineItem.Server(g), Busy.DOWNLOAD + key)
            else LineGame(key, g.name, system, name, Shelves.SERVER + system, Stop.STEP, Verb.GET, LineItem.Server(g))
        }
    }

    private const val OTHER = "other"

    /** The keys a game may go by once it can be played: a server's game becomes a file, a built Switch game its engine's. */
    fun readyKeys(game: LineGame, fromServer: Map<Long, String>): List<String> = when (val item = game.item) {
        is LineItem.Server -> listOfNotNull(fromServer[item.game.id]?.let { "rom:$it" })
        is LineItem.Switch -> item.game.titleId.uppercase().let { listOf("peanuts:$it", "built:$it", "peanuts:${it.lowercase()}", "built:${it.lowercase()}") }
        else -> listOf(game.key)
    }
}
