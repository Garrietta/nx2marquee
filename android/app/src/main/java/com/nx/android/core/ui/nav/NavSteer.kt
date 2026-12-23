package com.nx.android.core.ui.nav

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A gamepad's hat and stick as arrows, one direction at a time.
 *
 * The first step comes at once. Held, the direction goes on by itself, as a held key does. The stick lets go later than it
 * took hold ([RELEASE]): a thumb that trembles at the edge is one step, not five.
 */
class NavSteer(private val scope: CoroutineScope, private val step: (NavKey) -> Unit) {

    private var held: NavKey? = null
    private var going: Job? = null

    /** Where the hat and the stick are now. The hat counts first. */
    fun at(hatX: Float, hatY: Float, x: Float, y: Float) = hold(
        NavKeys.fromAxis(hatX, hatY, HAT)
            ?: NavKeys.fromAxis(x, y)
            ?: held?.takeIf { it == NavKeys.fromAxis(x, y, RELEASE) }
    )

    /** Nothing is held any more: what came up over the page has the gamepad now, and this will not hear it let go. */
    fun release() = hold(null)

    private fun hold(direction: NavKey?) {
        if (direction == held) return
        held = direction
        going?.cancel()
        going = direction?.let {
            step(it)
            scope.launch {
                delay(FIRST)
                while (true) {
                    step(it)
                    delay(NEXT)
                }
            }
        }
    }

    companion object {
        const val HAT = 0.5f
        const val RELEASE = 0.4f

        /** How long a direction is held before it goes on, and its pace from then on, in milliseconds. */
        const val FIRST = 420L
        const val NEXT = 130L
    }
}
