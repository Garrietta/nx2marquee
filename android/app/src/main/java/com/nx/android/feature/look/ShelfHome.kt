package com.nx.android.feature.look

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.nav.NavKey
import com.nx.android.core.ui.nav.OnNavKey
import com.nx.android.core.ui.theme.ShelfRoom
import com.nx.android.domain.catalog.GameItem
import com.nx.android.domain.look.BoxSize
import com.nx.android.domain.look.BoxSizes
import com.nx.android.domain.look.BoxWrap
import com.nx.android.domain.look.ShelfForm
import com.nx.android.domain.look.ShelfGame
import com.nx.android.domain.look.ShelfGroup
import com.nx.android.domain.look.ShelfMedia
import com.nx.android.domain.look.ShelfPlan
import com.nx.android.domain.look.ShelfPose
import com.nx.android.domain.look.ShelfRow
import com.nx.android.domain.look.ShelfSizes
import com.nx.android.domain.look.ShelfSort
import com.nx.android.domain.look.StripSide
import com.nx.android.domain.ports.PortSystems
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.switch2.LocalShellInsets
import com.nx.android.feature.switch2.RecentPlays
import com.nx.android.feature.switch2.keyOf
import com.nx.android.feature.switch2.switchStep
import kotlinx.coroutines.launch

/** Where the arrows go from a game: set by the shelves as they are laid out, asked by the shell (app/AppShell.kt). */
class ShelfNav {
    /** The index an arrow leads to, or null when it leads off the shelves. */
    var step: (Int, NavKey) -> Int? = { _, _ -> null }
}

private val Sizes = ShelfSizes()

/** The shop's sign at the end of the shelf: a case of its own. */
private val ShopMedia = ShelfMedia(
    ShelfForm.CASE, 0xFFFFCF4A.toInt(), 0xFF1C3045.toInt(), "",
    wrap = BoxWrap(StripSide.TAB, 0f, 0xFFFFCF4A.toInt(), 0xFF1C3045.toInt(), shell = 0xFFFFCF4A.toInt(), plainSpine = true),
)

/** What the home does with its games: kept together, the pieces below pass it on whole. */
private class ShelfHands(
    val pick: (Int) -> Unit,
    val launch: (GameItem) -> Unit,
    val shop: () -> Unit,
    val options: (GameItem) -> Unit,
) {
    fun open(item: GameItem?) = if (item != null) launch(item) else shop()
}

/**
 * The Shelf home: a bookcase with its lamps on, the games in it as their boxes, each at its real size
 * (domain/look/BoxSize.kt).
 *
 * On the folded phone the first shelf holds every game, most recent first, spines out with the picked one turned to
 * show its front; the drawer under it has its name, Play and its options, and the shelves below hold the whole
 * collection by console (or by last play, or by name: the header's menu). On a tablet-size screen the collection is on
 * the left and the picked game stands large in a lit niche on the right, over the same drawer.
 *
 * A tap picks a game, a tap on the picked one plays it, a long press opens its options.
 */
@Composable
fun ShelfHome(
    viewModel: GamesViewModel,
    focusedIndex: Int,
    onFocusChange: (Int) -> Unit,
    railFocused: Boolean,
    onLaunch: (GameItem) -> Unit,
    onOpenPorts: () -> Unit,
    sort: ShelfSort,
    nav: ShelfNav,
) {
    val entries = RecentPlays.rememberEntries(viewModel.items)
    val focusIdx = focusedIndex.coerceIn(0, (entries.size - 1).coerceAtLeast(0))
    val entry = entries.getOrNull(focusIdx)
    val hands = ShelfHands(onFocusChange, onLaunch, onOpenPorts) { viewModel.optionsKey = it.key }
    OnNavKey(enabled = railFocused) { key ->
        val item = (entry as? RecentPlays.RailEntry.Game)?.item
        when (key) {
            NavKey.Confirm -> if (entry != null) hands.open(item)
            NavKey.Menu -> if (item != null) hands.options(item)
            else -> {}
        }
    }
    val layout = LocalWindowLayout.current
    val shell = LocalShellInsets.current
    val direction = LocalLayoutDirection.current
    val sides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal).asPaddingValues()
    val start = sides.calculateStartPadding(direction)
    val end = sides.calculateEndPadding(direction)
    Box(Modifier.fillMaxSize().shelfWall()) {
        if (lookWide(layout)) {
            val niche = NichePost + if (layout.widthDp >= 840f) 340.dp else 288.dp
            Box(Modifier.fillMaxSize().padding(top = shell.top, end = niche + end)) {
                Shelves(viewModel, entries, focusIdx, start + 28.dp, 20.dp, featured = false, hands, sort, nav)
            }
            Niche(viewModel, entry, hands, end, Modifier.align(Alignment.CenterEnd).width(niche + end).fillMaxHeight())
        } else Box(Modifier.fillMaxSize().padding(top = shell.top)) {
            Shelves(viewModel, entries, focusIdx, start + 22.dp, 22.dp, featured = true, hands, sort, nav)
        }
    }
}

/** The collection's shelves, scrolled up and down; [featured]: under a first shelf with the picked game and its drawer. */
@Composable
private fun Shelves(
    viewModel: GamesViewModel,
    entries: List<RecentPlays.RailEntry>,
    focusIdx: Int,
    start: Dp,
    end: Dp,
    featured: Boolean,
    hands: ShelfHands,
    sort: ShelfSort,
    nav: ShelfNav,
) {
    val shell = LocalShellInsets.current
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val whole = maxWidth
        val width = (maxWidth - start - end).value
        val groups = shelfGroups(entries, sort)
        val rows = remember(groups, width) {
            // a label needs about 6.6 dp a letter, its count and its margins
            ShelfPlan.rows(groups, width, Sizes) { g -> if (g.label.length <= 1) 27f else g.label.length * 6.6f + 42f }
        }
        val before = if (featured) 1 else 0
        SideEffect {
            nav.step = { from, key ->
                when (key) {
                    NavKey.Left -> if (featured) (from - 1).takeIf { it >= 0 } else ShelfPlan.beside(rows, from, forward = false)
                    NavKey.Right -> if (featured) (from + 1).takeIf { it <= entries.lastIndex } else ShelfPlan.beside(rows, from, forward = true)
                    NavKey.Up -> if (featured) null else ShelfPlan.step(rows, from, down = false, sizes = Sizes)
                    NavKey.Down -> if (featured) null else ShelfPlan.step(rows, from, down = true, sizes = Sizes)
                    else -> null
                }
            }
        }
        // the picked game's shelf stays in sight on the tablet page (the arrows move past its foot)
        var settled by remember { mutableIntStateOf(focusIdx) }
        if (!featured) LaunchedEffect(focusIdx) {
            // (not as the page opens: it opens at its top)
            if (settled == focusIdx) return@LaunchedEffect
            settled = focusIdx
            val at = rows.indexOfFirst { focusIdx in it.games }
            if (at < 0) return@LaunchedEffect
            val info = list.layoutInfo
            val shown = info.visibleItemsInfo.firstOrNull { it.index == at + before }
            if (shown == null || shown.offset < 0 || shown.offset + shown.size > info.viewportEndOffset - info.afterContentPadding) {
                list.animateScrollToItem(at + before)
            }
        }
        // a new order starts at its top
        var sorted by remember { mutableIntStateOf(sort.ordinal) }
        LaunchedEffect(sort) {
            if (sorted == sort.ordinal) return@LaunchedEffect
            sorted = sort.ordinal
            list.scrollToItem(0)
        }
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = shell.bottom + 6.dp)) {
            if (featured) item(key = "picked", contentType = "picked") {
                // a Wii case stands a little under two thirds of the phone's width
                val scale = (whole.value * 0.003f).coerceIn(1.05f, 1.5f)
                Column(Modifier.padding(bottom = UnderPlank)) {
                    PickedShelf(viewModel, entries, focusIdx, start, whole, scale, hands)
                    PickedDrawer(entries.getOrNull(focusIdx), hands, stacked = false, Modifier.fillMaxWidth().heightIn(min = 104.dp))
                }
            }
            itemsIndexed(rows, key = { i, _ -> "shelf$i" }, contentType = { _, _ -> "shelf" }) { i, row ->
                ShelfRowView(viewModel, entries, row, i, focusIdx.takeIf { !featured }, start) { index ->
                    val item = (entries.getOrNull(index) as? RecentPlays.RailEntry.Game)?.item
                    if (index == focusIdx && item != null) hands.launch(item)
                    else {
                        hands.pick(index)
                        // the picked game stands on the first shelf: that is where Play is
                        if (featured) scope.launch { list.animateScrollToItem(0) }
                    }
                }
            }
        }
        HeaderShade { list.canScrollBackward }
    }
}

/** The games in groups, as [sort] has them. The home's own order (recent first) is kept within a console. */
@Composable
private fun shelfGroups(entries: List<RecentPlays.RailEntry>, sort: ShelfSort): List<ShelfGroup> {
    val ctx = LocalContext.current
    val recent = stringResource(R.string.look_sort_recent)
    val fresh = stringResource(R.string.look_not_played)
    return remember(entries, sort, recent, fresh) {
        val games = entries.mapIndexedNotNull { i, e -> (e as? RecentPlays.RailEntry.Game)?.let { i to it.item } }
        fun game(p: Pair<Int, GameItem>) = ShelfGame(p.first, mediaOf(p.second).box)
        when (sort) {
            ShelfSort.CONSOLE -> games.groupBy { systemNameOf(it.second) }.entries
                .sortedWith(compareByDescending<Map.Entry<String, List<Pair<Int, GameItem>>>> { it.value.size }.thenBy { it.key })
                .map { (name, list) -> ShelfGroup(name, list.map(::game)) }
            ShelfSort.RECENT -> {
                val (played, not) = games.partition { RecentPlays.playedAt(ctx, it.second.key) != null }
                listOf(ShelfGroup(recent, played.map(::game)), ShelfGroup(fresh, not.map(::game)))
            }
            ShelfSort.NAME -> games
                .map { PortSystems.sortName(it.second.title) to it }
                .sortedBy { it.first }
                .groupBy({ it.first.firstOrNull()?.takeIf(Char::isLetter)?.uppercase() ?: "#" }, { it.second })
                .map { (letter, list) -> ShelfGroup(letter, list.map(::game), spinesOnly = true) }
        }
    }
}

/** One shelf: its lamp, what stands on it, and the plank with a label for each console on it. */
@Composable
private fun ShelfRowView(
    viewModel: GamesViewModel,
    entries: List<RecentPlays.RailEntry>,
    row: ShelfRow,
    at: Int,
    /** The picked game's place where a shelf shows it; null where it stands on a shelf of its own. */
    picked: Int?,
    start: Dp,
    onTap: (Int) -> Unit,
) {
    val tall = (row.tallest * Sizes.scale).dp
    val stand = LampRoom + tall - StandIn
    Box(Modifier.fillMaxWidth().height(stand + Plank + UnderPlank).shelfBay(Maple.board(), stand, cut = (at + 2) * 173f)) {
        Row(
            Modifier.padding(start = start, top = LampRoom).height(tall),
            horizontalArrangement = Arrangement.spacedBy(Sizes.groupGap.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            for (run in row.runs) Row(Modifier.width(run.width.dp), verticalAlignment = Alignment.Bottom) {
                for ((i, game) in run.boxes.withIndex()) {
                    val item = (entries.getOrNull(game.index) as? RecentPlays.RailEntry.Game)?.item ?: continue
                    OnShelf(viewModel, item, run.pose(i), game.index == picked, onClick = { onTap(game.index) }) { viewModel.optionsKey = item.key }
                    if (i < run.boxes.lastIndex) Spacer(Modifier.width(Sizes.gap(run.pose(i)).dp))
                }
            }
        }
        Row(Modifier.padding(start = start).offset(y = stand + PlankFace), horizontalArrangement = Arrangement.spacedBy(Sizes.groupGap.dp)) {
            for (run in row.runs) Box(Modifier.width(run.width.dp)) {
                if (run.count > 0) PlankTag(run.label, run.count.takeIf { run.label.length > 1 })
            }
        }
    }
}

/** A game on its shelf; the picked one is pulled up a little, with the lamp's glow round it. */
@Composable
private fun OnShelf(viewModel: GamesViewModel, item: GameItem, pose: ShelfPose, picked: Boolean, onClick: () -> Unit, onOptions: () -> Unit) {
    val media = mediaOf(item)
    val on by animateFloatAsState(if (picked) 1f else 0f, tween(200, easing = FastOutSlowInEasing), label = "picked")
    val base = Modifier
        .graphicsLayer { translationY = -10.dp.toPx() * on }
        .drawBehind {
            if (on < 0.01f) return@drawBehind
            for (i in 1..3) {
                val out = i * 2.4.dp.toPx()
                drawRoundRect(
                    ShelfRoom.Yellow.copy(alpha = on * (0.62f - i * 0.17f)), Offset(-out, -out), Size(size.width + out * 2, size.height + out * 2),
                    CornerRadius(2.dp.toPx() + out),
                )
            }
        }
        .onShelf(item.title, onClick, onOptions)
    when (pose) {
        ShelfPose.SPINE -> Spine(item.title, media, Sizes.scale, rememberSpinePaint(viewModel, item, media), base)
        ShelfPose.FRONT -> ItemBox(viewModel, item, Sizes.scale, base)
    }
}

/** The folded phone's first shelf: every game's spine, the picked one turned to its front. */
@Composable
private fun PickedShelf(
    viewModel: GamesViewModel,
    entries: List<RecentPlays.RailEntry>,
    focusIdx: Int,
    start: Dp,
    whole: Dp,
    scale: Float,
    hands: ShelfHands,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (focusIdx - 3).coerceAtLeast(0))
    var before by remember { mutableIntStateOf(focusIdx) }
    LaunchedEffect(focusIdx) {
        if (before != focusIdx) view.switchStep(forward = focusIdx > before, vertical = false)
        before = focusIdx
        // the picked case comes to the middle of the shelf
        val across = (boxAt(entries, focusIdx).across * scale).dp
        val lead = with(density) { ((whole - across) / 2 - start).roundToPx() }
        state.animateScrollToItem(focusIdx, -lead)
    }
    // as tall as the player's tallest box
    val tallest = remember(entries) { entries.indices.maxOfOrNull { boxAt(entries, it).height } ?: BoxSizes.DVD.height }
    val tall = (tallest * scale).dp
    val stand = LampRoom + tall - StandIn
    Box(Modifier.fillMaxWidth().height(stand + Plank).shelfBay(Maple.board(), stand, cut = 0f)) {
        LazyRow(
            state = state,
            modifier = Modifier.fillMaxWidth().height(LampRoom + tall),
            contentPadding = PaddingValues(start = start, end = start, top = LampRoom),
            horizontalArrangement = Arrangement.spacedBy(Sizes.spineGap.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            itemsIndexed(entries, key = { _, e -> keyOf(e) }) { index, entry ->
                val picked = index == focusIdx
                val open by animateFloatAsState(if (picked) 1f else 0f, tween(300, easing = FastOutSlowInEasing), label = "turn")
                val item = (entry as? RecentPlays.RailEntry.Game)?.item
                val title = item?.title ?: stringResource(R.string.look_the_shop)
                val media = item?.let(::mediaOf) ?: ShopMedia
                Box(
                    Modifier
                        .width(lerp((media.box.depth * scale).dp, (media.box.across * scale).dp + 26.dp, open))
                        .onShelf(
                            title,
                            onClick = { if (picked) hands.open(item) else hands.pick(index) },
                            onLongClick = item?.let { { hands.pick(index); hands.options(it) } },
                        ),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    if (open < 0.5f) {
                        Spine(
                            title, media, scale, item?.let { rememberSpinePaint(viewModel, it, media) },
                            Modifier.graphicsLayer {
                                transformOrigin = TransformOrigin(0.5f, 1f)
                                cameraDistance = 14f * density.density
                                rotationY = -150f * open
                            },
                        )
                    } else {
                        val turn = Modifier.graphicsLayer {
                            transformOrigin = TransformOrigin(0.5f, 1f)
                            cameraDistance = 14f * density.density
                            rotationY = 150f * (1f - open)
                        }
                        if (item != null) ItemBox(viewModel, item, scale, turn)
                        else GameBox(media, "", scale, title, null, null, turn) { w, _ -> ShopFace(w) }
                    }
                }
            }
        }
    }
}

private fun boxAt(entries: List<RecentPlays.RailEntry>, index: Int): BoxSize =
    (entries.getOrNull(index) as? RecentPlays.RailEntry.Game)?.let { mediaOf(it.item).box } ?: ShopMedia.box

@Composable
private fun BoxScope.ShopFace(width: Dp) {
    Column(Modifier.matchParentSize().background(ShelfRoom.Well), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Filled.Storefront, null, Modifier.size(width * 0.36f), tint = ShelfRoom.Yellow)
        FaceWords(stringResource(R.string.look_the_shop), width, top = 8.dp)
    }
}

/**
 * The drawer under the picked game: its name on a paper card, Play, and the brass knob of its options. [stacked]: the
 * card over the buttons (the niche is narrow), else beside them.
 */
@Composable
private fun PickedDrawer(entry: RecentPlays.RailEntry?, hands: ShelfHands, stacked: Boolean, modifier: Modifier) {
    val item = (entry as? RecentPlays.RailEntry.Game)?.item
    val opens = item == null || item is GameItem.Built
    val play = @Composable { size: Modifier ->
        LacquerButton(
            if (opens) Icons.Filled.GridView else Icons.Filled.PlayArrow, stringResource(if (opens) R.string.home_open else R.string.games_play), size,
        ) { hands.open(item) }
    }
    val knob = @Composable { if (item != null) BrassKnob(stringResource(R.string.home_options)) { hands.options(item) } }
    Drawer(modifier) {
        if (stacked) Column(Modifier.align(Alignment.Center).padding(start = 26.dp, end = 26.dp, top = 22.dp, bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            NameCard(entry, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                play(Modifier.weight(1f))
                knob()
            }
        } else Row(
            Modifier.align(Alignment.Center).padding(start = 24.dp, end = 18.dp, top = 16.dp, bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            NameCard(entry, Modifier.weight(1f))
            play(Modifier)
            knob()
        }
    }
}

/** The picked game's name and line on a paper card in a brass frame. */
@Composable
private fun NameCard(entry: RecentPlays.RailEntry?, modifier: Modifier) {
    Box(modifier.brassFrame().heightIn(min = 62.dp).padding(horizontal = 13.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
        Crossfade(entry, animationSpec = tween(180), label = "nameCard") { shown ->
            val item = (shown as? RecentPlays.RailEntry.Game)?.item
            Column {
                Text(
                    item?.title ?: stringResource(R.string.home_all_ports), color = ShelfRoom.Ink, fontSize = 18.5.sp, lineHeight = 21.sp,
                    fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                val lines = if (item == null) listOf(stringResource(R.string.home_all_ports_note)) else gameLines(item)
                FirstFit(
                    lines.map<String, @Composable () -> Unit> { line ->
                        {
                            Text(
                                line, color = ShelfRoom.InkSoft, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium,
                                maxLines = if (item == null) 2 else 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/** The niche beside the shelves: a lamp, the picked game's box large under it, and its drawer. */
@Composable
private fun Niche(viewModel: GamesViewModel, entry: RecentPlays.RailEntry?, hands: ShelfHands, end: Dp, modifier: Modifier) {
    val shell = LocalShellInsets.current
    val short = LocalWindowLayout.current.short
    val board = Maple.board()
    val drawer = 176.dp
    val stand = 27.dp
    BoxWithConstraints(modifier.niche(board, lampAt = shell.top + 4.dp, foot = shell.bottom + drawer)) {
        // under the lamp, over the stand; at one scale for every game, so a large box is large here too
        val room = (maxHeight - shell.top - shell.bottom - drawer - stand + StandIn - if (short) 10.dp else 34.dp).coerceAtLeast(110.dp)
        val inner = maxWidth - NichePost - end - 44.dp
        val scale = minOf(room.value / BoxSizes.DVD.height, inner.value / BoxSizes.DVD.across, 1.9f)
        Column(
            Modifier.fillMaxSize().padding(start = NichePost, end = end, bottom = shell.bottom),
            verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.padding(horizontal = 26.dp).fillMaxWidth().height(stand).nicheStand(board))
                Crossfade(entry, animationSpec = tween(220), label = "niche", modifier = Modifier.padding(bottom = stand - StandIn)) { shown ->
                    val item = (shown as? RecentPlays.RailEntry.Game)?.item
                    val tap = Modifier.onShelf(
                        item?.title ?: stringResource(R.string.look_the_shop), onClick = { hands.open(item) }, onLongClick = item?.let { { hands.options(it) } },
                    )
                    val box = item?.let { mediaOf(it).box } ?: ShopMedia.box
                    // (a box that lies on its side is as wide as the niche allows)
                    val own = minOf(scale, room.value / box.height, inner.value / box.across)
                    Box(Modifier.fillMaxWidth().height((box.height * own).dp), contentAlignment = Alignment.BottomCenter) {
                        if (item != null) ItemBox(viewModel, item, own, tap)
                        else GameBox(ShopMedia, "", own, "", null, null, tap) { w, _ -> ShopFace(w) }
                    }
                }
            }
            PickedDrawer(entry, hands, stacked = true, Modifier.fillMaxWidth().heightIn(min = drawer))
        }
    }
}
