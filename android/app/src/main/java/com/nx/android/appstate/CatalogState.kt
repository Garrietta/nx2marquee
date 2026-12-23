package com.nx.android.appstate

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nx.android.data.discover.DiscoverRepository
import com.nx.android.data.discover.DiscoverSnapshot
import com.nx.android.data.ports.EshopCatalog
import com.nx.android.data.ports.PortApps
import com.nx.android.data.ports.PortCatalog
import com.nx.android.domain.discover.CatalogGame
import com.nx.android.domain.ports.PortGame
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The games there are to get, and the player's own files for them: the porter's and the Switch engine's games, the games other
 * Android ports play, and what the player's folders and servers hold. One copy for the whole app - the shop, the home, the build
 * pages - read from the phone when it is first asked for ([open]) and then from the sources behind it.
 *
 * Main thread, like the rest of the app's state; the reading is done elsewhere.
 */
@Singleton
class CatalogState @Inject constructor(
    private val repo: DiscoverRepository,
    private val portCatalog: PortCatalog,
    private val eshop: EshopCatalog,
    private val apps: PortApps,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** The Switch games the app can build. */
    var games by mutableStateOf<List<CatalogGame>>(emptyList())
        private set

    /** The games other Android ports play (Marquee's catalog: Recompa merged with its curated ports). */
    var portGames by mutableStateOf<List<PortGame>>(emptyList())
        private set

    var snapshot by mutableStateOf(DiscoverSnapshot())
        private set

    /** The catalog and the last answer are not read yet (nothing to show). */
    var loading by mutableStateOf(true)
        private set

    /** The sources are being read. */
    var refreshing by mutableStateOf(false)
        private set

    private var opened = false

    /** A source changed while a refresh was on: one more runs when it ends (the new source is read too). */
    private var again = false

    /** The first refresh may wait for the port index's age; the player's own refresh does not. */
    private var forceIndex = false

    /** Reads what is kept on the phone, then the sources behind it; the first call only. */
    fun open() {
        if (opened) return
        opened = true
        scope.launch {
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
    }

    /** Reads every source again; [index]: the port catalog's site is asked now, whatever the kept index's age. */
    fun refresh(index: Boolean = false) {
        if (index) forceIndex = true
        if (refreshing) {
            again = true
            return
        }
        refreshing = true
        scope.launch {
            val force = forceIndex
            forceIndex = false
            val catalog = launch { refreshPorts(force) }
            do {
                again = false
                snapshot = runCatching { repo.refresh() }.getOrDefault(snapshot)
            } while (again)
            catalog.join()
            refreshing = false
        }
    }

    /** A download landed: this phone's folders are read again (the file is a local one now). */
    suspend fun refreshPhone() {
        snapshot = repo.refreshLocal()
    }

    private suspend fun refreshPorts(force: Boolean) {
        val state = runCatching { portCatalog.refresh(force) }.getOrNull() ?: return
        repo.portGames = state.games
        portGames = state.games
        snapshot = repo.relinkPorts()
        refreshInstalled()
    }

    /** Looks again for the port apps on this phone (the app comes back to the front, an install ended). */
    fun refreshInstalled() {
        scope.launch { apps.refresh(portGames.flatMap { it.ports }) }
    }
}
