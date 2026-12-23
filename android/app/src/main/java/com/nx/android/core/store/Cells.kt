package com.nx.android.core.store

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import com.nx.android.core.common.MainThread
import java.util.concurrent.ConcurrentHashMap

/**
 * Facts by key, each a state of its own. A screen that reads one key is drawn again when that key changes and at no other time:
 * with one map as the state, every card on screen was drawn again for each cover that arrived.
 *
 * Facts are set from any thread; the states change on the main thread only. A state made while a composition runs is not there
 * for other threads until that composition is done, and writing it from one of them closes the app.
 *
 * @param onMain runs a step on the main thread (a test runs it at once)
 */
class Cells<K : Any, V>(private val none: V, private val onMain: (() -> Unit) -> Unit = MainThread::run) {
    private val cells = ConcurrentHashMap<K, MutableState<V>>()
    private val facts = ConcurrentHashMap<K, Any>()

    /** The fact kept under [key], read as state: main thread. */
    operator fun get(key: K): V = cells.getOrPut(key) { mutableStateOf(peek(key)) }.value

    /** The fact as it is now, from any thread and without following it. */
    @Suppress("UNCHECKED_CAST")
    fun peek(key: K): V = facts[key]?.let { it as V } ?: none

    operator fun set(key: K, value: V) {
        put(key, value)
        onMain { cells[key]?.value = peek(key) }
    }

    /** Many facts at once (a list just read from its file). */
    fun putAll(all: Map<K, V>) {
        for ((k, v) in all) put(k, v)
        onMain { for ((k, cell) in cells) cell.value = peek(k) }
    }

    private fun put(key: K, value: V) {
        if (value == null || value == none) facts.remove(key) else facts[key] = value
    }

    /** Every fact, as they are now. */
    @Suppress("UNCHECKED_CAST")
    fun all(): Map<K, V> = facts.entries.associate { it.key to it.value as V }

    val size: Int get() = facts.size
}
