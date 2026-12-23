package com.nx.android.domain.look

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The colours the Spotlight look takes from a game's art (ARGB): the page's [ground], the [raised] ground of its
 * cards, and a light [glow] of the same hue for marks and values. White text is readable on both grounds.
 */
data class LookTint(val ground: Int, val raised: Int, val glow: Int)

/** Works a [LookTint] out of a picture's pixels. Plain arithmetic, no Android. */
object LookColors {

    /** The tint before any art is known, and for a black-and-white picture: a deep slate blue. */
    val DEFAULT: LookTint = tint(hue = 216f, sat = 0.42f)

    private const val BINS = 24
    /** White on the page's ground, and on a card's: at least this much contrast. */
    private const val GROUND_CONTRAST = 11.0
    private const val RAISED_CONTRAST = 7.5

    /** The tint of a picture (ARGB [pixels], a small copy is enough): its strongest hue, made deep. */
    fun of(pixels: IntArray): LookTint {
        val weight = FloatArray(BINS)
        val sats = FloatArray(BINS)
        // a hue is averaged as an angle: the reds sit on both sides of zero
        val sin = FloatArray(BINS)
        val cos = FloatArray(BINS)
        val hsv = FloatArray(3)
        var seen = 0
        var coloured = 0f
        for (p in pixels) {
            if ((p ushr 24) < 160) continue
            seen++
            toHsv(p, hsv)
            // near-black and washed-out pixels say little about the art's colour
            if (hsv[1] < 0.18f || hsv[2] < 0.16f) continue
            val w = hsv[1] * (0.35f + 0.65f * hsv[2])
            val bin = ((hsv[0] / 360f * BINS).toInt()).coerceIn(0, BINS - 1)
            val rad = Math.toRadians(hsv[0].toDouble())
            weight[bin] += w
            sats[bin] += w * hsv[1]
            sin[bin] += w * Math.sin(rad).toFloat()
            cos[bin] += w * Math.cos(rad).toFloat()
            coloured += w
        }
        if (seen == 0 || coloured < seen * 0.03f) return DEFAULT
        // neighbours count half: a hue on the edge of two bins is not split in two
        var best = 0
        var bestWeight = -1f
        for (i in 0 until BINS) {
            val w = weight[i] + 0.5f * (weight[(i + 1) % BINS] + weight[(i + BINS - 1) % BINS])
            if (w > bestWeight) { bestWeight = w; best = i }
        }
        if (weight[best] <= 0f) return DEFAULT
        val hue = ((Math.toDegrees(kotlin.math.atan2(sin[best].toDouble(), cos[best].toDouble())) + 360.0) % 360.0).toFloat()
        return tint(hue, sats[best] / weight[best])
    }

    private const val NAVY = 0xFF15202B.toInt()
    /** Bands down a box's side, and how much of the art's edge is in them. */
    private const val BANDS = 12
    private const val EDGE_PART = 0.34f

    /**
     * The colours the sides of a box take from its cover, as the sides of a real one do: [pixels] is a [size] by [size]
     * copy of the picture (ARGB), of which the system's own strip ([wrap]) is left out when it is [printed] on it. Null
     * when there is nothing to see in it.
     */
    fun paint(pixels: IntArray, size: Int, wrap: BoxWrap, printed: Boolean): BoxPaint? {
        if (pixels.size < size * size) return null
        val strip = if (printed) wrap.share + wrap.bow.coerceAtLeast(0f) else 0f
        val cut = kotlin.math.ceil(size * strip).toInt()
        val x0 = if (wrap.side == StripSide.LEFT) cut else 0
        val x1 = if (wrap.side == StripSide.RIGHT) size - cut else size
        val y0 = if (wrap.side == StripSide.TOP) cut else 0
        val w = x1 - x0
        val h = size - y0
        // the hues, then the greys: dark, middle and light
        val n = BINS + 3
        val weight = FloatArray(n)
        val sum = Array(3) { FloatArray(n) }
        val hsv = FloatArray(3)
        for (y in y0 until size) for (x in x0 until x1) {
            val p = pixels[y * size + x]
            if ((p ushr 24) < 160) continue
            toHsv(p, hsv)
            // the ground of a cover is at its edges, its figures in the middle
            val edge = minOf(minOf(x - x0, x1 - 1 - x) / w.toFloat(), minOf(y - y0, size - 1 - y) / h.toFloat())
            var k = if (edge < 0.12f) 1.6f else 1f
            val grey = hsv[1] < 0.22f || hsv[2] < 0.18f
            val bin = if (grey) BINS + (if (hsv[2] < 0.3f) 0 else if (hsv[2] < 0.72f) 1 else 2) else (hsv[0] / 360f * BINS).toInt().coerceIn(0, BINS - 1)
            k *= if (grey) 0.42f else 0.6f + 0.55f * hsv[1] * hsv[2]
            weight[bin] += k
            sum[0][bin] += k * ((p shr 16) and 0xFF)
            sum[1][bin] += k * ((p shr 8) and 0xFF)
            sum[2][bin] += k * (p and 0xFF)
        }
        var best = -1
        var most = 0f
        for (i in 0 until n) {
            val s = if (i < BINS) weight[i] + 0.5f * (weight[(i + 1) % BINS] + weight[(i + BINS - 1) % BINS]) else weight[i]
            if (weight[i] > 0f && s > most) { most = s; best = i }
        }
        if (best < 0) return null
        fun mean(c: Int) = (sum[c][best] / weight[best] + 0.5f).toInt().coerceIn(0, 255)
        toHsv(rgb(mean(0), mean(1), mean(2)), hsv)
        if (best < BINS) {
            hsv[1] = (hsv[1] * 1.12f).coerceIn(0.45f, 1f)
            hsv[2] = (hsv[2] * 1.06f).coerceIn(0.34f, 1f)
        }
        val ink = if (contrast(WHITE, fromHsv(hsv[0], hsv[1], hsv[2])) >= 2.35) WHITE else NAVY
        val color = readable(hsv, ink)
        val bands = List(BANDS) { b ->
            val from = y0 + h * b / BANDS
            val to = max(from + 1, y0 + h * (b + 1) / BANDS)
            var r = 0; var g = 0; var bl = 0; var count = 0
            for (y in from until minOf(to, size)) for (x in x0 until minOf(x1, x0 + max(2, w / 7))) {
                val p = pixels[y * size + x]
                r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; bl += p and 0xFF; count++
            }
            if (count == 0) return@List color
            val edge = rgb(r / count, g / count, bl / count)
            var part = EDGE_PART
            var mixed = mix(color, edge, part)
            while (part > 0.02f && contrast(ink, mixed) < 3.6) { part -= 0.04f; mixed = mix(color, edge, part.coerceAtLeast(0f)) }
            mixed
        }
        return BoxPaint(color, ink, bands)
    }

    /** A colour as it is, or moved away from [ink] until words in that ink are readable on it. */
    private fun readable(hsv: FloatArray, ink: Int): Int {
        var c = fromHsv(hsv[0], hsv[1], hsv[2])
        for (i in 0 until 200) {
            if (contrast(ink, c) >= 4.5) return c
            if (ink == WHITE) hsv[2] *= 0.985f
            else { hsv[2] = (hsv[2] * 1.01f).coerceAtMost(1f); hsv[1] *= 0.985f }
            c = fromHsv(hsv[0], hsv[1], hsv[2])
        }
        return c
    }

    private fun rgb(r: Int, g: Int, b: Int): Int = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private fun mix(a: Int, b: Int, part: Float): Int {
        fun ch(s: Int) = (((a shr s) and 0xFF) * (1 - part) + ((b shr s) and 0xFF) * part + 0.5f).toInt().coerceIn(0, 255)
        return rgb(ch(16), ch(8), ch(0))
    }

    private fun tint(hue: Float, sat: Float): LookTint {
        // a deep yellow is a muddy olive: it leans to amber instead
        val h = if (hue in 44f..82f) 38f else hue
        val s = sat.coerceIn(0.42f, 0.78f)
        return LookTint(
            ground = deepest(h, s, from = 0.30f, contrast = GROUND_CONTRAST),
            raised = deepest(h, s * 0.86f, from = 0.46f, contrast = RAISED_CONTRAST),
            glow = fromHsv(h, 0.26f, 1f),
        )
    }

    /** The hue at the brightest value (at most [from]) that still leaves white text [contrast] on it. */
    private fun deepest(h: Float, s: Float, from: Float, contrast: Double): Int {
        var v = from
        while (v > 0.08f) {
            val c = fromHsv(h, s, v)
            if (contrast(WHITE, c) >= contrast) return c
            v -= 0.01f
        }
        return fromHsv(h, s, v)
    }

    const val WHITE: Int = -1

    /** The contrast ratio of two opaque colours (WCAG): 1 to 21. */
    fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun luminance(c: Int): Double {
        fun part(shift: Int): Double {
            val v = ((c shr shift) and 0xFF) / 255.0
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * part(16) + 0.7152 * part(8) + 0.0722 * part(0)
    }

    private fun toHsv(c: Int, out: FloatArray) {
        val r = ((c shr 16) and 0xFF) / 255f
        val g = ((c shr 8) and 0xFF) / 255f
        val b = (c and 0xFF) / 255f
        val hi = max(r, max(g, b))
        val lo = min(r, min(g, b))
        val d = hi - lo
        out[0] = when {
            d == 0f -> 0f
            hi == r -> (60f * ((g - b) / d) + 360f) % 360f
            hi == g -> 60f * ((b - r) / d) + 120f
            else -> 60f * ((r - g) / d) + 240f
        }
        out[1] = if (hi == 0f) 0f else d / hi
        out[2] = hi
    }

    private fun fromHsv(h: Float, s: Float, v: Float): Int {
        val c = v * s
        val x = c * (1 - kotlin.math.abs((h / 60f) % 2 - 1))
        val m = v - c
        val (r, g, b) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        fun ch(f: Float) = ((f + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
    }
}
