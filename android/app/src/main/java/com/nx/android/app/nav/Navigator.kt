package com.nx.android.app.nav

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.nx.android.feature.settings.SettingsSection

/** The places of the app. [Home] is under all the others. */
sealed interface Route {
    data object Home : Route

    /** Everything that is not a game (the Handheld look). */
    data object Bench : Route

    /** Every game on the phone, to search and pick from (the Spotlight and Shelf looks). */
    data object Games : Route
    data object Builds : Route
    data object Ports : Route
    data object Community : Route
    data class Settings(val section: SettingsSection = SettingsSection.LOOK) : Route
    data object Help : Route

    /** A word for the place that can be kept and read again. */
    fun word(): String = when (this) {
        Home -> "home"
        Bench -> "bench"
        Games -> "games"
        Builds -> "builds"
        Ports -> "ports"
        Community -> "community"
        is Settings -> "settings/${section.name}"
        Help -> "help"
    }

    companion object {
        fun of(word: String): Route? = when (word.substringBefore('/')) {
            "home" -> Home
            "bench" -> Bench
            "games" -> Games
            "builds" -> Builds
            "ports" -> Ports
            "community" -> Community
            "settings" -> Settings(SettingsSection.entries.firstOrNull { it.name == word.substringAfter('/') } ?: SettingsSection.LOOK)
            "help" -> Help
            else -> null
        }

        /** The number a notification carries for a page (its first users were tabs, and the numbers stayed). */
        fun ofNotification(number: Int): Route = when (number) {
            BUILDS_NUMBER -> Builds
            2 -> Community
            PORTS_NUMBER -> Ports
            else -> Home
        }

        const val BUILDS_NUMBER = 1
        const val PORTS_NUMBER = 3
    }
}

/**
 * Where the player is: one stack of typed places ([BackStack]) for every look, kept over a turn, a fold and the app's process. It
 * took the place of fourteen flags whose combinations nobody could list, and of the back handlers that sorted them out by the order
 * they happened to be composed in.
 */
@Stable
class Navigator(kept: List<Route> = emptyList()) {
    private var stack by mutableStateOf(RULES.restored(kept))

    val top: Route get() = stack.last()
    val atHome: Boolean get() = stack.size == 1

    /** The settings page is on screen, at this section; null when it is not. */
    val settings: SettingsSection? get() = (top as? Route.Settings)?.section

    fun open(to: Route) {
        stack = RULES.open(stack, to)
    }

    fun root(to: Route) {
        stack = RULES.root(to)
    }

    fun home() = root(Route.Home)

    fun back(): Boolean {
        stack = RULES.back(stack) ?: return false
        return true
    }

    /** [place] is somewhere on the way back. */
    fun has(place: Route): Boolean = stack.any { SAME(it, place) }

    companion object {
        /** The settings are one place, whichever section they are at. */
        private val SAME: (Route, Route) -> Boolean = { a, b -> a::class == b::class }
        private val RULES = BackStack<Route>(Route.Home, SAME)

        val Saver = listSaver<Navigator, String>(save = { n -> n.stack.map(Route::word) }, restore = { words -> Navigator(words.mapNotNull(Route::of)) })
    }
}

@Composable
fun rememberNavigator(first: Route): Navigator = rememberSaveable(saver = Navigator.Saver) { Navigator(listOf(first)) }

/** Back goes one place back. The one handler for the places; what a page has open over itself takes the press first. */
@Composable
fun NavigatorBack(nav: Navigator, enabled: Boolean) {
    BackHandler(enabled = enabled && !nav.atHome) { nav.back() }
}
