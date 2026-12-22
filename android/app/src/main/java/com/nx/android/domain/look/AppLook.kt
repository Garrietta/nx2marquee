package com.nx.android.domain.look

/**
 * The app's looks (Settings > Look): each has its own home, navigation, Ports page, colours and type.
 *
 * - [SPOTLIGHT]: the focused game's art fills the screen and the app takes its colours from it.
 * - [SHELF]: the games are cases, spines and cartridges on wooden shelves; the Ports page is the shop.
 * - [SWITCH2]: the Switch 2-style home the app had before (the rail, the dock, Basic White and Basic Black).
 */
enum class AppLook(val key: String) {
    SPOTLIGHT("spotlight"),
    SHELF("shelf"),
    SWITCH2("switch2");

    companion object {
        fun fromString(key: String?): AppLook = entries.firstOrNull { it.key == key } ?: SPOTLIGHT
    }
}

/** A page the looks' navigation leads to. */
enum class LookPlace { HOME, PORTS, GAMES, BUILDS, SETTINGS }

/** The four places of a look's navigation, in its order (the Switch 2 look has its own dock). */
fun AppLook.places(): List<LookPlace> = when (this) {
    AppLook.SHELF -> listOf(LookPlace.HOME, LookPlace.PORTS, LookPlace.BUILDS, LookPlace.SETTINGS)
    else -> listOf(LookPlace.HOME, LookPlace.PORTS, LookPlace.GAMES, LookPlace.BUILDS)
}
