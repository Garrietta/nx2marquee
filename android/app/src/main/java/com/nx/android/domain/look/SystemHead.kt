package com.nx.android.domain.look

import com.nx.android.domain.ports.PortSystems

/**
 * The lettering of a header, one for each kind of system (the app's own small cuts of free fonts: devtools/head_fonts.py).
 *
 * @property cap how tall its capitals are, as a part of the type's size
 * @property spread the room between its letters, in ems
 */
enum class HeadType(val cap: Float, val spread: Float) {
    ROUND(0.73f, 0.015f), WIDE(0.70f, 0.01f), SLANT(0.644f, 0.01f), BLOCK(0.71f, 0.02f), TECH(0.70f, 0.03f), MONO(0.70f, 0f),

    /** The app's own. */
    PLAIN(0.70f, 0.02f),
}

/**
 * The small drawing at a header's end: something of the machine itself - its two screens, its buttons, its power light - and never
 * a maker's logo. [room]: what it keeps clear of the words, in heights of the header (0: it lies behind them).
 */
enum class HeadMark(val room: Float) {
    /** Two lines from the words to the edge, as round a Game Boy's screen. */
    LINES(0.9f),
    /** A row of dots in the colours the machine was sold in. */
    DOTS(1.5f),
    /** A curved shoulder. */
    ARC(0f),
    /** Two screens as wide as each other; and the upper one wider. */
    SCREENS(0.75f), WIDE_SCREEN(1f),
    PLUS_MINUS(1f),
    /** A line of light along the foot. */
    GLOW(0f),
    GAMEPAD(1.4f), PORTS(1.4f),
    /** Slanted bars to the edge, one for each colour. */
    BARS(1.1f),
    /** Four buttons. */
    DIAMOND(0.75f),
    /** The front of an old gamepad: bars, and two buttons. */
    OLD_PAD(1.7f),
    DISC(0.9f), TOWERS(1.3f), WAVE(0f), SLANT(0f), BALL(1f),
    /** A ring in four parts, one of them lit. */
    RING(0.8f),
    VENTS(1.6f), GRID(0f), SQUARES(1f), PLANET(1.2f), TRIANGLE(0.5f), WOOD(0f), RAINBOW(0.8f), CLAWS(1f), SCAN(0f), STICK(0.7f),
    PIXELS(1.2f), CURSOR(0.5f), DISK(0.65f), SHAPES(1.4f), KEYS(1.5f), APPS(0.65f), WINDOW(0.9f),
}

/**
 * The header over a game's icon (Spotlight and Switch 2): the system's colours, its name in a lettering of its own and a small
 * drawing of the machine. Colours are ARGB.
 *
 * @property top the ground's colour at its top, and [low] at its foot
 * @property ink the words' colour, and [word] that of the last one
 * @property lead the quieter words before the [name] ("GAME BOY" before "ADVANCE")
 * @property short what a small icon says instead ("GBA")
 * @property marks the drawing's colours
 */
data class SystemHead(
    val top: Int, val low: Int, val ink: Int, val lead: String, val name: String, val short: String,
    val type: HeadType, val mark: HeadMark, val marks: List<Int>, val word: Int = ink,
) {
    companion object {
        /** A header's height, as a part of the icon's width. */
        const val SHARE = 0.155f

        /** The shape of the place left for the art on a square icon, its width over its height. */
        const val ART = 1f / (1f - SHARE)
    }
}

/** Every system's header, by the app's own ids (and the other names catalogs give them). */
object SystemHeads {
    private const val WHITE = 0xFFFFFFFF
    private const val COAL = 0xFF20252D

    private fun head(
        top: Long, low: Long, ink: Long, lead: String, name: String, short: String, type: HeadType, mark: HeadMark, vararg marks: Long, word: Long = ink,
    ) = SystemHead(top.toInt(), low.toInt(), ink.toInt(), lead, name, short, type, mark, marks.map { it.toInt() }, word.toInt())

    private val RAINBOW = longArrayOf(0xFFD8322B, 0xFFF08A24, 0xFFF3C623, 0xFF3D9B4A, 0xFF2F6FC4)

    private val KNOWN: Map<String, SystemHead> = mapOf(
        "gb" to head(0xFFD3CFC6, 0xFFBDB9AF, 0xFF2A2F7A, "", "GAME BOY", "GAME BOY", HeadType.SLANT, HeadMark.LINES, 0xFF8E2456, 0xFF2A2F7A),
        "gbc" to head(0xFF179A97, 0xFF0C7377, WHITE, "GAME BOY", "COLOR", "GBC", HeadType.SLANT, HeadMark.DOTS, 0xFFE8447E, 0xFF7D5BD0, 0xFF8CD14B, 0xFFFFD23C),
        "gba" to head(0xFF6656C4, 0xFF43359A, WHITE, "GAME BOY", "ADVANCE", "GBA", HeadType.WIDE, HeadMark.ARC, 0xFF8F82E6),
        "nds" to head(0xFFF6F8FA, 0xFFDADFE6, COAL, "NINTENDO", "DS", "DS", HeadType.ROUND, HeadMark.SCREENS, COAL, 0xFF4FB4E6),
        "3ds" to head(WHITE, 0xFFE6EAEF, COAL, "NINTENDO", "3DS", "3DS", HeadType.ROUND, HeadMark.WIDE_SCREEN, 0xFFD61F2C, COAL, word = 0xFFD61F2C),
        "switch" to head(0xFFF0141E, 0xFFD0000C, WHITE, "NINTENDO", "SWITCH", "SWITCH", HeadType.PLAIN, HeadMark.PLUS_MINUS, WHITE),
        "switch2" to head(0xFFE60012, 0xFFAE000D, WHITE, "NINTENDO", "SWITCH 2", "SWITCH 2", HeadType.PLAIN, HeadMark.SLANT, 0xFFFF6A72),
        "wii" to head(WHITE, 0xFFE9EDF0, 0xFF6E7881, "", "Wii", "Wii", HeadType.ROUND, HeadMark.GLOW, 0xFF35BDEB),
        "wiiu" to head(0xFF0F9BC4, 0xFF08779C, WHITE, "", "Wii U", "Wii U", HeadType.ROUND, HeadMark.GAMEPAD, WHITE),
        "gc" to head(0xFF57499F, 0xFF372C74, 0xFFF0EEFA, "NINTENDO", "GAMECUBE", "GAMECUBE", HeadType.TECH, HeadMark.PORTS, 0xFFC9C2EC),
        "n64" to head(0xFF383C44, 0xFF20232A, WHITE, "NINTENDO", "64", "N64", HeadType.BLOCK, HeadMark.BARS, 0xFF2F62D9, 0xFF2FA33F, 0xFFFFC21A, 0xFFE5302A),
        "snes" to head(0xFFE2E0EA, 0xFFC6C3D4, 0xFF3B3468, "SUPER", "NINTENDO", "SNES", HeadType.BLOCK, HeadMark.DIAMOND, 0xFF5946AE, 0xFFA79EDB),
        "nes" to head(0xFF34363C, 0xFF1C1D21, 0xFFFF5346, "", "NES", "NES", HeadType.TECH, HeadMark.OLD_PAD, 0xFFE3342B, 0xFF9A9DA3),
        "fds" to head(0xFFD8232F, 0xFFA9141F, 0xFFFFE08A, "DISK", "SYSTEM", "FDS", HeadType.SLANT, HeadMark.DISK, 0xFFFFD24A, 0xFF7D0F17),
        "vb" to head(0xFF2A0A0C, 0xFF0D0304, 0xFFFF3A34, "VIRTUAL", "BOY", "VB", HeadType.SLANT, HeadMark.SCAN, 0xFFFF3A34),
        "pokemini" to head(0xFFFFD84A, 0xFFF0B81E, 0xFF2A3E86, "POK\u00C9MON", "MINI", "MINI", HeadType.ROUND, HeadMark.DOTS, 0xFFE5484D, 0xFF2A3E86, 0xFF3BAA63, WHITE),
        "psx" to head(0xFFD2D5DA, 0xFFB3B7BE, 0xFF2A2D34, "", "PLAYSTATION", "PS1", HeadType.TECH, HeadMark.DISC, 0xFF7C818A),
        "ps2" to head(0xFF16204E, 0xFF070B1D, 0xFFDCE7FF, "PLAYSTATION", "2", "PS2", HeadType.WIDE, HeadMark.TOWERS, 0xFF2C66F2, 0xFF8DB6FF),
        "ps3" to head(0xFF474B53, 0xFF1E2025, 0xFFEEF1F5, "PLAYSTATION", "3", "PS3", HeadType.TECH, HeadMark.WAVE, 0xFFAEB6C2),
        "ps4" to head(0xFF1667C4, 0xFF074A99, WHITE, "PLAYSTATION", "4", "PS4", HeadType.PLAIN, HeadMark.SLANT, 0xFF4C93E6),
        "ps5" to head(WHITE, 0xFFE8ECF2, 0xFF14171C, "PLAYSTATION", "5", "PS5", HeadType.PLAIN, HeadMark.GLOW, 0xFF1D74F5),
        "psp" to head(0xFF3B3F46, 0xFF1B1D21, 0xFFEEF1F5, "", "PSP", "PSP", HeadType.WIDE, HeadMark.DISC, 0xFF9EA6B2),
        "vita" to head(0xFF1A72CC, 0xFF0B57A6, WHITE, "PLAYSTATION", "VITA", "PS VITA", HeadType.PLAIN, HeadMark.WAVE, 0xFF8CC0F7),
        "xbox" to head(0xFF2A3A20, 0xFF121A0D, 0xFFB4E34F, "", "XBOX", "XBOX", HeadType.TECH, HeadMark.BALL, 0xFF7FC22B, 0xFFE6FF9C),
        "xbox360" to head(0xFFF7F9F6, 0xFFDCE2D9, 0xFF3A7718, "XBOX", "360", "XBOX 360", HeadType.TECH, HeadMark.RING, 0xFFB7C2B0, 0xFF6DBE2B),
        "xboxone" to head(0xFF1E8A25, 0xFF0F6A17, WHITE, "XBOX", "ONE", "XBOX ONE", HeadType.PLAIN, HeadMark.SLANT, 0xFF57BE5B),
        "xboxseries" to head(0xFF1D3A21, 0xFF0C170E, 0xFFA9F0A4, "XBOX", "SERIES", "SERIES X", HeadType.PLAIN, HeadMark.VENTS, 0xFF4FD04A),
        "md" to head(0xFF2C2E34, 0xFF121317, WHITE, "SEGA", "GENESIS", "GENESIS", HeadType.TECH, HeadMark.GRID, 0xFFD8232F),
        "sms" to head(WHITE, 0xFFE8EDF3, 0xFFCB1E29, "MASTER", "SYSTEM", "SMS", HeadType.TECH, HeadMark.GRID, 0xFF8FB2D9),
        "gg" to head(0xFF2D3037, 0xFF15171B, WHITE, "GAME", "GEAR", "GAME GEAR", HeadType.TECH, HeadMark.SQUARES, 0xFFE93A32, 0xFF37B24A, 0xFF2F72E8),
        "sg1000" to head(0xFF2E63C6, 0xFF1B418F, WHITE, "SEGA", "SG-1000", "SG-1000", HeadType.TECH, HeadMark.GRID, 0xFF7FA6EC),
        "segacd" to head(0xFF223052, 0xFF0F1730, 0xFFA8C8FF, "SEGA", "CD", "SEGA CD", HeadType.TECH, HeadMark.DISC, 0xFF6F92D6),
        "32x" to head(0xFFFFD21F, 0xFFE9AE00, 0xFF1B1B1E, "SEGA", "32X", "32X", HeadType.TECH, HeadMark.CLAWS, 0xFF1B1B1E),
        "saturn" to head(0xFF4C5870, 0xFF2A3243, 0xFFEEF2F8, "SEGA", "SATURN", "SATURN", HeadType.TECH, HeadMark.PLANET, 0xFFA9BAD6),
        "dc" to head(WHITE, 0xFFE7EBEF, 0xFF3C434B, "", "DREAMCAST", "DREAMCAST", HeadType.ROUND, HeadMark.TRIANGLE, 0xFFF47521),
        "pce" to head(0xFFE0720F, 0xFFBE5403, WHITE, "TURBOGRAFX", "16", "TG16", HeadType.TECH, HeadMark.SLANT, 0xFFFFC07A),
        "pcecd" to head(0xFFE0720F, 0xFFBE5403, WHITE, "TURBOGRAFX", "CD", "TGCD", HeadType.TECH, HeadMark.DISC, 0xFFFFD9AE),
        "a2600" to head(0xFF8A5628, 0xFF5E3716, 0xFFFBE7C6, "ATARI", "2600", "2600", HeadType.BLOCK, HeadMark.WOOD, 0xFF41240C),
        "a7800" to head(0xFFCDD0D5, 0xFFAEB2B9, 0xFF23262C, "ATARI", "7800", "7800", HeadType.BLOCK, HeadMark.RAINBOW, *RAINBOW),
        "lynx" to head(0xFF474B53, 0xFF23262C, 0xFFFFC93C, "ATARI", "LYNX", "LYNX", HeadType.BLOCK, HeadMark.LINES, 0xFFFFC93C, 0xFFC9791E),
        "jaguar" to head(0xFF2A2B2F, 0xFF101114, 0xFFFF5145, "ATARI", "JAGUAR", "JAGUAR", HeadType.BLOCK, HeadMark.CLAWS, 0xFFD8232F),
        "3do" to head(0xFF33363D, 0xFF17191D, WHITE, "", "3DO", "3DO", HeadType.TECH, HeadMark.SHAPES, 0xFFE5342D, 0xFFF3C021, 0xFF2D73E0),
        "ngp" to head(0xFF6D7683, 0xFF464E5A, WHITE, "NEO GEO", "POCKET", "NGP", HeadType.TECH, HeadMark.STICK, 0xFFD5DBE3),
        "ngpc" to head(0xFF2F78C6, 0xFF1A569D, WHITE, "NEO GEO", "POCKET", "NGPC", HeadType.TECH, HeadMark.STICK, 0xFFBBD9F8),
        "ws" to head(0xFF6A7480, 0xFF454E59, WHITE, "", "WONDERSWAN", "SWAN", HeadType.ROUND, HeadMark.ARC, 0xFFA7B2BF),
        "wsc" to head(0xFF5E7186, 0xFF3D4D60, WHITE, "WONDERSWAN", "COLOR", "WSC", HeadType.ROUND, HeadMark.ARC, 0xFF93AAC4),
        "arcade" to head(0xFFB0249A, 0xFF64188F, 0xFFFFEB5A, "", "ARCADE", "ARCADE", HeadType.BLOCK, HeadMark.PIXELS, 0xFFFFEB5A, 0xFF5FE3F2),
        "neogeo" to head(0xFF30333A, 0xFF131519, 0xFFF0CB6B, "", "NEO GEO", "NEO GEO", HeadType.TECH, HeadMark.LINES, 0xFFF0CB6B, 0xFF8C7433),
        "msx" to head(0xFF2B74D9, 0xFF1650A8, WHITE, "", "MSX", "MSX", HeadType.TECH, HeadMark.KEYS, 0xFFBFD8FA),
        "coleco" to head(0xFF2A2B30, 0xFF0F1013, WHITE, "COLECO", "VISION", "COLECO", HeadType.BLOCK, HeadMark.RAINBOW, *RAINBOW),
        "intv" to head(0xFF6B4527, 0xFF432812, 0xFFF2CF86, "", "INTELLIVISION", "INTV", HeadType.TECH, HeadMark.WOOD, 0xFF2C1808),
        "dos" to head(0xFF14201A, 0xFF070C09, 0xFF66F29A, "", "DOS", "DOS", HeadType.MONO, HeadMark.CURSOR, 0xFF66F29A),
        "pc" to head(0xFF3B4354, 0xFF222937, WHITE, "", "PC", "PC", HeadType.PLAIN, HeadMark.WINDOW, 0xFF9FB2D1),
        "android" to head(0xFF2F8653, 0xFF1D6A3D, WHITE, "", "ANDROID", "ANDROID", HeadType.PLAIN, HeadMark.APPS, 0xFFBFE8CD),
    )

    /** The ids a header was drawn for. */
    val ids: Set<String> get() = KNOWN.keys

    /** The header of a system; one nothing is known of has its name on its box's own colour. */
    fun of(systemId: String, name: String = ""): SystemHead {
        KNOWN[ShelfMedias.idOf(systemId)]?.let { return it }
        val media = ShelfMedias.of(systemId, name)
        val short = PortSystems.shortName(systemId, name).ifEmpty { "GAME" }
        val said = name.trim().uppercase().ifEmpty { short }.take(18)
        return SystemHead(
            blend(media.color, 0xFFFFFFFF.toInt(), 0.12f), blend(media.color, 0xFF000000.toInt(), 0.14f), media.ink, "", said, short,
            HeadType.PLAIN, HeadMark.SLANT, listOf(blend(media.color, 0xFFFFFFFF.toInt(), 0.45f)),
        )
    }

    /** [part] of [b] in [a]. */
    private fun blend(a: Int, b: Int, part: Float): Int {
        fun ch(shift: Int): Int {
            val x = (a shr shift) and 0xFF
            val y = (b shr shift) and 0xFF
            return (x + (y - x) * part + 0.5f).toInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }
}
