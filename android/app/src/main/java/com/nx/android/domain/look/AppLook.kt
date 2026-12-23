package com.nx.android.domain.look

/**
 * The app's looks (Settings > Look): each has its own home, navigation, Ports page, colours and type.
 *
 * - [HANDHELD]: the phone laid out as a handheld console: one line of shelves, one stick under the thumb, day or night.
 * - [SPOTLIGHT]: the focused game's art fills the screen and the app takes its colours from it.
 * - [SHELF]: the games are cases, spines and cartridges on wooden shelves; the Ports page is the shop.
 * - [SWITCH2]: the Switch 2-style home the app had before (the rail, the dock, Basic White and Basic Black).
 */
enum class AppLook(val key: String) {
    HANDHELD("handheld"),
    SPOTLIGHT("spotlight"),
    SHELF("shelf"),
    SWITCH2("switch2");

    companion object {
        /** The look of a kept word; one nobody knows is Spotlight, which was the first with no word kept. */
        fun fromString(key: String?): AppLook = entries.firstOrNull { it.key == key } ?: SPOTLIGHT
    }
}

/** The look's pages stand on a plain ground, light or dark as the player has it; the others bring a dark one of their own. */
val AppLook.plain: Boolean get() = this == AppLook.SWITCH2 || this == AppLook.HANDHELD

/** A page the looks' navigation leads to. */
enum class LookPlace { HOME, PORTS, GAMES, BUILDS, SETTINGS }

/** The four places of a look's navigation, in its order (the Switch 2 look has its own dock). */
fun AppLook.places(): List<LookPlace> = when (this) {
    AppLook.SHELF -> listOf(LookPlace.HOME, LookPlace.PORTS, LookPlace.BUILDS, LookPlace.SETTINGS)
    else -> listOf(LookPlace.HOME, LookPlace.PORTS, LookPlace.GAMES, LookPlace.BUILDS)
}
