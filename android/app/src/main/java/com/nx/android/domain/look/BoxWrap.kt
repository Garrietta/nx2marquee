package com.nx.android.domain.look

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

/** Where a system's own strip runs on its boxes' printed front. */
enum class StripSide { TOP, LEFT, RIGHT, /** No strip: the system's name on a small tab in the corner. */ TAB }

/**
 * How a system wraps its printed sheet round a box: the strip that is the same on all of its games, and what the spine
 * takes its colour from. The strips' places and sizes were measured on scans of real fronts (docs/LOOKS.md).
 *
 * @property share the strip's part of the front's width (LEFT, RIGHT) or height (TOP)
 * @property bow how far the strip's inner edge bows into the art, as a part of the front; below 0 it bows back
 * @property color the strip's ground, and [ink] the words on it (ARGB)
 * @property words what the strip says; null for the system's short name
 * @property shell the case's plastic; null for cardboard
 * @property plainSpine the spine has the system's own colour on every game, not the cover's
 */
data class BoxWrap(
    val side: StripSide, val share: Float, val color: Int, val ink: Int, val words: String? = null, val bow: Float = 0f,
    val shell: Int? = null, val plainSpine: Boolean = false,
) {
    /** A picture's shape over that of the place beside this strip, when it is [over] times as wide as the whole front. */
    fun beside(over: Float): Float = when (side) {
        StripSide.TOP -> over * (1f - share)
        StripSide.TAB -> over
        else -> over / (1f - share)
    }

    /**
     * Whether a picture already has this strip printed on it, so that it is a whole front and no strip is added: most of
     * the strip's place is in the strip's colours. [pixels] is a [size] by [size] copy of the picture (ARGB).
     */
    fun printedOn(pixels: IntArray, size: Int): Boolean {
        if (side == StripSide.TAB) return false
        val deep = (size * share).toInt().coerceAtLeast(2)
        if (shell == null && side == StripSide.LEFT) return metal(pixels, size)
        var like = 0
        var all = 0
        for (along in 0 until size) for (across in 0 until deep) {
            val p = when (side) {
                StripSide.TOP -> pixels[across * size + along]
                StripSide.LEFT -> pixels[along * size + across]
                else -> pixels[along * size + size - 1 - across]
            }
            all++
            if (near(p, color)) like++
        }
        return like >= all * 0.42f
    }

    /**
     * The Game Boys' strips run from white to dark grey under navy or black words, and so does many a cover beside them. What no
     * cover has is where the strip ends: one edge from top to bottom, at the same place across. Of 235 scanned fronts this knows
     * 226; of the same ones with their strips cut off it takes six for a front.
     */
    private fun metal(pixels: IntArray, size: Int): Boolean {
        val end = size * share
        val deep = end.toInt().coerceAtLeast(2)
        var plain = 0
        for (y in 0 until size) for (x in 0 until deep) {
            val p = pixels[y * size + x]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val hi = max(r, max(g, b))
            if (hi - minOf(r, g, b) <= 34 || b > r && b > g && hi < 190) plain++
        }
        if (plain < size * deep * 0.5f) return false
        // the edge bows a little, and a fan's front has it a little to the side
        val reach = size * 0.055f
        val places = max(2, (end - reach).toInt())..minOf(size - 3, ceil(end + reach).toInt())
        return places.any { x ->
            val rows = (0 until size).count { y -> (x - 1..x + 1).any { apart(pixels[y * size + it - 1], pixels[y * size + it + 1]) > 40 } }
            rows >= size * 0.9f
        }
    }

    private fun near(a: Int, b: Int): Boolean = apart(a, b) <= 58

    /** How far two colours are apart, in the part they differ in most. */
    private fun apart(a: Int, b: Int): Int {
        fun ch(c: Int, s: Int) = (c shr s) and 0xFF
        return max(abs(ch(a, 16) - ch(b, 16)), max(abs(ch(a, 8) - ch(b, 8)), abs(ch(a, 0) - ch(b, 0))))
    }
}

object BoxWraps {
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val PAPER = 0xFFF4F6F8.toInt()
    private const val SILVER = 0xFFC3C7CD.toInt()
    private const val BLACK = 0xFF0C0D10.toInt()
    private const val INK = 0xFF15171C.toInt()
    private const val NAVY = 0xFF1B1F63.toInt()
    /** Clear plastic. */
    private const val CLEAR = 0xFFC9CED6.toInt()
    private const val DARK = 0xFF1B1D22.toInt()

    private fun top(share: Float, color: Int, ink: Int, shell: Int, words: String? = null, bow: Float = 0f) =
        BoxWrap(StripSide.TOP, share, color, ink, words, bow, shell)

    private fun left(share: Float, color: Int, ink: Int, words: String, bow: Float = 0f, shell: Int? = null) =
        BoxWrap(StripSide.LEFT, share, color, ink, words, bow, shell)

    private val KNOWN: Map<String, BoxWrap> = mapOf(
        // a clear case, a plain red spine on nearly every game, no strip on the front
        "switch" to BoxWrap(StripSide.TAB, 0f, 0xFFD4000F.toInt(), WHITE, "SWITCH", shell = CLEAR, plainSpine = true),
        // a red case with a red strip; the art goes on round the spine
        "switch2" to top(0.095f, 0xFFD4000F.toInt(), WHITE, shell = 0xFFB3000D.toInt(), words = "SWITCH 2"),
        "gb" to left(0.185f, SILVER, NAVY, "GAME BOY"),
        "gbc" to left(0.20f, SILVER, NAVY, "GAME BOY COLOR"),
        "gba" to left(0.215f, SILVER, INK, "GAME BOY ADVANCE", bow = 0.02f),
        "nds" to left(0.14f, PAPER, INK, "NINTENDO DS", shell = DARK),
        "3ds" to BoxWrap(StripSide.RIGHT, 0.11f, PAPER, INK, "NINTENDO 3DS", shell = 0xFFE4E8EC.toInt()),
        "gc" to top(0.066f, BLACK, WHITE, shell = DARK, words = "GAMECUBE", bow = 0.034f),
        "wii" to top(0.10f, WHITE, 0xFF5B6169.toInt(), shell = 0xFFE9ECEF.toInt(), words = "Wii").copy(plainSpine = true),
        "wiiu" to top(0.062f, 0xFF007896.toInt(), WHITE, shell = 0xFF1D93B4.toInt(), words = "Wii U", bow = 0.034f),
        "psx" to left(0.15f, BLACK, WHITE, "PLAYSTATION", shell = DARK).copy(plainSpine = true),
        "ps2" to top(0.095f, BLACK, WHITE, shell = DARK, words = "PLAYSTATION 2"),
        "ps3" to top(0.087f, 0xFF24262B.toInt(), WHITE, shell = CLEAR),
        "ps4" to top(0.112f, 0xFF00529F.toInt(), WHITE, shell = 0xFF2B6FBE.toInt()),
        "ps5" to top(0.112f, WHITE, INK, shell = 0xFF2B6FBE.toInt()),
        "psp" to top(0.058f, BLACK, WHITE, shell = CLEAR),
        "vita" to top(0.085f, 0xFF1F5FAE.toInt(), WHITE, shell = 0xFF2B6FBE.toInt(), words = "PS VITA"),
        "xbox" to top(0.12f, 0xFF20251C.toInt(), 0xFFB8DE4C.toInt(), shell = 0xFF3F7F22.toInt(), words = "XBOX"),
        "xbox360" to top(0.117f, WHITE, 0xFF2F7412.toInt(), shell = 0xFF6BB234.toInt(), words = "XBOX 360"),
        "xboxone" to top(0.10f, 0xFF107C10.toInt(), WHITE, shell = 0xFF2E8B2E.toInt(), words = "XBOX ONE"),
        "xboxseries" to top(0.10f, 0xFF107C10.toInt(), WHITE, shell = 0xFF2E8B2E.toInt()),
        "snes" to BoxWrap(StripSide.RIGHT, 0.18f, BLACK, 0xFFD3D6DB.toInt(), "SUPER NES"),
        "n64" to BoxWrap(StripSide.RIGHT, 0.18f, 0xFFC4261B.toInt(), WHITE, "NINTENDO 64"),
    )

    /** The wrap of a system's boxes; one nothing is known of has its name on a tab in its own colours. */
    fun of(id: String, form: ShelfForm, color: Int, ink: Int): BoxWrap =
        KNOWN[id] ?: BoxWrap(StripSide.TAB, 0f, color, ink, shell = if (form == ShelfForm.CASE) DARK else null)
}

/**
 * What a game's cover gives the sides of its box: its strongest [color], the [ink] readable on it, and [bands], the
 * same colour from top to bottom with some of the art's left edge in it, as if the picture went on round the corner.
 */
data class BoxPaint(val color: Int, val ink: Int, val bands: List<Int>)
