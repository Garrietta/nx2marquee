package com.nx.android.feature.switch2

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.nx.android.data.catalog.PlayHistory
import com.nx.android.domain.catalog.GameItem
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * The Switch 2, Spotlight and Shelf homes' view of [PlayHistory]: the most recently played first, then the rest by name, then the
 * "All Ports" card.
 */
object RecentPlays {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Entry {
        fun history(): PlayHistory
    }

    @Volatile private var kept: PlayHistory? = null

    fun history(context: Context): PlayHistory =
        kept ?: EntryPointAccessors.fromApplication(context.applicationContext, Entry::class.java).history().also { kept = it }

    /** One entry of the home rail: a game, or the trailing "All Ports" card. */
    sealed interface RailEntry {
        data class Game(val item: GameItem) : RailEntry
        data object AllPorts : RailEntry
    }

    /** The rail's entries, worked out again only when the games or the history change. */
    @Composable
    fun rememberEntries(items: List<GameItem>): List<RailEntry> {
        val history = history(LocalContext.current)
        val recent = history.recent
        val hidden = history.hidden
        return remember(items, recent, hidden) { entriesOf(history, items) }
    }

    /** How many of [items] were taken off the home. */
    @Composable
    fun rememberHiddenCount(items: List<GameItem>): Int {
        val hidden = history(LocalContext.current).hidden
        return remember(items, hidden) { items.count { it.key in hidden } }
    }

    fun entries(context: Context, items: List<GameItem>): List<RailEntry> = entriesOf(history(context), items)

    private fun entriesOf(history: PlayHistory, items: List<GameItem>): List<RailEntry> =
        history.arrange(items).map { RailEntry.Game(it) } + RailEntry.AllPorts

    fun showAll(context: Context) = history(context).showAll()

    fun record(context: Context, key: String) = history(context).record(key)

    fun playedAt(context: Context, key: String): Long? = history(context).playedAt(key)

    fun hide(context: Context, key: String) = history(context).hide(key)
}
