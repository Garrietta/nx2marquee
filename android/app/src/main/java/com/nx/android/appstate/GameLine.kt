package com.nx.android.appstate

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.nx.android.data.PrefsStore
import com.nx.android.data.catalog.PlayHistory
import com.nx.android.data.catalog.RommLibrary
import com.nx.android.data.discover.GameDownloads
import com.nx.android.data.ports.PortApps
import com.nx.android.data.recomp.RecompBuilds
import com.nx.android.domain.GameIdentity
import com.nx.android.domain.catalog.GameItem
import com.nx.android.domain.line.Busy
import com.nx.android.domain.line.Hold
import com.nx.android.domain.line.Line
import com.nx.android.domain.line.LineGame
import com.nx.android.domain.line.LineMaker
import com.nx.android.domain.line.LineParts
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The home's one line ([Line]): every game the app knows, by how far it is from being played.
 *
 * It follows the player's games, the shop, the player's sources, the server, the downloads and the builds, and is made again away
 * from the main thread when one of them changes. How far a download has come is not one of those changes: [progress] says it, and
 * only the box that is filling reads it.
 */
@Singleton
class GameLine @Inject constructor(
    private val games: PlayerGames,
    private val history: PlayHistory,
    private val catalog: CatalogState,
    private val romm: RommLibrary,
    private val downloads: GameDownloads,
    private val recomp: RecompBuilds,
    private val port: PortState,
    private val portApps: PortApps,
    private val prefs: PrefsStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var line by mutableStateOf(Line.EMPTY)
        private set

    /** The first line is made: until then an empty one only means not yet. */
    var ready by mutableStateOf(false)
        private set

    /** The game that stays where it stands for now (a push was just given for it). */
    var hold by mutableStateOf<Hold?>(null)

    private var started = false

    /** Reads the shop's shelves (what is kept of them, then the sources behind them): once the home is on screen. */
    fun openShop() = catalog.open()

    /** Follows everything from now on; the first call only. */
    fun start() {
        if (started) return
        started = true
        games.start()
        scope.launch {
            snapshotFlow { parts() to games.ready }
                .conflate()
                .map { (parts, known) -> LineMaker.make(parts, PortApps::preferredApk, { p, f -> APK_KEY + PortApps.apkKey(p, f) }) to known }
                .flowOn(Dispatchers.Default)
                .collect { (made, known) ->
                    line = made
                    // the player's own games are enough to open on: the shop's shelves join them when they are read
                    if (known) ready = true
                }
        }
    }

    private fun parts() = LineParts(
        mine = games.items,
        lately = history.recent.take(LATELY),
        hidden = history.hidden,
        switchGames = catalog.games,
        portGames = catalog.portGames,
        links = catalog.snapshot.links,
        portLinks = catalog.snapshot.portLinks,
        installed = portApps.installed.keys,
        server = if (romm.ready) romm.games else emptyList(),
        fromServer = romm.downloaded,
        moving = downloads.keys.toSet(),
        builds = recomp.builds.map { it.titleId to it.state },
        built = recomp.built + games.items.mapNotNull { (it as? GameItem.Built)?.titleId?.uppercase() },
        porting = if (port.running) GameIdentity.titleIdIn(File(port.gameFile).name).orEmpty() else null,
        systems = prefs.portSystems,
        hold = hold,
    )

    /** How much of a game that is coming is here (0 to 1), as state; null when nobody knows yet. */
    fun progress(game: LineGame): Float? = when {
        game.busy.startsWith(Busy.DOWNLOAD) -> downloads.progressOf(game.busy.removePrefix(Busy.DOWNLOAD))?.fraction
        game.busy.startsWith(Busy.BUILD) -> recomp.of(game.busy.removePrefix(Busy.BUILD))?.let { it.percent / 100f }
        game.busy == Busy.PORTER -> port.progress
        else -> null
    }

    /** The keys [game] may go by once it can be played. */
    fun readyKeys(game: LineGame): List<String> = LineMaker.readyKeys(game, romm.downloaded)

    companion object {
        /** The games on the first shelf. */
        private const val LATELY = 12

        /** What the shop puts before a port app's own key when it downloads it. */
        const val APK_KEY = "apk|"
    }
}
