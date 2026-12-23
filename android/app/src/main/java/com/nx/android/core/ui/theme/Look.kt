package com.nx.android.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.design.Inks
import com.nx.android.domain.look.AppLook
import com.nx.android.domain.look.LookColors
import com.nx.android.domain.look.LookTint

/**
 * The look being drawn, and in the Spotlight look the colours of the game on screen. Compose state, like
 * [NxPalette]: every screen reads it, so a new look (Settings > Look) or a new game re-reads what shows it.
 */
object NxLook {
    var look by mutableStateOf(AppLook.SPOTLIGHT)
        internal set

    /** The Spotlight look's colours: the focused game's, once the player has settled on it. */
    var tint by mutableStateOf(LookColors.DEFAULT)
        private set

    val spotlight: Boolean get() = look == AppLook.SPOTLIGHT
    val shelf: Boolean get() = look == AppLook.SHELF

    fun tintFrom(tint: LookTint) {
        if (tint == this.tint) return
        this.tint = tint
        NxPalette.applyLook()
    }
}

/** The Shelf look's room: the wall, the panel beside the shelves, the wood, the paper and the ink on them. */
object ShelfRoom {
    val Wall = Color(0xFF2B4A66)
    val Panel = Color(0xFF20394F)
    val Button = Color(0xFF33536E)
    val Well = Color(0xFF1C3650)
    val Wood = Color(0xFFECD2A6)
    val WoodEdge = Color(0xFFB98F58)
    val WoodInk = Color(0xFF5B3D14)
    val Paper = Color(0xFFFFFFFF)
    val Ink = Color(0xFF1C3045)
    val Soft = Color(0xFFD5E4F1)
    val Yellow = Color(0xFFFFCF4A)
}

/** A bundled variable font at the weights the app uses (Android 9 and later draw them all). */
@OptIn(ExperimentalTextApi::class)
private fun family(res: Int): FontFamily = FontFamily(
    listOf(400, 500, 600, 700, 800).map { w ->
        Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    },
)

/** The looks' type: Figtree for Spotlight, Rubik for Shelf (both under the Open Font License, assets/licenses). */
private val Figtree = family(R.font.figtree)
private val Rubik = family(R.font.rubik)

/** The look's own type; null: the phone's (the Switch 2 look). */
fun lookFont(look: AppLook): FontFamily? = when (look) {
    AppLook.HANDHELD, AppLook.SPOTLIGHT -> Figtree
    AppLook.SHELF -> Rubik
    AppLook.SWITCH2 -> null
}

/** [base] in the look's own type. */
internal fun lookTypography(base: Typography, look: AppLook): Typography {
    val f = lookFont(look) ?: return base
    return base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = f),
        displayMedium = base.displayMedium.copy(fontFamily = f),
        displaySmall = base.displaySmall.copy(fontFamily = f),
        headlineLarge = base.headlineLarge.copy(fontFamily = f),
        headlineMedium = base.headlineMedium.copy(fontFamily = f),
        headlineSmall = base.headlineSmall.copy(fontFamily = f),
        titleLarge = base.titleLarge.copy(fontFamily = f),
        titleMedium = base.titleMedium.copy(fontFamily = f),
        titleSmall = base.titleSmall.copy(fontFamily = f),
        bodyLarge = base.bodyLarge.copy(fontFamily = f, letterSpacing = 0.sp),
        bodyMedium = base.bodyMedium.copy(fontFamily = f),
        bodySmall = base.bodySmall.copy(fontFamily = f),
        labelLarge = base.labelLarge.copy(fontFamily = f),
        labelMedium = base.labelMedium.copy(fontFamily = f),
        labelSmall = base.labelSmall.copy(fontFamily = f),
    )
}

/** The colours the palette takes for a look: its ground, its cards' ground, the main action and its ink, the accent. */
internal class LookPalette(val background: Color, val surface: Color, val action: Color, val onAction: Color, val accent: Color)

internal fun lookPalette(look: AppLook, tint: LookTint): LookPalette = when (look) {
    AppLook.SHELF -> LookPalette(ShelfRoom.Wall, ShelfRoom.Panel, ShelfRoom.Yellow, ShelfRoom.Ink, ShelfRoom.Yellow)
    else -> LookPalette(Color(tint.ground), Color(tint.raised), Color.White, Color(tint.ground), Color(tint.glow))
}

/**
 * The Material scheme of the Handheld look, for the pages that are Material's (the settings, the builds, dialogs, menus): the shell
 * is the ground, a card is a key, and what is chosen or pressed is in the print's own ink.
 */
internal fun handheldScheme(inks: Inks): ColorScheme {
    val base = if (inks.dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = inks.print, onPrimary = inks.onPrint, primaryContainer = inks.print, onPrimaryContainer = inks.onPrint,
        secondary = inks.print.copy(alpha = 0.14f), onSecondary = inks.print, secondaryContainer = inks.key, onSecondaryContainer = inks.print,
        tertiary = inks.print, onTertiary = inks.onPrint,
        background = inks.shell, onBackground = inks.print, surface = inks.key, onSurface = inks.print,
        surfaceVariant = inks.key, onSurfaceVariant = inks.soft, error = inks.bad, onError = inks.onPrint,
        outline = inks.soft.copy(alpha = 0.7f), outlineVariant = inks.faint, surfaceTint = Color.Transparent,
        surfaceBright = inks.key, surfaceDim = inks.shell, surfaceContainerLowest = inks.shell, surfaceContainerLow = inks.key,
        surfaceContainer = inks.key, surfaceContainerHigh = inks.key, surfaceContainerHighest = inks.shellLight,
    )
}

/** The Material scheme of a look: dark, on its own ground, so menus, dialogs and forms are the look's too. */
internal fun lookScheme(look: AppLook) = NxPalette.run {
    val soft = if (look == AppLook.SHELF) ShelfRoom.Soft else lerp(Color.White, Background, 0.24f)
    val high = lerp(Surface, Color.White, 0.12f)
    darkColorScheme(
        primary = Cream,
        onPrimary = OnCream,
        secondary = Cream.copy(alpha = 0.16f),
        onSecondary = Cream,
        background = Background,
        onBackground = Color.White,
        surface = Surface,
        onSurface = Color.White,
        surfaceVariant = Surface,
        onSurfaceVariant = soft,
        error = Danger,
        onError = OnCream,
        outline = soft.copy(alpha = 0.6f),
        outlineVariant = Color.White.copy(alpha = 0.14f),
        surfaceTint = Color.Transparent,
        surfaceBright = high,
        surfaceDim = Background,
        surfaceContainerLowest = Background,
        surfaceContainerLow = Surface,
        surfaceContainer = Surface,
        surfaceContainerHigh = Surface,
        surfaceContainerHighest = high,
    )
}
