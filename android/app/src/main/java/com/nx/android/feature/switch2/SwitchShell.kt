package com.nx.android.feature.switch2

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.SoundEffectConstants
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.layout.WindowLayout
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.core.ui.theme.ShelfRoom
import com.nx.android.core.ui.theme.SwitchThemeMode
import com.nx.android.data.discover.DownloadProgress
import com.nx.android.domain.EnvCheck
import com.nx.android.domain.look.AppLook
import com.nx.android.feature.environment.EnvChip
import kotlinx.coroutines.launch

/** Which of the dock's four circles a tab or page is. */
enum class DockTarget { BUILDS, PORTS, COMMUNITY, SETTINGS, NONE }

/**
 * The submenus that open as sheets over the home: the dock's four pages, and the FAQ. [order] is a
 * sheet's place along the dock, so a switch from one sheet to another slides the way the dock reads.
 */
enum class SwitchSheet(val dock: DockTarget, val order: Int) {
    BUILDS(DockTarget.BUILDS, 0),
    PORTS(DockTarget.PORTS, 1),
    COMMUNITY(DockTarget.COMMUNITY, 2),
    SETTINGS(DockTarget.SETTINGS, 3),
    FAQ(DockTarget.NONE, 4),
    /** Every game on the phone, to search and pick from. */
    GAMES(DockTarget.NONE, 5),
}

/**
 * How much of the window the shell's floating chrome covers: [top] is the status bar plus the home's
 * header row, [dock] the dock with the navigation bar under it, [bottom] the dock plus the activity
 * bar when one shows. The pages draw under the chrome and pad by these instead of being clipped by it.
 */
@Immutable
data class ShellInsets(val top: Dp = 0.dp, val dock: Dp = 0.dp, val bottom: Dp = 0.dp)

/** The shell's chrome, for every page under the main screen. */
val LocalShellInsets = compositionLocalOf { ShellInsets() }

/** The shell's fixed sizes: the header row and the dock, per window shape. */
object SwitchMetrics {
    /** The header row under the status bar: the avatar and the chips. */
    fun headerRow(layout: WindowLayout): Dp = if (layout.short) 54.dp else 60.dp

    /** A dock circle's diameter. */
    fun dockCircle(layout: WindowLayout): Dp = when {
        layout.portrait -> 56.dp
        layout.short -> 50.dp
        else -> 64.dp
    }

    /**
     * The width each dock circle owns. Every slot is the same width and the circle sits in its
     * middle, so the four circles are evenly spaced whatever their labels say.
     */
    fun dockSlot(layout: WindowLayout): Dp = dockCircle(layout) + if (layout.portrait) 30.dp else 48.dp

    val DockTop = 10.dp
    val DockLabelGap = 4.dp
    val DockLabel = 18.dp
    fun dockBottom(layout: WindowLayout): Dp = if (layout.portrait) 14.dp else 10.dp

    /** The dock's height above the navigation bar. */
    fun dockBody(layout: WindowLayout): Dp =
        DockTop + dockCircle(layout) + DockLabelGap + DockLabel + dockBottom(layout)
}

/** The chrome's insets for this window: the status bar and the navigation bar are read live. */
@Composable
fun shellInsets(layout: WindowLayout, activityBar: Dp): ShellInsets {
    val density = LocalDensity.current
    val statusTop = WindowInsets.safeDrawing.only(WindowInsetsSides.Top).getTop(density)
    val navBottom = WindowInsets.navigationBars.getBottom(density)
    return with(density) {
        val dock = SwitchMetrics.dockBody(layout) + navBottom.toDp()
        ShellInsets(top = statusTop.toDp() + SwitchMetrics.headerRow(layout), dock = dock, bottom = dock + activityBar)
    }
}

// ---- the system bars ------------------------------------------------------------------------------------

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/**
 * The real status and navigation bars, drawn over the app's own flat ground: the window goes edge to
 * edge, both bars are transparent, and their icons are dark on Basic White and light on Basic Black.
 * The app no longer hides the bars: a catalog has no reason to, and the phone's own clock, Wi-Fi and
 * battery are the ones the player trusts.
 */
fun ComponentActivity.applySwitchSystemBars(dark: Boolean) {
    val clear = android.graphics.Color.TRANSPARENT
    val style = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
}

/** Keeps the system bars' icons in step with the theme while the app runs. */
@Composable
fun SwitchSystemBars(dark: Boolean) {
    val view = LocalView.current
    // again when the window changes too: folding or unfolding hands the bars back their own colours
    val window = androidx.compose.ui.platform.LocalConfiguration.current
    LaunchedEffect(dark, window) {
        (view.context.findActivity() as? ComponentActivity)?.applySwitchSystemBars(dark)
    }
}

/**
 * A page that covers the whole window (the file picker, the driver page, the logs, the game's
 * panel): its content stays clear of the system bars, and [barTint] fills the strips behind the bars
 * with the same scrim or ground the page draws, so the cover still reads as one piece edge to edge.
 */
@Composable
fun EdgeCover(barTint: Color, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
            content()
        }
        if (barTint.alpha > 0f) {
            Box(
                Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars).background(barTint)
            )
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .windowInsetsBottomHeight(WindowInsets.navigationBars).background(barTint)
            )
        }
    }
}

// ---- feel -----------------------------------------------------------------------------------------------

/** The rail's click from one card to the next: a short, crisp tick. */
fun View.switchTick() {
    performHapticFeedback(
        if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CLOCK_TICK
    )
}

/**
 * The rail moved one card: the tick, and the system's navigation sound for the way it moved — the
 * Switch gives every cursor move a sound of its own. The sound follows the phone's own "touch sounds"
 * setting and its silent mode, so it is never louder than the player asked for.
 */
fun View.switchStep(forward: Boolean, vertical: Boolean) {
    switchTick()
    playSoundEffect(
        when {
            vertical && forward -> SoundEffectConstants.NAVIGATION_DOWN
            vertical -> SoundEffectConstants.NAVIGATION_UP
            forward -> SoundEffectConstants.NAVIGATION_RIGHT
            else -> SoundEffectConstants.NAVIGATION_LEFT
        }
    )
}

/** A press on the shell's own buttons (a dock circle, Play, a sheet's Home): a tap and the system click. */
fun View.switchTap() {
    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    playSoundEffect(SoundEffectConstants.CLICK)
}

/**
 * A game launching: a firmer confirm than a tap (Android 11 and later), and the system click.
 */
fun View.switchLaunch() {
    performHapticFeedback(
        if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
    )
    playSoundEffect(SoundEffectConstants.CLICK)
}

/**
 * The panel under the dock. On the folded phone ([whole]) the games run on behind it, so it is a solid pane with a line
 * along its top (their names would read through anything thinner); on a wider window there is nothing behind it, and a
 * line inset from the sides is enough. [alpha] is how much of it shows (none while a sheet is up: the sheet's page fades
 * out by itself).
 */
fun Modifier.dockPanel(whole: Boolean, alpha: () -> Float): Modifier = drawBehind {
    val a = alpha()
    if (a <= 0.01f) return@drawBehind
    val dark = NxPalette.Background.luminance() < 0.5f
    val line = 1.dp.toPx()
    val rule = (if (dark) Color.White else Color.Black).copy(alpha = 0.13f * a)
    if (whole) {
        drawRect((if (dark) Color(0xFF2E2E32) else Color(0xFFFAFAFB)).copy(alpha = a))
        drawRect(rule, size = Size(size.width, line))
    } else {
        val inset = 44.dp.toPx()
        drawRect(rule, Offset(inset, 0f), Size(size.width - inset * 2, line))
    }
}

/**
 * The last non-null [value]: what an overlay keeps drawing while it animates out after its state has
 * already gone (the options popup, the launch splash, a sheet).
 */
@Composable
fun <T : Any> rememberLatest(value: T?): T? {
    val box = remember { arrayOfNulls<Any?>(1) }
    if (value != null) box[0] = value
    @Suppress("UNCHECKED_CAST")
    return box[0] as T?
}

/**
 * Soft edges for a scrolling region: the content fades out over [top] and [bottom] instead of being
 * cut by a hard line where it meets the chrome.
 */
fun Modifier.fadingEdges(top: Dp = 0.dp, bottom: Dp = 0.dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val t = top.toPx()
        val b = bottom.toPx()
        if (t > 0f) {
            drawRect(
                Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = 0f, endY = t),
                size = Size(size.width, t),
                blendMode = BlendMode.DstIn,
            )
        }
        if (b > 0f) {
            drawRect(
                Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = size.height - b, endY = size.height),
                topLeft = Offset(0f, size.height - b),
                size = Size(size.width, b),
                blendMode = BlendMode.DstIn,
            )
        }
    }

/**
 * The home under an open sheet: blurred (Android 12 and later) and dimmed by [progress] — 0 with no
 * sheet, 1 with one fully up. The dim is drawn outside the blurred layer, so it reaches every edge.
 */
fun Modifier.sheetBackdrop(progress: () -> Float, dim: Float): Modifier = this
    .drawWithContent {
        drawContent()
        val p = progress()
        if (p > 0.001f) drawRect(Color.Black.copy(alpha = dim * p))
    }
    .graphicsLayer {
        val r = 20.dp.toPx() * progress()
        renderEffect = if (Build.VERSION.SDK_INT >= 31 && r >= 1f) BlurEffect(r, r, TileMode.Clamp) else null
    }

// ---- the header -----------------------------------------------------------------------------------------

/**
 * The home's header row, just under the real status bar (the phone draws the clock, Wi-Fi and
 * battery itself now): the player's avatar on the left; on the right the downloads chip, the
 * environment chip and the secondary actions folded into a menu (import pack, refresh, FAQ).
 */
@Composable
fun SwitchHeader(
    downloads: () -> List<DownloadProgress>,
    onDownloads: () -> Unit,
    chip: EnvCheck.Chip,
    onChip: () -> Unit,
    menu: HomeMenuActions,
    modifier: Modifier = Modifier,
    onRomm: () -> Unit = {},
    rommReady: Boolean = false,
    onSearch: () -> Unit = {},
) {
    val layout = LocalWindowLayout.current
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .height(SwitchMetrics.headerRow(layout))
            .padding(horizontal = layout.gutter),
    ) {
        // the player's avatar: a red circle with their initial in a thin ring, where the Switch draws the profile
        Box(
            Modifier.size(44.dp).border(1.5.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.16f), CircleShape).padding(4.dp)
                .clip(CircleShape).background(NxPalette.SwitchRed),
            contentAlignment = Alignment.Center,
        ) {
            Text("G", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.weight(1f))
        SwitchDownloadsChip(downloads, onDownloads)
        // the RomM library, once a server is set up: the player's games to download
        if (rommReady) {
            val rommLabel = stringResource(R.string.romm_library)
            Box(
                Modifier.size(42.dp).clip(CircleShape).clickable(onClickLabel = rommLabel) { onRomm() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.CloudDownload, rommLabel, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onBackground)
            }
            Spacer(Modifier.width(2.dp))
        }
        // the environment chip says its word where there is room; on a narrow window its dot says it
        EnvChip(chip, onChip, compact = layout.widthDp < 720f)
        Spacer(Modifier.width(2.dp))
        SwitchHeaderButton(Icons.Filled.Search, stringResource(R.string.look_search_games), onSearch)
        Box {
            SwitchHeaderButton(Icons.Filled.MoreVert, stringResource(R.string.app_more)) { menuOpen = true }
            HomeMenu(menuOpen, { menuOpen = false }, menu)
        }
    }
}

@Composable
private fun SwitchHeaderButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(width = 44.dp, height = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onBackground) }
}

/** What the home's menu does; [onCommunity] is there where the navigation has no Community of its own. */
class HomeMenuActions(
    val look: AppLook,
    val onLook: (AppLook) -> Unit,
    val onImportPack: () -> Unit,
    val onRomm: () -> Unit,
    val onRefresh: () -> Unit,
    val onFaq: () -> Unit,
    val onCommunity: (() -> Unit)? = null,
    val onSources: (() -> Unit)? = null,
)

/** The home's menu: the other looks, the RomM library, the Peanuts engine, a refresh, importing a pack, the FAQ. */
@Composable
fun HomeMenu(open: Boolean, onDismiss: () -> Unit, actions: HomeMenuActions) {
    val ctx = LocalContext.current
    // paper on the shelf, as the menu of its order is
    val paper = actions.look == AppLook.SHELF
    val ink = if (paper) ShelfRoom.Ink else MaterialTheme.colorScheme.onSurface
    DropdownMenu(
        expanded = open, onDismissRequest = onDismiss, shape = RoundedCornerShape(12.dp),
        containerColor = if (paper) ShelfRoom.Paper else MenuDefaults.containerColor,
    ) {
        @Composable
        fun item(icon: ImageVector, label: String, onClick: () -> Unit) = DropdownMenuItem(
            text = { Text(label, color = ink) },
            leadingIcon = { Icon(icon, null, Modifier.size(20.dp), tint = ink) },
            onClick = { onDismiss(); onClick() },
        )
        // the looks first: switching between them is one tap from any page
        for (look in AppLook.entries) if (look != actions.look) {
            val icon = when (look) {
                AppLook.SPOTLIGHT -> Icons.Filled.Wallpaper
                AppLook.SHELF -> Icons.Filled.CollectionsBookmark
                AppLook.SWITCH2 -> Icons.Filled.ViewCarousel
            }
            item(icon, stringResource(R.string.look_switch_to, com.nx.android.feature.look.lookName(look))) { actions.onLook(look) }
        }
        actions.onCommunity?.let { item(Icons.Filled.People, stringResource(R.string.app_tab_community), it) }
        item(Icons.Filled.CloudDownload, stringResource(R.string.romm_library), actions.onRomm)
        actions.onSources?.let { item(Icons.Filled.Tune, stringResource(R.string.discover_sources), it) }
        // the Peanuts Native engine Marquee carries (peanuts/README.md): its own home, library and builds
        item(Icons.Filled.SportsEsports, stringResource(R.string.peanuts_open)) {
            runCatching { ctx.startActivity(dev.nxnative.android.PeanutsEmbed.open(ctx)) }
        }
        item(Icons.Filled.Add, stringResource(R.string.lib_pack_import_action), actions.onImportPack)
        item(Icons.Filled.Refresh, stringResource(R.string.app_refresh_library), actions.onRefresh)
        item(Icons.Filled.HelpOutline, stringResource(R.string.app_faq), actions.onFaq)
    }
}

/** The downloads in the header: how many, and how far along they are together. */
@Composable
private fun SwitchDownloadsChip(read: () -> List<DownloadProgress>, onClick: () -> Unit) {
    // (read here: a transfer reports four times a second, and only this chip is drawn again for it)
    val downloads = read()
    if (downloads.isEmpty()) return
    val totals = downloads.filter { it.total > 0 }
    val percent = if (totals.isEmpty()) null
    else ((totals.sumOf { it.done } * 100) / totals.sumOf { it.total }.coerceAtLeast(1)).toInt().coerceIn(0, 100)
    Row(
        Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(50)).clickable(onClick = onClick)
            .background(NxPalette.Building.copy(alpha = 0.16f)).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Filled.Download, stringResource(R.string.app_downloads), Modifier.size(16.dp), tint = NxPalette.Building)
        Text(
            if (percent != null) "${downloads.size} · $percent%" else "${downloads.size}",
            style = MaterialTheme.typography.labelLarge,
            color = NxPalette.Building,
            maxLines = 1,
        )
    }
    Spacer(Modifier.width(6.dp))
}

// ---- the dock -------------------------------------------------------------------------------------------

/**
 * The shell's dock: four circles in a row, centered — Builds, Ports, Community, Settings. It floats
 * over the home and over every sheet, with no bar behind it: the rail and the pages run on under it.
 *
 * Each circle owns a slot of the same width, so the four are evenly spaced. The circle of the open
 * sheet is lit (white, a red ring, its label under it) and a tap on it goes home; the gamepad's focused
 * circle is white, 1.15× and ringed in cyan. A press squeezes the circle and ticks.
 */
@Composable
fun SwitchDock(
    selected: DockTarget,
    dockFocus: Int,
    dockFocused: Boolean,
    mode: SwitchThemeMode,
    downloading: Boolean,
    onSelect: (DockTarget) -> Unit,
    onFocusChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val layout = LocalWindowLayout.current
    val circle = SwitchMetrics.dockCircle(layout)
    // four slots always fit: a narrow window (or a large display size) closes them up rather than lose the last
    val slot = minOf(SwitchMetrics.dockSlot(layout), (layout.width - 8.dp) / 4)
    val dark = mode == SwitchThemeMode.BLACK
    val view = LocalView.current
    val circles = listOf(
        Triple(DockTarget.BUILDS, Icons.Filled.Build, R.string.app_tab_builds),
        Triple(DockTarget.PORTS, Icons.Filled.SportsEsports, R.string.games_ports),
        Triple(DockTarget.COMMUNITY, Icons.Filled.People, R.string.app_tab_community),
        Triple(DockTarget.SETTINGS, Icons.Filled.Settings, R.string.app_tab_settings),
    )
    // each circle's icon in its own colour, as the Switch 2's home buttons are (the settings gear in the ink)
    val ink = if (dark) Color(0xFFE8E8EA) else Color(0xFF2B2B2E)
    val tints = mapOf(
        DockTarget.BUILDS to Color(0xFFF5A524),
        DockTarget.PORTS to NxPalette.SwitchRed,
        DockTarget.COMMUNITY to Color(0xFF2D8CF0),
        DockTarget.SETTINGS to ink,
    )
    Row(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
            .padding(top = SwitchMetrics.DockTop, bottom = SwitchMetrics.dockBottom(layout)),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.Top,
    ) {
        circles.forEachIndexed { index, (target, icon, label) ->
            DockCircle(
                icon = icon,
                tint = tints[target] ?: ink,
                label = stringResource(label),
                slot = slot,
                circle = circle,
                dark = dark,
                focused = dockFocused && dockFocus == index,
                chosen = target == selected,
                badge = target == DockTarget.PORTS && downloading,
                onClick = {
                    view.switchTap()
                    onFocusChange(index)
                    onSelect(target)
                },
            )
        }
    }
}

@Composable
private fun DockCircle(
    icon: ImageVector,
    tint: Color,
    label: String,
    slot: Dp,
    circle: Dp,
    dark: Boolean,
    focused: Boolean,
    chosen: Boolean,
    badge: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val lit = focused || chosen
    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.9f
            focused -> 1.15f
            chosen -> 1.06f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 700f),
        label = "dockScale",
    )
    // white circles on Basic White, graphite ones on Basic Black, a shade lighter when lit
    val fill by animateColorAsState(
        if (lit) (if (dark) Color(0xFF48484C) else Color.White) else (if (dark) Color(0xFF2E2E31) else Color.White),
        tween(160),
        label = "dockFill",
    )
    val ring by animateColorAsState(
        when {
            focused -> NxPalette.FocusCyan
            chosen -> NxPalette.SwitchRed
            else -> Color.Transparent
        },
        tween(160),
        label = "dockRing",
    )
    // every circle says what it is: a touch screen has no cursor to reveal a label, so the labels stay
    // (quiet for the others, bold for the lit one)
    val ink by animateColorAsState(
        if (lit) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
        tween(150),
        label = "dockLabel",
    )
    Column(Modifier.width(slot), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(circle).graphicsLayer { scaleX = scale; scaleY = scale }) {
            Box(
                Modifier
                    .matchParentSize()
                    .shadow(if (lit) 8.dp else 3.dp, CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(fill)
                    .border(if (focused) 3.dp else 2.5.dp, ring, CircleShape)
                    .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, label, Modifier.size(circle * 0.46f), tint = tint)
            }
            if (badge) {
                Box(
                    Modifier.align(Alignment.TopEnd).size(12.dp).clip(CircleShape)
                        .background(NxPalette.Building).border(2.dp, NxPalette.Background, CircleShape),
                )
            }
        }
        // the label never takes width from the slot: it may run wider than the slot, centered under its circle
        Text(
            label,
            style = MaterialTheme.typography.labelMedium.copy(
                shadow = Shadow(color = NxPalette.Background, blurRadius = 8f),
            ),
            fontWeight = if (lit) FontWeight.Bold else FontWeight.Normal,
            color = ink,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .padding(top = SwitchMetrics.DockLabelGap)
                .height(SwitchMetrics.DockLabel)
                .wrapContentWidth(unbounded = true),
        )
    }
}

// ---- the sheets -----------------------------------------------------------------------------------------

/** A sheet's own top bar: its colour, its name and the buttons at its end; the Home pill stands at its start. */
class SheetBar(val color: Color, val title: String, val actions: @Composable RowScope.() -> Unit)

/**
 * The submenus' sheet: it slides up over the home (which blurs and dims behind it), rides just under
 * the status bar with rounded top corners, and runs under the dock to the bottom of the window — its
 * page ends above the dock and fades out instead of stopping at a hard line.
 *
 * Moving from one submenu to another keeps the sheet and slides its page sideways, the way the dock
 * reads. The way home is everywhere: the Home pill on the sheet's grip, a drag of the grip downward, a
 * tap on the dimmed home above it, the lit dock circle, and Back.
 */
@Composable
fun SwitchSheetHost(
    sheet: SwitchSheet?,
    onHome: () -> Unit,
    /** A page whose top is a bar of its own colour (the Ports store); null: the plain grip. */
    bar: @Composable (SwitchSheet) -> SheetBar? = { null },
    underlay: @Composable BoxScope.(SwitchSheet) -> Unit = {},
    content: @Composable (SwitchSheet) -> Unit,
) {
    val layout = LocalWindowLayout.current
    val shell = LocalShellInsets.current
    val shown = rememberLatest(sheet)
    val holder = rememberSaveableStateHolder()
    AnimatedVisibility(
        visible = sheet != null,
        modifier = Modifier.fillMaxSize(),
        enter = slideInVertically(
            spring(dampingRatio = 0.86f, stiffness = 380f, visibilityThreshold = IntOffset.VisibilityThreshold)
        ) { it } + fadeIn(tween(140)),
        exit = slideOutVertically(tween(240, easing = FastOutLinearInEasing)) { it } +
            fadeOut(tween(200, delayMillis = 60)),
    ) {
        val page = shown ?: return@AnimatedVisibility
        val density = LocalDensity.current
        val view = LocalView.current
        val scope = rememberCoroutineScope()
        val statusTop = WindowInsets.safeDrawing.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()
        val shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        val ground by animateColorAsState(
            if (page == SwitchSheet.SETTINGS || page == SwitchSheet.FAQ) NxPalette.Surface else NxPalette.Background,
            tween(200),
            label = "sheetGround",
        )
        var dragPx by remember { mutableFloatStateOf(0f) }
        val dismissPx = with(density) { 140.dp.toPx() }
        val dragState = rememberDraggableState { delta -> dragPx = (dragPx + delta).coerceAtLeast(0f) }
        Box(
            Modifier
                .fillMaxSize()
                .padding(top = statusTop + if (layout.portrait) 10.dp else 8.dp)
                .graphicsLayer { translationY = dragPx }
                .shadow(18.dp, shape, clip = false)
                .clip(shape)
                .background(ground)
                // the sheet keeps its touches: nothing it does not handle falls through to the home under it
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
        ) {
            underlay(page)
            Column(Modifier.fillMaxSize()) {
                SheetGrip(
                    title = when (page) {
                        SwitchSheet.BUILDS -> stringResource(R.string.app_tab_builds)
                        SwitchSheet.COMMUNITY -> stringResource(R.string.app_tab_community)
                        SwitchSheet.GAMES -> stringResource(R.string.look_every_game)
                        SwitchSheet.SETTINGS -> stringResource(R.string.app_tab_settings)
                        SwitchSheet.FAQ -> stringResource(R.string.app_faq)
                        // the Ports store has a bar of its own
                        SwitchSheet.PORTS -> null
                    },
                    onHome = { view.switchTap(); onHome() },
                    bar = bar(page),
                    modifier = Modifier.draggable(
                        state = dragState,
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity ->
                            if (dragPx > dismissPx || velocity > 1800f) {
                                onHome()
                            } else {
                                scope.launch {
                                    animate(dragPx, 0f, velocity, spring(dampingRatio = 0.8f, stiffness = 520f)) { value, _ ->
                                        dragPx = value
                                    }
                                }
                            }
                        },
                    ),
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(bottom = shell.bottom)
                        .fadingEdges(bottom = 20.dp)
                ) {
                    AnimatedContent(
                        targetState = page,
                        transitionSpec = {
                            val dir = if (targetState.order >= initialState.order) 1 else -1
                            (slideInHorizontally(
                                spring(dampingRatio = 0.9f, stiffness = 520f, visibilityThreshold = IntOffset.VisibilityThreshold)
                            ) { w -> dir * w / 5 } + fadeIn(tween(200, delayMillis = 50)))
                                .togetherWith(
                                    slideOutHorizontally(tween(180, easing = FastOutLinearInEasing)) { w -> -dir * w / 5 } +
                                        fadeOut(tween(140))
                                )
                        },
                        label = "sheetPage",
                    ) { key ->
                        holder.SaveableStateProvider(key.name) { content(key) }
                    }
                }
            }
        }
    }
}

/**
 * The sheet's grip: the drag handle, the Home pill that takes the player back to the rail, and the
 * page's name when the page has no title bar of its own.
 */
@Composable
private fun SheetGrip(title: String?, onHome: () -> Unit, modifier: Modifier = Modifier, bar: SheetBar? = null) {
    val ink = if (bar != null) Color.White else MaterialTheme.colorScheme.onBackground
    val ground = if (bar != null) Modifier.background(bar.color) else Modifier
    Box(modifier.fillMaxWidth().then(ground).height(if (bar != null) 58.dp else 52.dp)) {
        Box(
            Modifier.align(Alignment.TopCenter).padding(top = 8.dp).size(width = 38.dp, height = 5.dp)
                .clip(RoundedCornerShape(50)).background(ink.copy(alpha = 0.2f)),
        )
        Row(
            Modifier
                .align(Alignment.CenterStart)
                .padding(start = 14.dp, top = 6.dp)
                .clip(RoundedCornerShape(50))
                .background(ink.copy(alpha = if (bar != null) 0.2f else 0.07f))
                .clickable(role = Role.Button, onClick = onHome)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Home, null, Modifier.size(17.dp), tint = ink)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.home_go_home), style = MaterialTheme.typography.labelLarge, color = ink)
        }
        if (bar != null) {
            Row(
                Modifier.align(Alignment.CenterEnd).padding(end = 6.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = bar.actions,
            )
        }
        val name = bar?.title ?: title
        // the bar's name sits between the Home pill and the actions: only where there is room for it
        if (name != null && (bar == null || LocalWindowLayout.current.widthDp >= 440f)) {
            Text(
                name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = ink,
                maxLines = 1,
                modifier = Modifier.align(Alignment.Center).padding(top = 6.dp),
            )
        }
    }
}
