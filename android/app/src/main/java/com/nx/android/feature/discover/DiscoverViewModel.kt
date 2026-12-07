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
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Discover page: every game the porter knows, which of them are ported to Android, and which of
 * them the player has the files for - on this phone, in the Premiumize cloud, on the player's own
 * server - with the way from a file to a port: download it, then hand it to the builds page.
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
) : ViewModel() {

    /** A one-shot word for the screen (a toast), with the counter that lets the same word come twice. */
    sealed interface Notice {
        data class Downloaded(val name: String) : Notice
        data class Failed(val name: String, val reason: String) : Notice
        data object BadServerUrl : Notice
        data object FileGone : Notice
    }

    var games by mutableStateOf<List<CatalogGame>>(emptyList())
        private set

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

    /** The list as the page shows it: the filter and the search over the catalog. */
    val shown: List<CatalogGame> by derivedStateOf {
        DiscoverMatcher.filter(games, snapshot.links, query, filter)
    }

    /** The games with at least one file, and the ported ones among them (the header's counts). */
    val withFiles: Int by derivedStateOf { games.count { snapshot.links[it.titleId].orEmpty().isNotEmpty() } }
    val ported: Int by derivedStateOf { games.count { it.ported } }

    /** The game on the detail side. */
    val selected: CatalogGame?
        get() = shown.firstOrNull { it.titleId == selectedId } ?: shown.firstOrNull()

    /** A game's files, in the order the page shows them. */
    fun filesOf(titleId: String): List<LinkedFile> = snapshot.links[titleId].orEmpty()

    /**
     * The games the player can port now: a base game's file is in one of their sources and the game is
     * not in the library yet. The ones whose file is on this phone first (Port is one tap), then the
     * ones with an Android profile, then by name - the library's shelf and the builds page show these.
     */
    val readyToPort: List<CatalogGame> by derivedStateOf {
        val inLibrary = library.games.filter { it.pack != null }.map { it.titleId.uppercase() }.toSet()
        games.filter { game ->
            game.titleId !in inLibrary && DiscoverMatcher.hasBase(snapshot.links[game.titleId].orEmpty())
        }.sortedWith(
            compareByDescending<CatalogGame> { localBase(it.titleId) != null }
                .thenByDescending { it.ported }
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
            repo.cached()?.let { snapshot = it }
            loading = false
            refresh()
        }
        // a download that ended: this phone's folders are read again (the file is a local one now)
        viewModelScope.launch {
            var seen = downloads.resultSeq
            snapshotFlow { downloads.resultSeq }.collect { seq ->
                if (seq == seen) return@collect
                seen = seq
                val ended = downloads.lastResult ?: return@collect
                when (val result = ended.result) {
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
            do {
                again = false
                snapshot = runCatching { repo.refresh() }.getOrDefault(snapshot)
            } while (again)
            refreshing = false
        }
    }

    fun select(titleId: String) {
        selectedId = titleId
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
    fun openGame(titleId: String, filter: DiscoverFilter = DiscoverFilter.ALL) {
        query = ""
        this.filter = filter
        selectedId = titleId
        detailOpen = true
    }

    /** Opens the list itself with a filter (the shelf's "see all"). */
    fun openList(filter: DiscoverFilter) {
        query = ""
        this.filter = filter
        detailOpen = false
    }

    /** The gamepad's up and down: the next or the previous game of the list. */
    fun move(delta: Int) {
        val list = shown
        if (list.isEmpty()) return
        val at = list.indexOfFirst { it.titleId == selected?.titleId }.coerceAtLeast(0)
        selectedId = list[(at + delta).coerceIn(0, list.lastIndex)].titleId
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

    private fun say(n: Notice) {
        notice = n
        noticeSeq++
    }
}
