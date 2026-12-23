package com.nx.android.domain.catalog

import com.nx.android.domain.ports.Port
import com.nx.android.domain.ports.PortGame

/** The groups of games that are not a console's: a console's group is its system id. */
object GameGroups {
    const val ALL = "all"
    /** The Switch games nx2arm built. */
    const val BUILT = "nx2arm"
    const val ANDROID = "android"
    const val PORTS = "ports"
    /** The Peanuts Native engine's Switch games. */
    const val PEANUTS = "peanuts"
}

/**
 * One game of the player's: a Switch game nx2arm built ([Built]), a ROM on the phone ([Rom]), an Android game the player
 * added ([App]), a native port whose app is installed ([Ported]), or one of the Switch engine's ([Peanuts]).
 */
sealed interface GameItem {
    val key: String
    val title: String

    /** The group it is under: a system id, or one of [GameGroups]. */
    val group: String
    val artKey: String

    /** The name the player gave the game (null: its own). */
    val rename: String?

    /** The app the game is, or is played in; null for a game that is a file. */
    val packageName: String? get() = null

    data class Built(val titleId: String, val name: String, override val rename: String? = null) : GameItem {
        override val key get() = "built:$titleId"
        override val title get() = rename ?: name
        override val group get() = GameGroups.BUILT
        override val artKey get() = "switch:${titleId.uppercase()}"
    }

    data class Rom(val rom: RomFile, override val rename: String? = null) : GameItem {
        override val key get() = "rom:${rom.path}"
        override val title get() = rename ?: rom.title
        override val group get() = rom.systemId
        override val artKey get() = rom.artKey
    }

    data class App(val game: AndroidGame, override val rename: String? = null) : GameItem {
        override val key get() = game.artKey
        override val title get() = rename ?: game.label
        override val group get() = GameGroups.ANDROID
        override val artKey get() = game.artKey
        override val packageName get() = game.packageName
    }

    data class Ported(val game: PortGame, val port: Port, override val packageName: String, override val rename: String? = null) : GameItem {
        override val key get() = "port:${game.key}"
        override val title get() = rename ?: game.title
        override val group get() = GameGroups.PORTS
        override val artKey get() = key
    }

    /** A Switch game on the Peanuts Native engine's list (peanuts/README.md); [ready]: built, so Play starts it. */
    data class Peanuts(val titleId: String, val name: String, val ready: Boolean, override val rename: String? = null) : GameItem {
        override val key get() = "peanuts:$titleId"
        override val title get() = rename ?: name
        override val group get() = GameGroups.PEANUTS
        override val artKey get() = "switch:${titleId.uppercase()}"
    }
}

/** The game under the name the player gave it ([to]; null: its own name). */
fun GameItem.renamed(to: String?): GameItem = when (this) {
    is GameItem.Built -> copy(rename = to)
    is GameItem.Rom -> copy(rename = to)
    is GameItem.App -> copy(rename = to)
    is GameItem.Ported -> copy(rename = to)
    is GameItem.Peanuts -> copy(rename = to)
}

/** A list by title, without making a lower-case copy of every title for every comparison. */
fun <T> List<T>.byTitle(title: (T) -> String): List<T> =
    map { title(it).lowercase() to it }.sortedBy { it.first }.map { it.second }

/**
 * The home's order: the games played lately first (the last one at the front), then the rest as they come, without those the
 * player took off the home.
 */
fun <T> arranged(items: List<T>, key: (T) -> String, recent: List<String>, hidden: Set<String>): List<T> {
    val shown = if (hidden.isEmpty()) items else items.filter { key(it) !in hidden }
    if (recent.isEmpty()) return shown
    val wanted = recent.toHashSet()
    val lately = shown.filter { key(it) in wanted }.associateBy(key)
    return recent.mapNotNull { lately[it] } + shown.filter { key(it) !in wanted }
}
