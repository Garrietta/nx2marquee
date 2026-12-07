package com.nx.android.core.ui.layout

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How wide the window is: a phone held upright, a phone on its side or a small tablet, a tablet. */
enum class WidthClass { COMPACT, MEDIUM, EXPANDED }

/** How tall the window is: a phone on its side, most windows, a tablet held upright. */
enum class HeightClass { COMPACT, MEDIUM, EXPANDED }

/**
 * The shape of the window the app is drawn in, and the layout decisions that follow from it.
 *
 * The app used to be landscape only. It now turns with the phone, and a foldable gives it four very
 * different windows - the Galaxy Z Fold8, for one (its numbers at the default display size):
 *
 * | Window                  | Size (dp) | What the app does                                      |
 * |-------------------------|-----------|--------------------------------------------------------|
 * | Cover screen, upright   | 475 × 750 | tabs at the bottom, one pane, sheets take the width    |
 * | Cover screen, on side   | 750 × 475 | tabs on top, actions folded into a menu, short page    |
 * | Inner screen, on side   | 930 × 700 | tabs on top, two panes, the tall library               |
 * | Inner screen, upright   | 700 × 930 | tabs on top, two panes, the tall library               |
 *
 * Every decision is made from the window's size, not from the device or the orientation: split
 * screen, a pop-up window and another phone get the same rules. The thresholds are Material's window
 * size classes (600 / 840 wide, 480 / 900 tall) plus the few the app's own pieces need.
 */
@Immutable
data class WindowLayout(val widthDp: Float, val heightDp: Float) {

    val width: Dp get() = widthDp.dp
    val height: Dp get() = heightDp.dp

    val widthClass: WidthClass
        get() = when {
            widthDp < 600f -> WidthClass.COMPACT
            widthDp < 840f -> WidthClass.MEDIUM
            else -> WidthClass.EXPANDED
        }

    val heightClass: HeightClass
        get() = when {
            heightDp < 480f -> HeightClass.COMPACT
            heightDp < 900f -> HeightClass.MEDIUM
            else -> HeightClass.EXPANDED
        }

    /** Taller than wide. */
    val portrait: Boolean get() = heightDp > widthDp

    /** The tabs sit at the bottom, under the thumb: a window too narrow for them in the top bar. */
    val bottomTabs: Boolean get() = widthClass == WidthClass.COMPACT

    /**
     * The top bar keeps only the tabs, the settings, the environment chip and a menu: its other icons
     * and the clock need the width of a tablet on its side (they used to overflow a phone's).
     */
    val condensedTopBar: Boolean get() = widthDp < 1000f

    /** A list and its detail side by side (Discover, the settings' sections). */
    val twoPane: Boolean get() = widthDp >= 680f

    /** A side sheet (the game's panel) takes the whole window instead of its right edge. */
    val fullWidthSheets: Boolean get() = widthDp < 600f

    /** The assistant's 700dp drawer needs the room beside it; narrower, its full page opens instead. */
    val agentDrawer: Boolean get() = widthDp >= 760f

    /** Too short for a second row of tiles: a phone on its side, the cover screen on its side. */
    val short: Boolean get() = heightClass == HeightClass.COMPACT

    /** Tall enough for the library's large art and its second shelf. */
    val tallLibrary: Boolean get() = heightDp >= 600f

    /** The page's side margin. */
    val gutter: Dp get() = if (widthClass == WidthClass.COMPACT) 14.dp else 24.dp

    /** The width of the game's side panel (it covers the window when [fullWidthSheets]). */
    val sheetWidth: Dp get() = if (widthDp >= 900f) 480.dp else 440.dp

    /** A reading column: forms and long pages are not stretched across a tablet. */
    val readingWidth: Dp get() = 760.dp

    companion object {
        /** The landscape phone the app was drawn for: the value before the window is measured. */
        val Default = WindowLayout(900f, 420f)
    }
}

/** The window's layout, for every page under [ProvideWindowLayout]. */
val LocalWindowLayout = compositionLocalOf { WindowLayout.Default }

/**
 * Measures the window and provides its [WindowLayout]. The activity takes every configuration change
 * itself (the manifest's configChanges), so folding, unfolding and turning the phone only lay the tree
 * out again: nothing is rebuilt and every page keeps its state.
 */
@Composable
fun ProvideWindowLayout(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth.value
        val h = maxHeight.value
        val layout = remember(w, h) { WindowLayout(w, h) }
        CompositionLocalProvider(LocalWindowLayout provides layout) { content() }
    }
}
