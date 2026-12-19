package com.nx.android.feature.switch2

import android.content.Context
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

    /** Take a game off the home screen (it stays in Ports). */
    fun hide(context: Context, key: String) {
        val hidden = readHidden(context).toMutableSet()
        if (hidden.add(key)) writeHidden(context, hidden.toList())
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
