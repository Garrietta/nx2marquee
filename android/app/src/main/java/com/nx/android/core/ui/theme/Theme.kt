package com.nx.android.core.ui.theme

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.core.design.Inks
import com.nx.android.core.design.LocalInks
import com.nx.android.domain.look.AppLook
import com.nx.android.domain.look.plain

/**
 * The Switch home's two themes: Basic White and Basic Black. The whole app follows the one the
 * player picks in Settings > About; the default, Automatic, follows the phone's own light or dark
 * setting ([resolve]: the palette and the screens only ever see White or Black).
 *
 * The palette is one object whose fields are Compose state: every screen reads [NxPalette] or the
 * Material scheme built from it, so flipping the theme re-reads everywhere at once — no call site
 * is edited for the theme, the values just change under it. [apply] is the only writer; it runs
 * once before the first frame (MainActivity) and again whenever the mode changes ([NxTheme]).
 *
 * Nintendo Red is the accent in both themes, sparingly: the main action, the game-box banner, the
 * avatar. The focus ring is cyan, the way the Switch draws it.
 */
enum class SwitchThemeMode(val key: String) {
    AUTO("auto"),
    WHITE("white"),
    BLACK("black");

    /** The theme drawn: Automatic is White or Black by the phone's setting ([systemDark]). */
    fun resolve(systemDark: Boolean): SwitchThemeMode = when (this) {
        AUTO -> if (systemDark) BLACK else WHITE
        else -> this
    }

    companion object {
        fun fromString(key: String?): SwitchThemeMode =
            entries.firstOrNull { it.key == key } ?: AUTO
    }
}

/** The app's ground is dark: light icons go on the system's bars. */
fun darkDrawn(look: AppLook, mode: SwitchThemeMode, systemDark: Boolean): Boolean = !look.plain || mode.resolve(systemDark) == SwitchThemeMode.BLACK

/** Whether the phone is in its dark mode, outside Compose (before the first frame). */
fun android.content.Context.systemDark(): Boolean =
    (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
        android.content.res.Configuration.UI_MODE_NIGHT_YES

private val BrandOnWhite = Color(0xFFB34D00)
private val ReadyOnWhite = Color(0xFF157A36)
private val BuildingOnWhite = Color(0xFF8F6000)
private val DangerOnWhite = Color(0xFFC5221F)

object NxPalette {
    // The Switch 2 red, and the cyan of its focus ring — the same in both themes.
    val SwitchRed = Color(0xFFE60012)
    val FocusCyan = Color(0xFF00C3E3)
    val FocusCyanBright = Color(0xFF0AB9E6)

    var Background by mutableStateOf(Color(0xFFF2F2F2))
        private set
    var Surface by mutableStateOf(Color(0xFFFFFFFF))
        private set
    /** The main action's ground (Basic White: red; Basic Black: the old cream). */
    var Cream by mutableStateOf(SwitchRed)
        private set
    // The status colours are text as often as dots, so each theme has its own: bright on black, deep on white (the
    // bright ones have a contrast of 1.6 to 2.8 there; these are 4.5 or more, on the page and on a card).
    var Brand by mutableStateOf(BrandOnWhite)
        private set
    var Ready by mutableStateOf(ReadyOnWhite)
        private set
    var Building by mutableStateOf(BuildingOnWhite)
        private set
    var Unbuilt by mutableStateOf(Color(0xFF8A8A8E))
        private set
    var Danger by mutableStateOf(DangerOnWhite)
        private set
    /** The ink on the main action (Basic White: white on red; Basic Black: dark on cream). */
    var OnCream by mutableStateOf(Color(0xFFFFFFFF))
        private set
    /** The Switch 2's settings blue: a setting's value, a switch that is on, the chosen section. */
    var Accent by mutableStateOf(Color(0xFF1A73E8))
        private set

    /** What is chosen in the shop: the shop's red, or the print on the Handheld look, which keeps colour for the games. */
    val Shop: Color get() = if (NxLook.look == AppLook.HANDHELD) Cream else SwitchRed
    val OnShop: Color get() = if (NxLook.look == AppLook.HANDHELD) OnCream else Color.White

    /** The palette of [look]; the Switch 2 and the Handheld looks' are [mode]'s, the others have colours of their own. */
    fun apply(mode: SwitchThemeMode, look: AppLook) {
        NxLook.look = look
        when (look) {
            AppLook.SWITCH2 -> apply(mode)
            AppLook.HANDHELD -> apply(Inks.of(mode == SwitchThemeMode.BLACK))
            else -> applyLook()
        }
    }

    private fun apply(inks: Inks) {
        Background = inks.shell
        Surface = inks.key
        Cream = inks.print
        OnCream = inks.onPrint
        Accent = inks.print
        Unbuilt = inks.soft
        Brand = inks.warn
        Ready = inks.good
        Building = inks.warn
        Danger = inks.bad
    }

    /** The colours of the look being drawn (Spotlight's follow the game on screen: [NxLook.tint]). */
    internal fun applyLook() {
        if (NxLook.look.plain) return
        val p = lookPalette(NxLook.look, NxLook.tint)
        Background = p.background
        Surface = p.surface
        Cream = p.action
        OnCream = p.onAction
        Accent = p.accent
        // the status colours are words as often as dots: light ones, readable on a mid-dark ground
        Unbuilt = Color(0xFFB9C4CF)
        Brand = Color(0xFFFFC078)
        Ready = Color(0xFF7BE3A0)
        Building = Color(0xFFFFD66B)
        Danger = Color(0xFFFFA8A2)
    }

    private fun apply(mode: SwitchThemeMode) {
        when (mode) {
            SwitchThemeMode.AUTO, SwitchThemeMode.WHITE -> {
                Background = Color(0xFFF2F2F2)
                Surface = Color(0xFFFFFFFF)
                Cream = SwitchRed
                Unbuilt = Color(0xFF8A8A8E)
                OnCream = Color(0xFFFFFFFF)
                Accent = Color(0xFF1A73E8)
                Brand = BrandOnWhite
                Ready = ReadyOnWhite
                Building = BuildingOnWhite
                Danger = DangerOnWhite
            }
            SwitchThemeMode.BLACK -> {
                Background = Color(0xFF1C1C1E)
                Surface = Color(0xFF2C2C2E)
                Cream = Color(0xFFFFF0D6)
                Unbuilt = Color(0xFF91949B)
                OnCream = Color(0xFF141416)
                Accent = Color(0xFF45AEF5)
                Brand = Color(0xFFFF8A00)
                Ready = Color(0xFF40D678)
                Building = Color(0xFFFFC73D)
                Danger = Color(0xFFFF6B66)
            }
        }
    }
}

/** The Material scheme for the active theme, built from the palette's current values. */
@Composable
private fun nxColors(mode: SwitchThemeMode, look: AppLook) = if (look == AppLook.HANDHELD) handheldScheme(Inks.of(mode == SwitchThemeMode.BLACK)) else if (look != AppLook.SWITCH2) lookScheme(look) else when (mode) {
    SwitchThemeMode.AUTO, SwitchThemeMode.WHITE -> lightColorScheme(
        primary = NxPalette.Cream,
        onPrimary = NxPalette.OnCream,
        secondary = NxPalette.Cream.copy(alpha = 0.16f),
        onSecondary = NxPalette.Cream,
        background = NxPalette.Background,
        onBackground = Color(0xFF111111),
        surface = NxPalette.Surface,
        onSurface = Color(0xFF111111),
        surfaceVariant = Color(0xFFE9E9EB),
        onSurfaceVariant = Color(0xFF595959),
        error = NxPalette.Danger,
        onError = Color(0xFFFFFFFF),
        outlineVariant = Color(0x1F000000),
        // menus, dialogs and sheets sit on the theme's own surfaces, never Material's default tinted ones
        // (the lavender of a stock DropdownMenu): flat white on Basic White
        surfaceTint = Color.Transparent,
        surfaceBright = NxPalette.Surface,
        surfaceDim = NxPalette.Background,
        surfaceContainerLowest = NxPalette.Surface,
        surfaceContainerLow = NxPalette.Surface,
        surfaceContainer = NxPalette.Surface,
        surfaceContainerHigh = NxPalette.Surface,
        surfaceContainerHighest = Color(0xFFE9E9EB),
    )
    SwitchThemeMode.BLACK -> darkColorScheme(
        primary = NxPalette.Cream,
        onPrimary = NxPalette.OnCream,
        secondary = NxPalette.Cream.copy(alpha = 0.16f),
        onSecondary = NxPalette.Cream,
        background = NxPalette.Background,
        onBackground = Color(0xFFF5F5F7),
        surface = NxPalette.Surface,
        onSurface = Color(0xFFF5F5F7),
        surfaceVariant = NxPalette.Surface,
        onSurfaceVariant = Color(0xFFA7A7AD),
        error = NxPalette.Danger,
        onError = Color(0xFF141416),
        outlineVariant = Color(0x15FFFFFF),
        // the same for Basic Black: its grey surface, no tint
        surfaceTint = Color.Transparent,
        surfaceBright = Color(0xFF3A3A3C),
        surfaceDim = NxPalette.Background,
        surfaceContainerLowest = NxPalette.Background,
        surfaceContainerLow = NxPalette.Surface,
        surfaceContainer = NxPalette.Surface,
        surfaceContainerHigh = NxPalette.Surface,
        surfaceContainerHighest = Color(0xFF3A3A3C),
    )
}

private val NxTypography = Typography(
    displaySmall = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 13.sp),
    bodySmall = TextStyle(fontSize = 11.sp),
    labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp),
)

/**
 * The app's theme: Basic White or Basic Black, from the player's setting — Automatic follows the phone's light or
 * dark mode, and turns with it. The palette is applied on every composition whose mode changed, so a switch in
 * Settings (or in the phone's quick settings) re-reads the whole tree at once. A [look] other than the Switch 2's
 * brings its own colours and type (Look.kt), whatever the mode.
 */
@Composable
fun NxTheme(mode: SwitchThemeMode = SwitchThemeMode.AUTO, look: AppLook = AppLook.SWITCH2, content: @Composable () -> Unit) {
    val drawn = mode.resolve(androidx.compose.foundation.isSystemInDarkTheme())
    NxThemeDrawn(drawn, look, content)
}

@Composable
private fun NxThemeDrawn(mode: SwitchThemeMode, look: AppLook, content: @Composable () -> Unit) {
    SideEffect { NxPalette.apply(mode, look) }
    val colors = nxColors(mode, look)
    val type = remember(look) { lookTypography(NxTypography, look) }
    MaterialTheme(colorScheme = colors, typography = type) {
        // 页面自己画背景（不用 Surface），默认的文字颜色在这里给足：没写 color 的 Text 才不会黑字落黑底
        // 水波纹全关：Material3 的主题波纹读 LocalRippleConfiguration，给 null 就不再画。
        // 组件自己的 ripple() 与裸 Modifier.clickable 都走这一条路（MaterialTheme 把 LocalIndication
        // 指向了那个节点），所以这一行关掉的是全 app 的波纹。
        // 为什么不要：抽屉画在跑着的游戏之上，水波纹那层按住的每一帧都要重绘整个界面层，
        // 跟游戏抢 GPU（120Hz 的屏上就是每秒 120 次）。而这层反馈本来就看不见——选中、开关
        // 都是元素自己的颜色在说话。
        CompositionLocalProvider(
            LocalContentColor provides colors.onBackground,
            LocalRippleConfiguration provides null,
            LocalInks provides Inks.of(mode == SwitchThemeMode.BLACK),
            content = content
        )
    }
}

/**
 * A panel of frosted glass: a deep translucent ground with a hairline, and from Android 12 the ground itself is
 * blurred once more behind the content (below that it is just the translucent ground — the look holds, the
 * blur is the flourish).
 */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier.clip(shape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)) {
        Box(
            Modifier
                .matchParentSize()
                .blur(if (Build.VERSION.SDK_INT >= 31) 16.dp else 0.dp, BlurredEdgeTreatment.Unbounded)
                .background(NxPalette.Surface.copy(alpha = 0.72f))
        )
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.05f), Color.Transparent))
            )
        )
        Column(Modifier.padding(contentPadding), content = content)
    }
}

/**
 * A glass sheet that fills its box (the overlays' ground)
 *
 * The ground is one flat, translucent colour. (It used to blur itself as well: a blur of a flat colour
 * changes nothing in the middle and smears the edges into a soft gradient, which read as a stain
 * around every sheet. The page behind still shows through by [alpha].)
 *
 * [alpha] is how much of the sheet's own ground shows through: the overlays that cover
 * one small thing keep the default (the page behind stays visible), a page that covers
 * everything asks for nearly opaque — otherwise what is behind it bleeds through and
 * the two pages' words collide.
 *
 * [shape] is the sheet's own shape: most sheets keep the rounded card, a drawer that
 * runs the full height of the screen rounds only the side that is not against the edge.
 *
 * The content sizes the sheet: a sheet given no height (the options popup, the activity bar) is as
 * tall as what it holds. (Drawn as a matchParentSize layer, the content gave the sheet no size, and
 * such a sheet was 0 dp tall — the screen dimmed and nothing showed.)
 */
@Composable
fun GlassSheet(
    modifier: Modifier = Modifier,
    alpha: Float = 0.78f,
    shape: Shape = RoundedCornerShape(20.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .clip(shape)
            .background(NxPalette.Surface.copy(alpha = alpha))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        content = content,
    )
}
