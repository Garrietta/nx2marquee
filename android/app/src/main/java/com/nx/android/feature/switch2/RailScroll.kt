package com.nx.android.feature.switch2

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.withFrameNanos
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * How the Switch 2 home's games move: a card at a time, the one at the leading edge being the focused one.
 */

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
internal fun LazyListState.anchorPosition(): Float? {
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
 * critically damped spring, so each card passes the edge once (and ticks once). [onLanded] has the card it
 * came to rest on: with the phone's animations off the last ones pass in a single frame.
 */
internal class TileSnapFling(
    private val state: LazyListState,
    private val flickVelocity: Float,
    private val maxTiles: Int,
    private val flinging: MutableState<Boolean>,
    private val onLanded: (Int) -> Unit,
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
        if (abs(distance) < 0.5f) {
            onLanded(target)
            return 0f
        }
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
        onLanded(state.anchorIndex())
        return 0f
    }

    private companion object {
        const val STIFFNESS = 380f
    }
}
