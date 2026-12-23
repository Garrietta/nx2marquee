package com.nx.android.feature.switch2

import android.os.Build
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.components.CoverImage
import com.nx.android.core.image.Pictures
import com.nx.android.core.ui.components.loadCover
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.layout.WindowLayout
import com.nx.android.core.ui.nav.NavKey
import com.nx.android.core.ui.nav.OnNavKey
import com.nx.android.core.ui.theme.GlassSheet
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.domain.catalog.GameSystems
import com.nx.android.domain.catalog.GameItem
import com.nx.android.feature.games.GamesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** The Switch 2 case's footprint: 104 × 170 mm, about 1:1.63. The cards keep it in both postures. */
private const val CARD_RATIO = 170f / 104f

/** The case's corner radius, as a share of its short side. */
private const val CASE_CORNER = 0.045f

/** The case's red banner, as a share of the upright case's height: a thin band, red used sparingly. */
private const val BANNER_SHARE = 0.045f

/** The focused card's zoom. */
private const val FOCUS_SCALE = 1.06f

/** The focused card's title sits in this strip above the card's top-left edge. */
private val TITLE_H = 26.dp

/** The shelf's focus panel under the rail (Play, Options, the game's system and when it was played). */
private val PANEL_H = 56.dp
private val PANEL_GAP = 8.dp

/** Room above and below the cards inside the rail, for the zoom and the ring to grow into. */
private val RAIL_PAD = 20.dp

/** The focus halo: a red ring [RING_GAP] off the card's outline, [RING_WIDTH] wide, in a soft red glow [GLOW] wide. */
private val RING_GAP = 3.dp
private val RING_WIDTH = 3.5.dp
private val GLOW = 12.dp

/** The halo's two reds: the Switch's own and a lighter one the ring breathes towards. */
private val HaloRed = Color(0xFFE60012)
private val HaloRedLight = Color(0xFFFF4757)

/** The Switch 2's focus ring: a sweep of cyan, blue, violet and pink that turns slowly around the card. */
private val SweepColors = intArrayOf(
    0xFF19D3F5.toInt(), 0xFF3C7BFF.toInt(), 0xFF9A5CF5.toInt(), 0xFFF75CB0.toInt(), 0xFF19D3F5.toInt(),
)

/** Whether the rail's focus ring is the Switch 2's colour sweep (else the red halo); Settings > About. */
val LocalSweepFocus = androidx.compose.runtime.staticCompositionLocalOf { true }

/** The icon tiles' corner: a squircle (a superellipse of this power), as on the Switch home and SwitchUNative. */
private const val SQUIRCLE_POWER = 4.6

/** The long side a rail cover is decoded at, and the size an app icon is drawn at. */
private const val ART_PX = 720
private const val ICON_PX = 288

/**
 * Whether the rail runs top to bottom: on the folded phone's cover screen held upright (a narrow,
 * upright window), a column of wide cards suits one thumb — every other window has the shelf.
 */
fun railVertical(layout: WindowLayout): Boolean = layout.portrait && layout.widthDp < 600f

/**
 * The game case's silhouette. It is the one outline the card is clipped to, the red banner is drawn
 * inside, and the focus ring is traced around — so the ring follows the card's own corners exactly,
 * in both postures and at every zoom.
 */
private object GameCaseShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = min(size.width, size.height) * CASE_CORNER
        return Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r, r)))
    }
}

/**
 * The icon tiles' squircle: a superellipse, smoother at the corners than a rounded rectangle, the shape
 * the Switch home's icons (and SwitchUNative's) have. The halo follows it like the case's outline.
 */
private object SquircleShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val a = size.width / 2f
        val b = size.height / 2f
        val path = Path()
        val steps = 96
        for (i in 0..steps) {
            val t = 2.0 * Math.PI * i / steps
            val c = Math.cos(t)
            val s = Math.sin(t)
            val x = a + a * Math.signum(c) * Math.pow(Math.abs(c), 2.0 / SQUIRCLE_POWER)
            val y = b + b * Math.signum(s) * Math.pow(Math.abs(s), 2.0 / SQUIRCLE_POWER)
            if (i == 0) path.moveTo(x.toFloat(), y.toFloat()) else path.lineTo(x.toFloat(), y.toFloat())
        }
        path.close()
        return Outline.Generic(path)
    }
}

/**
 * The Switch home's game rail: the player's games as game-box cards, most-recent first, in the
 * physical case's ratio, the "All Ports" card last.
 *
 * The shelf, on the unfolded screen: a row of upright cases sized to the window — about 2.6 across
 * held upright, 3.9 on its side — with the focused game's panel under it (Play, Options, its system,
 * when it was last played), the whole block centered between the header and the dock.
 *
 * The stack, on the cover screen held upright ([vertical]): the same upright cases in a column down
 * the left side, the focused one at the top with its name, system, last play, Play and Options
 * floating beside it; the next case peeks below.
 *
 * Either way the rail moves a card at a time: a drag carries it, a release snaps the nearest card to
 * the leading edge (a flick moves a few, never a free glide), the card at the edge becomes the focused
 * one, and every change of card ticks (a haptic tick and the system's navigation sound). A tap on the
 * focused card launches it; a tap on another one brings it to the edge; a long press, the panel's
 * Options or the gamepad's Start open its options.
 */
@Composable
fun SwitchRail(
    viewModel: GamesViewModel,
    focusedIndex: Int,
    onFocusChange: (Int) -> Unit,
    railFocused: Boolean,
    vertical: Boolean,
    onLaunch: (GameItem) -> Unit,
    onOpenPorts: () -> Unit,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val entries = RecentPlays.rememberEntries(viewModel.items)
    val lastIndex = (entries.size - 1).coerceAtLeast(0)
    val focusIdx = focusedIndex.coerceIn(0, lastIndex)
    // a fresh scroll state per direction, opened at the focused card (an offset down the column means
    // nothing to the row)
    val listState = rememberSaveable(vertical, saver = LazyListState.Saver) { LazyListState(focusIdx) }
    val flinging = remember { mutableStateOf(false) }
    val dragged = listState.interactionSource.collectIsDraggedAsState()
    val flickPx = with(density) { 400.dp.toPx() }
    val fling = remember(listState, flickPx) { TileSnapFling(listState, flickPx, maxTiles = 4, flinging = flinging) }
    val onFocus by rememberUpdatedState(onFocusChange)

    // the card at the leading edge is the focused one while the finger (or its fling) moves the rail,
    // and every change of card ticks — the dpad's moves tick on the way too
    LaunchedEffect(listState) {
        var last = listState.anchorIndex()
        snapshotFlow { listState.anchorIndex() }
            .distinctUntilChanged()
            .drop(1)
            .collect { index ->
                if (listState.isScrollInProgress) view.switchStep(forward = index > last, vertical = vertical)
                last = index
                if (dragged.value || flinging.value) onFocus(index)
            }
    }

    // the gamepad: Confirm launches the focused card, Start opens its options (the shell's arrow
    // handler moves the focus; these live here, where the rail is)
    OnNavKey(enabled = railFocused) { key ->
        val entry = entries.getOrNull(focusIdx)
        when (key) {
            NavKey.Confirm -> when (entry) {
                is RecentPlays.RailEntry.Game -> onLaunch(entry.item)
                RecentPlays.RailEntry.AllPorts -> onOpenPorts()
                null -> {}
            }
            NavKey.Menu -> if (entry is RecentPlays.RailEntry.Game) viewModel.optionsKey = entry.item.key
            else -> {}
        }
    }
    val userScroll = { dragged.value || flinging.value }
    // the player's tiles (Settings > About): upright game boxes, or square icons with the squircle's corners
    val icons = viewModel.iconTiles
    androidx.compose.runtime.CompositionLocalProvider(LocalSweepFocus provides viewModel.sweepFocus) {
        if (vertical) {
            StackRail(viewModel, entries, listState, fling, focusIdx, railFocused, onFocusChange, onLaunch, onOpenPorts, userScroll, icons)
        } else {
            ShelfRail(viewModel, entries, listState, fling, focusIdx, railFocused, onFocusChange, onLaunch, onOpenPorts, userScroll, icons)
        }
    }
}

internal fun keyOf(entry: RecentPlays.RailEntry): String = when (entry) {
    is RecentPlays.RailEntry.Game -> entry.item.key
    RecentPlays.RailEntry.AllPorts -> "all-ports"
}

/**
 * The shelf: one row of upright cases, the focus panel under it, the block centered in the room
 * between the header and the dock. The cards are as large as the room allows and no larger than the
 * row's share of the width, so the next cards always peek in from the right — the row tells the
 * player it scrolls.
 */
@Composable
private fun ShelfRail(
    viewModel: GamesViewModel,
    entries: List<RecentPlays.RailEntry>,
    listState: LazyListState,
    fling: FlingBehavior,
    focusIdx: Int,
    railFocused: Boolean,
    onFocusChange: (Int) -> Unit,
    onLaunch: (GameItem) -> Unit,
    onOpenPorts: () -> Unit,
    userScroll: () -> Boolean,
    icons: Boolean,
) {
    val layout = LocalWindowLayout.current
    val shell = LocalShellInsets.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val sides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal).asPaddingValues()
    val insetStart = sides.calculateStartPadding(direction)
    val insetEnd = sides.calculateEndPadding(direction)
    BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = shell.dock)) {
        val narrow = maxWidth < 600.dp
        val gap = if (narrow) 16.dp else 22.dp
        val lead = layout.gutter + 6.dp + insetStart
        // how many cards the row shows: the cover screen ~1.75, the unfolded screen upright ~2.6,
        // on its side ~3.9 — the games stay the biggest things on the screen
        // (the square icons: a few more across, still larger than the Switch home's own)
        val perRow = when {
            narrow -> if (icons) 2.1f else 1.75f
            maxWidth < 840.dp -> if (icons) 3.1f else 2.6f
            maxWidth < 1200.dp -> if (icons) 4.4f else 3.9f
            else -> if (icons) 5.6f else 5f
        }
        val ratio = if (icons) 1f else CARD_RATIO
        val byWidth = (maxWidth - lead) / perRow - gap
        val byHeight = (maxHeight - TITLE_H - RAIL_PAD * 2 - PANEL_GAP - PANEL_H - 16.dp) / ratio
        val cardW = minOf(byWidth, byHeight).coerceAtLeast(96.dp)
        val cardH = cardW * ratio
        val railH = TITLE_H + cardH + RAIL_PAD * 2
        val blockH = railH + PANEL_GAP + PANEL_H
        val top = ((maxHeight - blockH) / 2).coerceAtLeast(0.dp)
        // room after the last card, so it too can come to the leading edge
        val trail = maxOf(maxWidth - lead - cardW, lead)
        val stepPx = with(density) { (cardW + gap).toPx() }
        FocusFollower(listState, focusIdx, entries.size, stepPx, userScroll)
        Column(Modifier.fillMaxSize().padding(top = top)) {
            LazyRow(
                state = listState,
                modifier = Modifier.fillMaxWidth().height(railH),
                contentPadding = PaddingValues(start = lead, end = trail, top = RAIL_PAD, bottom = RAIL_PAD),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.Top,
                flingBehavior = fling,
            ) {
                itemsIndexed(entries, key = { _, entry -> keyOf(entry) }) { index, entry ->
                    RailCard(
                        viewModel, entry, index, focusIdx, railFocused,
                        cardW = cardW, cardH = cardH,
                        onFocusChange = onFocusChange, onLaunch = onLaunch, onOpenPorts = onOpenPorts,
                        icons = icons,
                    )
                }
            }
            Spacer(Modifier.height(PANEL_GAP))
            FocusPanel(
                viewModel = viewModel,
                entry = entries.getOrNull(focusIdx),
                start = lead,
                end = layout.gutter + insetEnd,
                onLaunch = onLaunch,
                onOpenPorts = onOpenPorts,
            )
        }
    }
}

/**
 * The stack (the cover screen held upright): a column of the same upright cases as the shelf's — the
 * banner across the top, each only as wide as the box — down the left side, the focused one at the
 * top and the next peeking below, the column running on under the dock. The focused game's words and
 * buttons float on the background to the right of its case and fill in as it comes up to the top.
 */
@Composable
private fun StackRail(
    viewModel: GamesViewModel,
    entries: List<RecentPlays.RailEntry>,
    listState: LazyListState,
    fling: FlingBehavior,
    focusIdx: Int,
    railFocused: Boolean,
    onFocusChange: (Int) -> Unit,
    onLaunch: (GameItem) -> Unit,
    onOpenPorts: () -> Unit,
    userScroll: () -> Boolean,
    icons: Boolean,
) {
    val layout = LocalWindowLayout.current
    val shell = LocalShellInsets.current
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // the zoom and the ring grow into the left margin and the gap beside the case
        val start = layout.gutter + 8.dp
        val end = layout.gutter
        val gap = 20.dp
        val top = 22.dp
        // a little under half the width, and short enough that the next case shows under the focused one
        val ratio = if (icons) 1f else CARD_RATIO
        val byWidth = (maxWidth - start - end) * (if (icons) 0.44f else 0.46f)
        val byHeight = (maxHeight - top - 120.dp) / ratio
        val cardW = minOf(byWidth, byHeight).coerceAtLeast(96.dp)
        val cardH = cardW * ratio
        // room after the last case, so it too can come up to the top (and clear the dock)
        val trail = maxOf(maxHeight - top - cardH, shell.bottom + 16.dp)
        val stepPx = with(density) { (cardH + gap).toPx() }
        FocusFollower(listState, focusIdx, entries.size, stepPx, userScroll)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().fadingEdges(top = 16.dp),
            contentPadding = PaddingValues(top = top, bottom = trail),
            verticalArrangement = Arrangement.spacedBy(gap),
            flingBehavior = fling,
        ) {
            itemsIndexed(entries, key = { _, entry -> keyOf(entry) }) { index, entry ->
                val focused = railFocused && index == focusIdx
                Row(Modifier.fillMaxWidth().padding(start = start, end = end)) {
                    RailCard(
                        viewModel, entry, index, focusIdx, railFocused, cardW, cardH,
                        onFocusChange, onLaunch, onOpenPorts, titleAbove = false, icons = icons,
                    )
                    // clear of the focused case's zoom and its ring
                    Spacer(Modifier.width(26.dp))
                    FloatingInfo(viewModel, entry, focused, cardH, onLaunch, onOpenPorts)
                }
            }
        }
    }
}

/**
 * The focused case's words and buttons, floating on the background beside it: the name, the system in
 * small capitals and the last play at the top, Play and Options level with the case's foot. They fade
 * and slide in as the case becomes the focused one (at the top of the stack) and out as it leaves; the
 * room stays, so nothing moves.
 */
@Composable
private fun RowScope.FloatingInfo(
    viewModel: GamesViewModel,
    entry: RecentPlays.RailEntry,
    focused: Boolean,
    cardH: Dp,
    onLaunch: (GameItem) -> Unit,
    onOpenPorts: () -> Unit,
) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val shown by animateFloatAsState(if (focused) 1f else 0f, tween(if (focused) 220 else 120), label = "floatingInfo")
    BoxWithConstraints(
        Modifier
            .weight(1f)
            .height(cardH)
            .graphicsLayer {
                alpha = shown
                translationX = (1f - shown) * with(density) { (-16).dp.toPx() }
            },
    ) {
        if (shown < 0.01f) return@BoxWithConstraints
        val ink = MaterialTheme.colorScheme.onBackground
        val titleSize = (maxWidth.value / 10f).coerceIn(17f, 24f)
        Column(Modifier.fillMaxSize().padding(top = TITLE_H / 4)) {
            val title: String
            val system: String?
            val note: String?
            when (entry) {
                is RecentPlays.RailEntry.Game -> {
                    title = entry.item.title
                    system = railGroupName(entry.item).uppercase()
                    note = RecentPlays.playedAt(ctx, entry.item.key)?.let { at ->
                        stringResource(
                            R.string.home_played,
                            DateUtils.getRelativeTimeSpanString(at, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(),
                        )
                    }
                }
                RecentPlays.RailEntry.AllPorts -> {
                    title = stringResource(R.string.home_all_ports)
                    system = null
                    note = stringResource(R.string.home_all_ports_note)
                }
            }
            Text(
                title, color = ink, fontSize = titleSize.sp, fontWeight = FontWeight.Bold,
                maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = (titleSize * 1.18f).sp,
            )
            if (system != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    system, color = ink.copy(alpha = 0.55f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (note != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    note, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.weight(1f))
            // the buttons answer only on the focused case (not while they fade out)
            Row(verticalAlignment = Alignment.CenterVertically) {
                when (entry) {
                    is RecentPlays.RailEntry.Game -> {
                        val item = entry.item
                        PanelPill(
                            icon = if (item is GameItem.Built) Icons.Filled.GridView else Icons.Filled.PlayArrow,
                            label = stringResource(if (item is GameItem.Built) R.string.home_open else R.string.games_play),
                        ) { if (focused) onLaunch(item) }
                        Spacer(Modifier.width(8.dp))
                        PanelRound(Icons.Filled.MoreHoriz, stringResource(R.string.home_options)) {
                            if (focused) viewModel.optionsKey = item.key
                        }
                    }
                    RecentPlays.RailEntry.AllPorts -> PanelPill(
                        icon = Icons.Filled.GridView, label = stringResource(R.string.home_open),
                    ) { if (focused) onOpenPorts() }
                }
            }
        }
    }
}

/**
 * The focused game's panel under the shelf, in the thumb's reach: Play (the main action, in the
 * theme's red), Options (what the long press opens, now where it can be seen), and one line on the
 * game — its system, and when it was last played. It crossfades as the focus moves.
 */
@Composable
private fun FocusPanel(
    viewModel: GamesViewModel,
    entry: RecentPlays.RailEntry?,
    start: Dp,
    end: Dp,
    onLaunch: (GameItem) -> Unit,
    onOpenPorts: () -> Unit,
) {
    val ctx = LocalContext.current
    AnimatedContent(
        targetState = entry,
        contentKey = { it?.let(::keyOf) },
        transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(100)) },
        label = "focusPanel",
        modifier = Modifier.fillMaxWidth().height(PANEL_H),
    ) { shown ->
        Row(
            Modifier.fillMaxSize().padding(start = start, end = end),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (shown) {
                is RecentPlays.RailEntry.Game -> {
                    val item = shown.item
                    PanelPill(
                        icon = if (item is GameItem.Built) Icons.Filled.GridView else Icons.Filled.PlayArrow,
                        label = stringResource(if (item is GameItem.Built) R.string.home_open else R.string.games_play),
                    ) { onLaunch(item) }
                    Spacer(Modifier.width(10.dp))
                    PanelRound(Icons.Filled.MoreHoriz, stringResource(R.string.home_options)) {
                        viewModel.optionsKey = item.key
                    }
                    Spacer(Modifier.width(14.dp))
                    val played = RecentPlays.playedAt(ctx, item.key)?.let { at ->
                        stringResource(
                            R.string.home_played,
                            DateUtils.getRelativeTimeSpanString(at, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(),
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            railGroupName(item), style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (played != null) {
                            Text(
                                played, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                RecentPlays.RailEntry.AllPorts -> {
                    PanelPill(icon = Icons.Filled.GridView, label = stringResource(R.string.home_open)) { onOpenPorts() }
                    Spacer(Modifier.width(14.dp))
                    Text(
                        stringResource(R.string.home_all_ports_note), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                }
                null -> {}
            }
        }
    }
}

/** The panel's main action: a pill in the theme's action colour (Nintendo red on Basic White). */
@Composable
private fun PanelPill(icon: ImageVector, label: String, onClick: () -> Unit) {
    val view = LocalView.current
    Row(
        Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(50))
            .background(NxPalette.Cream)
            .clickable(role = Role.Button) { view.switchTap(); onClick() }
            .padding(start = 16.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = NxPalette.OnCream)
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = NxPalette.OnCream)
    }
}

/** The panel's round secondary button. */
@Composable
private fun PanelRound(icon: ImageVector, label: String, onClick: () -> Unit) {
    val view = LocalView.current
    val ink = MaterialTheme.colorScheme.onBackground
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(ink.copy(alpha = 0.08f))
            .clickable(role = Role.Button, onClickLabel = label) { view.switchTap(); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, Modifier.size(24.dp), tint = ink)
    }
}

/**
 * Brings the focused card to the rail's leading edge when the focus moves by itself (the dpad, a tap
 * on another card, a game moved to the front) — with a quick critically damped spring, no overshoot.
 * While the finger leads, the rail is left alone: the focus follows the rail then, not the other way.
 */
@Composable
internal fun FocusFollower(state: LazyListState, focusIdx: Int, count: Int, stepPx: Float, userScroll: () -> Boolean) {
    LaunchedEffect(state, focusIdx, count, stepPx) {
        // measured from the laid-out rail, a frame after the change (a launched game has just moved to
        // the front, and the rail has to have re-laid itself out first); a second pass corrects what a
        // re-layout during the first one moved
        repeat(2) {
            withFrameNanos { }
            if (userScroll()) return@LaunchedEffect
            val pos = state.anchorPosition() ?: return@LaunchedEffect
            val step = state.anchorStep() ?: return@LaunchedEffect
            val distance = (focusIdx - pos) * step
            if (abs(distance) < 1f) return@LaunchedEffect
            state.animateScrollBy(distance, spring(dampingRatio = 1f, stiffness = 420f))
        }
    }
}

/** The card closest to the leading edge, as a fractional index (2.5 = halfway from card 2 to 3). */
private fun LazyListState.anchorPosition(): Float? {
    val info = layoutInfo
    val nearest = info.visibleItemsInfo.minByOrNull { abs(it.offset) } ?: return null
    val step = (nearest.size + info.mainAxisItemSpacing).coerceAtLeast(1)
    return nearest.index - nearest.offset.toFloat() / step
}

/** One card's step along the rail: its size and the gap after it. */
private fun LazyListState.anchorStep(): Float? {
    val info = layoutInfo
    val nearest = info.visibleItemsInfo.firstOrNull() ?: return null
    return (nearest.size + info.mainAxisItemSpacing).coerceAtLeast(1).toFloat()
}

/** The card at the leading edge. */
internal fun LazyListState.anchorIndex(): Int {
    val last = (layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
    return anchorPosition()?.roundToInt()?.coerceIn(0, last) ?: firstVisibleItemIndex
}

/**
 * The rail's fling: never a free glide. A slow release settles on the nearest card; a flick moves on
 * by a whole number of cards — one for a soft flick, up to [maxTiles] for a hard one — and lands with a
 * critically damped spring, so each card passes the edge once (and ticks once).
 */
internal class TileSnapFling(
    private val state: LazyListState,
    private val flickVelocity: Float,
    private val maxTiles: Int,
    private val flinging: MutableState<Boolean>,
) : FlingBehavior {
    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        val pos = state.anchorPosition() ?: return initialVelocity
        val step = state.anchorStep() ?: return initialVelocity
        val last = (state.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
        val target = if (abs(initialVelocity) < flickVelocity) {
            pos.roundToInt()
        } else {
            // how far a free fling would have carried the rail, in cards (an exponential decay's reach)
            val reach = (abs(initialVelocity) / 4.2f / step).roundToInt().coerceIn(1, maxTiles)
            if (initialVelocity > 0f) floor(pos + 0.02f).toInt() + reach else ceil(pos - 0.02f).toInt() - reach
        }.coerceIn(0, last)
        val distance = (target - pos) * step
        if (abs(distance) < 0.5f) return 0f
        // the release's speed carries into the landing, but never so much that it overshoots the card
        val omega = sqrt(STIFFNESS)
        val cap = abs(distance) * omega
        val velocity = if (initialVelocity * distance > 0f) initialVelocity.coerceIn(-cap, cap) else 0f
        flinging.value = true
        try {
            var applied = 0f
            AnimationState(initialValue = 0f, initialVelocity = velocity)
                .animateTo(distance, spring(dampingRatio = 1f, stiffness = STIFFNESS)) {
                    val delta = value - applied
                    val consumed = scrollBy(delta)
                    applied += delta
                    if (abs(consumed - delta) > 0.5f) cancelAnimation()   // the rail's end
                }
        } finally {
            flinging.value = false
        }
        return 0f
    }

    private companion object {
        const val STIFFNESS = 380f
    }
}

/** One entry of the rail, as its card. */
@Composable
private fun RailCard(
    viewModel: GamesViewModel,
    entry: RecentPlays.RailEntry,
    index: Int,
    focusIdx: Int,
    railFocused: Boolean,
    cardW: Dp,
    cardH: Dp,
    onFocusChange: (Int) -> Unit,
    onLaunch: (GameItem) -> Unit,
    onOpenPorts: () -> Unit,
    titleAbove: Boolean = true,
    icons: Boolean = false,
) {
    val focused = railFocused && index == focusIdx
    val playLabel = stringResource(R.string.games_play)
    val optionsLabel = stringResource(R.string.home_options)
    when (entry) {
        is RecentPlays.RailEntry.Game -> GameBoxFrame(
            title = entry.item.title, focused = focused, cardW = cardW, cardH = cardH, titleAbove = titleAbove,
            onClickLabel = playLabel, onLongClickLabel = optionsLabel,
            onClick = { if (focused) onLaunch(entry.item) else onFocusChange(index) },
            onLongClick = { onFocusChange(index); viewModel.optionsKey = entry.item.key },
            icons = icons,
        ) { GameFace(viewModel, entry.item, cardW, cardH, icons) }
        RecentPlays.RailEntry.AllPorts -> GameBoxFrame(
            title = stringResource(R.string.home_all_ports), focused = focused,
            cardW = cardW, cardH = cardH, titleAbove = titleAbove, icons = icons,
            onClickLabel = stringResource(R.string.home_open), onLongClickLabel = null,
            onClick = { if (focused) onOpenPorts() else onFocusChange(index) },
            onLongClick = null,
        ) { AllPortsFace() }
    }
}

/**
 * One rail item: the title above the card's top-left edge (only while focused, its space always
 * reserved so the rail never shifts) and the case itself — zoomed with a FastOutSlowIn ease while
 * focused, squeezed a touch while pressed, the focus ring (the Switch 2's turning colour sweep, or the red halo) in
 * a soft glow traced around its own outline.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GameBoxFrame(
    title: String,
    focused: Boolean,
    cardW: Dp,
    cardH: Dp,
    onClickLabel: String?,
    onLongClickLabel: String?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    titleAbove: Boolean = true,
    icons: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape: Shape = if (icons) SquircleShape else GameCaseShape
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val zoom = animateFloatAsState(if (focused) FOCUS_SCALE else 1f, tween(180, easing = FastOutSlowInEasing), label = "focusZoom")
    val press = animateFloatAsState(if (pressed) 0.97f else 1f, spring(dampingRatio = 0.6f, stiffness = 800f), label = "press")
    val shown = animateFloatAsState(if (focused) 1f else 0f, tween(160), label = "focusShown")
    val pulse = if (focused) focusPulse() else null
    val sweep = LocalSweepFocus.current
    val spin = if (focused && sweep) focusSpin() else null
    val density = LocalDensity.current
    val wPx = with(density) { cardW.toPx() }
    val hPx = with(density) { cardH.toPx() }
    val hairline = MaterialTheme.colorScheme.outlineVariant
    Column(Modifier.width(cardW)) {
        // the title rides the zoom: it stays just above the zoomed card's top-left corner (the stack's
        // wide cards carry their name inside)
        if (titleAbove) Text(
            title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = if (sweep) FontWeight.SemiBold else FontWeight.Bold,
                fontSize = if (cardW < 240.dp) 16.sp else 19.sp,
            ),
            // the Switch 2 names the focused game in its blue
            color = if (sweep) NxPalette.Accent else MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .height(TITLE_H)
                .graphicsLayer {
                    val grow = zoom.value * press.value - 1f
                    translationX = -grow * wPx / 2f
                    translationY = -grow * hPx / 2f
                    alpha = shown.value
                },
        )
        Box(
            Modifier
                .size(cardW, cardH)
                .graphicsLayer {
                    val s = zoom.value * press.value
                    scaleX = s
                    scaleY = s
                }
                .caseOutline(
                    shape = shape,
                    hairline = hairline,
                    ring = {
                        val p = pulse?.value ?: 0f
                        if (sweep) Color.White.copy(alpha = shown.value)
                        else lerp(HaloRed, HaloRedLight, p).copy(alpha = shown.value * (0.8f + 0.2f * p))
                    },
                    glow = {
                        val p = pulse?.value ?: 0f
                        shown.value * (if (sweep) 0.32f + 0.12f * p else 0.38f + 0.22f * p)
                    },
                    sweep = sweep,
                    spin = { spin?.value ?: 0f },
                )
                .clip(shape)
                .background(NxPalette.Surface)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClickLabel = onClickLabel,
                    onLongClickLabel = onLongClickLabel,
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
            content = content,
        )
    }
}

/** The colour sweep's slow turn (0 → 1, one turn in eight seconds). */
@Composable
private fun focusSpin(): State<Float> =
    rememberInfiniteTransition(label = "focusSpin").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(8000, easing = androidx.compose.animation.core.LinearEasing), RepeatMode.Restart),
        label = "spin",
    )

/** The focus ring's slow pulse (0 → 1 → 0, about two seconds a cycle). */
@Composable
private fun focusPulse(): State<Float> =
    rememberInfiniteTransition(label = "focusPulse").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )

/**
 * The case's hairline and its focus ring. The ring is the case's own outline pushed out by
 * [RING_GAP]: the outline is stroked wide, then everything within [RING_GAP] of it (and inside it) is
 * cleared — an exact offset of whatever shape the case has, corners and all.
 */
private fun Modifier.caseOutline(
    shape: Shape,
    hairline: Color,
    ring: () -> Color,
    glow: () -> Float = { 0f },
    sweep: Boolean = false,
    spin: () -> Float = { 0f },
): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val path = Path().apply { addOutline(outline) }
    val gap = RING_GAP.toPx()
    val width = RING_WIDTH.toPx()
    val reach = gap + width + 2f
    val bounds = Rect(-reach, -reach, size.width + reach, size.height + reach)
    val outer = Stroke(width = 2f * (gap + width), join = StrokeJoin.Round)
    val inner = Stroke(width = 2f * gap, join = StrokeJoin.Round)
    val hair = Stroke(width = 1.dp.toPx())
    val layer = Paint()
    // the halo's glow: the outline stroked wide in red and blurred, drawn under the card
    val glowPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 2f * (gap + width) + GLOW.toPx() * 0.6f
        strokeJoin = android.graphics.Paint.Join.ROUND
        color = HaloRed.toArgb()
        maskFilter = android.graphics.BlurMaskFilter(GLOW.toPx(), android.graphics.BlurMaskFilter.Blur.NORMAL)
    }
    // the Switch 2's ring and its glow share one sweep, turned about the card's centre
    val sweepShader = if (sweep) android.graphics.SweepGradient(size.width / 2f, size.height / 2f, SweepColors, null) else null
    val sweepBrush = sweepShader?.let { androidx.compose.ui.graphics.ShaderBrush(it) }
    val turn = android.graphics.Matrix()
    if (sweepShader != null) { glowPaint.shader = sweepShader; glowPaint.color = android.graphics.Color.WHITE }
    val glowPath = path.asAndroidPath()
    onDrawWithContent {
        if (sweepShader != null) {
            turn.setRotate(spin() * 360f, size.width / 2f, size.height / 2f)
            sweepShader.setLocalMatrix(turn)
        }
        val g = glow()
        if (g > 0.01f) {
            glowPaint.alpha = (255 * g.coerceIn(0f, 1f)).toInt()
            drawIntoCanvas { it.nativeCanvas.drawPath(glowPath, glowPaint) }
        }
        drawContent()
        drawPath(path, hairline, style = hair)
        val color = ring()
        if (color.alpha > 0.01f) {
            drawContext.canvas.saveLayer(bounds, layer)
            if (sweepBrush != null) drawPath(path, sweepBrush, alpha = color.alpha, style = outer)
            else drawPath(path, color, style = outer)
            drawPath(path, Color.Black, style = inner, blendMode = BlendMode.Clear)
            drawPath(path, Color.Black, blendMode = BlendMode.Clear)
            drawContext.canvas.restore()
        }
    }
}

/** What a game's card shows: its cover, its app's icon, or its name. */
internal sealed interface Face {
    /** Still loading: the bare case. */
    data object Blank : Face

    /** A cover; [ownBanner] when the cover carries the red case banner itself (a scan of the box). */
    data class Art(val image: ImageBitmap, val ownBanner: Boolean) : Face

    /**
     * An Android game or a port with no cover yet: a cover made for it — its launcher icon and its
     * name, on a ground tinted with the icon's own colour ([tone]; null for a black-and-white icon).
     */
    data class AppIcon(val image: ImageBitmap, val tone: Color?) : Face

    /** Nothing to draw: the same made-up cover, without an icon. */
    data object Words : Face
}

/** Whether a cover carries the case's banner itself, by its file: read once from a small copy (the pictures are [Pictures]'s). */
private val banners = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

/** An icon's own colour, by its app: worked out once. */
private val tones = java.util.concurrent.ConcurrentHashMap<String, java.util.Optional<Color>>()

/** The face a game had last, while its picture is still decoded: a card that scrolls back in draws at once. */
private fun keptFace(art: String?, px: Int = 0): Face? {
    val image = art?.let { com.nx.android.core.image.Pictures.cached(it, px) } ?: return null
    return banners[art]?.let { Face.Art(image, it) }
}

/** A game's face on its card, with the red banner along the case's top. */
@Composable
private fun BoxScope.GameFace(viewModel: GamesViewModel, item: GameItem, cardW: Dp, cardH: Dp, icons: Boolean = false) {
    val face = rememberFace(viewModel, item)
    // the icon tiles carry no case banner: the art fills the squircle, cropped from a little above its middle,
    // where a poster's name and characters usually are
    val banner = if (icons) 0.dp else cardH * BANNER_SHARE
    val ownBanner = (face as? Face.Art)?.ownBanner == true
    when (val f = face) {
        is Face.Art -> ArtFace(f.image, bannerInset = if (f.ownBanner || icons) 0.dp else banner, icons = icons)
        is Face.AppIcon -> MadeCover(item, f.image, f.tone, cardW, cardH, banner)
        Face.Words -> MadeCover(item, null, null, cardW, cardH, banner)
        Face.Blank -> {}
    }
    if (!ownBanner && !icons) CaseBanner(banner)
}

/** A game's face: its cover, else its app's icon, else its name — from the session's cache when it is there. */
@Composable
internal fun rememberFace(viewModel: GamesViewModel, item: GameItem, px: Int = ART_PX): Face {
    val art = viewModel.infoOf(item)?.art
    val pkg = when (item) {
        is GameItem.App -> item.game.packageName
        is GameItem.Ported -> item.packageName
        else -> null
    }
    val key = art ?: pkg?.let { "icon:$it" }
    // until the kept art is read, a game without art may only be unknown yet: a blank face, not its name
    val known = viewModel.artReady
    val face by produceState<Face>(keptFace(art) ?: if (key == null && known) Face.Words else Face.Blank, key, known, px) {
        // one decoded for a smaller card serves the first frame, not the box it would be stretched over
        value = if (key == null) { if (known) Face.Words else Face.Blank } else keptFace(art, px) ?: loadFace(viewModel, art, pkg, px)
    }
    return face
}

/** The cover first, then the app's icon, then nothing to draw. */
private suspend fun loadFace(viewModel: GamesViewModel, art: String?, pkg: String?, px: Int = ART_PX): Face {
    if (art != null) {
        val image = loadCover(art, px)
        if (image != null) {
            val own = banners[art] ?: withContext(Dispatchers.Default) {
                Pictures.small(art, 96)?.let { hasOwnBanner(it.asImageBitmap()) } ?: false
            }.also { banners[art] = it }
            return Face.Art(image, own)
        }
    }
    if (pkg != null) {
        val icon = viewModel.apps.icon(pkg, ICON_PX)
        if (icon != null) {
            val tone = tones[pkg] ?: withContext(Dispatchers.Default) { java.util.Optional.ofNullable(toneOf(icon)) }.also { tones[pkg] = it }
            return Face.AppIcon(icon, tone.orElse(null))
        }
    }
    return Face.Words
}

/** A cover, filling the case under its banner (cropped to the case's shape, never stretched). */
@Composable
internal fun BoxScope.ArtFace(image: ImageBitmap, bannerInset: Dp, icons: Boolean = false) {
    Image(
        image, null,
        Modifier.matchParentSize().padding(top = bannerInset),
        contentScale = ContentScale.Crop,
        alignment = if (icons) BiasAlignment(0f, -0.35f) else Alignment.Center,
        filterQuality = FilterQuality.High,
    )
}

/**
 * The cover the app makes for a game that has none (an Android game, a port without art yet, a ROM
 * not scraped): flat, like the Switch's own art — a ground tinted with the icon's colour (plain when
 * the icon has none), the icon, the game's name set large, and its system in small capitals at the
 * foot. Every card can be told apart at a glance, focused or not, and the text is always upright.
 */
@Composable
private fun BoxScope.MadeCover(
    item: GameItem,
    icon: ImageBitmap?,
    tone: Color?,
    cardW: Dp,
    cardH: Dp,
    banner: Dp,
) {
    val dark = NxPalette.Background.luminance() < 0.5f
    val ground = tone?.let { lerp(it, NxPalette.Surface, if (dark) 0.72f else 0.8f) } ?: NxPalette.Surface
    val ink = if (dark) Color(0xFFF5F5F7) else Color(0xFF111111)
    val system = railGroupName(item).uppercase()
    Box(Modifier.matchParentSize().background(ground))
    val titleSize = (cardW.value / 12f).coerceIn(12f, 20f)
    Column(
        Modifier
            .matchParentSize()
            .padding(top = banner)
            .padding(horizontal = cardW * 0.08f, vertical = cardH * 0.05f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        if (icon != null) {
            Image(icon, null, Modifier.size(cardW * 0.46f), filterQuality = FilterQuality.High)
            Spacer(Modifier.height(cardH * 0.045f))
        }
        Text(
            item.title, color = ink, fontSize = titleSize.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
            lineHeight = (titleSize * 1.2f).sp,
        )
        Spacer(Modifier.weight(1.3f))
        Text(
            system, color = ink.copy(alpha = 0.55f), fontSize = (titleSize * 0.58f).coerceAtLeast(10f).sp,
            fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The case's red banner along the top of the box. */
@Composable
private fun BoxScope.CaseBanner(thickness: Dp) {
    Box(
        Modifier
            .align(Alignment.TopCenter)
            .height(thickness)
            .fillMaxWidth()
            .background(NxPalette.SwitchRed),
    )
}

/** The trailing "All Ports" card: a grid icon and the label, on the card's ground. */
@Composable
private fun BoxScope.AllPortsFace() {
    Column(
        Modifier.matchParentSize().padding(12.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Filled.GridView, stringResource(R.string.home_all_ports),
            Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.home_all_ports),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Does the cover carry the case's red banner itself (a scan of the box front)? Then the card draws
 * no second one. A few rows near the top are sampled: mostly Nintendo red means a banner.
 */
private fun hasOwnBanner(image: ImageBitmap): Boolean {
    val w = image.width
    val h = image.height
    if (w < 8 || h < 8) return false
    return runCatching { redTop(image, w, h) }.getOrDefault(false)
}

private fun redTop(image: ImageBitmap, w: Int, h: Int): Boolean {
    val row = IntArray(w)
    val stride = (w / 40).coerceAtLeast(1)
    var red = 0
    var seen = 0
    for (share in floatArrayOf(0.012f, 0.03f, 0.05f)) {
        val y = (h * share).toInt().coerceIn(0, h - 1)
        image.readPixels(row, 0, y, w, 1)
        var x = 0
        while (x < w) {
            val c = row[x]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            seen++
            if (r > 150 && r - g > 80 && r - b > 70) red++
            x += stride
        }
    }
    return red >= seen * 0.6f
}

/**
 * An icon's own colour: the average of its vivid pixels (saturated and not dark), or null when the
 * icon is mostly black, white and grey — that card stays plain rather than going muddy.
 */
private fun toneOf(image: ImageBitmap): Color? = runCatching {
    val px = IntArray(image.width * image.height)
    image.readPixels(px)
    val hsv = FloatArray(3)
    var r = 0L
    var g = 0L
    var b = 0L
    var vivid = 0L
    var opaque = 0L
    var i = 0
    while (i < px.size) {
        val c = px[i]
        if (((c ushr 24) and 0xFF) > 200) {
            opaque++
            android.graphics.Color.colorToHSV(c, hsv)
            if (hsv[1] > 0.35f && hsv[2] > 0.3f) {
                r += (c shr 16) and 0xFF
                g += (c shr 8) and 0xFF
                b += c and 0xFF
                vivid++
            }
        }
        i += 2
    }
    if (opaque == 0L || vivid < opaque / 12) null
    else Color((r / vivid).toInt(), (g / vivid).toInt(), (b / vivid).toInt())
}.getOrNull()

/** A game's short platform name for its card and its options. */
internal fun railGroupName(item: GameItem): String = when (item) {
    is GameItem.Built -> "nx2arm"
    is GameItem.Rom -> GameSystems.byId(item.rom.systemId)?.name ?: item.rom.systemId
    is GameItem.App -> "Android"
    is GameItem.Ported -> item.game.platform
    is GameItem.Peanuts -> "Switch"
}

/**
 * The long-press options for a game: Play, Details, Change poster, Rename, On Discover (a port), Remove from Home.
 * Removing takes the game off the home rail only — it stays in Ports.
 *
 * The scrim fades in and the sheet springs up from the bottom; both go the same way out. [item] is the
 * game whose options are open, null when none are.
 */
@Composable
fun SwitchOptionsPopup(
    item: GameItem?,
    onDismiss: () -> Unit,
    onPlay: (GameItem) -> Unit,
    onDetails: (GameItem) -> Unit,
    onPoster: (GameItem) -> Unit,
    onRename: (GameItem) -> Unit,
    onOpenOnDiscover: (GameItem) -> Unit,
    onRemoveFromHome: (GameItem) -> Unit,
) {
    val shown = rememberLatest(item)
    BackHandler(enabled = item != null, onBack = onDismiss)
    AnimatedVisibility(visible = item != null, enter = fadeIn(tween(160)), exit = fadeOut(tween(200))) {
        val game = shown ?: return@AnimatedVisibility
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter,
        ) {
            GlassSheet(
                Modifier
                    .animateEnterExit(
                        enter = slideInVertically(
                            spring(dampingRatio = 0.82f, stiffness = 520f, visibilityThreshold = IntOffset.VisibilityThreshold)
                        ) { it / 2 } + scaleIn(initialScale = 0.96f),
                        exit = slideOutVertically(tween(180, easing = FastOutLinearInEasing)) { it / 2 },
                    )
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 440.dp)
                    .padding(bottom = 24.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
                alpha = 0.97f,
            ) {
                // a short screen (the cover screen on its side) or large type: the options scroll
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(game.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(railGroupName(game), color = NxPalette.Brand, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    if (game !is GameItem.Built) {
                        OptionRow(Icons.Filled.PlayArrow, stringResource(R.string.games_play)) { onPlay(game) }
                    }
                    OptionRow(Icons.Filled.Info, stringResource(R.string.ui_nav_details)) { onDetails(game) }
                    OptionRow(Icons.Filled.Wallpaper, stringResource(R.string.poster_change)) { onPoster(game) }
                    OptionRow(Icons.Filled.Edit, stringResource(R.string.games_rename)) { onRename(game) }
                    if (game is GameItem.Ported) {
                        OptionRow(Icons.Filled.TravelExplore, stringResource(R.string.games_on_discover)) { onOpenOnDiscover(game) }
                    }
                    OptionRow(Icons.Filled.RemoveCircleOutline, stringResource(R.string.home_remove_from_home)) { onRemoveFromHome(game) }
                }
            }
        }
    }
}

@Composable
private fun OptionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onBackground)
        Text(label, style = MaterialTheme.typography.titleMedium)
    }
}

/**
 * The launch splash: the game's art full-screen under a scrim, its title, and a bar that fills
 * over about a second and a half while the game starts behind it. Back hides it early. The caller
 * fades it in and out (GamesOverlays).
 */
@Composable
fun SwitchLaunchSplash(item: GameItem, artPath: String?, onDone: () -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var target by remember { mutableFloatStateOf(0f) }
    val progress by animateFloatAsState(target, tween(1600, easing = LinearEasing), label = "launch")
    LaunchedEffect(item.key) {
        target = 1f
        delay(1600)
        onDone()
    }
    Box(Modifier.fillMaxSize().background(NxPalette.Background)) {
        artPath?.let { CoverImage(it, Modifier.fillMaxSize()) {} }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                item.title, style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.home_launching), color = Color.White.copy(alpha = 0.8f))
            Spacer(Modifier.height(20.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth(0.6f),
                color = NxPalette.FocusCyan,
                trackColor = Color.White.copy(alpha = 0.25f),
            )
        }
    }
}
