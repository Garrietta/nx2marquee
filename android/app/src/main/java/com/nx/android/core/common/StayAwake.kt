package com.nx.android.core.common

import android.content.Context
import android.os.PowerManager

/**
 * Keeps the processor running while long work goes on with the screen off.
 *
 * A foreground service only keeps the process: under it Android still puts the processor to sleep a moment after the screen goes
 * dark, and a build or a download stands still until the phone is picked up. The lock is taken for [forMs] at a time and taken again
 * as the work moves ([on]), so one that is never given back runs out by itself instead of emptying the battery.
 */
class StayAwake(context: Context, what: String, private val forMs: Long) {
    private val lock = context.getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "marquee:$what").apply { setReferenceCounted(false) }

    fun on() = lock.acquire(forMs)

    fun off() { if (lock.isHeld) lock.release() }
}
