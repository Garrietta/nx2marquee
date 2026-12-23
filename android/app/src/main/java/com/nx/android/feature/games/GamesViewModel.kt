package com.nx.android.feature.games

import android.content.Context
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.nxnative.android.PeanutsEmbed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.nx.android.domain.discover.SwitchTitles
import com.nx.android.core.ui.components.loadCover
import androidx.lifecycle.ViewModel
import com.nx.android.appstate.LibraryState
import com.nx.android.data.PrefsStore
import com.nx.android.data.catalog.AndroidGames
import com.nx.android.data.catalog.ArtRequest
import com.nx.android.data.catalog.EmulatorLauncher
import com.nx.android.data.catalog.GameArt
import com.nx.android.data.catalog.LaunchResult
import com.nx.android.data.catalog.PosterSearch
import com.nx.android.data.catalog.RommLibrary
import com.nx.android.data.discover.GameDownloads
import com.nx.android.data.catalog.RomLibrary
import com.nx.android.data.ports.PortApps
import com.nx.android.domain.catalog.AndroidGame
import com.nx.android.domain.catalog.GameInfo
import com.nx.android.domain.catalog.GameSystems
import com.nx.android.domain.catalog.PosterHit
import com.nx.android.domain.catalog.RomFile
import com.nx.android.domain.ports.Port
import com.nx.android.domain.ports.PortGame
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import org.json.JSONObject

/**
 * One game of the Games tab: a Switch game nx2arm built ([Built]), a ROM on the phone ([Rom]), an
 * Android game the player added ([App]), or a native port whose app is installed ([Ported]).
 */
sealed interface GameItem {
    val key: String
    val title: String

    /** The chip it is under: a system id, or [GamesViewModel.NX2ARM], [GamesViewModel.ANDROID], [GamesViewModel.PORTS]. */
    val group: String
    val artKey: String

    /** The name the player gave the game (null: its own). */
    val rename: String?

    data class Built(val titleId: String, val name: String, override val rename: String? = null) : GameItem {
        override val key get() = "built:$titleId"
        override val title get() = rename ?: name
        override val group get() = GamesViewModel.NX2ARM
        override val artKey get() = "switch:${titleId.uppercase()}"
    }

    data class Rom(val rom: RomFile, override val rename: String? = null) : GameItem {
        override val key get() = "rom:${rom.path}"
        override val title get() = rename ?: rom.title
        override val group get() = rom.systemId
        override val artKey get() = rom.artKey
    }

    data class App(val game: AndroidGame, override val rename: String? = null) : GameItem {
        override val key get() = game.artKey
        override val title get() = rename ?: game.label
        override val group get() = GamesViewModel.ANDROID
        override val artKey get() = game.artKey
    }

    data class Ported(val game: PortGame, val port: Port, val packageName: String, override val rename: String? = null) : GameItem {
        override val key get() = "port:${game.key}"
        override val title get() = rename ?: game.title
        override val group get() = GamesViewModel.PORTS
        override val artKey get() = key
    }

    /** A Switch game on the Peanuts Native engine's list (peanuts/README.md); [ready]: built, so Play starts it. */
    data class Peanuts(val titleId: String, val name: String, val ready: Boolean, override val rename: String? = null) : GameItem {
        override val key get() = "peanuts:$titleId"
        override val title get() = rename ?: name
        override val group get() = GamesViewModel.PEANUTS
        override val artKey get() = "switch:${titleId.uppercase()}"
    }
}

/** The game under the name the player gave it ([to]; null: its own name). */
fun GameItem.renamed(to: String?): GameItem = when (this) {
    is GameItem.Built -> copy(rename = to)
    is GameItem.Rom -> copy(rename = to)
    is GameItem.App -> copy(rename = to)
    is GameItem.Ported -> copy(rename = to)
    is GameItem.Peanuts -> copy(rename = to)
}

/** A chip of the tab: what it shows and how many games it holds. */
data class GroupChip(val id: String, val name: String, val count: Int)

/**
 * The Games tab: every game on this phone in one list - nx2arm's builds, the ROMs a scan found, the
 * Android games the player added, the native ports installed - by system, with covers and info from
 * the art services, and Play.
 */
@HiltViewModel
class GamesViewModel @Inject constructor(
    private val library: LibraryState,
    val roms: RomLibrary,
    val apps: AndroidGames,
    val emulators: EmulatorLauncher,
    val art: GameArt,
    val romm: RommLibrary,
    val downloads: GameDownloads,
    private val portApps: PortApps,
    val recomp: com.nx.android.data.recomp.RecompBuilds,
    private val scans: com.nx.android.data.catalog.BoxScans,
    private val prefs: PrefsStore,
    @ApplicationContext private val ctx: Context,
) : ViewModel() {

    companion object {
        /** The names the player gave games (a JSON object: game key -> name). */
        private const val NAMES = "catalog.names"
        /** The long side a home cover is decoded at. */
        const val COVER_PX = 720
        const val ALL = "all"
        const val NX2ARM = "nx2arm"
        const val ANDROID = "android"
        const val PORTS = "ports"
        /** The Peanuts Native engine's games. */
        const val PEANUTS = "peanuts"
    }

    /** The chip that is on. */
    var group by mutableStateOf(ALL)
    var query by mutableStateOf("")
    var selectedKey by mutableStateOf<String?>(null)
    /** The game whose long-press options are open on the Switch home (null when none are). */
    var optionsKey by mutableStateOf<String?>(null)
    /** The game whose poster picker is open (null when none is). */
    var posterKey by mutableStateOf<String?>(null)
    /** The RomM library page is open. */
    var rommOpen by mutableStateOf(false)
    /** The game whose rename dialog is open (null when none is). */
    var renameKey by mutableStateOf<String?>(null)

    /** The names the player gave games, by the game's key. */
    var names by mutableStateOf(readNames())
        private set

    private fun readNames(): Map<String, String> {
        val o = prefs.json(NAMES)
        return o.keys().asSequence().mapNotNull { k -> o.optString(k).takeIf { it.isNotBlank() }?.let { k to it } }.toMap()
    }

    /**
     * Gives [item] the name [to] (blank, or its own name: back to its own). The name shows on the home, in
     * the library and on the launch, and the art services are asked by it; a game with no cover yet is
     * asked again under it.
     */
    /** The home shows its games as squircle icons rather than upright game boxes (Settings > About). */
    val iconTiles: Boolean get() = prefs.tileStyle == "icon"
    /** The focus ring: the Switch 2's colour sweep, unless the player chose the red halo. */
    val sweepFocus: Boolean get() = prefs.focusStyle != "red"

    fun rename(item: GameItem, to: String?) {
        val own = item.renamed(null).title
        val name = to?.trim()?.takeIf { it.isNotEmpty() && it != own }
        names = if (name == null) names - item.key else names + (item.key to name)
        prefs.putJson(NAMES, JSONObject(names))
        if (infoOf(item)?.art == null) art.fetchNow(artRequest(item.renamed(name)))
    }
    /** The game whose launch splash is up (null when none is). */
    var splash by mutableStateOf<GameItem?>(null)
    /** The Android-games picker is open (the home's empty state opens it). */
    var pickerOpen by mutableStateOf(false)

    /** A one-shot word for the screen (Play's outcome); [noticeSeq] counts them. */
    var notice by mutableStateOf<String?>(null)
        private set
    var noticeSeq by mutableIntStateOf(0)
        private set

    /** The names of the porter's games by title ID (the Discover catalog's), for the built games' tiles. */
    var switchNames by mutableStateOf<Map<String, String>>(emptyMap())

    /** The port games (Discover's catalog), for the installed ports. */
    var portGames by mutableStateOf<List<PortGame>>(emptyList())

    /** The Peanuts Native engine's games (its Home's list), read again whenever the tab comes back. */
    var peanutsGames by mutableStateOf<List<PeanutsEmbed.Title>>(emptyList())
        private set

    /** The files on this phone for the games of the recompiler apps (EnginePorts), by the game's key: a game with none is not the player's. */
    var engineFiles by mutableStateOf<Map<String, String>>(emptyMap())

    /** A Switch game that is not built yet was played: its page, where it is built, opens. */
    var toBuild by mutableStateOf<String?>(null)

    fun refreshPeanuts() {
        recomp.refreshBuilt()
        viewModelScope.launch {
            peanutsGames = withContext(Dispatchers.IO) { runCatching { PeanutsEmbed.games(ctx) }.getOrDefault(emptyList()) }
        }
    }

    val items: List<GameItem> by derivedStateOf {
        val built = library.games.filter { it.pack != null || it.isImported }.map {
            GameItem.Built(it.titleId, switchNames[it.titleId.uppercase()] ?: it.titleId)
        }
        val ported = portGames.mapNotNull { g ->
            // one app plays many games: only those the player has a file for are on the home
            if (g.ports.all { it.engine.isNotEmpty() } && g.key !in engineFiles) return@mapNotNull null
            g.ports.firstNotNullOfOrNull { p -> portApps.installed[p.id]?.let { GameItem.Ported(g, p, it) } }
        }
        val peanuts = peanutsGames.map { GameItem.Peanuts(it.titleId, switchNames[it.titleId.uppercase()] ?: it.name, it.ready) }
        (built + roms.roms.map { GameItem.Rom(it) } + apps.games.map { GameItem.App(it) } + ported + peanuts)
            .map { item -> names[item.key]?.let(item::renamed) ?: item }
            .sortedBy { it.title.lowercase() }
    }

    val chips: List<GroupChip> by derivedStateOf {
        val counts = items.groupingBy { it.group }.eachCount()
        val fixed = listOf(NX2ARM, ANDROID, PORTS, PEANUTS)
        listOf(GroupChip(ALL, "", items.size)) +
            listOfNotNull(GroupChip(NX2ARM, "nx2arm", counts[NX2ARM] ?: 0)) +
            listOfNotNull(counts[PEANUTS]?.let { GroupChip(PEANUTS, "Switch", it) }) +
            counts.filterKeys { it !in fixed }.map { (id, n) -> GroupChip(id, GameSystems.byId(id)?.name ?: id, n) }
                .sortedByDescending { it.count } +
            listOfNotNull(
                counts[ANDROID]?.let { GroupChip(ANDROID, "Android", it) },
                counts[PORTS]?.let { GroupChip(PORTS, "", it) },
            )
    }

    val shown: List<GameItem> by derivedStateOf {
        val q = query.trim()
        items.filter { (group == ALL || it.group == group) && (q.isEmpty() || SwitchTitles.found(it.title, q)) }
    }

    val selected: GameItem? get() = shown.firstOrNull { it.key == selectedKey }

    fun infoOf(item: GameItem): GameInfo? = art.info[item.artKey]

    /** The kept art has been read (until then a card without art shows nothing rather than its name). */
    val artReady: Boolean get() = art.ready

    /** What the art services are asked about a game. */
    fun artRequest(item: GameItem): ArtRequest = when (item) {
        is GameItem.Rom -> ArtRequest(item.artKey, item.rom.name, item.title, GameSystems.byId(item.rom.systemId), item.rom.size, rom = true)
        is GameItem.App -> ArtRequest(item.artKey, "${item.game.label}.apk", item.title, null, android = true)
        is GameItem.Ported -> ArtRequest(item.artKey, item.game.title, item.title, null)
        is GameItem.Peanuts -> ArtRequest(item.artKey, "${item.name}.nsp", item.title, GameSystems.byId("switch"))
        is GameItem.Built -> ArtRequest(item.artKey, "${item.name}.nsp", item.title, GameSystems.byId("switch"))
    }

    /** Covers for every game without one (the tab's "Fetch art"). */
    fun fetchMissingArt() = art.fetch(items.map(::artRequest))

    /**
     * The home's own fetch: posters for the games that have none, in the background, when the phone is
     * on Wi-Fi (or another unmetered network). A game every service missed is asked again after a week.
     */
    fun fetchMissingArtQuietly() {
        // the art still on the phone comes back on any network; the services are asked on Wi-Fi only
        if (art.metered()) art.restore(items.map(::artRequest)) else fetchMissingArt()
    }

    /** The poster picker's search: [term] is the name the player typed (the game's own at first). */
    suspend fun searchPosters(item: GameItem, term: String): PosterSearch = art.searchPosters(term, rom = item is GameItem.Rom)

    /** The player's poster for [item]; false when it could not be fetched. */
    /**
     * Where the scan of a game's real box is, for the Shelf look; null when there is none, or when the player picked a
     * cover of their own (that one is shown then).
     */
    fun boxScanUrl(item: GameItem): String? = when {
        infoOf(item)?.picked == true -> null
        item is GameItem.Rom -> scans.url(item.rom.systemId, java.io.File(item.rom.path).nameWithoutExtension, item.rom.title)
        item is GameItem.Ported -> scans.url(item.game.platformId, item.game.title)
        else -> null
    }

    fun boxScan(url: String): String? = scans.path(url)

    fun wantBoxScan(url: String) = scans.want(url)

    suspend fun usePoster(item: GameItem, hit: PosterHit, whole: Boolean = false): Boolean = art.usePoster(item.artKey, hit, whole)

    /** A picture from the phone's photos as [item]'s poster; false when it could not be read. */
    suspend fun usePosterFrom(item: GameItem, uri: android.net.Uri): Boolean = art.usePosterFrom(item.artKey, uri)

    /** No poster for [item]: its card shows the cover the app makes. */
    fun clearPoster(item: GameItem) = art.clearPoster(item.artKey)

    /** One game's cover and info, asked again. */
    fun fetchAgain(item: GameItem) = art.fetchNow(artRequest(item))

    /** Play: a ROM to its emulator, an app or a port opened. */
    fun play(item: GameItem, words: (LaunchResult) -> String?) {
        when (item) {
            is GameItem.Rom -> say(words(emulators.launch(item.rom, item.title)))
            is GameItem.App -> if (!apps.launch(item.game.packageName)) say(words(LaunchResult.Gone))
            is GameItem.Ported -> if (!portApps.open(item.port, item.packageName, engineFiles[item.game.key])) say(words(LaunchResult.Gone))
            is GameItem.Built -> Unit
            is GameItem.Peanuts -> if (!recomp.play(item.titleId)) say(words(LaunchResult.Gone))
        }
    }

    /** Looks again for the apps and emulators (the tab comes back to the front). */
    fun refreshApps() {
        apps.refresh()
        emulators.refresh()
        refreshPeanuts()
        // the ROM folders, read again quietly (at most every two minutes): new games join, deleted ones go
        roms.refresh()
    }

    private fun say(word: String?) {
        if (word == null) return
        notice = word
        noticeSeq++
    }

    // Last in the class on purpose: a coroutine started here runs at once, up to its first wait, before the
    // constructor goes on. Above [items] it read a property that was not there yet when the kept art was in first,
    // and the app closed as it opened.
    init {
        refreshPeanuts()
        // the first cards' covers decoded ahead, once the kept art and the games are in: the home draws them at once
        viewModelScope.launch {
            snapshotFlow { art.ready && items.isNotEmpty() }.first { it }
            for (item in items.take(16)) art.info[item.artKey]?.art?.let { loadCover(it, COVER_PX) }
        }
    }
}
