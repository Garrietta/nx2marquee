package com.nx.android.feature.look

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
import com.nx.android.domain.look.BoxSize
import com.nx.android.domain.look.BoxSizes
import com.nx.android.domain.look.BoxWrap
import com.nx.android.domain.look.StripSide
import com.nx.android.domain.look.ShelfForm
import com.nx.android.domain.look.ShelfGame
import com.nx.android.domain.look.ShelfGroup
import com.nx.android.domain.look.ShelfMedia
import com.nx.android.domain.look.ShelfPlan
import com.nx.android.domain.look.ShelfPose
import com.nx.android.domain.look.ShelfRow
import com.nx.android.domain.look.ShelfSizes
import com.nx.android.domain.look.ShelfSort
import com.nx.android.domain.ports.PortSystems
import com.nx.android.domain.catalog.GameItem
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.switch2.LocalShellInsets
import com.nx.android.feature.switch2.RecentPlays
import com.nx.android.feature.switch2.keyOf
import com.nx.android.feature.switch2.switchStep
import kotlinx.coroutines.launch

/** Where the arrows go from a game: set by the shelves as they are laid out, asked by the shell (app/AppRoot.kt). */
class ShelfNav {
    /** The index an arrow leads to, or null when it leads off the shelves. */
    var step: (Int, NavKey) -> Int? = { _, _ -> null }
}

private val Sizes = ShelfSizes()
private val ButtonShape = RoundedCornerShape(12.dp)

/** The shop's sign at the end of the shelf: a case of its own. */
private val ShopMedia = ShelfMedia(
    ShelfForm.CASE, 0xFFFFCF4A.toInt(), 0xFF1C3045.toInt(), "",
    wrap = BoxWrap(StripSide.TAB, 0f, 0xFFFFCF4A.toInt(), 0xFF1C3045.toInt(), shell = 0xFFFFCF4A.toInt(), plainSpine = true),
)

/**
 * The Shelf home: the games as their boxes on wooden shelves, each at its real size (domain/look/BoxSize.kt).
 *
 * On the folded phone the first shelf holds every game, most recent first, spines out with the picked one turned to
 * show its front; its name, Play and its options are under it, and the shelves below hold the whole collection by
 * console (or by last play, or by name). On a tablet-size screen the collection is on the left and the picked game
 * stands large in the panel on the right.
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
    onSort: (ShelfSort) -> Unit,
    nav: ShelfNav,
) {
    val entries = RecentPlays.rememberEntries(viewModel.items)
    val focusIdx = focusedIndex.coerceIn(0, (entries.size - 1).coerceAtLeast(0))
    val entry = entries.getOrNull(focusIdx)
    OnNavKey(enabled = railFocused) { key ->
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
    val layout = LocalWindowLayout.current
    val shell = LocalShellInsets.current
    val direction = LocalLayoutDirection.current
    val sides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal).asPaddingValues()
    val start = sides.calculateStartPadding(direction)
    val end = sides.calculateEndPadding(direction)
    Box(Modifier.fillMaxSize().background(ShelfRoom.Wall).padding(top = shell.top)) {
        if (lookTopNav(layout)) {
            Row(Modifier.fillMaxSize()) {
                val panel = if (layout.widthDp >= 840f) 330.dp else 290.dp
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    Shelves(viewModel, entries, focusIdx, start + 28.dp, 18.dp, featured = false, onFocusChange, onLaunch, onOpenPorts, sort, onSort, nav)
                }
                PickedPanel(
                    viewModel, entry, onLaunch, onOpenPorts,
                    Modifier.width(panel + end).fillMaxHeight().background(ShelfRoom.Panel).padding(end = end),
                )
            }
        } else {
            Shelves(viewModel, entries, focusIdx, start + 22.dp, 22.dp, featured = true, onFocusChange, onLaunch, onOpenPorts, sort, onSort, nav)
        }
    }
}

/** The collection's shelves, scrolled up and down; [featured]: under a first shelf with the picked game. */
@Composable
private fun Shelves(
    viewModel: GamesViewModel,
    entries: List<RecentPlays.RailEntry>,
    focusIdx: Int,
    start: Dp,
    end: Dp,
    featured: Boolean,
    onFocusChange: (Int) -> Unit,
    onLaunch: (GameItem) -> Unit,
    onOpenPorts: () -> Unit,
    sort: ShelfSort,
    onSort: (ShelfSort) -> Unit,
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
            // a run's label needs about 6.4 dp a letter, and its count
            ShelfPlan.rows(groups, width, Sizes) { g -> if (g.label.length <= 1) 18f else g.label.length * 6.4f + 30f }
        }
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
            val shown = info.visibleItemsInfo.firstOrNull { it.index == at + 1 }
            if (shown == null || shown.offset < 0 || shown.offset + shown.size > info.viewportEndOffset - info.afterContentPadding) {
                list.animateScrollToItem(at + 1)
            }
        }
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = shell.bottom + 20.dp)) {
            if (featured) item(key = "picked") {
                // a Wii case stands a little under two thirds of the phone's width
                val scale = (whole.value * 0.003f).coerceIn(1.05f, 1.5f)
                Column {
                    PickedShelf(viewModel, entries, focusIdx, start, whole, scale, onFocusChange, onLaunch, onOpenPorts)
                    PickedLine(viewModel, entries.getOrNull(focusIdx), start, end, onLaunch, onOpenPorts)
                }
            }
            item(key = "sorts") { SortRow(sort, onSort, start, top = if (featured) 18.dp else 4.dp) }
            itemsIndexed(rows, key = { i, _ -> "shelf$i" }, contentType = { _, _ -> "shelf" }) { _, row ->
                ShelfRowView(viewModel, entries, row, focusIdx, start) { index ->
                    val item = (entries.getOrNull(index) as? RecentPlays.RailEntry.Game)?.item
                    when {
                        index != focusIdx || item == null -> {
                            onFocusChange(index)
                            // the picked game stands on the first shelf: that is where Play is
                            if (featured) scope.launch { list.animateScrollToItem(0) }
                        }
                        else -> onLaunch(item)
                    }
                }
            }
        }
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

@Composable
private fun SortRow(sort: ShelfSort, onSort: (ShelfSort) -> Unit, start: Dp, top: Dp) {
    Row(
        Modifier.fillMaxWidth().padding(top = top, bottom = 6.dp).horizontalScroll(rememberScrollState()).padding(start = start, end = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (s in ShelfSort.entries) ShelfChip(
            stringResource(
                when (s) {
                    ShelfSort.CONSOLE -> R.string.look_sort_console
                    ShelfSort.RECENT -> R.string.look_sort_recent
                    ShelfSort.NAME -> R.string.look_sort_name
                },
            ),
            chosen = s == sort,
        ) { onSort(s) }
    }
}

/** A square-cornered button of the Shelf look: the chosen one is wood. */
@Composable
internal fun ShelfChip(label: String, chosen: Boolean, ground: Color = ShelfRoom.Well, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (chosen) ShelfRoom.Wood else ground)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = chosen }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (chosen) ShelfRoom.Ink else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** One shelf: what stands on it, and the plank with the names of its runs. */
@Composable
private fun ShelfRowView(
    viewModel: GamesViewModel,
    entries: List<RecentPlays.RailEntry>,
    row: ShelfRow,
    focusIdx: Int,
    start: Dp,
    onTap: (Int) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().height((row.tallest * Sizes.scale + 10f).dp).padding(start = start),
            horizontalArrangement = Arrangement.spacedBy(Sizes.groupGap.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            for (run in row.runs) Row(
                Modifier.width(run.width.dp),
                horizontalArrangement = Arrangement.spacedBy(Sizes.gap(run.pose).dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                for (index in run.games) {
                    val item = (entries.getOrNull(index) as? RecentPlays.RailEntry.Game)?.item ?: continue
                    OnShelf(viewModel, item, run.pose, picked = index == focusIdx, onClick = { onTap(index) }) { viewModel.optionsKey = item.key }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().height(PlankFace + PlankEdge + 6.dp).plank().padding(start = start),
            horizontalArrangement = Arrangement.spacedBy(Sizes.groupGap.dp),
        ) {
            for (run in row.runs) Box(Modifier.width(run.width.dp).height(PlankFace), contentAlignment = Alignment.CenterStart) {
                if (run.count > 0) Text(
                    if (run.label.length <= 1) run.label else "${run.label}  ${run.count}",
                    color = ShelfRoom.WoodInk, fontSize = 11.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A game on its shelf; the picked one is pulled up a little and marked. */
@Composable
private fun OnShelf(viewModel: GamesViewModel, item: GameItem, pose: ShelfPose, picked: Boolean, onClick: () -> Unit, onOptions: () -> Unit) {
    val media = mediaOf(item)
    val on by animateFloatAsState(if (picked) 1f else 0f, tween(180, easing = FastOutSlowInEasing), label = "picked")
    val base = Modifier
        .graphicsLayer { translationY = -6.dp.toPx() * on }
        .shelfMark({ on }, 2.dp)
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
    onFocusChange: (Int) -> Unit,
    onLaunch: (GameItem) -> Unit,
    onOpenPorts: () -> Unit,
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
    val height = (tallest * scale + 14f).dp
    Column(Modifier.fillMaxWidth()) {
        LazyRow(
            state = state,
            modifier = Modifier.fillMaxWidth().height(height),
            contentPadding = PaddingValues(start = start, end = start, top = 6.dp),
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
                        .width(lerp((media.box.depth * scale).dp, (media.box.across * scale).dp + 24.dp, open))
                        .onShelf(
                            title,
                            onClick = { if (!picked) onFocusChange(index) else if (item != null) onLaunch(item) else onOpenPorts() },
                            onLongClick = item?.let { { onFocusChange(index); viewModel.optionsKey = it.key } },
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
        Box(Modifier.fillMaxWidth().height(PlankFace + PlankEdge + 10.dp).plank())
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

/** Under the first shelf: the picked game's name and line, Play and its options. */
@Composable
private fun PickedLine(
    viewModel: GamesViewModel, entry: RecentPlays.RailEntry?, start: Dp, end: Dp,
    onLaunch: (GameItem) -> Unit, onOpenPorts: () -> Unit,
) {
    Crossfade(entry, animationSpec = tween(160), label = "pickedLine") { shown ->
        Row(
            Modifier.fillMaxWidth().padding(start = start, end = end).heightIn(min = 58.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val item = (shown as? RecentPlays.RailEntry.Game)?.item
            Column(Modifier.weight(1f)) {
                Text(
                    item?.title ?: stringResource(R.string.home_all_ports), color = Color.White, fontSize = 20.sp, lineHeight = 23.sp,
                    fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    item?.let { gameLine(it) } ?: stringResource(R.string.home_all_ports_note), color = ShelfRoom.Soft, fontSize = 14.sp, lineHeight = 17.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            PlayButton(item, Modifier) { if (item != null) onLaunch(item) else onOpenPorts() }
            if (item != null) OptionsButton(ShelfRoom.Well, ButtonShape, 50.dp) { viewModel.optionsKey = item.key }
        }
    }
}

@Composable
private fun PlayButton(item: GameItem?, modifier: Modifier, onClick: () -> Unit) {
    val opens = item == null || item is GameItem.Built
    MainButton(
        if (opens) Icons.Filled.GridView else Icons.Filled.PlayArrow, stringResource(if (opens) R.string.home_open else R.string.games_play),
        ShelfRoom.Yellow, ShelfRoom.Ink, ButtonShape, 52.dp, modifier, onClick,
    )
}

/** The picked game beside the shelves: its case, large, and what can be done with it. */
@Composable
private fun PickedPanel(
    viewModel: GamesViewModel, entry: RecentPlays.RailEntry?, onLaunch: (GameItem) -> Unit, onOpenPorts: () -> Unit, modifier: Modifier,
) {
    val shell = LocalShellInsets.current
    BoxWithConstraints(modifier) {
        val inner = maxWidth - 52.dp
        // the words and the buttons need about 250 dp; the box takes what is left, at one scale for every game
        val room = (maxHeight - shell.bottom - 250.dp).coerceAtLeast(126.dp)
        val scale = minOf(room.value / BoxSizes.DVD.height, inner.value / 193f, 1.7f)
        Crossfade(entry, animationSpec = tween(200), label = "pickedPanel") { shown ->
            val item = (shown as? RecentPlays.RailEntry.Game)?.item
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 26.dp, end = 26.dp, top = 24.dp, bottom = shell.bottom + 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val tap = Modifier.onShelf(
                    item?.title ?: stringResource(R.string.look_the_shop),
                    onClick = { if (item != null) onLaunch(item) else onOpenPorts() },
                    onLongClick = item?.let { { viewModel.optionsKey = it.key } },
                )
                val box = item?.let { mediaOf(it).box } ?: ShopMedia.box
                val own = minOf(scale, room.value / box.height, inner.value / box.across)
                if (item != null) ItemBox(viewModel, item, own, tap)
                else GameBox(ShopMedia, "", own, "", null, null, tap) { w, _ -> ShopFace(w) }
                Spacer(Modifier.height(22.dp))
                Text(
                    item?.title ?: stringResource(R.string.home_all_ports), color = Color.White, fontSize = 26.sp, lineHeight = 29.sp,
                    fontWeight = FontWeight.ExtraBold, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    item?.let { gameLine(it) } ?: stringResource(R.string.home_all_ports_note), color = ShelfRoom.Soft, fontSize = 15.sp, lineHeight = 20.sp,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 18.dp),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PlayButton(item, Modifier.weight(1f)) { if (item != null) onLaunch(item) else onOpenPorts() }
                    if (item != null) OptionsButton(ShelfRoom.Button, ButtonShape, 52.dp) { viewModel.optionsKey = item.key }
                }
                if (item != null) {
                    Box(
                        Modifier.padding(top = 10.dp).fillMaxWidth().height(48.dp).clip(ButtonShape).background(ShelfRoom.Button)
                            .clickable(role = Role.Button) { viewModel.posterKey = item.key },
                        contentAlignment = Alignment.Center,
                    ) { Text(stringResource(R.string.poster_change), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                }
            }
        }
    }
}
