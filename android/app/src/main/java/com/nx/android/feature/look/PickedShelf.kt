package com.nx.android.feature.look

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.horizontalScrollAxisRange
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nx.android.R
import com.nx.android.domain.look.BoxSizes
import com.nx.android.domain.look.Ratchet
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.switch2.RecentPlays
import com.nx.android.feature.switch2.keyOf
import com.nx.android.feature.switch2.switchStep
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * The folded phone's first shelf: the picked game at its left with its front out, the ones after it spine out to its right.
 * It moves as a ratchet does (domain/look/Ratchet.kt): a game a notch, with a tick, and each box turns from its spine to its
 * front as it comes to the left.
 */

/** How far a finger goes for a game. */
private val Notch = 44.dp

/** The room beside the box that has its front out. */
private val Beside = 13.dp

/** How much of the way to the next notch the shelf leans after the finger: it is felt before it jumps. */
private const val LEAN = 0.16f

/**
 * Which boxes are turned, and how far: 0 shows the spine, 1 the front. The shelf has no place of its own to scroll to: it stands
 * where the turned boxes pull it, so the two never come apart, however fast the picks follow each other.
 */
@Stable
private class Turning(first: Int) {
    private val boxes = mutableStateMapOf<Int, Animatable<Float, AnimationVector1D>>(first to Animatable(1f))
    private var target = first

    /** The boxes that are more than a spine now. */
    val turned: Set<Int> get() = boxes.keys

    fun of(index: Int): Float = boxes[index]?.value ?: 0f

    /** Turns [index] to its front and the others back, each from where it is and at the speed it has. */
    suspend fun to(index: Int) {
        target = index
        // (from far off it does not run past everything in between)
        if (boxes.keys.none { abs(it - index) <= FAR }) boxes.clear()
        boxes.getOrPut(index) { Animatable(0f) }
        coroutineScope {
            for ((i, turn) in boxes.toMap()) launch {
                turn.animateTo(if (i == index) 1f else 0f, spring(dampingRatio = 1f, stiffness = 1_300f))
                if (i != target) boxes.remove(i)
            }
        }
    }

    private companion object {
        const val FAR = 14
    }
}

/** The hand on the shelf: what the finger does to the [Ratchet], and what a flick goes on to do by itself. */
@Stable
private class ShelfHand(private val scope: CoroutineScope, notch: Float, private val step: (Int) -> Boolean) {
    private val ratchet = Ratchet(notch)

    /** How far the shelf leans after the finger, in pixels. */
    val lean = Animatable(0f)

    /** A flick still runs: the next touch stops it, and is no tap. */
    var running by mutableStateOf(false)
        private set
    private var run: Job? = null

    fun hold() {
        run?.cancel()
        running = false
    }

    fun pull(by: Float) {
        ratchet.pull(by, step)
        leanTo(ratchet.slack * LEAN)
    }

    fun letGo(speed: Float) {
        ratchet.letGo()
        leanTo(0f)
        val notches = ratchet.flick(speed)
        if (notches.isEmpty()) return
        running = true
        run = scope.launch {
            var now = 0L
            for (then in notches) {
                delay(then - now)
                now = then
                if (!step(if (speed < 0f) 1 else -1)) break
            }
            running = false
        }
    }

    private fun leanTo(px: Float) {
        scope.launch { lean.animateTo(px, spring(dampingRatio = 1f, stiffness = 2_400f)) }
    }
}

@Composable
internal fun PickedShelf(
    viewModel: GamesViewModel,
    entries: List<RecentPlays.RailEntry>,
    focusIdx: Int,
    start: Dp,
    whole: Dp,
    scale: Float,
    hands: ShelfHands,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val turning = remember { Turning(focusIdx) }
    // where the hand is (several notches can pass before the next frame knows the new pick), and the pick that ticked last
    val place = remember { intArrayOf(focusIdx, focusIdx) }
    SideEffect { place[0] = focusIdx }
    LaunchedEffect(focusIdx) {
        if (place[1] != focusIdx) view.switchStep(forward = focusIdx > place[1], vertical = false)
        place[1] = focusIdx
        // (in the shelf's own scope: the next pick takes the boxes over in the middle of their turn)
        scope.launch { turning.to(focusIdx) }
    }
    val step by rememberUpdatedState<(Int) -> Boolean>({ by ->
        val to = place[0] + by
        val there = to in entries.indices
        if (there) {
            place[0] = to
            hands.pick(to)
        }
        there
    })
    val notch = with(LocalDensity.current) { Notch.toPx() }
    val hand = remember(notch) { ShelfHand(scope, notch) { step(it) } }

    // as tall as the player's tallest box
    val tallest = remember(entries) { entries.indices.maxOfOrNull { boxAt(entries, it).height } ?: BoxSizes.DVD.height }
    val tall = (tallest * scale).dp
    val stand = LampRoom + tall - StandIn
    // the boxes there are to see: from the one that went by last to the shelf's right end
    val seen by remember(entries, whole, scale) {
        derivedStateOf {
            val turned = turning.turned.filter { it in entries.indices }.ifEmpty { listOf(0) }
            var last = turned.max()
            var room = whole.value
            while (last < entries.lastIndex && room > 0f) room -= boxAt(entries, ++last).depth * scale + Sizes.spineGap
            (turned.min() - 1).coerceAtLeast(0)..last
        }
    }
    val range = seen
    Box(
        Modifier
            .fillMaxWidth()
            .height(stand + Plank)
            .shelfBay(Maple.board(), stand, cut = 0f)
            .draggable(
                rememberDraggableState(hand::pull), Orientation.Horizontal, startDragImmediately = hand.running,
                onDragStarted = { hand.hold() }, onDragStopped = { hand.letGo(it) },
            )
            .semantics {
                horizontalScrollAxisRange = ScrollAxisRange({ focusIdx.toFloat() }, { entries.lastIndex.coerceAtLeast(0).toFloat() })
                scrollBy { x, _ -> step(if (x > 0f) 1 else -1) }
            },
    ) {
        Layout(
            content = {
                for (index in range) {
                    val entry = entries.getOrNull(index) ?: continue
                    key(keyOf(entry)) {
                        // (its neighbours' pictures are read before they are asked for)
                        val near = abs(index - focusIdx) <= 1 || index in turning.turned
                        TurningBox(viewModel, entry, index == focusIdx, near, scale, { turning.of(index) }, hands) { hands.pick(index) }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = LampRoom).height(tall),
        ) { measurables, constraints ->
            val boxes = measurables.map { it.measure(Constraints()) }
            // each box's place counted from the first, and where the turned ones pull the shelf to
            val at = FloatArray(boxes.size)
            var x = 0f
            var pulled = 0f
            var pull = 0f
            for (i in boxes.indices) {
                val open = turning.of(range.first + i)
                at[i] = x
                pulled += open * x
                pull += open
                x += boxes[i].width + Sizes.spineGap.dp.toPx() + Beside.toPx() * (open + turning.of(range.first + i + 1)).coerceAtMost(1f)
            }
            val left = start.toPx() - if (pull > 0f) pulled / pull else 0f
            layout(constraints.maxWidth, constraints.maxHeight) {
                for (i in boxes.indices) boxes[i].place((left + at[i] + hand.lean.value).roundToInt(), constraints.maxHeight - boxes[i].height)
            }
        }
    }
}

/**
 * A box between its spine and its front, seen straight on: while it turns, the one gets narrower and the other wider, and nothing
 * else changes. At rest there is only one of them.
 *
 * @param near it is turned, or may be next: its front is at hand
 * @param open how far it is turned: 0 to 1, read while the shelf is laid out and drawn
 */
@Composable
private fun TurningBox(
    viewModel: GamesViewModel, entry: RecentPlays.RailEntry, picked: Boolean, near: Boolean, scale: Float, open: () -> Float, hands: ShelfHands, onPick: () -> Unit,
) {
    val item = (entry as? RecentPlays.RailEntry.Game)?.item
    val title = item?.title ?: stringResource(R.string.look_the_shop)
    val media = item?.let(::mediaOf) ?: ShopMedia
    val tap = Modifier
        .onShelf(
            title, onClick = { if (picked) hands.open(item) else onPick() },
            onLongClick = item?.let { { if (!picked) onPick(); hands.options(it) } },
        )
        .semantics { selected = picked }
    if (!near) {
        Spine(title, media, scale, item?.let { rememberSpinePaint(viewModel, it, media) }, tap)
        return
    }
    Layout(
        contents = listOf<@Composable () -> Unit>(
            { Spine(title, media, scale, item?.let { rememberSpinePaint(viewModel, it, media) }, Modifier.turnedAway { open() }) },
            {
                val turn = Modifier.turnedAway { 1f - open() }
                if (item != null) ItemBox(viewModel, item, scale, turn) else GameBox(media, "", scale, title, null, null, turn) { w, _ -> ShopFace(w) }
            },
        ),
        modifier = tap,
    ) { (spines, fronts), _ ->
        val spine = spines.first().measure(Constraints())
        val front = fronts.first().measure(Constraints())
        val face = open().coerceIn(0f, 1f)
        val side = 1f - face
        val edge = (spine.width * side).roundToInt()
        val tall = maxOf(spine.height, front.height)
        layout(edge + (front.width * face).roundToInt(), tall) {
            if (side > THIN) spine.placeWithLayer(0, tall - spine.height) { narrow(side) }
            if (face > THIN) front.placeWithLayer(edge, tall - front.height) { narrow(face) }
        }
    }
}

private const val THIN = 0.02f

private fun GraphicsLayerScope.narrow(to: Float) {
    scaleX = to
    transformOrigin = TransformOrigin(0f, 1f)
}

/** A side that is turned from the lamp darkens: [by] is 0 while it faces the room, 1 on its edge. */
private fun Modifier.turnedAway(by: () -> Float): Modifier = drawWithContent {
    drawContent()
    val a = by().coerceIn(0f, 1f)
    if (a > 0.01f) drawRect(Color.Black.copy(alpha = 0.5f * a))
}
