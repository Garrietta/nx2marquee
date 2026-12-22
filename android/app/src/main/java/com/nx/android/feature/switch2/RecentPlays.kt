package com.nx.android.feature.switch2

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.nx.android.feature.games.GameItem
import org.json.JSONArray
import org.json.JSONObject

/**
 * The Switch home's memory: which games were played lately, in what order, and which ones the
 * player took off the home screen. One small JSON list in the app's own prefs — the rail reads it
 * every time it draws, so a launch moves its game to the front at once.
 *
 * The home rail shows the most-recently-played first, then the rest alphabetically, then the
 * "All Ports" card. A game taken off the home screen stays in Ports (Discover / the library);
 * nothing is uninstalled or deleted here.
 */
object RecentPlays {
    private const val PREFS = "nx2a"
    private const val ORDER_KEY = "home.recent"
    private const val HIDDEN_KEY = "home.hidden"
    private const val PLAYED_KEY = "home.played"
    private const val MAX_KEPT = 50

    /** One entry of the home rail: a game, or the trailing "All Ports" card. */
    sealed interface RailEntry {
        data class Game(val item: GameItem) : RailEntry
        data object AllPorts : RailEntry
    }

    /** Counts the changes to the lists here, so the home reads them again after one and not on every frame. */
    private var changes by mutableIntStateOf(0)

    /** The rail's entries, worked out again only when the games or these lists change. */
    @Composable
    fun rememberEntries(items: List<GameItem>): List<RailEntry> {
        val ctx = LocalContext.current
        val seen = changes
        return remember(items, seen) { entries(ctx, items) }
    }

    /** How many of [items] were taken off the home. */
    @Composable
    fun rememberHiddenCount(items: List<GameItem>): Int {
        val ctx = LocalContext.current
        val seen = changes
        return remember(items, seen) { readHidden(ctx).let { h -> items.count { it.key in h } } }
    }

    /** Puts every game taken off the home back on it. */
    fun showAll(context: Context) {
        writeHidden(context, emptyList())
        changes++
    }

    /** The rail's order for [items]: recent first, the rest alphabetical, hidden dropped, All Ports last. */
    fun entries(context: Context, items: List<GameItem>): List<RailEntry> {
        val order = readOrder(context)
        val hidden = readHidden(context)
        val rank = order.withIndex().associate { (i, key) -> key to i }
        val shown = items.filter { it.key !in hidden }
            .sortedWith(compareBy({ rank[it.key] ?: Int.MAX_VALUE }, { it.title.lowercase() }))
        return shown.map { RailEntry.Game(it) } + RailEntry.AllPorts
    }

    /** A game was launched: it goes to the front of the recent list, and its time is kept. */
    fun record(context: Context, key: String) {
        val order = readOrder(context).toMutableList()
        order.remove(key)
        order.add(0, key)
        val kept = order.take(MAX_KEPT)
        writeOrder(context, kept)
        // the launch time, for the home's "played 3 days ago"; only the kept games keep theirs
        val played = readPlayed(context)
        val next = JSONObject()
        for (k in kept) {
            if (k == key) next.put(k, System.currentTimeMillis())
            else if (played.has(k)) next.put(k, played.optLong(k))
        }
        prefs(context).edit().putString(PLAYED_KEY, next.toString()).apply()
        changes++
    }

    /** When the game was last launched from the app (epoch milliseconds), or null if never. */
    fun playedAt(context: Context, key: String): Long? {
        val played = readPlayed(context)
        return if (played.has(key)) played.optLong(key).takeIf { it > 0L } else null
    }

    private fun readPlayed(context: Context): JSONObject =
        try {
            JSONObject(prefs(context).getString(PLAYED_KEY, "{}") ?: "{}")
        } catch (e: Exception) {
            JSONObject()
        }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Takes a game off the home (Settings > Games puts it back: [showAll]). */
    fun hide(context: Context, key: String) {
        val hidden = readHidden(context).toMutableSet()
        if (hidden.add(key)) {
            writeHidden(context, hidden.toList())
            changes++
        }
    }

    private fun readOrder(context: Context): List<String> =
        readList(context, ORDER_KEY)

    private fun readHidden(context: Context): Set<String> =
        readList(context, HIDDEN_KEY).toSet()

    private fun readList(context: Context, key: String): List<String> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key, "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { arr.optString(it) }.filter { it.isNotEmpty() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun writeOrder(context: Context, order: List<String>) =
        writeList(context, ORDER_KEY, order)

    private fun writeHidden(context: Context, hidden: List<String>) =
        writeList(context, HIDDEN_KEY, hidden)

    private fun writeList(context: Context, key: String, values: List<String>) {
        val arr = JSONArray()
        values.forEach { arr.put(it) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(key, arr.toString()).apply()
    }
}
