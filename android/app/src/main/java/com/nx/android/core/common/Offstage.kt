package com.nx.android.core.common

import java.util.concurrent.CopyOnWriteArrayList

/**
 * What the app does when it leaves the screen. This app exists to start other ones: while a game runs, its memory is the
 * game's, and nothing may still wait to be written. Whoever keeps pictures, or files to write, says here what to do then;
 * the application calls it when Android says the app is no longer seen (NxApp.onTrimMemory).
 */
object Offstage {
    private val steps = CopyOnWriteArrayList<() -> Unit>()

    /** [step] runs each time the app leaves the screen. It must be quick and may come on the main thread. */
    fun whenHidden(step: () -> Unit) {
        steps += step
    }

    fun hidden() {
        for (step in steps) runCatching(step)
    }
}
