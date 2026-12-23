package com.nx.android.core.design

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * The colours of the Handheld look: two inks, putty and navy, as the plastic and the print of an old handheld. By day the shell is
 * putty and the print navy; at night they change places. Every other colour on screen is a game's own ([GameTint]).
 *
 * Three surfaces, each with one meaning: the [shell] is the body, and labels are printed on it; a [well] is sunk into it and holds
 * things; a [key] stands up from it and can be pressed. Contrast (WCAG): [print] on every surface at least 6.3, [soft] on the shell
 * and on a key at least 4.7 - it is not used on a well.
 */
@Immutable
data class Inks(
    val dark: Boolean,
    val shell: Color,
    /** The light the shell catches along an edge. */
    val shellLight: Color,
    val well: Color,
    /** The shade under a well's upper edge. */
    val wellShade: Color,
    val key: Color,
    /** A key's side, seen under it. */
    val keySide: Color,
    /** The light on a key's upper edge. */
    val keyLight: Color,
    val print: Color,
    /** The print for what comes second. */
    val soft: Color,
    /** A hairline. */
    val faint: Color,
    /** What a thing standing on the shell throws. */
    val shade: Color,
    /** What lies over a game that cannot be played yet. */
    val unlit: Color,
    val good: Color,
    val warn: Color,
    val bad: Color,
) {
    /** The words on something in the print's own colour. */
    val onPrint: Color get() = shell

    companion object {
        val Day = Inks(
            dark = false,
            shell = Color(0xFFCDCAC2), shellLight = Color(0xFFDEDBD4),
            well = Color(0xFFB4B0A5), wellShade = Color(0xFF8F8B80),
            key = Color(0xFFE6E3DC), keySide = Color(0xFFA9A599), keyLight = Color(0x80FFFFFF),
            print = Color(0xFF232B52), soft = Color(0xFF4A5072), faint = Color(0x29232B52),
            shade = Color(0x6B1C1E30), unlit = Color(0x9E161B33),
            good = Color(0xFF1C5E33), warn = Color(0xFF754400), bad = Color(0xFFA3261C),
        )
        val Night = Inks(
            dark = true,
            shell = Color(0xFF1E2440), shellLight = Color(0xFF2A3155),
            well = Color(0xFF141930), wellShade = Color(0xFF0C1022),
            key = Color(0xFF303962), keySide = Color(0xFF12162B), keyLight = Color(0x1FFFFFFF),
            print = Color(0xFFE9E6DF), soft = Color(0xFFA9ADC6), faint = Color(0x24E9E6DF),
            shade = Color(0x99040610), unlit = Color(0xA80A0E1F),
            good = Color(0xFF7BE3A0), warn = Color(0xFFFFD66B), bad = Color(0xFFFF9C8F),
        )

        fun of(dark: Boolean): Inks = if (dark) Night else Day
    }
}

val LocalInks = staticCompositionLocalOf { Inks.Day }

/** A game's own colour and the ink that is readable on it (its box's: domain/look/BoxPaint). */
@Immutable
data class GameTint(val color: Color, val ink: Color) {
    companion object {
        /** Between the two inks, and seen on either: for a cover that is black, white or grey, and would leave the controls without a colour. */
        val Slate = GameTint(Color(0xFF5E6690), Color.White)

        fun of(color: Color, ink: Color): GameTint {
            val most = maxOf(color.red, color.green, color.blue)
            val least = minOf(color.red, color.green, color.blue)
            return if (most - least < 0.1f) Slate else GameTint(color, ink)
        }
    }
}
