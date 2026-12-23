package com.nx.android.domain.look

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToLong

/**
 * A row that moves by whole games under a finger, as a ratchet does.
 *
 * @param notch how far a finger goes from one game to the next, in pixels
 */
class Ratchet(private val notch: Float) {

    /**
     * How far the finger is from the middle of its notch. The next game takes over a little past half way, so a short pull is
     * enough for one, and a finger that trembles there does not go back and forth.
     */
    var slack = 0f
        private set
    private val edge = notch * EDGE

    /**
     * The finger went [by] further. For each notch it came into [step] is asked for a game on (1: the row goes with the finger, to
     * the left) or back (-1), and says whether there was one.
     */
    fun pull(by: Float, step: (Int) -> Boolean) {
        slack += by
        while (abs(slack) >= edge) {
            val on = slack < 0f
            if (!step(if (on) 1 else -1)) {
                slack = if (on) -edge else edge
                return
            }
            slack += if (on) notch else -notch
        }
    }

    /**
     * The finger left the row at [speed] pixels a second. When the notches its flick has the force for go by, in milliseconds from
     * now: as a glide that slows down evenly comes into them, each a little later than the one before.
     */
    fun letGo(speed: Float): List<Long> {
        val first = edge - if (speed < 0f) -slack else slack
        slack = 0f
        if (abs(speed) < notch * SLOWEST) return emptyList()
        val force = abs(speed) * FORCE / BRAKE
        val far = force * REACH - first
        val notches = if (far < 0f) 0 else (1 + (far / notch).toInt()).coerceAtMost(MOST)
        return List(notches) { i -> (-ln(1f - (first + i * notch) / force) / BRAKE * 1000f).roundToLong() }
    }

    private companion object {
        /** Where a notch ends, in notches from its middle. */
        const val EDGE = 0.65f

        /** A finger that leaves at fewer notches a second than this has stopped, and flicks nothing. */
        const val SLOWEST = 5f

        /** The part of the finger's speed the row takes from a flick. */
        const val FORCE = 0.6f
        const val BRAKE = 4.2f

        /** The part of a glide that counts: its last tenth takes longer than the rest of it. */
        const val REACH = 0.9f
        const val MOST = 16
    }
}
