package com.nx.android.feature.handheld

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.design.Detents
import com.nx.android.core.design.LocalInks
import com.nx.android.core.design.Wide
import com.nx.android.core.design.groove
import com.nx.android.domain.line.Line
import com.nx.android.domain.line.LineGame
import com.nx.android.domain.line.LineShelf
import com.nx.android.domain.line.LineStop
import com.nx.android.domain.line.Ruler
import com.nx.android.domain.line.Shelves
import com.nx.android.domain.line.Spot
import com.nx.android.domain.line.Stop
import com.nx.android.feature.discover.DiscoverViewModel
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.look.onShelf
import kotlin.math.abs

/** The room between two boxes, before the first, and over the tallest one inside its groove. */
private val BoxGap = 12.dp
private val RowStart = 16.dp
private val HeadRoom = 10.dp
private val Lip = 2.dp

/** How large the boxes stand on each stop, in dp a millimetre: the games to go back to largest, the far ones smallest. */
internal fun scaleOf(stop: Stop, wide: Boolean): Float = when (stop) {
    Stop.NOW -> if (wide) 1.2f else 1.14f
    Stop.ALL -> 0.72f
    else -> if (wide) 1f else 0.94f
}

/** One row of the rack: a stop's name, or a shelf. */
private sealed interface RackRow {
    /** What a home without games says, before the shop's shelves. */
    data object Welcome : RackRow
    data class Name(val stop: LineStop) : RackRow
    data class Shelf(val stop: Stop, val shelf: LineShelf, val first: Boolean) : RackRow
}

/**
 * Where everything on the rack stands, in pixels, worked out before it is drawn: the rack scrolls to a shelf it has not shown yet,
 * and the stick finds the box nearest to the one it leaves.
 */
@Stable
internal class RackPlan(val line: Line, val wide: Boolean, private val density: Density, private val hand: HandState, val welcome: Boolean = false) {
    private val rows: List<RackRow> = (if (welcome) listOf(RackRow.Welcome) else emptyList<RackRow>()) + line.stops.flatMap { s -> listOf(RackRow.Name(s)) + s.shelves.mapIndexed { i, shelf -> RackRow.Shelf(s.stop, shelf, i == 0) } }
    internal val list: List<Any> get() = rows

    val nameHeight: Dp = with(density) { 20.dp + 30.sp.toDp() }

    /** The label's part of a shelf's height; the one shelf of a stop that needs no label keeps only the room a picked box rises into. */
    fun labelHeight(shelf: String): Dp = if (shelf == Shelves.LATELY || shelf == Shelves.COMING) 14.dp else with(density) { 18.dp + 16.sp.toDp() }

    private val tallest = HashMap<Pair<Stop, String>, Float>()

    /** The tallest box of a shelf, in millimetres. */
    fun tallest(stop: Stop, shelf: LineShelf): Float = tallest.getOrPut(stop to shelf.id) { shelf.games.maxOf { mediaOf(it).box.height } }

    fun shelfHeight(stop: Stop, shelf: LineShelf): Dp = labelHeight(shelf.id) + HeadRoom + (tallest(stop, shelf) * scaleOf(stop, wide)).dp + Lip

    private val column: Ruler by lazy {
        Ruler(rows.map { with(density) { it.height().roundToPx().toFloat() } }, 0f, 0f)
    }

    val welcomeHeight: Dp = with(density) { 236.dp + 60.sp.toDp() }

    private fun RackRow.height(): Dp = when (this) {
        RackRow.Welcome -> welcomeHeight
        is RackRow.Name -> nameHeight
        is RackRow.Shelf -> shelfHeight(stop, shelf)
    }

    private val rulers = HashMap<Pair<Stop, String>, Ruler>()

    /** The boxes of a shelf along its row. */
    fun ruler(stop: Stop, shelf: LineShelf): Ruler = rulers.getOrPut(stop to shelf.id) {
        val scale = scaleOf(stop, wide)
        with(density) {
            Ruler(
                shelf.games.map { g -> mediaOf(g).box.let { ((it.depth * com.nx.android.domain.look.BoxSize.TURN * scale).dp + (it.width * scale).dp).roundToPx().toFloat() } },
                BoxGap.roundToPx().toFloat(), RowStart.roundToPx().toFloat(),
            )
        }
    }

    private fun rowIndex(stop: Stop, shelf: String): Int = rows.indexOfFirst { it is RackRow.Shelf && it.stop == stop && it.shelf.id == shelf }

    private fun scrolled(list: LazyListState, ruler: Ruler): Float = ruler.scrolled(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset.toFloat())

    /** The picked shelf can be seen: the stick goes on from it. */
    fun inSight(spot: Spot): Boolean {
        val at = rowIndex(spot.stop, spot.shelf).takeIf { it >= 0 } ?: return false
        val top = scrolled(hand.rack, column)
        val view = hand.rack.layoutInfo.viewportSize.height
        return view == 0 || column.edge(at + 1) > top + view * 0.2f && column.edge(at) < top + view * 0.8f
    }

    /** The game in the middle of what is on screen: where the stick goes when the finger has scrolled away from its own. */
    fun middle(): Spot? {
        val view = hand.rack.layoutInfo.viewportSize
        val row = rows.getOrNull(column.nearest(scrolled(hand.rack, column) + view.height * 0.45f))
        val shelf = row as? RackRow.Shelf ?: rows.dropWhile { it !== row }.firstNotNullOfOrNull { it as? RackRow.Shelf } ?: return null
        return Spot(shelf.stop, shelf.shelf.id, shelf.shelf.games[nearestAt(shelf.stop, shelf.shelf, view.width / 2f)].key)
    }

    /** The stop whose part of the line is on screen. */
    fun stopInSight(): Stop? {
        val at = column.nearest(scrolled(hand.rack, column) + hand.rack.layoutInfo.viewportSize.height * 0.4f)
        return when (val row = rows.getOrNull(at)) {
            is RackRow.Name -> row.stop.stop
            is RackRow.Shelf -> row.stop
            RackRow.Welcome, null -> null
        }
    }

    /** The box of a shelf that stands nearest to [x], a place on the screen's width. */
    private fun nearestAt(stop: Stop, shelf: LineShelf, x: Float): Int = ruler(stop, shelf).let { it.nearest(x + scrolled(hand.row(stop, shelf.id), it)) }

    /** Where the picked box's middle is across the screen. */
    private fun across(spot: Spot): Float {
        val shelf = line.shelf(spot) ?: return 0f
        val r = ruler(spot.stop, shelf)
        val i = shelf.games.indexOfFirst { it.key == spot.key }.coerceAtLeast(0)
        return r.centre(i) - scrolled(hand.row(spot.stop, spot.shelf), r)
    }

    /** The spot one click away, or null where the shelf or the line ends. */
    fun click(spot: Spot, dx: Int, dy: Int): Spot? {
        if (hand.away && !inSight(spot)) return middle()
        if (dx != 0) return line.along(spot, dx)
        val x = across(spot)
        return line.down(spot, dy) { stop, shelf -> nearestAt(stop, shelf, x) }
    }

    /** Brings the picked box under the eye: its shelf to the middle of the rack (a stop's first one with the stop's name), the box to the middle of its row. */
    suspend fun reveal(spot: Spot, along: Boolean, atOnce: Boolean) {
        val shelf = line.shelf(spot) ?: return
        if (along) {
            val r = ruler(spot.stop, shelf)
            val row = hand.row(spot.stop, spot.shelf)
            val view = row.layoutInfo.viewportSize.width.toFloat().takeIf { it > 0f } ?: hand.rack.layoutInfo.viewportSize.width.toFloat()
            val i = shelf.games.indexOfFirst { it.key == spot.key }
            if (view > 0f && i >= 0) to(row, r, r.toCentre(i, view, view / 2), view, i, atOnce)
            return
        }
        val at = rowIndex(spot.stop, spot.shelf)
        val view = hand.rack.layoutInfo.viewportSize.height.toFloat()
        if (at < 0 || view <= 0f) return
        val top = column.edge(at)
        val bottom = column.edge(at + 1)
        val first = (rows[at] as RackRow.Shelf).first
        val name = if (first) column.edge(at - 1) else top
        // the stop's name and its first shelf together, when both fit
        val want = if (first && bottom - name <= view) name else top - (view - (bottom - top)) / 2
        to(hand.rack, column, want.coerceIn(0f, (column.end - view * 0.6f).coerceAtLeast(0f)), view, at, atOnce)
    }

    private suspend fun to(list: LazyListState, ruler: Ruler, want: Float, view: Float, near: Int, atOnce: Boolean) {
        val by = want - scrolled(list, ruler)
        if (abs(by) < 1f) return
        // far away: straight there, without drawing everything between
        if (atOnce || abs(by) > view * 2.4f) list.scrollToItem(near, (want - ruler.scrolled(near, 0f)).toInt())
        else list.animateScrollBy(by, Detents.move())
    }
}

/** The shelves, scrolled up and down: every stop's name, and its shelves under it. A tap picks a game, a tap on the picked one is a push. */
@Composable
internal fun Rack(
    plan: RackPlan, hand: HandState, games: GamesViewModel, shop: DiscoverViewModel, progress: (LineGame) -> Float?,
    onPick: (Spot) -> Unit, onPush: (LineGame) -> Unit, onHold: (LineGame) -> Unit, modifier: Modifier = Modifier, welcome: @Composable () -> Unit = {},
) {
    LazyColumn(state = hand.rack, modifier = modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp)) {
        items(
            plan.list.size,
            key = { i -> when (val row = plan.list[i] as RackRow) { RackRow.Welcome -> "welcome"; is RackRow.Name -> row.stop.stop.name; is RackRow.Shelf -> "${row.stop}/${row.shelf.id}" } },
            contentType = { i -> (plan.list[i] as RackRow)::class },
        ) { i ->
            when (val row = plan.list[i] as RackRow) {
                RackRow.Welcome -> Box(Modifier.fillMaxWidth().height(plan.welcomeHeight)) { welcome() }
                is RackRow.Name -> StopName(row.stop, plan.nameHeight)
                is RackRow.Shelf -> ShelfRow(plan, row.stop, row.shelf, hand, games, shop, progress, onPick, onPush, onHold)
            }
        }
    }
}

/** A stop's name and what it means, printed on the shell. */
@Composable
private fun StopName(stop: LineStop, height: Dp) {
    val inks = LocalInks.current
    Row(Modifier.fillMaxWidth().height(height).padding(start = RowStart, end = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
        Text(stopName(stop.stop), color = inks.print, style = Wide.name(26.sp), maxLines = 1, modifier = Modifier.semantics { heading() })
        Text(
            stopSays(stop.stop), color = inks.soft, fontSize = 13.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 10.dp, bottom = 3.dp),
        )
    }
}

@Composable
internal fun stopName(stop: Stop): String = stringResource(
    when (stop) {
        Stop.NOW -> R.string.hand_now
        Stop.READY -> R.string.hand_ready
        Stop.COMING -> R.string.hand_coming
        Stop.STEP -> R.string.hand_step
        Stop.ALL -> R.string.hand_all
    },
)

@Composable
private fun stopSays(stop: Stop): String = stringResource(
    when (stop) {
        Stop.NOW -> R.string.hand_now_says
        Stop.READY -> R.string.hand_ready_says
        Stop.COMING -> R.string.hand_coming_says
        Stop.STEP -> R.string.hand_step_says
        Stop.ALL -> R.string.hand_all_says
    },
)

/** A shelf's label: its console, or where its games are. */
@Composable
private fun shelfName(shelf: LineShelf): String = when {
    shelf.id == Shelves.BUILD -> stringResource(R.string.hand_shelf_build)
    shelf.id == Shelves.APPS -> stringResource(R.string.hand_shelf_apps)
    shelf.id == Shelves.SOURCES -> stringResource(R.string.hand_shelf_sources)
    shelf.id.startsWith(Shelves.SERVER) -> stringResource(R.string.hand_shelf_server, shelf.games.first().system)
    else -> shelf.games.first().system
}

/** One shelf: its label on the shell, and the games standing in the groove under it. */
@Composable
private fun ShelfRow(
    plan: RackPlan, stop: Stop, shelf: LineShelf, hand: HandState, games: GamesViewModel, shop: DiscoverViewModel, progress: (LineGame) -> Float?,
    onPick: (Spot) -> Unit, onPush: (LineGame) -> Unit, onHold: (LineGame) -> Unit,
) {
    val inks = LocalInks.current
    val row = hand.row(stop, shelf.id)
    val scale = scaleOf(stop, plan.wide)
    val label = plan.labelHeight(shelf.id)
    val picked by remember(stop, shelf.id) { derivedStateOf { hand.spot?.takeIf { it.stop == stop && it.shelf == shelf.id }?.key } }
    Box(Modifier.fillMaxWidth().height(plan.shelfHeight(stop, shelf))) {
        Box(Modifier.padding(top = label).fillMaxSize().groove(inks).pickedGlow(plan, stop, shelf, hand, row))
        if (shelf.id != Shelves.LATELY && shelf.id != Shelves.COMING) ShelfLabel(shelfName(shelf), shelf.games.size, label)
        LazyRow(
            state = row,
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(BoxGap),
            contentPadding = PaddingValues(start = RowStart, end = 220.dp, bottom = Lip),
        ) {
            items(shelf.games, key = { it.key }, contentType = { it.systemId }) { game ->
                val on by remember(game.key) { derivedStateOf { picked == game.key } }
                val light = rememberLight(game, progress)
                LineBox(
                    game, scale, games, shop, hand,
                    Modifier
                        .underStick(on)
                        .light(light, inks)
                        .onShelf(game.title, onClick = { if (on) onPush(game) else onPick(Spot(stop, shelf.id, game.key)) }, onLongClick = { onHold(game) }),
                )
            }
        }
    }
}

@Composable
private fun BoxScope.ShelfLabel(name: String, count: Int, height: Dp) {
    val inks = LocalInks.current
    Column(Modifier.align(Alignment.TopStart).height(height).padding(start = RowStart, end = 16.dp, bottom = 11.dp), verticalArrangement = Arrangement.Bottom) {
        Row {
            Text(name, color = inks.print, style = Wide.label(14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Text("$count", color = inks.soft, style = Wide.count(14.sp), maxLines = 1, modifier = Modifier.padding(start = 7.dp))
        }
    }
}

/** The picked game's colour on the wall of its groove, as if the box were lit from behind. */
private fun Modifier.pickedGlow(plan: RackPlan, stop: Stop, shelf: LineShelf, hand: HandState, row: LazyListState): Modifier = drawBehind {
    val spot = hand.spot ?: return@drawBehind
    if (spot.stop != stop || spot.shelf != shelf.id) return@drawBehind
    val i = shelf.games.indexOfFirst { it.key == spot.key }
    if (i < 0) return@drawBehind
    val ruler = plan.ruler(stop, shelf)
    val x = ruler.centre(i) - ruler.scrolled(row.firstVisibleItemIndex, row.firstVisibleItemScrollOffset.toFloat())
    val tint = (hand.tints[spot.key] ?: plainTint(shelf.games[i])).color
    val r = size.height * 1.05f
    drawRect(
        Brush.radialGradient(listOf(tint.copy(alpha = 0.8f), tint.copy(alpha = 0.28f), Color.Transparent), center = Offset(x, size.height * 0.5f), radius = r),
        size = Size(size.width, size.height - 2.dp.toPx()),
    )
}

/** Keeps the picked game in sight as the stick moves, and puts everything in its place at once when the home is first drawn. */
@Composable
internal fun RevealPicked(plan: RackPlan, hand: HandState) {
    val drawn by remember(hand) { derivedStateOf { hand.rack.layoutInfo.viewportSize.height > 0 } }
    val settled = remember(plan.wide) { booleanArrayOf(false) }
    val spot = hand.spot
    LaunchedEffect(hand) { hand.rack.interactionSource.interactions.collect { if (it is DragInteraction.Start) hand.away = true } }
    LaunchedEffect(spot, plan, drawn) {
        if (spot == null || !drawn) return@LaunchedEffect
        plan.reveal(spot, along = true, atOnce = !settled[0])
    }
    LaunchedEffect(spot?.stop, spot?.shelf, plan.wide, plan.welcome, drawn) {
        // (a home without games shows what it says about that, not the first of the shop's)
        if (spot == null || !drawn || plan.welcome && !hand.moving) return@LaunchedEffect
        plan.reveal(spot, along = false, atOnce = !settled[0])
        settled[0] = true
    }
}
