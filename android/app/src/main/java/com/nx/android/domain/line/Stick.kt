package com.nx.android.domain.line

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sign

/** One click of the stick: along the shelf ([dx]) or between shelves ([dy]); one of them is 1 or -1, the other 0. */
data class Click(val dx: Int, val dy: Int)

/**
 * The stick under the thumb, without a screen: a slide is counted in clicks as a rotary knob's turn is, so the hand learns how far
 * one game is. A shelf is further than a game. Held far out it goes on by itself, faster along a shelf the longer it is held.
 * A press that never became a slide is a push.
 *
 * Distances are in dp and times in milliseconds. [move] and [tick] give the clicks to act on.
 */
class Stick(private val detent: Float = 27f, private val slack: Float = 13f, private val far: Float = 82f) {
    private enum class Axis { X, Y }

    private var x0 = 0f
    private var y0 = 0f
    private var axis: Axis? = null
    private var counted = 0
    private var held = 0
    private var heldFrom = 0L
    private var next = 0L

    /** It slid: letting go is not a push any more. */
    var moved = false
        private set

    /** The way it leans, for the arrow that lights: a [Click] of that direction, or null at rest. */
    var lean: Click? = null
        private set

    fun down(x: Float, y: Float) {
        x0 = x
        y0 = y
        axis = null
        counted = 0
        held = 0
        moved = false
        lean = null
    }

    fun move(x: Float, y: Float): List<Click> {
        val ax = abs(x - x0)
        val ay = abs(y - y0)
        if (axis == null && max(ax, ay) > slack) {
            axis = if (ax >= ay) Axis.X else Axis.Y
            moved = true
        }
        // a thumb that turns the corner goes on along the other axis, from where it is
        if (axis == Axis.X && ay > ax * TURN && ay > slack * 2.5f) turn(Axis.Y).also { x0 = x }
        else if (axis == Axis.Y && ax > ay * TURN && ax > slack * 2.5f) turn(Axis.X).also { y0 = y }
        val along = axis ?: return emptyList()
        val v = if (along == Axis.X) x - x0 else y - y0
        val step = if (along == Axis.X) detent else detent * SHELF
        val n = (v / step).toInt()
        val clicks = List(abs(n - counted)) { click(along, if (n > counted) 1 else -1) }
        counted = n
        lean = click(along, if (v < 0) -1 else 1)
        val out = if (abs(v) > far) v.sign.toInt() else 0
        if (out != held) {
            held = out
            heldFrom = 0L
        }
        return clicks
    }

    /** Called on every frame while the thumb is down: the click a stick held far out makes by itself, when its time has come. */
    fun tick(now: Long): Click? {
        val along = axis ?: return null
        if (held == 0) return null
        if (heldFrom == 0L) {
            heldFrom = now
            next = now + WAIT
            return null
        }
        if (now < next) return null
        next = now + if (along == Axis.Y) SHELF_EVERY else (GAME_EVERY - (now - heldFrom) / 22).coerceAtLeast(GAME_FASTEST)
        return click(along, held)
    }

    /** Lets go; true for a push. */
    fun up(): Boolean {
        held = 0
        lean = null
        return !moved
    }

    private fun turn(to: Axis) {
        axis = to
        counted = 0
        held = 0
    }

    private fun click(axis: Axis, by: Int) = if (axis == Axis.X) Click(by, 0) else Click(0, by)

    private companion object {
        const val TURN = 1.7f
        const val SHELF = 1.6f
        const val WAIT = 260L
        const val SHELF_EVERY = 230L
        const val GAME_EVERY = 120L
        const val GAME_FASTEST = 62L
    }
}
