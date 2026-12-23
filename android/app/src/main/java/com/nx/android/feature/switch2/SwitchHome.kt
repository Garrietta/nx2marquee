package com.nx.android.feature.switch2

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.layout.WindowLayout
import com.nx.android.core.ui.nav.NavKey
import com.nx.android.core.ui.nav.OnNavKey
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.domain.catalog.GameItem
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.look.CoverFace
import com.nx.android.feature.look.gameLine
import com.nx.android.feature.look.playedLine
import com.nx.android.feature.look.systemColor
import com.nx.android.feature.look.systemNameOf
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlin.math.abs
import kotlin.math.min

/** The Switch 2 case's footprint, 104 x 170 mm: the tiles' shape for a player who has them as game boxes. */
private const val CASE_RATIO = 170f / 104f

/** The corners, as a share of the short side: a console icon's, and a game case's. */
private const val ICON_CORNER = 0.103f
private const val CASE_CORNER = 0.045f

/** The focus ring: [RingGap] off the tile's outline, [RingWidth] wide, in a soft glow [Glow] wide. */
private val RingGap = 3.5.dp
private val RingWidth = 4.dp
private val Glow = 12.dp

private val HaloRed = Color(0xFFE60012)

/** The Switch 2's focus ring: a sweep of cyan, blue, pink and orange that turns round the tile. */
private val SweepColors = intArrayOf(
    0xFF18C8FF.toInt(), 0xFF5B7BFF.toInt(), 0xFFFF5AC8.toInt(), 0xFFFF7A4A.toInt(), 0xFF18C8FF.toInt(),
)

private val dark: Boolean get() = NxPalette.Background.luminance() < 0.5f

/** The picked game's name, in the console's own blue. */
private val PickedInk: Color get() = if (dark) Color(0xFF4CC5F5) else Color(0xFF0878B0)

/**
 * Whether the games run top to bottom: on the folded phone held upright a column suits one thumb; every other window has
 * a row.
 */
fun railVertical(layout: WindowLayout): Boolean = layout.portrait && layout.widthDp < 600f

internal fun keyOf(entry: RecentPlays.RailEntry): String = when (entry) {
    is RecentPlays.RailEntry.Game -> entry.item.key
    RecentPlays.RailEntry.AllPorts -> "all-ports"
}

/** A tile's silhouette: what it is clipped to, and what the focus ring follows. */
private class TileShape(private val corner: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = min(size.width, size.height) * corner
        return Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r, r)))
    }
}

private val IconShape: Shape = TileShape(ICON_CORNER)
private val CaseShape: Shape = TileShape(CASE_CORNER)

/** What the home does with its games. */
private class RailHands(
    val pick: (Int) -> Unit,
    val launch: (GameItem) -> Unit,
    val shop: () -> Unit,
    val options: (GameItem) -> Unit,
) {
    fun open(entry: RecentPlays.RailEntry?) = when (entry) {
        is RecentPlays.RailEntry.Game -> launch(entry.item)
        RecentPlays.RailEntry.AllPorts -> shop()
        null -> {}
    }
}

/** How the player has the tiles (Settings > Look): square icons or upright cases, and the ring's colours. */
private class TileStyle(val icons: Boolean, val sweep: Boolean) {
    val ratio: Float get() = if (icons) 1f else CASE_RATIO
    val shape: Shape get() = if (icons) IconShape else CaseShape
}

/**
 * The Switch 2 home: the player's games, most recent first, the way to every port last.
 *
 * On the folded phone they are a list ([vertical]): a tile, the system, the name and the last play in every row. The row at
 * the top is the picked one: it is larger, in the console's ring, with Play and Options beside it. On a wider window they
 * are a row of large tiles, the picked one's name over it and its buttons under it.
 *
 * Either way the games move one at a time: a drag carries them, a release brings the nearest to the leading edge (a flick
 * moves a few, never a free glide), the one there is the picked one, and every change of game ticks. A tap on the picked
 * tile plays it, on another brings it to the edge; a long press, Options or the gamepad's Start open its options.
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
    val focusIdx = focusedIndex.coerceIn(0, (entries.size - 1).coerceAtLeast(0))
    val hands = RailHands(onFocusChange, onLaunch, onOpenPorts) { viewModel.optionsKey = it.key }
    // a fresh scroll state per direction, opened at the picked game (an offset down the list means nothing to the row)
    val listState = rememberSaveable(vertical, saver = LazyListState.Saver) { LazyListState(focusIdx) }
    val flinging = remember { mutableStateOf(false) }
    val dragged = listState.interactionSource.collectIsDraggedAsState()
    val flickPx = with(density) { 400.dp.toPx() }
    val onFocus by rememberUpdatedState(onFocusChange)
    val fling = remember(listState, flickPx) { TileSnapFling(listState, flickPx, maxTiles = 5, flinging = flinging) { onFocus(it) } }

    // the game at the leading edge is the picked one while the finger (or its fling) moves them, and every change ticks:
    // the arrows' moves tick on the way too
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

    // the gamepad: Confirm opens the picked one, Start its options (the shell's arrows move the focus)
    OnNavKey(enabled = railFocused) { key ->
        val entry = entries.getOrNull(focusIdx)
        when (key) {
            NavKey.Confirm -> hands.open(entry)
            NavKey.Menu -> if (entry is RecentPlays.RailEntry.Game) hands.options(entry.item)
            else -> {}
        }
    }
    val byHand = { dragged.value || flinging.value }
    val style = TileStyle(icons = viewModel.iconTiles, sweep = viewModel.sweepFocus)
    if (vertical) GameList(viewModel, entries, listState, fling, focusIdx, railFocused, hands, byHand, style)
    else GameRow(viewModel, entries, listState, fling, focusIdx, railFocused, hands, byHand, style)
}

// ---- the list (the folded phone) ----------------------------------------------------------------------------

/** The list's measures: the picked tile, how much smaller the others are, and the room round them. */
private class ListSizes(val large: Dp, ratio: Float) {
    val largeTall = large * ratio
    /** The others' size, as a share of the picked one's. */
    val share = if (ratio > 1f) 0.46f else 0.57f
    val small = large * share
    val smallTall = largeTall * share
    val gap = 18.dp
    val top = 14.dp
    val side = 20.dp
    /** One game's step down the list: the small tile and its gap, for the picked one too (it lies over what the others leave). */
    val step = smallTall + gap
    val grow = largeTall - smallTall
}

/**
 * The games as a list. Every row is laid out as tall as a small tile; the one that comes up to the top grows out of its
 * row and the rows under it move down by as much, both by how close it is: a scroll only draws, it lays nothing out again.
 */
@Composable
private fun GameList(
    viewModel: GamesViewModel,
    entries: List<RecentPlays.RailEntry>,
    state: LazyListState,
    fling: FlingBehavior,
    focusIdx: Int,
    railFocused: Boolean,
    hands: RailHands,
    byHand: () -> Boolean,
    style: TileStyle,
) {
    val shell = LocalShellInsets.current
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sizes = remember(maxWidth, maxHeight, style.icons) {
            // about half the width, and never so tall that no other game shows under it
            val most = (maxHeight - 120.dp - 104.dp) / style.ratio
            ListSizes(minOf(maxWidth * (if (style.icons) 0.485f else 0.38f), most).coerceAtLeast(110.dp), style.ratio)
        }
        // room after the last game, so it too can come up to the top (and clear the dock)
        val trail = maxOf(maxHeight - sizes.top - sizes.smallTall, shell.bottom + sizes.grow + 24.dp)
        FocusFollower(state, focusIdx, entries.size, with(density) { sizes.step.toPx() }, byHand)
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = sizes.top, bottom = trail),
            verticalArrangement = Arrangement.spacedBy(sizes.gap),
            flingBehavior = fling,
        ) {
            itemsIndexed(entries, key = { _, entry -> keyOf(entry) }) { index, entry ->
                ListRow(viewModel, entry, index, state, focusIdx, railFocused, hands, sizes, style)
            }
        }
    }
}

@Composable
private fun ListRow(
    viewModel: GamesViewModel,
    entry: RecentPlays.RailEntry,
    index: Int,
    state: LazyListState,
    focusIdx: Int,
    railFocused: Boolean,
    hands: RailHands,
    sizes: ListSizes,
    style: TileStyle,
) {
    val picked = index == focusIdx
    // how far the row is from the top, in rows: read while drawing only
    val away = { index - (state.anchorPosition() ?: focusIdx.toFloat()) }
    val near = { (1f - abs(away())).coerceIn(0f, 1f) }
    val item = (entry as? RecentPlays.RailEntry.Game)?.item
    val title = item?.title ?: stringResource(R.string.home_all_ports)
    Box(Modifier.fillMaxWidth().height(sizes.smallTall).graphicsLayer { translationY = sizes.grow.toPx() * away().coerceIn(0f, 1f) }) {
        // the row's words, for as long as it is one of the others
        Column(
            Modifier
                .fillMaxSize()
                .then(if (picked) Modifier.clearAndSetSemantics { } else Modifier.clickable(remember { MutableInteractionSource() }, indication = null) { hands.pick(index) })
                .padding(start = sizes.side + sizes.small + 18.dp, end = sizes.side)
                .graphicsLayer { alpha = (1f - near() * 2.4f).coerceIn(0f, 1f) },
            verticalArrangement = Arrangement.Center,
        ) {
            if (item != null) SystemBadge(item)
            Text(
                title, color = MaterialTheme.colorScheme.onBackground, fontSize = 18.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Note(item, Modifier.padding(top = 4.dp), lines = if (item == null) 2 else 1)
        }
        // the picked one's, with its buttons: they come as it grows
        if (abs(index - focusIdx) <= 1) Column(
            Modifier
                .padding(start = sizes.side + sizes.large + 22.dp, end = sizes.side)
                .fillMaxWidth()
                .wrapContentHeight(Alignment.Top, unbounded = true)
                .height(sizes.largeTall)
                .graphicsLayer {
                    val on = ((near() - 0.5f) * 2f).coerceIn(0f, 1f)
                    alpha = on
                    translationX = (on - 1f) * 14.dp.toPx()
                }
                .then(if (picked) Modifier else Modifier.clearAndSetSemantics { }),
        ) { PickedWords(item, title, enabled = picked, hands, entry) }
        Box(
            Modifier
                .padding(start = sizes.side)
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .requiredSize(sizes.large, sizes.largeTall)
                .graphicsLayer {
                    val s = sizes.share + (1f - sizes.share) * near()
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0f, 0f)
                },
        ) {
            Tile(viewModel, entry, title, picked && railFocused, sizes.large, sizes.largeTall, style, shown = near, onClick = { if (picked) hands.open(entry) else hands.pick(index) }) {
                hands.pick(index)
                item?.let(hands.options)
            }
        }
    }
}

/** The picked game's system, name and last play, and its two buttons level with the tile's foot. */
@Composable
private fun ColumnScope.PickedWords(item: GameItem?, title: String, enabled: Boolean, hands: RailHands, entry: RecentPlays.RailEntry) {
    if (item != null) SystemBadge(item)
    Text(
        title, color = PickedInk, fontSize = 22.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold,
        maxLines = 3, overflow = TextOverflow.Ellipsis,
    )
    Note(item, Modifier.padding(top = 5.dp), lines = 2)
    Spacer(Modifier.weight(1f))
    val opens = item == null || item is GameItem.Built
    PlayPill(if (opens) Icons.Filled.GridView else Icons.Filled.PlayArrow, stringResource(if (opens) R.string.home_open else R.string.games_play), Modifier.fillMaxWidth()) {
        if (enabled) hands.open(entry)
    }
    if (item != null) {
        Spacer(Modifier.height(9.dp))
        OptionsPill(Modifier.fillMaxWidth()) { if (enabled) hands.options(item) }
    }
}

/** The system a game is for, on its own colour. */
@Composable
private fun SystemBadge(item: GameItem) {
    Text(
        systemNameOf(item), color = Color.White, fontSize = 11.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(bottom = 6.dp).clip(RoundedCornerShape(5.dp)).background(systemColor(item)).padding(horizontal = 7.dp, vertical = 2.5.dp),
    )
}

/** When a game was last played; what the last tile leads to. */
@Composable
private fun Note(item: GameItem?, modifier: Modifier, lines: Int) {
    val text = if (item != null) playedLine(item) ?: stringResource(R.string.look_not_played) else stringResource(R.string.home_all_ports_note)
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, lineHeight = 17.sp, maxLines = lines, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

// ---- the row (every wider window) ---------------------------------------------------------------------------

/** The picked game's name over its tile, and its buttons under it. */
private val TitleRoom = 44.dp
private val ButtonRoom = 60.dp

/** Room above and below the tiles, for the ring and the shadow to grow into. */
private val RowPad = 18.dp

/**
 * The games in a row, as large as the window allows and never so large that the next ones do not peek in from the right.
 * The block stands in the middle of the room between the header and the dock.
 */
@Composable
private fun GameRow(
    viewModel: GamesViewModel,
    entries: List<RecentPlays.RailEntry>,
    state: LazyListState,
    fling: FlingBehavior,
    focusIdx: Int,
    railFocused: Boolean,
    hands: RailHands,
    byHand: () -> Boolean,
    style: TileStyle,
) {
    val shell = LocalShellInsets.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val sides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal).asPaddingValues()
    BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = shell.dock)) {
        val narrow = maxWidth < 600.dp
        val gap = 20.dp
        val lead = sides.calculateStartPadding(direction) + if (narrow) 24.dp else 52.dp
        // how many tiles the row shows: the games stay the biggest things on the screen
        val across = when {
            narrow -> if (style.icons) 1.9f else 2.4f
            maxWidth < 840.dp -> if (style.icons) 2.4f else 3f
            maxWidth < 1200.dp -> if (style.icons) 3.3f else 4.2f
            else -> if (style.icons) 4.4f else 5.4f
        }
        val byWidth = (maxWidth - lead) / across - gap
        val byHeight = (maxHeight - TitleRoom - RowPad * 2 - ButtonRoom - 12.dp) / style.ratio
        val wide = minOf(byWidth, byHeight).coerceAtLeast(92.dp)
        val tall = wide * style.ratio
        val block = TitleRoom + tall + RowPad * 2 + ButtonRoom
        // over the tile's upper left corner; a long name runs on over the next tiles
        val titleRoom = minOf(maxWidth - lead - 24.dp, 760.dp)
        // room after the last tile, so it too can come to the leading edge
        val trail = maxOf(maxWidth - lead - wide, lead)
        FocusFollower(state, focusIdx, entries.size, with(density) { (wide + gap).toPx() }, byHand)
        Column(Modifier.fillMaxSize().padding(top = ((maxHeight - block) / 2 - 8.dp).coerceAtLeast(0.dp))) {
            LazyRow(
                state = state,
                modifier = Modifier.fillMaxWidth().height(TitleRoom + tall + RowPad * 2),
                contentPadding = PaddingValues(start = lead, end = trail, top = TitleRoom + RowPad, bottom = RowPad),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.Top,
                flingBehavior = fling,
            ) {
                itemsIndexed(entries, key = { _, entry -> keyOf(entry) }) { index, entry ->
                    val picked = index == focusIdx
                    val item = (entry as? RecentPlays.RailEntry.Game)?.item
                    val title = item?.title ?: stringResource(R.string.home_all_ports)
                    val on = animateFloatAsState(if (picked) 1f else 0f, tween(180, easing = FastOutSlowInEasing), label = "picked")
                    Box(Modifier.size(wide, tall)) {
                        if (picked) Text(
                            title, color = PickedInk, fontSize = if (wide < 200.dp) 20.sp else 25.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .graphicsLayer { translationY = -(TitleRoom + 2.dp).toPx(); alpha = on.value }
                                .wrapContentSize(Alignment.TopStart, unbounded = true)
                                .width(titleRoom),
                        )
                        Tile(viewModel, entry, title, picked && railFocused, wide, tall, style, shown = { on.value }, onClick = { if (picked) hands.open(entry) else hands.pick(index) }) {
                            hands.pick(index)
                            item?.let(hands.options)
                        }
                    }
                }
            }
            PickedButtons(entries.getOrNull(focusIdx), hands, Modifier.padding(start = lead, end = 24.dp + sides.calculateEndPadding(direction)))
        }
    }
}

/** Under the picked tile: Play, Options, and one line on the game. */
@Composable
private fun PickedButtons(entry: RecentPlays.RailEntry?, hands: RailHands, modifier: Modifier) {
    AnimatedContent(
        targetState = entry,
        contentKey = { it?.let(::keyOf) },
        transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(100)) },
        label = "pickedButtons",
        modifier = modifier.fillMaxWidth().height(ButtonRoom),
    ) { shown ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val item = (shown as? RecentPlays.RailEntry.Game)?.item
            val opens = item == null || item is GameItem.Built
            PlayPill(if (opens) Icons.Filled.GridView else Icons.Filled.PlayArrow, stringResource(if (opens) R.string.home_open else R.string.games_play), Modifier) { hands.open(shown) }
            if (item != null) OptionsPill(Modifier) { hands.options(item) }
            Text(
                item?.let { gameLine(it) } ?: stringResource(R.string.home_all_ports_note), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.5.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 6.dp),
            )
        }
    }
}

// ---- the pieces ---------------------------------------------------------------------------------------------

/** The main action: a pill in the theme's own colour (the console's red on Basic White). */
@Composable
private fun PlayPill(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val view = LocalView.current
    Row(
        modifier.height(52.dp).clip(CircleShape).background(NxPalette.Cream).clickable(role = Role.Button) { view.switchTap(); onClick() }.padding(start = 22.dp, end = 28.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = NxPalette.OnCream)
        Spacer(Modifier.width(6.dp))
        Text(label, color = NxPalette.OnCream, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

/** The second one: a pill in outline. */
@Composable
private fun OptionsPill(modifier: Modifier, onClick: () -> Unit) {
    val view = LocalView.current
    val ink = MaterialTheme.colorScheme.onBackground
    Row(
        modifier.height(48.dp).clip(CircleShape).border(1.5.dp, ink.copy(alpha = 0.17f), CircleShape).clickable(role = Role.Button) { view.switchTap(); onClick() }.padding(start = 16.dp, end = 22.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Add, null, Modifier.size(20.dp), tint = ink)
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.home_options), color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

/**
 * One tile, [wide] by [tall]: the game's picture in the tile's own outline, a small shadow under it and, while it is the
 * picked one, the ring round it ([shown]: how much of the ring is there). It gives a little under the finger.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tile(
    viewModel: GamesViewModel,
    entry: RecentPlays.RailEntry,
    title: String,
    focused: Boolean,
    wide: Dp,
    tall: Dp,
    style: TileStyle,
    shown: () -> Float,
    onClick: () -> Unit,
    onOptions: () -> Unit,
) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val press = animateFloatAsState(if (pressed) 0.97f else 1f, spring(dampingRatio = 0.6f, stiffness = 800f), label = "press")
    val turn = ringTurn(focused, title)
    val item = (entry as? RecentPlays.RailEntry.Game)?.item
    val options = stringResource(R.string.home_options)
    Box(
        Modifier
            .size(wide, tall)
            .graphicsLayer { scaleX = press.value; scaleY = press.value }
            .then(if (focused) Modifier.focusRing(style.shape, style.sweep, shown) { turn.value } else Modifier)
            .shadow(3.dp, style.shape, clip = false)
            .clip(style.shape)
            .background(NxPalette.Surface)
            .combinedClickable(
                interactionSource = touch, indication = null, onClickLabel = stringResource(if (item == null) R.string.home_open else R.string.games_play),
                onLongClickLabel = options.takeIf { item != null }, onLongClick = if (item != null) onOptions else null, onClick = onClick,
            )
            .semantics { contentDescription = title },
    ) {
        if (item == null) AllPortsFace(wide)
        else if (style.icons) CoverFace(viewModel, item, wide, tall)
        else CaseFace(viewModel, item, wide, tall)
    }
}

/** The way to every port. */
@Composable
private fun BoxScope.AllPortsFace(wide: Dp) {
    Icon(Icons.Filled.GridView, null, Modifier.align(Alignment.Center).size(wide * 0.34f), tint = NxPalette.SwitchRed)
}

/**
 * The ring's turn (one round in seven seconds). It turns while the player is with the game and comes to rest after three
 * rounds: a phone that lies on the table with the home open draws nothing.
 */
@Composable
private fun ringTurn(on: Boolean, game: String): Animatable<Float, *> {
    val turn = remember { Animatable(0f) }
    LaunchedEffect(on, game) {
        if (!on) return@LaunchedEffect
        turn.snapTo(turn.value % 1f)
        repeat(3) { turn.animateTo(turn.value + 1f, tween(7000, easing = LinearEasing)) }
        turn.animateTo(turn.value + 0.2f, tween(2800, easing = LinearOutSlowInEasing))
    }
    return turn
}

/**
 * The focus ring: the tile's own outline pushed out by [RingGap]. The outline is stroked wide, then everything within the
 * gap of it (and inside it) is cleared: an exact offset of whatever shape the tile has. A soft glow in the ring's colours
 * lies under it. [sweep]: the Switch 2's colours, turning; else the first Switch's red.
 */
private fun Modifier.focusRing(shape: Shape, sweep: Boolean, shown: () -> Float, turn: () -> Float): Modifier = drawWithCache {
    val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
    val gap = RingGap.toPx()
    val width = RingWidth.toPx()
    val reach = gap + width + 2f
    val bounds = Rect(-reach, -reach, size.width + reach, size.height + reach)
    val outer = Stroke(width = 2f * (gap + width), join = StrokeJoin.Round)
    val inner = Stroke(width = 2f * gap, join = StrokeJoin.Round)
    val layer = Paint()
    val glow = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 2f * (gap + width) + Glow.toPx() * 0.6f
        strokeJoin = android.graphics.Paint.Join.ROUND
        color = HaloRed.toArgb()
        maskFilter = android.graphics.BlurMaskFilter(Glow.toPx(), android.graphics.BlurMaskFilter.Blur.NORMAL)
    }
    // the ring and its glow share one sweep, turned about the tile's centre
    val colours = if (sweep) android.graphics.SweepGradient(size.width / 2f, size.height / 2f, SweepColors, null) else null
    val brush = colours?.let { ShaderBrush(it) } ?: SolidColor(HaloRed)
    if (colours != null) {
        glow.shader = colours
        glow.color = android.graphics.Color.WHITE
    }
    val turned = android.graphics.Matrix()
    val glowPath = path.asAndroidPath()
    onDrawWithContent {
        val on = shown().coerceIn(0f, 1f)
        if (on > 0.01f) {
            if (colours != null) {
                turned.setRotate(turn() * 360f, size.width / 2f, size.height / 2f)
                colours.setLocalMatrix(turned)
            }
            glow.alpha = (255 * 0.34f * on).toInt()
            drawIntoCanvas { it.nativeCanvas.drawPath(glowPath, glow) }
        }
        drawContent()
        if (on > 0.01f) {
            drawContext.canvas.saveLayer(bounds, layer)
            drawPath(path, brush, alpha = on, style = outer)
            drawPath(path, Color.Black, style = inner, blendMode = BlendMode.Clear)
            drawPath(path, Color.Black, blendMode = BlendMode.Clear)
            drawContext.canvas.restore()
        }
    }
}
