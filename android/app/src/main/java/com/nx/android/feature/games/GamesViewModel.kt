package com.nx.android.feature.games

import android.content.Context
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.qualifiers.ApplicationContext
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
import com.nx.android.appstate.PlayerGames
import com.nx.android.data.PrefsStore
import com.nx.android.data.catalog.AndroidGames
import com.nx.android.data.catalog.ArtRequest
import com.nx.android.data.catalog.EmulatorLauncher
import com.nx.android.data.catalog.GameArt
import com.nx.android.data.catalog.LaunchResult
import com.nx.android.data.catalog.PlayHistory
import com.nx.android.data.catalog.PosterSearch
import com.nx.android.data.catalog.RommLibrary
import com.nx.android.data.discover.GameDownloads
import com.nx.android.data.catalog.RomLibrary
import com.nx.android.data.ports.PortApps
import com.nx.android.domain.catalog.GameGroups
import com.nx.android.domain.catalog.GameInfo
import com.nx.android.domain.catalog.GameItem
import com.nx.android.domain.catalog.GameSystems
import com.nx.android.domain.catalog.PosterHit
import com.nx.android.domain.catalog.renamed
import com.nx.android.domain.look.AppLook
import com.nx.android.domain.look.IconFrame
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** A game's two pictures: the one on its icon (Spotlight, Switch 2), and the one on its box (the Shelf). */
enum class ArtKind { ICON, BOX }

/** A chip of the tab: what it shows and how many games it holds. */
data class GroupChip(val id: String, val name: String, val count: Int)

/**
 * The Games tab: every game on this phone in one list - nx2arm's builds, the ROMs a scan found, the
 * Android games the player added, the native ports installed - by system, with covers and info from
 * the art services, and Play.
 */
@HiltViewModel
class GamesViewModel @Inject constructor(
    private val games: PlayerGames,
    val history: PlayHistory,
    val roms: RomLibrary,
    val apps: AndroidGames,
    val emulators: EmulatorLauncher,
    val art: GameArt,
    val romm: RommLibrary,
    val downloads: GameDownloads,
    private val portApps: PortApps,
    val recomp: com.nx.android.data.recomp.RecompBuilds,
    /** The 3DS games built in the app. */
    val pocket: com.nx.android.data.recomp.PocketBuilds,
    /** The Switch 2 games built in the app. */
    val swap2: com.nx.android.data.recomp.Swap2Builds,
    /** The DS and GBA games Fulldex plays. */
    val fulldex: com.nx.android.data.recomp.FulldexPlayer,
    private val scans: com.nx.android.data.catalog.BoxScans,
    val looks: com.nx.android.data.look.BoxLooks,
    /** How each picture goes on its game's icon. */
    val icons: com.nx.android.data.look.IconLooks,
    private val prefs: PrefsStore,
    @ApplicationContext private val ctx: Context,
) : ViewModel() {

    companion object {
        /** The long side a home cover is decoded at. */
        const val COVER_PX = 720
        const val ALL = GameGroups.ALL
        const val NX2ARM = GameGroups.BUILT
        const val ANDROID = GameGroups.ANDROID
        const val PORTS = GameGroups.PORTS
        const val PEANUTS = GameGroups.PEANUTS
    }

    /** The chip that is on. */
    var group by mutableStateOf(ALL)
    var query by mutableStateOf("")
    var selectedKey by mutableStateOf<String?>(null)
    /** The game whose long-press options are open on the Switch home (null when none are). */
    var optionsKey by mutableStateOf<String?>(null)
    /** The game whose art picker is open (null when none is), and which of its two pictures it is for. */
    var posterKey by mutableStateOf<String?>(null)
        private set
    var artKind by mutableStateOf(ArtKind.ICON)

    /** Opens the picker for the picture the look that is on shows: a game's icon, or its box art on the Shelf. */
    fun pickArt(item: GameItem) {
        artKind = if (showsIcons) ArtKind.ICON else ArtKind.BOX
        posterKey = item.key
    }

    fun closeArtPicker() {
        posterKey = null
    }
    /** The RomM library page is open. */
    var rommOpen by mutableStateOf(false)
    /** The game whose rename dialog is open (null when none is). */
    var renameKey by mutableStateOf<String?>(null)

    /** The Switch 2 home's icons are square rather than upright (Settings > Look). */
    val iconTiles: Boolean get() = prefs.tileStyle == "icon"
    /** The focus ring: the Switch 2's colour sweep, unless the player chose the red halo. */
    val sweepFocus: Boolean get() = prefs.focusStyle != "red"

    /**
     * Gives [item] the name [to] (blank, or its own name: back to its own). The name shows on the home, in
     * the library and on the launch, and the art services are asked by it; a game with no cover yet is
     * asked again under it.
     */
    fun rename(item: GameItem, to: String?) {
        val own = item.renamed(null).title
        val name = to?.trim()?.takeIf { it.isNotEmpty() && it != own }
        games.rename(item.key, name)
        if (infoOf(item)?.art == null) art.fetchNow(artRequest(item.renamed(name)))
    }
    /** The game whose launch splash is up (null when none is). */
    var splash by mutableStateOf<GameItem?>(null)
    /** The Android-games picker is open (the home's empty state opens it). */
    var pickerOpen by mutableStateOf(false)

    /** One of the home's overlays is up (feature/games/GamesScreen.kt, GamesOverlays): the gamepad is its, not the home's. */
    val overlayUp: Boolean get() = selectedKey != null || optionsKey != null || posterKey != null || renameKey != null || rommOpen || splash != null || pickerOpen

    /** A one-shot word for the screen (Play's outcome); [noticeSeq] counts them. */
    var notice by mutableStateOf<String?>(null)
        private set
    var noticeSeq by mutableIntStateOf(0)
        private set

    /** A Switch game that is not built yet was played: its page, where it is built, opens. */
    var toBuild by mutableStateOf<String?>(null)

    /** Every game on this phone, by title ([PlayerGames]: made away from the main thread). */
    val items: List<GameItem> get() = games.items

    /** The kept lists have been read: until then no games may only mean not yet. */
    val ready: Boolean get() = games.ready

    /** The names the player gave games, by the game's key. */
    val names: Map<String, String> get() = games.names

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

    fun infoOf(item: GameItem): GameInfo? = art.infoOf(item.artKey)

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
        val games = items.map(::artRequest)
        if (art.metered()) art.restore(games) else {
            art.fetch(games)
            fetchIcons()
        }
    }

    /** The look that is on shows games as icons, not as boxes. */
    val showsIcons: Boolean get() = prefs.look != AppLook.SHELF

    /** Square art for the icons, in the looks that show them. */
    private fun fetchIcons() {
        if (showsIcons) art.fetchIcons(items.map(::artRequest))
    }

    /** The box art there is by the name the player typed ([term]; the game's own at first). */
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

    /** The same for a game on the player's server. */
    fun boxScanUrl(game: com.nx.android.domain.catalog.RommGame): String? =
        game.systemId?.let { scans.url(it, java.io.File(game.fileName).nameWithoutExtension, game.name) }

    fun boxScan(url: String): String? = scans.path(url)

    fun wantBoxScan(url: String) = scans.want(url)

    suspend fun usePoster(item: GameItem, hit: PosterHit): Boolean = art.usePoster(item.artKey, hit)

    /** A picture from the phone's photos as [item]'s poster; false when it could not be read. */
    suspend fun usePosterFrom(item: GameItem, uri: android.net.Uri): Boolean = art.usePosterFrom(item.artKey, uri)

    /** No poster for [item]: its card shows the cover the app makes. */
    fun clearPoster(item: GameItem) = art.clearPoster(item.artKey)

    /**
     * The pictures there are for [item]'s icon, by the name the player typed (the game's own at first). What is clear in one gets a ground
     * that goes with [low], the colour of its system.
     */
    suspend fun searchIcons(item: GameItem, term: String, low: Int): PosterSearch =
        art.searchIcons(term, rom = item is GameItem.Rom, titleId = artRequest(item).titleId, low = low)

    /** A picture on the phone, to be framed as an icon; null when it cannot be had. */
    suspend fun pull(hit: PosterHit, low: Int, small: Boolean = false): java.io.File? = art.pull(hit, small, low)

    suspend fun pullFrom(uri: android.net.Uri, low: Int): java.io.File? = art.pullFrom(uri, low)

    /** The player's icon for [item]: [frame] of the [picture]. */
    suspend fun useIcon(item: GameItem, picture: java.io.File, frame: IconFrame, source: String?): Boolean = art.useIcon(item.artKey, picture, frame, source)

    /** Back to the icon [item] has by itself; asked for again where a service may have one. */
    fun clearIcon(item: GameItem) {
        art.clearIcon(item.artKey)
        if (!art.metered()) fetchIcons()
    }

    /** One game's cover and info, asked again, and its icon's picture where the look shows icons. */
    fun fetchAgain(item: GameItem) {
        art.fetchNow(artRequest(item))
        if (showsIcons) {
            art.askIconAgain(item.artKey)
            fetchIcons()
        }
    }

    /** The page of the library's game that a build in the queue is of. */
    fun showBuild(build: com.nx.android.domain.recomp.RecompBuild) {
        // a game built again is built from the engine's own link to the player's file
        val path = build.file.takeIf { f -> items.any { it is GameItem.Rom && it.rom.path == f } } ?: pocket.built[build.titleId]?.from ?: return
        group = ALL
        query = ""
        selectedKey = "rom:$path"
    }

    /**
     * Play: a ROM as the native build there is of it or in Fulldex, else in its emulator; an app or a port opened. A Switch 2 game
     * has no emulator: one that is not built yet opens where it is. Finding the way to an emulator reads files: it is done off the
     * main thread.
     */
    fun play(item: GameItem, words: (LaunchResult) -> String?) {
        when (item) {
            is GameItem.Rom -> viewModelScope.launch {
                if (pocket.play(item.rom.path) || swap2.play(item.rom.path) || fulldex.play(item.rom.path, item.rom.systemId)) return@launch
                val result = withContext(Dispatchers.IO) { emulators.launch(item.rom, item.title) }
                say(words(result))
            }
            is GameItem.App -> if (!apps.launch(item.game.packageName)) say(words(LaunchResult.Gone))
            is GameItem.Ported -> if (!portApps.open(item.port, item.packageName, games.engineFiles[item.game.key])) say(words(LaunchResult.Gone))
            is GameItem.Built -> Unit
            is GameItem.Peanuts -> if (!recomp.play(item.titleId)) say(words(LaunchResult.Gone))
        }
    }

    /** Looks again for the apps and emulators (the tab comes back to the front). */
    fun refreshApps() {
        apps.refresh()
        emulators.refresh()
        games.refreshEngine()
        pocket.refresh()
        swap2.refresh()
        fulldex.refresh()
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
        games.start()
        pocket.start()
        swap2.start()
        // the first cards' covers decoded ahead, once the kept art and the games are in: the home draws them at once
        viewModelScope.launch {
            snapshotFlow { art.ready && items.isNotEmpty() }.first { it }
            if (!showsIcons) for (item in history.arrange(items).take(8)) art.infoOf(item.artKey)?.art?.let { loadCover(it, COVER_PX) }
        }
    }
}
