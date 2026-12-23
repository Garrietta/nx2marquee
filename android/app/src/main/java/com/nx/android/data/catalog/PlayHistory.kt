package com.nx.android.data.catalog

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nx.android.data.PrefsStore
import com.nx.android.domain.catalog.GameItem
import com.nx.android.domain.catalog.arranged
import javax.inject.Inject
import javax.inject.Singleton
import org.json.JSONArray
import org.json.JSONObject

/**
 * Which games were played lately, when, and which the player took off the home. Read from the settings once and kept in memory:
 * a home asks for a game's last play on every draw. Nothing is uninstalled or deleted here.
 */
@Singleton
class PlayHistory @Inject constructor(private val prefs: PrefsStore) {
    private companion object {
        const val ORDER = "home.recent"
        const val HIDDEN = "home.hidden"
        const val PLAYED = "home.played"
        const val KEPT = 50
    }

    /** The games' keys, the last one played first. */
    var recent by mutableStateOf(list(ORDER))
        private set

    var hidden by mutableStateOf(list(HIDDEN).toSet())
        private set

    private var played by mutableStateOf(times())

    /** When the game was last started from the app (epoch milliseconds), or null if never. */
    fun playedAt(key: String): Long? = played[key]

    /** The home's games in the home's order. */
    fun arrange(items: List<GameItem>): List<GameItem> = arranged(items, { it.key }, recent, hidden)

    /** A game was started: it goes to the front. */
    fun record(key: String, at: Long = System.currentTimeMillis()) {
        recent = (listOf(key) + (recent - key)).take(KEPT)
        // only the kept games keep their times
        played = recent.mapNotNull { k -> (if (k == key) at else played[k])?.let { k to it } }.toMap()
        prefs.putArray(ORDER, JSONArray(recent))
        prefs.putJson(PLAYED, JSONObject(played))
    }

    /** Takes a game off the home (Settings > Games puts it back: [showAll]). */
    fun hide(key: String) {
        if (key in hidden) return
        hidden = hidden + key
        prefs.putArray(HIDDEN, JSONArray(hidden.toList()))
    }

    fun showAll() {
        hidden = emptySet()
        prefs.putArray(HIDDEN, JSONArray())
    }

    private fun list(name: String): List<String> =
        prefs.array(name).let { a -> List(a.length()) { a.optString(it) }.filter { it.isNotEmpty() } }

    private fun times(): Map<String, Long> =
        prefs.json(PLAYED).let { o -> o.keys().asSequence().associateWith { o.optLong(it) }.filterValues { it > 0L } }
}
