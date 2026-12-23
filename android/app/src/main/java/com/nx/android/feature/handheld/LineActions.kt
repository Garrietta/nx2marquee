package com.nx.android.feature.handheld

import com.nx.android.appstate.GameLine
import com.nx.android.data.recomp.RecompBuilds
import com.nx.android.domain.catalog.GameItem
import com.nx.android.domain.line.Busy
import com.nx.android.domain.line.Hold
import com.nx.android.domain.line.LineGame
import com.nx.android.domain.line.LineItem
import com.nx.android.domain.line.Spot
import com.nx.android.domain.line.Verb
import com.nx.android.domain.ports.PortGames
import com.nx.android.feature.discover.DiscoverViewModel
import com.nx.android.feature.games.GamesViewModel
import java.io.File

/**
 * What a push does to a game, for each kind of game: it goes to whoever does that part of the work already (the shop's downloads
 * and installs, the server's, the Switch engine's queue, nx2arm's porter).
 *
 * @param onPlay starts a game of the player's
 * @param onPort hands a dump to nx2arm's porter, on the builds page
 * @param onBuilds opens the builds page
 * @param onTurn turns the box over: its back says what the game needs
 * @param onAway says that the player's server is out of reach (it is looked for again at once)
 */
internal class LineActions(
    private val line: GameLine,
    private val shop: DiscoverViewModel,
    private val games: GamesViewModel,
    private val recomp: RecompBuilds,
    private val onPlay: (GameItem) -> Unit,
    private val onPort: (File) -> Unit,
    private val onBuilds: () -> Unit,
    private val onTurn: () -> Unit,
    private val onAway: () -> Unit,
) {
    /** The next thing for [game], picked at [spot] (null: from the finder). */
    fun push(game: LineGame, spot: Spot?) {
        when (game.verb) {
            Verb.PLAY -> (game.item as? LineItem.Mine)?.let { onPlay(it.game) }
            Verb.OPEN -> onBuilds()
            Verb.LOOK -> onTurn()
            Verb.STOP -> stop(game)
            Verb.AGAIN -> buildOf(game)?.let(recomp::again)
            Verb.GET, Verb.BUILD, Verb.INSTALL -> {
                if (game.item is LineItem.Server && games.romm.reachable == false) {
                    games.romm.check()
                    onAway()
                    return
                }
                // it fills where it stands, and moves on when the stick leaves it
                if (spot != null) line.hold = Hold(game.key, spot.stop, spot.shelf)
                start(game)
            }
        }
    }

    private fun start(game: LineGame) {
        when (val item = game.item) {
            is LineItem.Server -> games.romm.download(item.game)
            is LineItem.Switch -> item.link?.let { shop.act(item.game, it, onPort) }
            is LineItem.Ported -> {
                val port = item.port
                val fork = item.fork
                if (game.verb == Verb.INSTALL && port != null && fork != null) shop.getApp(port, fork) else item.link?.let { shop.actPort(item.game, it) }
            }
            is LineItem.Mine -> Unit
        }
    }

    private fun stop(game: LineGame) {
        when {
            game.busy.startsWith(Busy.DOWNLOAD) -> shop.downloads.cancel(game.busy.removePrefix(Busy.DOWNLOAD))
            game.busy.startsWith(Busy.BUILD) -> buildOf(game)?.let(recomp::cancel)
            game.busy == Busy.PORTER -> onBuilds()
        }
    }

    private fun buildOf(game: LineGame) = recomp.of(game.busy.removePrefix(Busy.BUILD))

    companion object {
        /** The key the shop's own page of a game goes by; null for a game the shop does not have. */
        fun shopKey(game: LineGame): String? = when (val item = game.item) {
            is LineItem.Switch -> item.game.titleId
            is LineItem.Ported -> PortGames.ENTRY_PREFIX + item.game.key
            is LineItem.Mine -> when (val g = item.game) {
                is GameItem.Ported -> PortGames.ENTRY_PREFIX + g.game.key
                is GameItem.Peanuts -> g.titleId
                is GameItem.Built -> g.titleId
                else -> null
            }
            is LineItem.Server -> null
        }
    }
}
