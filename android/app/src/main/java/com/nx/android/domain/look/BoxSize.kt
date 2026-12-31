package com.nx.android.domain.look

/**
 * A game's retail box as it stood in the shop, in millimetres: [width] and [height] of its front, [depth] of its spine.
 *
 * @property hinge the strip at the front's left the printed sheet does not cover (a jewel case's hinge)
 * @property top the strip at the front's top it does not cover (the clear band of a PlayStation 3 case)
 */
data class BoxSize(val width: Float, val height: Float, val depth: Float, val hinge: Float = 0f, val top: Float = 0f) {
    /** A picture's shape, its width over its height, over that of the printed front: 1 for a scan of it, more for a wider one. */
    fun over(ratio: Float): Float = ratio / ((width - hinge) / (height - top))

    /** Whether a picture of this shape is a scan of this box's own front. */
    fun isFront(ratio: Float, within: Float = 0.08f): Boolean = over(ratio).let { it > 1 - within && it < 1 + within }
}

/**
 * The boxes games were sold in, by system: the North American ones, as measured by collectors and case makers
 * (docs/LOOKS.md has the sources). The shape of every one was checked against scans of real boxes.
 */
object BoxSizes {
    /** The keep case of a DVD: GameCube, Wii, Wii U, PlayStation 2, Xbox, Xbox 360, and a PC game's. */
    val DVD = BoxSize(135f, 190f, 14f)
    private val JEWEL = BoxSize(142f, 125f, 10f, hinge = 17f)
    private val LONG = BoxSize(145f, 208f, 22f, hinge = 17f)
    private val HANDHELD = BoxSize(125f, 125f, 23f)
    private val SWITCH = BoxSize(105f, 170f, 10f)

    private val KNOWN: Map<String, BoxSize> = mapOf(
        "switch" to SWITCH, "switch2" to SWITCH,
        "nds" to BoxSize(135f, 123f, 14f), "3ds" to BoxSize(133f, 121f, 10f),
        "gc" to DVD, "wii" to DVD, "wiiu" to DVD, "ps2" to DVD, "xbox" to DVD, "xbox360" to DVD, "pc" to DVD,
        "ps3" to BoxSize(133f, 170f, 14f, top = 18f),
        "ps4" to BoxSize(133f, 170f, 14f, top = 8f), "ps5" to BoxSize(133f, 170f, 14f, top = 8f),
        "xboxone" to BoxSize(133f, 170f, 12f, top = 8f), "xboxseries" to BoxSize(133f, 170f, 12f, top = 8f),
        "psp" to BoxSize(104f, 177f, 14f), "vita" to BoxSize(104f, 135f, 13f),
        "psx" to JEWEL, "dc" to JEWEL, "pce" to JEWEL, "pcecd" to JEWEL,
        "saturn" to LONG, "segacd" to LONG,
        "nes" to BoxSize(128f, 179f, 24f), "snes" to BoxSize(179f, 128f, 31f), "n64" to BoxSize(178f, 128f, 31f),
        "gb" to HANDHELD, "gbc" to HANDHELD, "gba" to HANDHELD, "vb" to HANDHELD,
        "md" to BoxSize(128f, 179f, 26f), "sms" to BoxSize(128f, 179f, 26f), "32x" to BoxSize(128f, 179f, 26f),
        "gg" to BoxSize(113f, 160f, 25f),
        "a2600" to BoxSize(140f, 194f, 23f), "a7800" to BoxSize(140f, 194f, 23f), "3do" to BoxSize(138f, 266f, 26f),
        // no measurement found: the scans' shape at a size like its neighbours'
        "fds" to BoxSize(122f, 125f, 20f), "pokemini" to BoxSize(100f, 100f, 22f), "lynx" to BoxSize(116f, 142f, 22f),
        "jaguar" to BoxSize(128f, 180f, 26f), "ngp" to BoxSize(110f, 125f, 22f), "ngpc" to BoxSize(110f, 125f, 22f),
        "ws" to BoxSize(91f, 125f, 20f), "wsc" to BoxSize(91f, 125f, 20f),
    )

    fun of(id: String): BoxSize? = KNOWN[id]
}

/** How a picture goes on a box's front ([over]: its width over its height, over the front's). */
enum class BoxFit {
    /** It fills the front, its edges cut a little. */
    FILL,

    /** Much wider than the front: whole across it, the name in the room that is left. */
    ACROSS,

    /** Much taller than the front: whole from top to bottom, its own colours beside it. */
    UPRIGHT;

    companion object {
        fun of(over: Float): BoxFit = when {
            over > 1.32f -> ACROSS
            over < 0.76f -> UPRIGHT
            else -> FILL
        }

        /** A picture this far off the front's shape may still be the whole of it; one further off is of something else. */
        fun near(over: Float): Boolean = over in 0.8f..1.25f

        /**
         * How many times too wide a whole front is that is [over] times as wide as the box's own: a front has its box's shape, so a
         * picture of another one was stretched (one in five of the Game Boy Advance's scans is 256 by 229, and that box is square).
         * No more than by an eighth: what is further off was cut or has something beside it, and that is cut here.
         */
        fun stretch(over: Float): Float = over.coerceIn(1f / 1.125f, 1.125f)
    }
}
