package com.nx.android.feature.handheld

import android.view.View
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nx.android.appstate.GameLine
import com.nx.android.core.design.detentTick
import com.nx.android.core.design.endStop
import com.nx.android.core.design.pushThud
import com.nx.android.core.design.shelfTick
import com.nx.android.core.ui.nav.NavKey
import com.nx.android.data.recomp.RecompBuilds
import com.nx.android.domain.line.Click
import com.nx.android.domain.line.Line
import com.nx.android.domain.line.LineGame
import com.nx.android.domain.line.Spot
import com.nx.android.domain.line.Stop
import com.nx.android.domain.line.Verb
import com.nx.android.feature.discover.DiscoverViewModel
import com.nx.android.feature.games.GamesViewModel

/**
 * What the stick, a key, a tap and a gamepad do on the home.
 *
 * A class that asks for everything at the moment it needs it. As functions inside the composable they kept the game that was picked
 * when they were first made, so that every slide set out from there again; and two clicks of one quick slide, which come before the
 * screen is drawn once more, both set out from the same game.
 */
@Stable
internal class Moves(
    private val line: GameLine, private val hand: HandState, private val view: View,
    shop: DiscoverViewModel, games: GamesViewModel, recomp: RecompBuilds, private val doors: HandheldDoors, onAway: () -> Unit,
) {
    /** The shelves and the finder's games as they stand on the screen: the home hands them over each time it has drawn them. */
    var plan: RackPlan? = null
    var found: Found = Found()

    /** The controls stand beside the shelves, so a box that is turned over leaves them in reach. */
    var beside = false

    /** A gamepad is being played: its buttons are shown in the place of the controls. */
    var pad by mutableStateOf(false)

    private var pushed: LineGame? = null
    private val actions = LineActions(
        line, shop, games, recomp,
        onPlay = { hand.starting = pushed }, onPort = doors.onPort, onBuilds = doors.onBuilds, onTurn = { hand.over = if (hand.over == Over.BACK) Over.NOTHING else Over.BACK }, onAway = onAway,
    )

    private val made: Line get() = plan?.line ?: Line.EMPTY
    private val finding: Boolean get() = hand.over == Over.FIND

    /** The game under the stick, or the one picked in the finder. */
    val game: LineGame? get() = if (finding) found.games.getOrNull(hand.hit) else made.game(hand.spot)

    fun pick(to: Spot, click: Click? = null) {
        // the game that was held in its place goes where it belongs once the stick is off it
        if (line.hold?.key != to.key) line.hold = null
        if (click != null) hand.clicked(click.dx, click.dy)
        hand.goTo(to)
    }

    /** One click of the stick, or of the gamepad's arrows. */
    fun step(click: Click) {
        if (finding) {
            val to = hand.hit + click.dx + click.dy
            if (to in found.games.indices) { hand.hit = to; view.detentTick() } else view.endStop()
            return
        }
        // the controls stay in reach of a turned box: on the folded phone the next game turns it back
        if (hand.over == Over.BACK && !beside) hand.close()
        val to = hand.spot?.let { plan?.click(it, click.dx, click.dy) }
        if (to == null) { view.endStop(); return }
        if (click.dy != 0) view.shelfTick() else view.detentTick()
        pick(to, click)
    }

    /** The next thing for the game under the stick. */
    fun push() {
        val g = game ?: return
        pushed = g
        view.pushThud()
        if (finding) {
            // found: the finder has done its work, and the stick is on the game
            made.find(g.key, g.stop)?.let { pick(it) }
            hand.close()
            actions.push(g, null)
            if (g.verb == Verb.LOOK) hand.over = Over.BACK
        } else actions.push(g, hand.spot)
    }

    /** To a stop, on the spine. */
    fun go(stop: Stop) {
        if (hand.over != Over.NOTHING) hand.close()
        made.first(stop)?.let { pick(it, Click(0, 1)) }
    }

    /** A box touched on its shelf. */
    fun touch(to: Spot) {
        view.detentTick()
        if (hand.over == Over.BACK) hand.close()
        pick(to)
    }

    fun turn() {
        val g = game ?: return
        if (finding) {
            made.find(g.key, g.stop)?.let { pick(it) }
            hand.over = Over.BACK
        } else hand.over = if (hand.over == Over.BACK) Over.NOTHING else Over.BACK
    }

    /** A box held on its shelf: it is picked, and turned over. */
    fun turn(game: LineGame) {
        made.find(game.key, hand.spot?.stop)?.let { pick(it) }
        hand.over = Over.BACK
    }

    fun key(key: NavKey) {
        pad = true
        when (key) {
            NavKey.Left -> step(Click(-1, 0))
            NavKey.Right -> step(Click(1, 0))
            NavKey.Up -> step(Click(0, -1))
            NavKey.Down -> step(Click(0, 1))
            NavKey.Confirm -> push()
            NavKey.Back -> if (hand.over != Over.NOTHING) hand.close()
            NavKey.Find -> if (finding) hand.close() else hand.find()
            NavKey.Turn -> turn()
            NavKey.Menu -> doors.onBench()
            NavKey.TabLeft, NavKey.TabRight -> {
                val at = made.stops.indexOfFirst { it.stop == hand.spot?.stop }
                val to = made.stops.getOrNull(at + if (key == NavKey.TabLeft) -1 else 1)
                if (to == null) view.endStop() else { view.shelfTick(); go(to.stop) }
            }
        }
    }
}
