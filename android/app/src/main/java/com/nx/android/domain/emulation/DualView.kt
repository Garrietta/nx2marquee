package com.nx.android.domain.emulation

/** Where a two-screen console's screens go without a skin around them: on the whole screen, while a controller is played. */
object DualView {

    /** The small screen over the large one's corner: this much of its width. */
    private const val CORNER = 0.28f

    /** Beside or under the large screen, the small one is at least this much of the whole width; else it goes over the corner. */
    private const val LEAST = 0.2f

    /**
     * One screen (of the shape [large]) as large as [w] x [h] holds it, and the other ([small]) in what is left beside or under it, at the
     * foot; over its upper corner when nothing much is left: games have their text at the foot of a screen.
     */
    fun one(large: Float, small: Float, w: Float, h: Float): Pair<Box, Box> {
        val lw = minOf(w, h * large)
        val lh = lw / large
        val side = (w - lw) / 2f
        val under = h - lh
        if (side >= w * LEAST) {
            val sw = minOf(side, h * small)
            return Box(side, 0f, side + lw, h) to Box(w - sw, h - sw / small, w, h)
        }
        val left = (w - lw) / 2f
        if (under * small >= w * LEAST) {
            val sw = minOf(under * small, w * 0.5f)
            return Box(left, 0f, left + lw, lh) to Box(w - sw, h - sw / small, w, h)
        }
        // no room of its own: in the upper corner, with the large one moved away from it as far as there is any
        val sw = lw * CORNER
        val spare = w - lw
        val from = if (spare > sw) (spare - sw) / 2f else 0f
        val at = if (spare > sw) from + lw else w - sw
        return Box(from, under, from + lw, h) to Box(at, 0f, at + sw, sw / small)
    }

    /** Both screens at one height, side by side or one over the other, whichever makes them larger. */
    fun both(top: Float, bottom: Float, w: Float, h: Float): Pair<Box, Box> {
        val beside = minOf(h, w / (top + bottom))
        val over = minOf(h / 2f, w / maxOf(top, bottom))
        if (beside > over) {
            val left = (w - beside * (top + bottom)) / 2f
            val y = (h - beside) / 2f
            val mid = left + beside * top
            return Box(left, y, mid, y + beside) to Box(mid, y, mid + beside * bottom, y + beside)
        }
        val y = h / 2f - over
        fun row(aspect: Float, from: Float) = Box((w - over * aspect) / 2f, from, (w + over * aspect) / 2f, from + over)
        return row(top, y) to row(bottom, y + over)
    }

    /** The small screen (of the shape [small]) over the upper right corner of the large one. */
    fun corner(large: Box, small: Float): Box {
        val sw = large.width * CORNER
        return Box(large.right - sw, large.top, large.right, large.top + sw / small)
    }
}
