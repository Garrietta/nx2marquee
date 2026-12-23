package com.nx.android.core.common

import android.os.Handler
import android.os.Looper

/** The main thread, for what only it may do: a screen's state changes there, between two compositions. */
object MainThread {
    private val handler by lazy { Handler(Looper.getMainLooper()) }

    /** [step] on the main thread: at once when this is it, else as soon as it is free. */
    fun run(step: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) step() else handler.post(step)
    }
}
