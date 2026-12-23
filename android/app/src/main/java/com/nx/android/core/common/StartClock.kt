package com.nx.android.core.common

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.view.ViewTreeObserver
import com.nx.android.core.storage.MarqueeLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Where the time of a cold start goes, from the tap on the icon to the games on their shelves: one line a start in
 * Marquee/Logs/library.log, so that the budget (docs/HANDHELD.md) is read on the phone it is meant for.
 */
object StartClock {
    private val marks = ArrayList<Pair<String, Long>>()
    private var over = false

    /** What has been reached. The first page of the process counts, nothing after it. */
    fun mark(what: String) {
        if (!over) marks += what to SystemClock.elapsedRealtime()
    }

    /** Marks the first picture on the screen. */
    fun watch(activity: Activity) {
        if (over) return
        val view = activity.window.decorView
        view.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                view.viewTreeObserver.removeOnPreDrawListener(this)
                // after everything this frame still has to do
                Handler(Looper.getMainLooper()).postAtFrontOfQueue { mark("first picture") }
                return true
            }
        })
    }

    /** The games are there: the start is over. Android is told as well (`Fully drawn` in logcat). */
    suspend fun games(activity: Activity?, count: Int) {
        if (over) return
        mark("$count games on their shelves")
        over = true
        val from = Process.getStartElapsedRealtime()
        val all = marks.last().second - from
        // (an app that was started for something else, and opened later, did not take that long to open)
        if (activity == null || all > 20_000) return
        runCatching { activity.reportFullyDrawn() }
        val line = "cold start: " + marks.joinToString(", ") { (what, at) -> "$what ${at - from} ms" }
        withContext(Dispatchers.IO) { MarqueeLog.note(activity.applicationContext, "library.log", line) }
    }
}
