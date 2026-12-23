package com.nx.android.core.design

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween

/**
 * The Handheld look's motion: things click into place, as a detent does, and nothing floats. Four lengths, one for each kind of
 * movement; all start fast, so that the screen has moved before the thumb has.
 */
object Detents {
    private val Fast = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1f)
    private val Settle = CubicBezierEasing(0.2f, 0.85f, 0.25f, 1f)
    private val Turning = CubicBezierEasing(0.3f, 0.9f, 0.3f, 1f)

    const val PRESS = 90
    const val MOVE = 190
    const val OPEN = 260
    const val TURN = 420

    /** A key or the knob goes down. */
    fun <T> press(): TweenSpec<T> = tween(PRESS, easing = Fast)

    /** The next box comes under the stick. */
    fun <T> move(): TweenSpec<T> = tween(MOVE, easing = Settle)

    /** A page, the pad or a box's back arrives. */
    fun <T> open(): FiniteAnimationSpec<T> = tween(OPEN, easing = Settle)

    /** A box turns over. */
    fun <T> turn(): TweenSpec<T> = tween(TURN, easing = Turning)
}
