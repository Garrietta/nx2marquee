package com.nx.android.appstate

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.nx.android.data.PrefsStore
import com.nx.android.data.catalog.AndroidGames
import com.nx.android.data.catalog.RomLibrary
import com.nx.android.data.discover.DiscoverSnapshot
import com.nx.android.data.ports.PortApps
import com.nx.android.data.recomp.RecompBuilds
import com.nx.android.domain.GameEntry
import com.nx.android.domain.catalog.AndroidGame
import com.nx.android.domain.catalog.GameItem
import com.nx.android.domain.catalog.RomFile
import com.nx.android.domain.catalog.byTitle
import com.nx.android.domain.catalog.renamed
import com.nx.android.domain.discover.CatalogGame
import com.nx.android.domain.discover.SourceKind
import com.nx.android.domain.ports.EnginePorts
import com.nx.android.domain.ports.PortGame
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.nxnative.android.PeanutsEmbed
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Every game on this phone as one list, by title: nx2arm's builds, the ROMs, the Android games the player added, the native
 * ports installed and the Switch engine's games, each under the name the player gave it.
 *
 * It is made of nine lists that change at their own times. Each change makes the list again away from the main thread and puts it
 * in place whole, so no page sorts a library while it draws.
 */
@Singleton
class PlayerGames @Inject constructor(
    private val library: LibraryState,
    private val roms: RomLibrary,
    private val apps: AndroidGames,
    private val portApps: PortApps,
    private val catalog: CatalogState,
    private val recomp: RecompBuilds,
    private val prefs: PrefsStore,
    @ApplicationContext private val ctx: Context,
) {
    private companion object {
        /** The names the player gave games (a JSON object: game key -> name). */
        const val NAMES = "catalog.names"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var items by mutableStateOf<List<GameItem>>(emptyList())
        private set

    /** The kept lists are in [items]: until then an empty list may only be unknown yet. */
    var ready by mutableStateOf(false)
        private set

    /** The files on this phone for the games recompilers build (EnginePorts), by the game's key: a game with none is not the player's. */
    var engineFiles by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    /** The names the player gave games, by the game's key. */
    var names by mutableStateOf(readNames())
        private set

    /** The Peanuts Native engine's games (its own list), read again whenever the app comes back or a build ends. */
    private var engineGames by mutableStateOf<List<PeanutsEmbed.Title>>(emptyList())

    /** What the list is made of, as it is at one moment. */
    private data class Parts(
        val built: List<GameEntry>,
        val roms: List<RomFile>,
        val apps: List<AndroidGame>,
        val ports: List<PortGame>,
        val installed: Map<String, String>,
        val files: DiscoverSnapshot,
        val switchGames: List<CatalogGame>,
        val engine: List<PeanutsEmbed.Title>,
        val names: Map<String, String>,
        val ready: Boolean,
    )

    /** What they make. */
    private class Made(val items: List<GameItem>, val files: Map<String, String>, val ready: Boolean)

    private var started = false

    /** Follows the lists from now on; the first call only. */
    fun start() {
        if (started) return
        started = true
        scope.launch {
            snapshotFlow {
                Parts(library.games, roms.roms, apps.games, catalog.portGames, portApps.installed, catalog.snapshot, catalog.games, engineGames, names, roms.ready)
            }.conflate().map(::made).flowOn(Dispatchers.Default).collect { made ->
                engineFiles = made.files
                items = made.items
                ready = made.ready
            }
        }
        refreshEngine()
        // a build that ended is on the home at once
        scope.launch {
            snapshotFlow { recomp.builds.map { it.titleId to it.state } }.collect { refreshEngine() }
        }
    }

    private fun made(p: Parts): Made {
        val titles = p.switchGames.associate { it.titleId.uppercase() to it.name }
        val library = p.roms.mapTo(HashSet()) { it.path }
        val files = p.ports.filter { g -> g.ports.any { it.engine.isNotEmpty() } }.mapNotNull { g ->
            p.files.portLinks[g.key].orEmpty().firstOrNull { it.file.kind == SourceKind.LOCAL && !it.archive }?.let { g.key to it.file.location }
        }.toMap()
        val list = ArrayList<GameItem>(p.roms.size + p.apps.size + p.built.size + 16)
        p.built.filter { it.pack != null || it.isImported }.mapTo(list) { GameItem.Built(it.titleId, titles[it.titleId.uppercase()] ?: it.titleId) }
        p.roms.mapTo(list) { GameItem.Rom(it) }
        p.apps.mapTo(list) { GameItem.App(it) }
        for (g in p.ports) {
            // one recompiler plays many games: only those the player has a file for are the player's, and a file the library has
            // is there already, as the game it is
            if (g.ports.all { it.engine.isNotEmpty() } && files[g.key].let { it == null || it in library }) continue
            g.ports.firstNotNullOfOrNull { port -> if (EnginePorts.inApp(port)) null else p.installed[port.id]?.let { GameItem.Ported(g, port, it) } }?.let(list::add)
        }
        p.engine.mapTo(list) { GameItem.Peanuts(it.titleId, titles[it.titleId.uppercase()] ?: it.name, it.ready) }
        val named = if (p.names.isEmpty()) list else list.map { item -> p.names[item.key]?.let(item::renamed) ?: item }
        // one game twice would be one key twice, and a list on screen may hold a key once
        return Made(named.distinctBy { it.key }.byTitle { it.title }, files, p.ready)
    }

    /** The Switch engine's own list again. */
    fun refreshEngine() {
        recomp.refreshBuilt()
        scope.launch {
            engineGames = withContext(Dispatchers.IO) { runCatching { PeanutsEmbed.games(ctx) }.getOrDefault(emptyList()) }
        }
    }

    /** The name [key]'s game goes by from now on (null: its own). */
    fun rename(key: String, to: String?) {
        names = if (to == null) names - key else names + (key to to)
        prefs.putJson(NAMES, JSONObject(names))
    }

    private fun readNames(): Map<String, String> {
        val o = prefs.json(NAMES)
        return o.keys().asSequence().mapNotNull { k -> o.optString(k).takeIf { it.isNotBlank() }?.let { k to it } }.toMap()
    }
}
