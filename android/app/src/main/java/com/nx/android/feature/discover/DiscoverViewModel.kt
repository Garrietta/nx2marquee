package com.nx.android.feature.discover

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nx.android.domain.discover.SwitchTitles
import com.nx.android.appstate.LibraryState
import com.nx.android.data.PrefsStore
import com.nx.android.data.discover.DiscoverRepository
import com.nx.android.data.discover.DiscoverSnapshot
import com.nx.android.data.discover.DiscoverSources
import com.nx.android.data.discover.DownloadResult
import com.nx.android.data.discover.GameDownloads
import com.nx.android.data.catalog.ArtRequest
import com.nx.android.data.catalog.GameArt
import com.nx.android.data.ports.EshopCatalog
import com.nx.android.data.recomp.RecompBuilds
import com.nx.android.domain.recomp.RecompFiles
import com.nx.android.domain.recomp.RecompRequest
import com.nx.android.data.ports.PortArt
import com.nx.android.domain.discover.EshopArt
import com.nx.android.domain.catalog.GameSystems
import com.nx.android.domain.catalog.PosterNames
import com.nx.android.domain.ports.CardArt
import com.nx.android.domain.ports.PortSystems
import com.nx.android.domain.ports.StoreArt
import com.nx.android.domain.ports.SystemFamily
import com.nx.android.feature.games.GameItem
import com.nx.android.domain.discover.CatalogGame
import com.nx.android.domain.discover.ContentKind
import com.nx.android.domain.discover.DiscoverFilter
import com.nx.android.domain.discover.DiscoverMatcher
import com.nx.android.domain.discover.LinkedFile
import com.nx.android.domain.discover.SourceKind
import com.nx.android.data.ports.PortApps
import com.nx.android.data.ports.PortCatalog
import com.nx.android.domain.ports.MatchKind
import com.nx.android.domain.ports.Port
import com.nx.android.domain.ports.PortFileLink
import com.nx.android.domain.ports.PortFork
import com.nx.android.domain.ports.PortGame
import com.nx.android.domain.ports.PortGames
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One game of the Discover list: a Switch game the porter builds ([Switch], keyed by its title ID), or
 * a game another Android port plays ([Ported]: an N64 recompilation, a PC source port..., keyed with
 * [PortGames.ENTRY_PREFIX]).
 */
sealed interface DiscoverEntry {
    val key: String
    val name: String

    /** The catalog's platform id ("switch" for the porter's games). */
    val platformId: String

    data class Switch(val game: CatalogGame) : DiscoverEntry {
        override val key: String get() = game.titleId
        override val name: String get() = game.name
        override val platformId: String get() = SWITCH
    }

    data class Ported(val game: PortGame) : DiscoverEntry {
        override val key: String get() = PortGames.ENTRY_PREFIX + game.key
        override val name: String get() = game.title
        override val platformId: String get() = game.platformId.ifEmpty { OTHER }
    }

    companion object {
        const val SWITCH = "switch"
        const val OTHER = "other"
    }
}

/** A platform chip: the catalog's id, the name it shows, and how many games it holds. */
data class PlatformChip(val id: String, val name: String, val count: Int)

/**
 * The Discover page: every game the porter knows and every game another Android port plays (Marquee's
 * catalog), which of them the player has the files for - on this phone, in the Premiumize cloud, on the
 * player's own server - with the way from a file to a game: for a Switch game, download it and hand it
 * to the builds page; for a port's game, download it and get the port's app.
 *
 * The data is the repository's ([DiscoverRepository]); the downloads are [GameDownloads]'s, which
 * outlive the page. This class turns them into what the page shows and the page's taps into calls.
 */
@HiltViewModel
class DiscoverViewModel @Inject constructor(
    private val repo: DiscoverRepository,
    val sources: DiscoverSources,
    val downloads: GameDownloads,
    private val library: LibraryState,
    private val prefs: PrefsStore,
    private val portCatalog: PortCatalog,
    val apps: PortApps,
    private val gameArt: GameArt,
    val portArt: PortArt,
    private val eshop: EshopCatalog,
    /** The Switch engine's builds (Peanuts Native, inside Marquee). */
    val recomp: RecompBuilds,
    private val scans: com.nx.android.data.catalog.BoxScans,
) : ViewModel() {

    /** A one-shot word for the screen (a toast), with the counter that lets the same word come twice. */
    sealed interface Notice {
        data class Downloaded(val name: String) : Notice
        data class Failed(val name: String, val reason: String) : Notice
        data object BadServerUrl : Notice
        data object FileGone : Notice

        /** The system does not let the app install yet: the settings are open. */
        data object AllowInstalls : Notice

        /** A port's app is not on the phone (it was uninstalled), or opening it failed. */
        data class AppGone(val name: String) : Notice

        /** The catalog has no APK for the port: its releases page is open in the browser. */
        data object NoApk : Notice
    }

    var games by mutableStateOf<List<CatalogGame>>(emptyList())
        private set

    /** The games other Android ports play (Marquee's catalog: Recompa merged with its curated ports). */
    var portGames by mutableStateOf<List<PortGame>>(emptyList())
        private set

    /** The platform chip that is on (null: every platform). */
    var platform by mutableStateOf<String?>(null)

    var snapshot by mutableStateOf(DiscoverSnapshot())
        private set

    /** The catalog and the last answer are not read yet (nothing to show). */
    var loading by mutableStateOf(true)
        private set

    /** The sources are being read. */
    var refreshing by mutableStateOf(false)
        private set

    var query by mutableStateOf("")

    /** The search field is open (the bar's button, or the side bar's Search). */
    var searchOpen by mutableStateOf(false)

    /** Closes the search, and what it was looking for with it. */
    fun closeSearch() {
        query = ""
        searchOpen = false
    }
    var filter by mutableStateOf(DiscoverFilter.ALL)

    /** The game the detail side shows (null: the first of the list). */
    var selectedId by mutableStateOf<String?>(null)
        private set

    /**
     * The game's detail is open over the list: in one pane (a narrow window) the list and the game take
     * turns; in two panes the game is always beside the list and this only says which one the player
     * opened last.
     */
    var detailOpen by mutableStateOf(false)
        private set

    var notice by mutableStateOf<Notice?>(null)
        private set
    var noticeSeq by mutableIntStateOf(0)
        private set

    /** Every game of the catalog, whatever systems the player chose: the porter's Switch games and the ports' games, by name. */
    val allEntries: List<DiscoverEntry> by derivedStateOf {
        (games.map { DiscoverEntry.Switch(it) } + portGames.map { DiscoverEntry.Ported(it) })
            // two titles that differ only in their punctuation make one key, and a list may hold a key once
            .distinctBy { it.key }
            .map { PortSystems.sortName(it.name) to it }
            .sortedWith(compareBy<Pair<String, DiscoverEntry>> { it.first }.thenBy { it.second.platformId })
            .map { it.second }
    }

    /** The systems' names by the catalog's id (the Switch's own for the porter's games). */
    private val platformNames: Map<String, String> by derivedStateOf {
        val names = HashMap<String, String>()
        names[DiscoverEntry.SWITCH] = "Nintendo Switch"
        names[DiscoverEntry.OTHER] = "Other"
        for (g in portGames) if (g.platform.isNotBlank()) names.putIfAbsent(g.platformId.ifEmpty { DiscoverEntry.OTHER }, g.platform)
        names
    }

    /** A system's name ("Nintendo 64"), by the catalog's id. */
    fun platformName(id: String): String = platformNames[id] ?: id

    /** The short name a card's band shows ("N64", "XBOX"). */
    fun platformShort(id: String): String = PortSystems.shortName(id, platformName(id))

    /** The Ports page shows the system [id] (Settings > Ports: the player's choice, else the default). */
    fun systemShown(id: String): Boolean = PortSystems.shown(id, platformName(id), prefs.portSystems)

    /**
     * The games of the systems the page shows (Settings > Ports): everything the page lists, counts and shelves. A
     * system that is off but was asked for by name (the builds page's own list of Switch games) shows while it is.
     */
    val entries: List<DiscoverEntry> by derivedStateOf {
        allEntries.filter { systemShown(it.platformId) || it.platformId == platform }
    }

    /** Every system the catalog has, with its number of games: Nintendo, PlayStation, Xbox, then the rest. */
    val allPlatforms: List<PlatformChip> by derivedStateOf {
        PortSystems.ordered(
            allEntries.groupingBy { it.platformId }.eachCount().map { (id, count) -> PlatformChip(id, platformName(id), count) },
            { it.id }, { it.name },
        )
    }

    /** How many of the catalog's games the systems the player turned off hide. */
    val hiddenGames: Int by derivedStateOf { allEntries.size - entries.size }

    /** Shows or hides a system on the Ports page; a choice that is the default is not kept (it follows the default). */
    fun setSystemShown(id: String, shown: Boolean) {
        val choices = prefs.portSystems.toMutableMap()
        if (shown == PortSystems.shownByDefault(id, platformName(id))) choices.remove(id) else choices[id] = shown
        prefs.writePortSystems(choices)
        if (!shown && platform == id) platform = null
    }

    /** Every system on (Settings > Ports' "Show all"). */
    fun showAllSystems() {
        prefs.writePortSystems(allPlatforms.associate { it.id to true }.filter { (id, _) -> !PortSystems.shownByDefault(id, platformName(id)) })
    }

    /** Back to the defaults: Nintendo, the PlayStation consoles and Xbox. */
    fun defaultSystems() {
        prefs.writePortSystems(emptyMap())
        platform?.let { if (!systemShown(it)) platform = null }
    }

    /** The systems the page shows, as its chips: the Switch first (the porter's own), then by how many games each has. */
    val platforms: List<PlatformChip> by derivedStateOf {
        entries.groupingBy { it.platformId }.eachCount()
            .map { (id, count) -> PlatformChip(id, if (id == DiscoverEntry.SWITCH) "Switch" else platformName(id), count) }
            .sortedWith(compareByDescending<PlatformChip> { it.id == DiscoverEntry.SWITCH }.thenByDescending { it.count })
    }

    /** The maker the Spotlight and Shelf looks' chips chose (null: every maker); a system of another one is let go. */
    private var makerChosen by mutableStateOf<SystemFamily?>(null)
    var family: SystemFamily?
        get() = makerChosen
        set(value) {
            if (value != makerChosen) platform = null
            makerChosen = value
        }

    /** The makers the page has games of, in their order. */
    val families: List<SystemFamily> by derivedStateOf {
        entries.mapTo(HashSet()) { it.platformId }.mapTo(HashSet()) { PortSystems.family(it, platformName(it)) }.sortedBy { it.ordinal }
    }

    /** The chosen maker's systems. */
    val familyPlatforms: List<PlatformChip> by derivedStateOf {
        val f = family
        if (f == null) emptyList() else platforms.filter { PortSystems.family(it.id, platformName(it.id)) == f }
    }

    /** The list as the page shows it: the platform, the filter and the search. */
    val shown: List<DiscoverEntry> by derivedStateOf {
        val q = query.trim()
        val maker = family
        // "has files" counts a magnet link too (Marquee does); "ready" needs a file
        val switchLinks = if (filter == DiscoverFilter.HAS_FILES) withMagnets(snapshot.links, snapshot.magnets) else snapshot.links
        val switchShown = DiscoverMatcher.filter(games, switchLinks, q, filter).map { it.titleId }.toHashSet()
        val list = entries.filter { entry ->
            (platform == null || entry.platformId == platform) &&
                (maker == null || PortSystems.family(entry.platformId, platformName(entry.platformId)) == maker) && when (entry) {
                is DiscoverEntry.Switch -> entry.game.titleId in switchShown
                is DiscoverEntry.Ported -> {
                    val files = snapshot.portLinks[entry.game.key].orEmpty()
                    val passes = when (filter) {
                        // a port's game is ported by definition; "ready" is having its file somewhere
                        DiscoverFilter.ALL, DiscoverFilter.PORTED -> true
                        DiscoverFilter.HAS_FILES -> files.isNotEmpty() || snapshot.portMagnets[entry.game.key].orEmpty().isNotEmpty()
                        DiscoverFilter.READY -> files.isNotEmpty()
                    }
                    passes && (q.isEmpty() || SwitchTitles.found(entry.game.title, q) ||
                        entry.game.platform.contains(q, ignoreCase = true) ||
                        entry.game.ports.any { it.title.contains(q, ignoreCase = true) })
                }
            }
        }
        // the store's front: what the player can port or play now, then what they have files for, then the rest
        // (each by name); a filter or a search is by name alone
        if (filter == DiscoverFilter.ALL && q.isEmpty()) list.sortedBy(::shelf) else list
    }

    private fun shelf(entry: DiscoverEntry): Int = when (entry) {
        is DiscoverEntry.Switch -> {
            val files = snapshot.links[entry.game.titleId].orEmpty()
            if (files.isEmpty()) 2 else if (entry.game.ported && DiscoverMatcher.hasBase(files)) 0 else 1
        }
        is DiscoverEntry.Ported -> when {
            snapshot.portLinks[entry.game.key].isNullOrEmpty() -> 2
            localPortFile(entry.game) != null -> 0
            else -> 1
        }
    }

    /** The games with at least one file, and the ported ones (the header's counts), of the systems the page shows. */
    val withFiles: Int by derivedStateOf {
        entries.count { e ->
            when (e) {
                is DiscoverEntry.Switch -> filesOf(e.game.titleId).isNotEmpty() || magnetsOf(e.game.titleId).isNotEmpty()
                is DiscoverEntry.Ported -> portFilesOf(e.game).isNotEmpty() || portMagnetsOf(e.game).isNotEmpty()
            }
        }
    }
    val ported: Int by derivedStateOf { entries.count { it is DiscoverEntry.Ported || (it as DiscoverEntry.Switch).game.ported } }

    // ---- the cards' art ----

    private val cardArts = HashMap<String, CardArt>()

    /** A port game's card art: the catalog's key art and logo (kept on the phone by [portArt]). */
    fun cardArt(game: PortGame): CardArt = cardArts.getOrPut(game.key) { StoreArt.forGame(game) }

    /** A Switch game's store art (Nintendo's own wide picture for it, by its title ID); empty when it has none. */
    fun switchWide(titleId: String): List<String> =
        (eshop.urls[titleId.uppercase()] ?: siblingArt[titleId.uppercase()])?.let(EshopArt::sizes).orEmpty()

    /** The art of a game's other release ("13 Sentinels (Asia)" takes "13 Sentinels"'), for one the store does not have. */
    private val siblingArt: Map<String, String> by derivedStateOf {
        val urls = eshop.urls
        val byName = HashMap<String, String>()
        for (g in games) urls[g.titleId.uppercase()]?.let { byName.putIfAbsent(PosterNames.normalize(g.name), it) }
        games.filter { it.titleId.uppercase() !in urls }
            .mapNotNull { g -> byName[PosterNames.normalize(g.name)]?.let { g.titleId.uppercase() to it } }.toMap()
    }

    /** The addresses of the Switch games' store art are in (the kept ones, then the store's answers). */
    val storeArtKnown: Int get() = eshop.urls.size

    /** A game's wide picture on the phone, or its cover when it has none; null until one lands. */
    fun widePicture(entry: DiscoverEntry): String? = when (entry) {
        is DiscoverEntry.Switch -> portArt.path(switchWide(entry.game.titleId)) ?: switchArt(entry.game.titleId)
        is DiscoverEntry.Ported -> portArt.path(cardArt(entry.game).picture)
    }

    /** The addresses of a wide picture for a game of the home: a port's key art, a Switch game's store art. */
    private fun wideTries(item: GameItem): List<String> = when (item) {
        is GameItem.Ported -> cardArt(item.game).picture
        is GameItem.Built -> switchWide(item.titleId)
        is GameItem.Peanuts -> switchWide(item.titleId)
        else -> emptyList()
    }

    /** That picture on the phone, or null (none, or not here yet: [wantWideFor] asks for it). */
    fun wideFor(item: GameItem): String? = portArt.path(wideTries(item))

    fun wantWideFor(item: GameItem) = portArt.want(wideTries(item))

    private val boxArts = HashMap<String, List<String>>()
    private fun boxArt(game: PortGame): List<String> = boxArts.getOrPut(game.key) { StoreArt.box(game) }

    /** Where the scan of a game's real box is (the Shelf look's boxes); null when there is none. */
    fun boxScanUrl(entry: DiscoverEntry): String? = (entry as? DiscoverEntry.Ported)?.let { scans.url(it.platformId, it.name) }

    fun boxScan(url: String): String? = scans.path(url)

    fun wantBoxScan(url: String) = scans.want(url)

    /** A game's box art on the phone (the Shelf look's cases), or its wide picture until there is one. */
    fun boxPicture(entry: DiscoverEntry): String? = when (entry) {
        is DiscoverEntry.Switch -> switchArt(entry.game.titleId) ?: portArt.path(switchWide(entry.game.titleId))
        is DiscoverEntry.Ported -> portArt.path(boxArt(entry.game)) ?: portArt.path(cardArt(entry.game).picture)
    }

    /** A case is on screen: its box art is fetched first; a game without any asks for its wide picture. */
    fun wantBox(entry: DiscoverEntry) {
        val box = (entry as? DiscoverEntry.Ported)?.let { boxArt(it.game) }.orEmpty()
        if (box.isEmpty()) wantArt(entry) else portArt.want(box)
    }

    /** The game's card has a picture on the way: it shows its plain ground until then, not the name in its place. */
    fun artComing(entry: DiscoverEntry): Boolean = !artReady || (entry is DiscoverEntry.Switch && !eshop.ready)

    /** A Switch game's art on the phone (the home's, the same the library shows), or null. */
    fun switchArt(titleId: String): String? = gameArt.info[switchArtKey(titleId)]?.art

    /** The art stores have read what they keep (until then a card does not draw its placeholder). */
    val artReady: Boolean get() = gameArt.ready && portArt.ready

    private fun switchArtKey(titleId: String) = "switch:${titleId.uppercase()}"

    /** A card came on screen: its picture first. */
    fun wantArt(entry: DiscoverEntry) {
        when (entry) {
            is DiscoverEntry.Switch -> portArt.want(switchWide(entry.game.titleId))
            is DiscoverEntry.Ported -> {
                val art = cardArt(entry.game)
                portArt.want(art.picture)
                portArt.want(art.logo)
            }
        }
    }

    /**
     * The art of every game the page shows, in the background: from the game at [from] of the list on (the ones
     * on screen first), then the rest of the list, then the other games of the shown systems; on Wi-Fi only. A
     * Switch game the store has no art for is asked of the home's art services, quietly (no progress bar).
     */
    fun artInBackground(from: Int = 0) {
        val list = shown
        val at = from.coerceIn(0, list.size)
        val shownKeys = list.mapTo(HashSet()) { it.key }
        val order = list.drop(at) + list.take(at) + entries.filter { it.key !in shownKeys }
        portArt.prefetch(
            order.flatMap { e ->
                when (e) {
                    is DiscoverEntry.Switch -> listOf(switchWide(e.game.titleId))
                    is DiscoverEntry.Ported -> cardArt(e.game).let { listOf(it.picture, it.logo) }
                }
            },
        )
        if (eshop.ready) gameArt.fetchQuietly(
            order.filterIsInstance<DiscoverEntry.Switch>().filter { switchWide(it.game.titleId).isEmpty() }.map { e ->
                ArtRequest(switchArtKey(e.game.titleId), "${e.game.name}.nsp", e.game.name, GameSystems.byId("switch"))
            },
        )
    }

    /**
     * The game that is open, or the card the gamepad is on. An open game is found in the whole catalog: a system
     * turned off, a filter or a search never puts another game in its place.
     */
    val selected: DiscoverEntry?
        get() = (if (detailOpen) allEntries else shown).firstOrNull { it.key == selectedId } ?: shown.firstOrNull()

    /** A Switch game's files, in the order the page shows them. */
    fun filesOf(titleId: String): List<LinkedFile> = snapshot.links[titleId].orEmpty()

    /** A Switch game's magnet links (links to copy into a torrent app, not files). */
    fun magnetsOf(titleId: String): List<LinkedFile> = snapshot.magnets[titleId].orEmpty()

    /** A port game's magnet links. */
    fun portMagnetsOf(game: PortGame): List<PortFileLink> = snapshot.portMagnets[game.key].orEmpty()

    /** A port game's files, in the order the page shows them. */
    fun portFilesOf(game: PortGame): List<PortFileLink> = snapshot.portLinks[game.key].orEmpty()

    /** The port a file of the game was matched to. */
    fun portOf(game: PortGame, link: PortFileLink): Port = game.ports.firstOrNull { it.id == link.portId } ?: game.ports.first()

    /** The first of the game's ports whose app is on this phone, with its package. */
    fun installedPort(game: PortGame): Pair<Port, String>? =
        game.ports.firstNotNullOfOrNull { port -> apps.installed[port.id]?.let { port to it } }

    /** A file of the game on this phone that the port reads as it is (not an archive). */
    fun localPortFile(game: PortGame): PortFileLink? =
        portFilesOf(game).firstOrNull { it.file.kind == SourceKind.LOCAL && !it.archive }

    /**
     * The port games the player can play once the port's app is on the phone: a file for them is in a
     * source. The ones whose app and file are both on the phone first, then a file on the phone, then
     * by name.
     */
    val readyPorts: List<PortGame> by derivedStateOf {
        portGames.filter {
            snapshot.portLinks[it.key].orEmpty().isNotEmpty() && systemShown(it.platformId.ifEmpty { DiscoverEntry.OTHER })
        }.sortedWith(
            compareByDescending<PortGame> { installedPort(it) != null && localPortFile(it) != null }
                .thenByDescending { localPortFile(it) != null }
                .thenBy { it.title.lowercase() },
        )
    }

    /** The library's shelf: the Switch games ready to port, then the port games ready to play. */
    val readyEntries: List<DiscoverEntry> by derivedStateOf {
        readyToPort.map { DiscoverEntry.Switch(it) } + readyPorts.map { DiscoverEntry.Ported(it) }
    }

    /**
     * The Switch games the player can port now: the game has an Android profile (only those can be
     * built), a base game's file is in one of their sources, and it is not in the library yet. The ones
     * whose file is on this phone first (Port is one tap), then by name - the library's shelf and the
     * builds page show these.
     */
    val readyToPort: List<CatalogGame> by derivedStateOf {
        val inLibrary = library.games.filter { it.pack != null }.map { it.titleId.uppercase() }.toSet()
        if (!systemShown(DiscoverEntry.SWITCH)) return@derivedStateOf emptyList<CatalogGame>()
        games.filter { game ->
            game.ported && game.titleId !in inLibrary && !recomp.isBuilt(game.titleId) && recomp.of(game.titleId) == null && DiscoverMatcher.hasBase(snapshot.links[game.titleId].orEmpty())
        }.sortedWith(
            compareByDescending<CatalogGame> { localBase(it.titleId) != null }
                .thenBy { it.name.lowercase() },
        )
    }

    /** A base game's dump on this phone for the game (the file Port hands to the builds page), or null. */
    fun localBase(titleId: String): LinkedFile? =
        snapshot.links[titleId].orEmpty().firstOrNull {
            it.file.kind == SourceKind.LOCAL && it.content == ContentKind.BASE && !it.archive
        }

    /** Some source is set up (a server, the cloud, or a folder of the player's own). */
    val hasSources: Boolean
        get() = sources.servers.isNotEmpty() || sources.premiumizeLinked || sources.folders.isNotEmpty() ||
            snapshot.links.isNotEmpty()

    /** The game is in the player's library already (the app ported it). */
    fun inLibrary(titleId: String): Boolean =
        library.games.any { it.titleId.equals(titleId, ignoreCase = true) && it.pack != null }

    /** What the Switch engine would build [game] from: its base game on this phone ([base], or the first), its update and its DLC. */
    fun recompRequest(game: CatalogGame, base: LinkedFile? = null): RecompRequest? =
        if (!game.recomp) null else RecompFiles.request(game.titleId, game.name, filesOf(game.titleId), base)

    /**
     * A game file the player picked: the Switch engine builds it when it knows the game; [onPort] takes every other (nx2arm's porter,
     * which says what it makes of it).
     */
    fun buildPicked(file: File, onPort: (File) -> Unit) {
        viewModelScope.launch {
            val id = com.nx.android.domain.GameIdentity.titleIdIn(file.name)?.uppercase() ?: recomp.identify(file)?.first
            val game = games.firstOrNull { it.recomp && it.titleId == id }
            if (game == null) {
                onPort(file)
                return@launch
            }
            // its update and DLC, where a source folder has them
            val beside = RecompFiles.request(game.titleId, game.name, filesOf(game.titleId))
            recomp.build(RecompRequest(game.titleId, game.name, file.path, beside?.update, beside?.dlc.orEmpty()))
        }
    }

    /** prod.keys is set and still there: the porter can read the dump. */
    val keysReady: Boolean get() = prefs.keys.isNotEmpty() && File(prefs.keys).isFile

    init {
        viewModelScope.launch {
            games = withContext(Dispatchers.IO) { repo.catalog }
            // the ports' games from the kept index (or the curated ports): the files are tied to them too
            val ports = portCatalog.cached().games
            repo.portGames = ports
            portGames = ports
            repo.cached()?.let { snapshot = it }
            loading = false
            launch { eshop.load(games.map { it.titleId }) }
            refreshInstalled()
            refresh()
        }
        // a download that ended: this phone's folders are read again (the file is a local one now)
        viewModelScope.launch {
            var seen = downloads.resultSeq
            snapshotFlow { downloads.resultSeq }.collect { seq ->
                if (seq == seen) return@collect
                seen = seq
                val ended = downloads.lastResult ?: return@collect
                val result = ended.result
                // a port app's APK: straight to the system installer
                if (result is DownloadResult.Done && ended.key.startsWith(APK_KEY)) {
                    install(result.file)
                    return@collect
                }
                when (result) {
                    is DownloadResult.Done -> {
                        snapshot = repo.refreshLocal()
                        say(Notice.Downloaded(result.file.name))
                    }
                    is DownloadResult.Failed -> say(Notice.Failed(ended.name, result.reason))
                    DownloadResult.Cancelled -> {}
                }
            }
        }
    }

    /** A source changed while a refresh was on: one more runs when it ends (the new source is read too). */
    private var again = false

    /** Reads every source again. */
    fun refresh() {
        if (refreshing) {
            again = true
            return
        }
        refreshing = true
        viewModelScope.launch {
            // the port catalog is asked for a newer index beside the sources (at most twice a day on
            // its own; every time the player refreshes)
            val force = forceCatalog
            forceCatalog = false
            val catalog = launch { refreshPortCatalog(force) }
            do {
                again = false
                snapshot = runCatching { repo.refresh() }.getOrDefault(snapshot)
            } while (again)
            catalog.join()
            refreshing = false
        }
    }

    /** The first refresh may wait for the index's age; the player's own refresh does not. */
    private var forceCatalog = false

    /** The player's refresh: the sources and the port catalog, now. */
    fun refreshAll() {
        forceCatalog = true
        refresh()
    }

    private suspend fun refreshPortCatalog(force: Boolean) {
        val state = runCatching { portCatalog.refresh(force) }.getOrNull() ?: return
        repo.portGames = state.games
        portGames = state.games
        snapshot = repo.relinkPorts()
        refreshInstalled()
    }

    /** Looks again for the port apps on this phone (the page comes back to the front, an install ended). */
    fun refreshInstalled() {
        viewModelScope.launch { apps.refresh(portGames.flatMap { it.ports }) }
    }

    fun select(key: String) {
        selectedId = key
        detailOpen = true
        padFocus = false
    }

    /** The gamepad moved the selection: the selected card shows the focus ring (a tap does not). */
    var padFocus by mutableStateOf(false)
        private set

    /** Back from the game to the list (one pane). */
    fun closeDetail() {
        detailOpen = false
    }

    /**
     * Opens a game from another page (the library's shelf, the builds page, the game's panel): the
     * search and the filter make way so the game is in the list, and its detail is open.
     */
    fun openGame(key: String, filter: DiscoverFilter = DiscoverFilter.ALL) {
        query = ""
        family = null
        platform = null
        this.filter = filter
        selectedId = key
        detailOpen = true
    }

    /** Opens the list itself with a filter, on one platform or all (the shelf's "see all", the builds page's list). */
    fun openList(filter: DiscoverFilter, platform: String? = null) {
        query = ""
        family = null
        this.platform = platform
        this.filter = filter
        detailOpen = false
    }

    /** The gamepad's up and down: the next or the previous game of the list. */
    fun move(delta: Int) {
        val list = shown
        if (list.isEmpty()) return
        val at = list.indexOfFirst { it.key == selected?.key }
        selectedId = if (at < 0 || !padFocus) list[at.coerceAtLeast(0)].key else list[(at + delta).coerceIn(0, list.lastIndex)].key
        padFocus = true
    }

    /**
     * A file row's action. A dump on this phone is built by the Switch engine when it knows the game, else handed to the
     * builds page ([onPort]); a zip on this phone is unpacked first; a file elsewhere is downloaded.
     */
    fun act(game: CatalogGame, link: LinkedFile, onPort: (File) -> Unit) {
        when {
            link.file.kind == SourceKind.LOCAL && !link.archive -> {
                // an update or a DLC is not ported on its own: the porter finds it beside the base game
                if (link.content != ContentKind.BASE) return
                val file = File(link.file.location)
                if (file.isFile) {
                    val request = recompRequest(game, link)
                    if (request != null) recomp.build(request) else onPort(file)
                } else {
                    say(Notice.FileGone)
                    refresh()
                }
            }
            link.file.kind == SourceKind.LOCAL -> downloads.unpackLocal(game, link)
            else -> downloads.start(game, link)
        }
    }

    fun cancel(link: LinkedFile) = downloads.cancel(link.file.key)

    /**
     * The file the gamepad's confirm key acts on: the first one that has an action - a base game
     * dump on this phone, a zip on this phone, a file elsewhere that is not on its way already.
     */
    fun primaryLink(game: CatalogGame): LinkedFile? =
        filesOf(game.titleId).firstOrNull { link ->
            when {
                link.file.key in downloads.active -> false
                link.file.kind != SourceKind.LOCAL -> true
                else -> link.archive || link.content == ContentKind.BASE
            }
        }

    // ---- the ports' games ----

    /**
     * A port game's file row: a file elsewhere is downloaded into the game's folder; a zip on this
     * phone has the port's file taken out; a file on this phone opens the port's app (which asks for
     * the file itself, as each port does) - or, without the app, nothing is done here (Get app is).
     */
    fun actPort(game: PortGame, link: PortFileLink) {
        val port = portOf(game, link)
        when {
            link.file.kind != SourceKind.LOCAL -> downloads.startPortFile(game, port, link)
            link.archive -> downloads.unpackPortLocal(game, port, link)
            else -> installedPort(game)?.let { (p, pkg) -> openApp(p, pkg, link.file.location) }
        }
    }

    fun cancelPort(link: PortFileLink) = downloads.cancel(link.file.key)

    /** Opens a port's app; a word when it is gone. */
    fun openApp(port: Port, pkg: String, file: String? = null) {
        if (!apps.open(port, pkg, file)) {
            say(Notice.AppGone(port.title))
            refreshInstalled()
        }
    }

    /**
     * Gets a port's app: its APK (the fork's latest release, as the catalog lists it) is downloaded and
     * handed to the system installer; one already downloaded is handed over at once. A fork without an
     * APK in the catalog opens its releases page instead.
     */
    fun getApp(port: Port, fork: PortFork) {
        if (!fork.latestAssetUrl.endsWith(".apk", ignoreCase = true)) {
            val page = fork.repo.takeIf { it.isNotBlank() }?.let { "https://github.com/$it/releases" } ?: port.releasesUrl
            if (page.isNotBlank()) apps.openUrl(page)
            say(Notice.NoApk)
            return
        }
        val name = PortApps.apkName(fork)
        val file = downloads.apkFile(name)
        if (file.isFile && (fork.latestAssetSize <= 0 || file.length() == fork.latestAssetSize)) {
            install(file)
            return
        }
        downloads.startApk(APK_KEY + PortApps.apkKey(port, fork), name, fork.latestAssetUrl, fork.latestAssetSize, fork.latestAssetSha256)
    }

    /** The download key of a port app's APK, for the page's progress. */
    fun apkProgressKey(port: Port, fork: PortFork): String = APK_KEY + PortApps.apkKey(port, fork)

    private fun install(apk: File) {
        if (!apps.canInstall()) {
            apps.openInstallSettings()
            say(Notice.AllowInstalls)
            return
        }
        apps.install(apk)
    }

    /** A port game's surest match kind among its files (the row's "by name" tag reads this). */
    fun bestKind(game: PortGame): MatchKind? = portFilesOf(game).minOfOrNull { it.kind }

    // ---- the sources page ----

    /** Adds a server and reads the sources again; false (and a word) when the URL is not one. */
    fun addServer(name: String, url: String, username: String, password: String): Boolean {
        val added = sources.addServer(name, url, username, password)
        if (added == null) {
            say(Notice.BadServerUrl)
            return false
        }
        refresh()
        return true
    }

    fun removeServer(id: String) {
        sources.removeServer(id)
        refresh()
    }

    fun savePremiumize(key: String) {
        sources.setPremiumizeKey(key)
        refresh()
    }

    fun removePremiumize() {
        sources.clearPremiumize()
        refresh()
    }

    fun addFolder(folder: File) {
        sources.addFolder(folder)
        refresh()
    }

    fun removeFolder(path: String) {
        sources.removeFolder(path)
        refresh()
    }

    fun clearNotice() {
        notice = null
    }

    private fun withMagnets(
        links: Map<String, List<LinkedFile>>,
        magnets: Map<String, List<LinkedFile>>,
    ): Map<String, List<LinkedFile>> = (links.keys + magnets.keys).associateWith { links[it].orEmpty() + magnets[it].orEmpty() }

    private companion object {
        /** The prefix of an APK download's key (the game files' keys are the files' own). */
        const val APK_KEY = "apk|"
    }

    private fun say(n: Notice) {
        notice = n
        noticeSeq++
    }
}
