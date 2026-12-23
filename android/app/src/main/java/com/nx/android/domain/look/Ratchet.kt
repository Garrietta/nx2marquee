package com.nx.android.domain.look

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToLong

/**
 * A row that moves by whole games under a finger, as a ratchet does.
 *
 * @param notch how far a finger goes for one game, in pixels
 */
class Ratchet(private val notch: Float) {

    /** The way since the last notch: against the end of the row it stops just before the next. */
    var slack = 0f
        private set

    /**
     * The finger went [by] further. For each notch it passed [step] is asked for a game on (1: the row goes with the finger, to the
     * left) or back (-1), and says whether there was one.
     */
    fun pull(by: Float, step: (Int) -> Boolean) {
        slack += by
        while (abs(slack) >= notch) {
            val on = slack < 0f
            if (!step(if (on) 1 else -1)) {
                slack = if (on) -notch else notch
                return
            }
            slack += if (on) notch else -notch
        }
    }

    /** The finger left the row. */
    fun letGo() {
        slack = 0f
    }

    /**
     * When a flick at [speed] pixels a second passes the notches it has the force for, in milliseconds after the finger left: as a
     * glide that slows down evenly would, each a little later than the one before.
     */
    fun flick(speed: Float): List<Long> {
        val fast = abs(speed)
        val notches = (REACH * fast / BRAKE / notch).toInt().coerceAtMost(MOST)
        return List(notches) { i -> (-ln(1f - (i + 1) * notch * BRAKE / fast) / BRAKE * 1000f).roundToLong() }
    }

    private companion object {
        const val BRAKE = 4.2f

        /** The part of a glide that counts: its last tenth takes longer than the rest of it. */
        const val REACH = 0.9f
        const val MOST = 16
    }
}
