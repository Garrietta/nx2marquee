package com.nx.android.feature.handheld

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.nx.android.core.design.GameTint
import com.nx.android.domain.line.Line
import com.nx.android.domain.line.LineGame
import com.nx.android.domain.line.Spot
import com.nx.android.domain.line.Stop

/** What is over the shelves: nothing, the finder, or the picked game's box turned over. */
enum class Over { NOTHING, FIND, BACK }

/** What the stick's last click did, for the title plate's roll: [seq] counts them. */
data class Moved(val seq: Int = 0, val dx: Int = 0, val dy: Int = 0)

/**
 * The home in the player's hand: where the stick is, and what is over the shelves. It outlives a turn of the phone, a fold and the
 * app's process ([rememberHandState]); the shelves' own scroll places are kept while the app runs.
 */
@Stable
class HandState(spot: Spot? = null, over: Over = Over.NOTHING, typed: String = "") {
    /** The game under the stick. */
    var spot by mutableStateOf(spot)

    var over by mutableStateOf(over)

    /** The keys pressed in the finder. */
    var typed by mutableStateOf(typed)

    /** What was typed on the phone's keyboard instead; null while the pad is up. */
    var words by mutableStateOf<String?>(null)

    /** Which of the finder's games is picked. */
    var hit by mutableIntStateOf(0)

    var moved by mutableStateOf(Moved())
        private set

    /** The colours the boxes take from their covers, by the game's key, as each is drawn. */
    val tints = mutableStateMapOf<String, GameTint>()

    /** The game that is being started: its colour floods the screen. */
    var starting by mutableStateOf<LineGame?>(null)

    val rack = LazyListState()
    private val rows = HashMap<Pair<Stop, String>, LazyListState>()

    /** The shelf's own scroll place. */
    fun row(stop: Stop, shelf: String): LazyListState = rows.getOrPut(stop to shelf) { LazyListState() }

    fun clicked(dx: Int, dy: Int) {
        moved = Moved(moved.seq + 1, dx, dy)
    }

    fun find() {
        typed = ""
        words = null
        hit = 0
        over = Over.FIND
    }

    fun close() {
        over = Over.NOTHING
    }

    fun picked(line: Line): LineGame? = line.game(spot)

    companion object {
        val Saver = listSaver<HandState, String>(
            save = { s -> listOf(s.spot?.stop?.name.orEmpty(), s.spot?.shelf.orEmpty(), s.spot?.key.orEmpty(), s.over.name, s.typed) },
            restore = { v ->
                val stop = Stop.entries.firstOrNull { it.name == v[0] }
                HandState(stop?.let { Spot(it, v[1], v[2]) }, Over.entries.firstOrNull { it.name == v[3] } ?: Over.NOTHING, v[4])
            },
        )
    }
}

@Composable
fun rememberHandState(): HandState = rememberSaveable(saver = HandState.Saver) { HandState() }
