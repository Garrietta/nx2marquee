package com.nx.android.domain.look

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** A part of a picture: its edges, as parts of the picture's width and height. */
data class Cut(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val wide: Float get() = right - left
    val tall: Float get() = bottom - top

    companion object {
        val ALL = Cut(0f, 0f, 1f, 1f)
    }
}

/**
 * Which part of a picture an icon shows: the middle of its window and the window's width, as parts of the picture's width and height.
 * The window has the shape of the place an icon leaves its art ([SystemHead.ART]).
 */
data class IconFrame(val x: Float, val y: Float, val wide: Float) {
    override fun toString(): String = listOf(x, y, wide).joinToString(",") { "%.4f".format(java.util.Locale.ROOT, it) }

    companion object {
        /** What [toString] wrote; null for anything else. */
        fun parse(text: String?): IconFrame? {
            val n = text?.split(',')?.map { it.toFloatOrNull() ?: return null } ?: return null
            if (n.size != 3 || n.any { !it.isFinite() } || n[2] <= 0f) return null
            return IconFrame(n[0], n[1], n[2])
        }
    }
}

/**
 * How a picture goes on an icon: its [shape] (its width over its height), the [art] in it - without what is only a box's - and the [frame]
 * that shows.
 */
data class IconLook(val shape: Float, val art: Cut, val frame: IconFrame) {
    /** The part of the picture that fills a place [over] times as wide as it is tall. */
    fun window(over: Float = SystemHead.ART): Cut = IconArt.window(frame, shape, over, art)
}

/**
 * How a picture fills an icon. The player frames one as they like ([kept]); until then a game's box art is framed by itself ([look]): the
 * system's strip and the plain edges of a scan are left out, for the icon has a header of its own, and the window goes where most of the
 * picture is, which is nearly always where the game's name is, without cutting through it.
 */
object IconArt {
    /** How far a picture can be enlarged in an icon. */
    const val MOST = 6f

    /** How tall a window [wide] wide is on a picture of [shape] (its width over its height), as a part of the picture's height. */
    private fun tall(wide: Float, shape: Float, over: Float) = wide * shape / over

    /** The width of the largest window there is room for in [art]. */
    fun widest(shape: Float, art: Cut = Cut.ALL, over: Float = SystemHead.ART): Float = min(art.wide, art.tall * over / shape)

    /** [frame] on the picture: never larger than it, never enlarged more than [MOST] times, its window inside. */
    fun kept(frame: IconFrame, shape: Float): IconFrame {
        val most = widest(shape)
        val wide = frame.wide.coerceIn(most / MOST, most)
        val half = wide / 2
        val high = tall(wide, shape, SystemHead.ART) / 2
        return IconFrame(frame.x.coerceIn(half, max(half, 1f - half)), frame.y.coerceIn(high, max(high, 1f - high)), wide)
    }

    /**
     * The part of a picture that fills a place [over] times as wide as it is tall: the [frame]'s own window for an icon; for another
     * place one about the same middle, as wide as that where [art] has the room.
     */
    fun window(frame: IconFrame, shape: Float, over: Float = SystemHead.ART, art: Cut = Cut.ALL): Cut {
        val wide = min(frame.wide, widest(shape, art, over))
        val high = tall(wide, shape, over)
        val left = (frame.x - wide / 2).coerceIn(art.left, max(art.left, art.right - wide))
        val top = (frame.y - high / 2).coerceIn(art.top, max(art.top, art.bottom - high))
        return Cut(left, top, left + wide, top + high)
    }

    // ---- what a picture with clear places stands on ------------------------------------------------------------

    private const val PALE = 0xFFF3F5F7.toInt()
    private const val COAL = 0xFF22252B.toInt()

    /** How light a colour looks, 0 to 1. */
    private fun light(c: Int): Float = (((c shr 16) and 0xFF) * 0.299f + ((c shr 8) and 0xFF) * 0.587f + (c and 0xFF) * 0.114f) / 255f

    private fun darker(c: Int, by: Float): Int {
        fun ch(s: Int) = (((c shr s) and 0xFF) * (1f - by) + 0.5f).toInt() shl s
        return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
    }

    /**
     * The ground for a picture with clear places (a logo, a figure cut out): its system's colour, [low]; near white or near black where the
     * picture's outline would be lost on that. A picture that only lacks its corners goes on into them. Null when nothing in it is clear.
     *
     * @param pixels a small copy of it, [w] by [h] (ARGB)
     */
    fun ground(pixels: IntArray, w: Int, h: Int, low: Int): Int? {
        if (w < 1 || h < 1 || pixels.size < w * h) return null
        fun clear(x: Int, y: Int) = pixels[y * w + x] ushr 24 < 128
        var gone = 0
        var n = 0
        var r = 0
        var g = 0
        var b = 0
        for (y in 0 until h) for (x in 0 until w) {
            if (clear(x, y)) {
                gone++
                continue
            }
            val outline = x > 0 && clear(x - 1, y) || x < w - 1 && clear(x + 1, y) || y > 0 && clear(x, y - 1) || y < h - 1 && clear(x, y + 1)
            if (!outline) continue
            val p = pixels[y * w + x]
            r += (p shr 16) and 0xFF
            g += (p shr 8) and 0xFF
            b += p and 0xFF
            n++
        }
        if (n == 0 || gone < w * h * 0.002f) return null
        val outline = (0xFF shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
        if (gone < w * h * 0.08f) return outline
        val own = darker(low, if (light(low) > 0.6f) 0.03f else 0.16f)
        return if (abs(light(outline) - light(own)) >= 0.2f) own else if (light(outline) > 0.5f) COAL else PALE
    }

    // ---- the frame a picture gets by itself ------------------------------------------------------------------

    /** A strip that is on boxes of its system and not on the ones made up here (docs/LOOKS.md): the later Genesis boxes' red one. */
    private val ALSO = mapOf("md" to BoxWrap(StripSide.LEFT, 0.155f, 0xFFCC1C28.toInt(), -1, shell = 0))

    /** A strip that scans have in another colour than the one the app prints it in. */
    private val SCANNED = mapOf("wiiu" to 0xFF20A3CB.toInt())

    /** Where a strip that swings down to one side is at its lowest, the same on every box: a Wii's is a wave, not a line to be found. */
    private val LOWEST = mapOf("wii" to 0.134f)

    /** The black frame round the art of a Super Nintendo box, once its strip says that it is one: at the top, and at the foot. */
    private const val FRAME_TOP = 0.055f
    private const val FRAME_FOOT = 0.135f

    /** The red tab in the corner of a Switch case, as a part of its height. */
    private const val TAB = 0.098f

    /**
     * The look of a picture of [shape] (its width over its height).
     *
     * @param pixels a small copy of it, [w] by [h] (ARGB); about a hundred pixels on its short side are enough
     * @param systemId the game's system, by the app's own id, and [wrap] how that system's boxes are printed
     */
    fun look(pixels: IntArray, w: Int, h: Int, shape: Float, systemId: String, wrap: BoxWrap): IconLook {
        if (w < 16 || h < 16 || pixels.size < w * h) return IconLook(shape, Cut.ALL, whole(shape))
        val small = Small(pixels, w, h)
        val sheet = ALSO[systemId] ?: wrap
        var left = 0f
        var top = 0f
        var right = 1f
        var foot = 1f
        val strip = small.stripEnd(sheet, systemId)
        if (strip > 0f) {
            when (sheet.side) {
                StripSide.LEFT -> left = strip
                StripSide.RIGHT -> right = 1f - strip
                StripSide.TOP -> top = strip
                StripSide.TAB -> {}
            }
            if (systemId == "snes") {
                top = FRAME_TOP
                foot = 1f - FRAME_FOOT
            }
        } else if (systemId == "switch" && small.redTab()) top = TAB
        val cut = small.unbordered(ceil(left * w).toInt(), ceil(top * h).toInt(), (right * w).toInt(), (foot * h).toInt())
        val art = Cut(cut[0] / w.toFloat(), cut[1] / h.toFloat(), cut[2] / w.toFloat(), cut[3] / h.toFloat())
        return IconLook(shape, art, small.frame(cut[0], cut[1], cut[2], cut[3], art, shape))
    }

    /** The largest window in the middle of [art]. */
    fun whole(shape: Float, art: Cut = Cut.ALL): IconFrame = IconFrame(art.left + art.wide / 2, art.top + art.tall / 2, widest(shape, art))

    /** A small copy of a picture, to be read. */
    private class Small(private val px: IntArray, val w: Int, val h: Int) {

        /** How far two pixels are apart, in the colour they differ in most. */
        private fun apart(a: Int, b: Int): Int = max(
            abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)),
            max(abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)), abs((a and 0xFF) - (b and 0xFF))),
        )

        /** The pixel [along] the strip's side and [across] from its edge. */
        private fun from(side: StripSide, along: Int, across: Int): Int = when (side) {
            StripSide.TOP -> px[across * w + along]
            StripSide.RIGHT -> px[along * w + w - 1 - across]
            else -> px[along * w + across]
        }

        /** How much of the picture is the system's strip, or 0 when it is not on it. */
        fun stripEnd(wrap: BoxWrap, systemId: String): Float {
            val side = wrap.side
            if (side == StripSide.TAB) return 0f
            val across = if (side == StripSide.TOP) h else w
            val along = if (side == StripSide.TOP) w else h
            val end = across * (wrap.share + wrap.bow / 2)
            val deep = (across * wrap.share).toInt().coerceAtLeast(2)
            // the Game Boys' strips run from white to dark grey, and a PSP's from black to grey: those are known by their one straight end as well
            val gameBoy = wrap.shell == null && side == StripSide.LEFT
            val metal = gameBoy || systemId == "psp"
            val color = SCANNED[systemId] ?: wrap.color
            var like = 0
            var grey = 0
            for (a in 0 until along) for (c in 0 until deep) {
                val p = from(side, a, c)
                if (apart(p, color) <= 58) like++
                if (metal && plain(p)) grey++
            }
            val part = grey / (along * deep).toFloat()
            // a Nintendo 64 box has its strip in any colour, and a yellow corner over it
            val known = !gameBoy && (like >= along * deep * 0.42f || systemId == "n64" && yellowCorner())
            if (!known && !(metal && part >= 0.35f)) return 0f
            LOWEST[systemId]?.let { return it }

            fun edge(a: Int, c: Int) = apart(from(side, a, c - 1), from(side, a, c + 1)) > 40
            val reach = across * 0.055f
            val places = max(2, (end - reach).toInt())..min(across - 3, ceil(end + reach).toInt())
            fun rows(c: Int) = (0 until along).count { a -> (c - 1..c + 1).any { edge(a, it) } }
            // (under a strip that lies across the top the edge of a name may be as straight as its own end: of two the nearer)
            val nearer = if (side == StripSide.TOP && !metal) 0.4f else 0f
            val best = places.maxByOrNull { rows(it) * (1f - nearer * abs(it - end) / reach) } ?: return 0f
            // (all 231 of the square fronts tried have it; of the same ones with their strips cut off one is taken for a front)
            if (!known) {
                val straight = rows(best) / along.toFloat()
                if (!(part >= 0.5f && straight >= 0.9f || part >= 0.85f && straight >= 0.79f || straight >= 0.97f)) return 0f
            }
            // where it ends in every row: a strip's end bows a little, and what is cut off is all of it
            val near = (across * 0.03f + 0.5f).toInt().coerceAtLeast(2)
            val ends = (0 until along).mapNotNull { a ->
                (max(1, best - near)..min(across - 2, best + near)).filter { edge(a, it) }.minByOrNull { abs(it - best) }
            }.sorted()
            if (ends.size < along * 0.45f) return (end + across * 0.006f) / across
            // (beside art as white as it is, the edge found may be that of its words)
            return max(wrap.share, (ends[((ends.size - 1) * 0.9f).toInt()] + 2f) / across)
        }

        /** Grey, or the navy of a Game Boy's words. */
        private fun plain(p: Int): Boolean {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val hi = max(r, max(g, b))
            return hi - minOf(r, g, b) <= 34 || b > r && b > g && hi < 190
        }

        private fun yellowCorner(): Boolean {
            var yellow = 0
            var all = 0
            for (y in 0 until (h * 0.12f).toInt()) for (x in (w * 0.80f).toInt() until (w * 0.98f).toInt()) {
                val p = px[y * w + x]
                all++
                if (((p shr 16) and 0xFF) > 200 && ((p shr 8) and 0xFF) in 131..224 && (p and 0xFF) < 110) yellow++
            }
            return yellow > all * 0.22f
        }

        /** The red tab a Switch case has in its upper left corner. */
        fun redTab(): Boolean {
            var red = 0
            var all = 0
            for (y in 0 until (h * 0.07f).toInt().coerceAtLeast(1)) for (x in 0 until (w * 0.12f).toInt().coerceAtLeast(1)) {
                val p = px[y * w + x]
                val r = (p shr 16) and 0xFF
                all++
                if (r > 170 && ((p shr 8) and 0xFF) < 60 && (p and 0xFF) < 70) red++
            }
            return red > all * 0.5f
        }

        /**
         * The place without a frame of one colour round it, a tenth of it at most on each side: (left, top, right, bottom). A plain ground
         * that runs on into the picture is no frame: the picture's name would stand at the very edge without it.
         */
        fun unbordered(x0: Int, y0: Int, x1: Int, y1: Int): IntArray {
            if (x1 - x0 < 8 || y1 - y0 < 8) return intArrayOf(0, 0, w, h)
            fun run(lines: Int, length: Int, at: (Int, Int) -> Int): Int {
                var frame = 0
                for (line in 0 until lines) {
                    var r = 0; var g = 0; var b = 0
                    for (i in 0 until length) {
                        val p = at(line, i)
                        r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF
                    }
                    val mean = ((r / length) shl 16) or ((g / length) shl 8) or (b / length)
                    if (line == 0) frame = mean
                    var off = 0
                    for (i in 0 until length) off += apart(at(line, i), mean)
                    if (off < length * 9 && apart(mean, frame) <= 24) continue
                    // its inner edge: the picture begins there nearly all along (a line further on, for the edge may be soft)
                    val begins = (0 until length).count { apart(at(line + 1, it), frame) > 32 }
                    return if (line > 0 && begins >= length * 0.6f) line else 0
                }
                return 0
            }
            val wide = x1 - x0
            val high = y1 - y0
            val top = run(high / 10, wide) { line, i -> px[(y0 + line) * w + x0 + i] }
            val foot = run(high / 10, wide) { line, i -> px[(y1 - 1 - line) * w + x0 + i] }
            val left = run(wide / 10, high) { line, i -> px[(y0 + i) * w + x0 + line] }
            val right = run(wide / 10, high) { line, i -> px[(y0 + i) * w + x1 - 1 - line] }
            return intArrayOf(x0 + left, y0 + top, x1 - right, y1 - foot)
        }

        /** The window in the art that has most in it: a tall picture's goes up and down, a wide one's from side to side. */
        fun frame(x0: Int, y0: Int, x1: Int, y1: Int, art: Cut, shape: Float): IconFrame {
            val wide = x1 - x0
            val high = y1 - y0
            val most = widest(shape, art)
            val upDown = most >= art.wide * 0.999f
            val lines = if (upDown) high else wide
            val length = if (upDown) wide else high
            // how much there is to see in each line: how much its pixels differ from their neighbours
            val busy = FloatArray(lines)
            for (y in 1 until high - 1) for (x in 1 until wide - 1) {
                val at = (y0 + y) * w + x0 + x
                val much = min(160, apart(px[at - 1], px[at + 1]) + apart(px[at - w], px[at + w])).toFloat()
                // the age rating stands at the foot on the left, the makers' names on the right of it
                val low = y > high * 0.80f
                val part = if (!low || !upDown) 1f else if (x < wide * 0.24f) 0f else if (x > wide * 0.62f) 0.4f else 1f
                busy[if (upDown) y else x] += much * part / length
            }
            if (upDown) for (y in 0 until high) {
                val down = (y + 0.5f) / high
                if (down > 0.78f) busy[y] *= 1f - (down - 0.78f) / 0.22f * 0.75f
            }
            val all = busy.sum()
            val size = if (upDown) (tall(most, shape, SystemHead.ART) * h + 0.5f).toInt() else (most * w + 0.5f).toInt()
            val n = size.coerceIn(1, lines)
            val middle = { start: Int -> (start + n / 2f) / lines }
            if (all <= 0f) return whole(shape, art)
            val mean = all / lines
            val k = max(1, lines / 40)
            val soft = FloatArray(lines) { i -> (i - k..i + k).sumOf { busy[it.coerceIn(0, lines - 1)].toDouble() }.toFloat() / (2 * k + 1) }
            val sums = FloatArray(lines + 1)
            for (i in 0 until lines) sums[i + 1] = sums[i] + busy[i]
            var best = 0
            var bestScore = Float.NEGATIVE_INFINITY
            for (i in 0..lines - n) {
                // an edge through a busy line cuts a name in half
                val from = if (i > 0) max(0f, soft[i] / mean - 0.7f) else 0f
                val to = if (i + n < lines) max(0f, soft[i + n - 1] / mean - 0.9f) else 0f
                val away = if (upDown) 0.10f * i / lines else 0.25f * abs(i - (lines - n) / 2f) / lines
                val score = (sums[i + n] - sums[i]) / all - away - 0.05f * (from + (if (upDown) 0.5f else 1f) * to)
                if (score > bestScore) { bestScore = score; best = i }
            }
            if (upDown && best > 0) {
                // a name that the header would cut in two is shown whole: the window goes up to the quiet place above it, or to the art's end
                val up = (max(0, best - (n * 0.22f).toInt())..best).minByOrNull { i -> (if (i == 0) 0f else soft[i] / mean) + (best - i) / (n * 0.22f) * 0.35f }
                if (up != null && up < best && soft[best] > mean * 0.8f && (up == 0 || soft[up] < soft[best] * 0.6f)) {
                    // (not at the price of one at the foot)
                    if (sums[best + n] - sums[up + n] <= (best - up) * mean * 1.35f) best = up
                }
                // and one that would stand right under the header gets some of the room it has on the cover
                val air = (n * 0.05f + 0.5f).toInt()
                val first = (best until best + air).firstOrNull { busy[it] > mean * 0.8f }
                if (first != null) best = max(0, first - air)
            }
            return if (upDown) IconFrame(art.left + art.wide / 2, art.top + art.tall * middle(best), most)
            else IconFrame(art.left + art.wide * middle(best), art.top + art.tall / 2, most)
        }
    }
}

/** The looks as the lines of a small file: the home opens on its icons as they were, with no picture read. */
object IconLookText {
    private const val HEAD = "icon looks 1"

    fun write(looks: Map<String, IconLook>): String = buildString {
        appendLine(HEAD)
        for ((key, look) in looks) {
            val (l, t, r, b) = look.art
            for (n in listOf(look.shape, l, t, r, b, look.frame.x, look.frame.y, look.frame.wide)) append((n * 10_000 + 0.5f).toInt()).append(' ')
            append('\t').appendLine(key)
        }
    }

    /** Null when the text is of another version (or none of this file's): the looks are worked out again. */
    fun parse(text: String): Map<String, IconLook>? {
        val lines = text.lineSequence().iterator()
        if (!lines.hasNext() || lines.next() != HEAD) return null
        val out = HashMap<String, IconLook>()
        for (line in lines) {
            val at = line.indexOf('\t')
            if (at < 1) continue
            val n = line.substring(0, at).trim().split(' ').map { (it.toIntOrNull() ?: return@parse null) / 10_000f }
            if (n.size != 8 || n[0] <= 0f) return null
            out[line.substring(at + 1)] = IconLook(n[0], Cut(n[1], n[2], n[3], n[4]), IconFrame(n[5], n[6], n[7]))
        }
        return out
    }
}
