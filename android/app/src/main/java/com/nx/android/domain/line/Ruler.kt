package com.nx.android.domain.line

/**
 * Where things stand in a scrolling row (or column) whose sizes are known: [start] before the first, [gap] between two. The home
 * scrolls to a game before the row has drawn it, and finds the one standing nearest to another on the shelf above.
 */
class Ruler(sizes: List<Float>, private val gap: Float, private val start: Float) {
    /** Each thing's near edge from the start of the content, and one more: where the next would stand. */
    private val edges = FloatArray(sizes.size + 1).also { e ->
        e[0] = start
        sizes.forEachIndexed { i, s -> e[i + 1] = e[i] + s + gap }
    }

    val size: Int get() = edges.size - 1

    /** Where the last one ends. */
    val end: Float get() = if (size == 0) start else edges[size] - gap

    fun edge(i: Int): Float = edges[i.coerceIn(0, size)]

    fun centre(i: Int): Float = (edges[i] + edges[i + 1] - gap) / 2

    /** How far the content is scrolled when the thing [first] is the first in sight and [offset] of it is past the edge. */
    fun scrolled(first: Int, offset: Float): Float = if (size == 0) 0f else edges[first.coerceIn(0, size)] - start + offset

    /** The one whose middle is nearest to [at] (from the start of the content). */
    fun nearest(at: Float): Int {
        var lo = 0
        var hi = size - 1
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (centre(mid) < at) lo = mid + 1 else hi = mid
        }
        return if (lo > 0 && at - centre(lo - 1) <= centre(lo) - at) lo - 1 else lo.coerceAtLeast(0)
    }

    /** How far to scroll to have [i] in the middle of a window of [view]; [after] is the room kept after the last one. */
    fun toCentre(i: Int, view: Float, after: Float): Float = (centre(i) - view / 2).coerceIn(0f, (end + after - view).coerceAtLeast(0f))
}
