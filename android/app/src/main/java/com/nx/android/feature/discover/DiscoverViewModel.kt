package com.nx.android.feature.discover

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nx.android.appstate.LibraryState
import com.nx.android.data.PrefsStore
import com.nx.android.data.discover.DiscoverRepository
import com.nx.android.data.discover.DiscoverSnapshot
import com.nx.android.data.discover.DiscoverSources
import com.nx.android.data.discover.DownloadResult
import com.nx.android.data.discover.GameDownloads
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

    /** Every game: the porter's Switch games and the ports' games, by name. */
    val entries: List<DiscoverEntry> by derivedStateOf {
        (games.map { DiscoverEntry.Switch(it) } + portGames.map { DiscoverEntry.Ported(it) })
            .sortedWith(compareBy<DiscoverEntry> { it.name.lowercase() }.thenBy { it.platformId })
    }

    /** The platforms of the list, the Switch first (the porter's own), then by how many games each has. */
    val platforms: List<PlatformChip> by derivedStateOf {
        val names = HashMap<String, String>()
        for (g in portGames) names.putIfAbsent(g.platformId.ifEmpty { DiscoverEntry.OTHER }, g.platform)
        entries.groupingBy { it.platformId }.eachCount()
            .map { (id, count) -> PlatformChip(id, if (id == DiscoverEntry.SWITCH) "Switch" else names[id] ?: id, count) }
            .sortedWith(compareByDescending<PlatformChip> { it.id == DiscoverEntry.SWITCH }.thenByDescending { it.count })
    }

    /** The list as the page shows it: the platform, the filter and the search. */
    val shown: List<DiscoverEntry> by derivedStateOf {
        val q = query.trim()
        // "has files" counts a magnet link too (Marquee does); "ready" needs a file
        val switchLinks = if (filter == DiscoverFilter.HAS_FILES) withMagnets(snapshot.links, snapshot.magnets) else snapshot.links
        val switchShown = DiscoverMatcher.filter(games, switchLinks, q, filter).map { it.titleId }.toHashSet()
        entries.filter { entry ->
            (platform == null || entry.platformId == platform) && when (entry) {
                is DiscoverEntry.Switch -> entry.game.titleId in switchShown
                is DiscoverEntry.Ported -> {
                    val files = snapshot.portLinks[entry.game.key].orEmpty()
                    val passes = when (filter) {
                        // a port's game is ported by definition; "ready" is having its file somewhere
                        DiscoverFilter.ALL, DiscoverFilter.PORTED -> true
                        DiscoverFilter.HAS_FILES -> files.isNotEmpty() || snapshot.portMagnets[entry.game.key].orEmpty().isNotEmpty()
                        DiscoverFilter.READY -> files.isNotEmpty()
                    }
                    passes && (q.isEmpty() || entry.game.title.contains(q, ignoreCase = true) ||
                        entry.game.platform.contains(q, ignoreCase = true) ||
                        entry.game.ports.any { it.title.contains(q, ignoreCase = true) })
                }
            }
        }
    }

    /** The games with at least one file, and the ported ones (the header's counts). */
    val withFiles: Int by derivedStateOf {
        (snapshot.links.keys + snapshot.magnets.keys).size + (snapshot.portLinks.keys + snapshot.portMagnets.keys).size
    }
    val ported: Int by derivedStateOf { games.count { it.ported } + portGames.size }

    /** The game on the detail side. */
    val selected: DiscoverEntry?
        get() = shown.firstOrNull { it.key == selectedId } ?: shown.firstOrNull()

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
        portGames.filter { snapshot.portLinks[it.key].orEmpty().isNotEmpty() }.sortedWith(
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
        games.filter { game ->
            game.ported && game.titleId !in inLibrary && DiscoverMatcher.hasBase(snapshot.links[game.titleId].orEmpty())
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
    }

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
        platform = null
        this.filter = filter
        selectedId = key
        detailOpen = true
    }

    /** Opens the list itself with a filter, on one platform or all (the shelf's "see all", the builds page's list). */
    fun openList(filter: DiscoverFilter, platform: String? = null) {
        query = ""
        this.platform = platform
        this.filter = filter
        detailOpen = false
    }

    /** The gamepad's up and down: the next or the previous game of the list. */
    fun move(delta: Int) {
        val list = shown
        if (list.isEmpty()) return
        val at = list.indexOfFirst { it.key == selected?.key }.coerceAtLeast(0)
        selectedId = list[(at + delta).coerceIn(0, list.lastIndex)].key
    }

    /**
     * A file row's action. A dump on this phone is handed to the builds page ([onPort]); a zip on
     * this phone is unpacked first; a file elsewhere is downloaded.
     */
    fun act(game: CatalogGame, link: LinkedFile, onPort: (File) -> Unit) {
        when {
            link.file.kind == SourceKind.LOCAL && !link.archive -> {
                // an update or a DLC is not ported on its own: the porter finds it beside the base game
                if (link.content != ContentKind.BASE) return
                val file = File(link.file.location)
                if (file.isFile) onPort(file) else {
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
            else -> installedPort(game)?.let { (p, pkg) -> openApp(p, pkg) }
        }
    }

    fun cancelPort(link: PortFileLink) = downloads.cancel(link.file.key)

    /** Opens a port's app; a word when it is gone. */
    fun openApp(port: Port, pkg: String) {
        if (!apps.launch(pkg)) {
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
