package com.nx.android.feature.switch2

import android.content.Context
import com.nx.android.feature.games.GameItem
import org.json.JSONArray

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

    /** A game was launched: it goes to the front of the recent list. */
    fun record(context: Context, key: String) {
        val order = readOrder(context).toMutableList()
        order.remove(key)
        order.add(0, key)
        writeOrder(context, order.take(MAX_KEPT))
    }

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
