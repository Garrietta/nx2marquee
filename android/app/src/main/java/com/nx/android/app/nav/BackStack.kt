package com.nx.android.app.nav

/**
 * The rules of the way back, on a plain list: the bottom is the home and never leaves, the top is what is on screen. Two places are
 * the same when [same] says so: a place is on the stack once, and going to it again takes the player back to it.
 */
class BackStack<T : Any>(private val home: T, private val same: (T, T) -> Boolean = { a, b -> a == b }) {

    /** The place opens over what is there; one that is under it already comes up again, with what it was asked for now. */
    fun open(stack: List<T>, to: T): List<T> {
        if (same(to, home)) return listOf(home)
        val at = stack.indexOfFirst { same(it, to) }
        return if (at < 0) stack + to else stack.take(at) + to
    }

    /** The place is the only one over the home: what the app's own places (a tab, a dock, a notification) do. */
    fun root(to: T): List<T> = if (same(to, home)) listOf(home) else listOf(home, to)

    /** One place back; null at the home, where Back leaves the app. */
    fun back(stack: List<T>): List<T>? = if (stack.size > 1) stack.dropLast(1) else null

    /** A stack that was kept somewhere: whatever is in it, the home is at its bottom and no place is on it twice. */
    fun restored(kept: List<T>): List<T> = kept.fold(listOf(home)) { stack, place -> if (same(place, home)) stack else open(stack, place) }
}
