package com.nx.android.core.store

import com.nx.android.core.common.Offstage
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A write that may wait: many changes close together (two hundred covers found one after the other) become one write once they
 * settle. [now] does it at once: for something the player did, and when the app leaves the screen.
 */
class Settling(private val scope: CoroutineScope, private val settleMs: Long, private val write: () -> Unit) {
    private val due = AtomicBoolean(false)
    private val waiting = AtomicBoolean(false)

    init {
        Offstage.whenHidden { if (due.get()) scope.launch(Dispatchers.IO) { now() } }
    }

    fun soon() {
        due.set(true)
        if (!waiting.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) {
            delay(settleMs)
            waiting.set(false)
            if (due.get()) now()
        }
    }

    /** Off the main thread. */
    fun now() {
        due.set(false)
        write()
    }
}
