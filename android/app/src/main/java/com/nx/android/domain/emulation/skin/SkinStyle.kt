package com.nx.android.domain.emulation.skin

/** The speaker grille a skin's shell carries. */
enum class Grille { NONE, SLOTS, DOTS }

/**
 * How one console's skin looks: a dark take on the console's own body and buttons (the skins are always dark,
 * whatever the app's theme). Colours are ARGB. No console's name, logo or lettering is drawn; the button letters
 * are the controls' own.
 */
data class SkinStyle(
    val shellTop: Int,
    val shellBottom: Int,
    val bezel: Int,
    val dpad: Int,
    /** The face buttons' colour; [faces] overrides it per label (the four-colour diamonds). */
    val button: Int,
    val accent: Int = button,
    val faces: Map<String, Int> = emptyMap(),
    /** The letters on the buttons. */
    val ink: Int = 0xFFECECF1.toInt(),
    /** Per-label letter colours (a dark diamond with coloured letters). */
    val inks: Map<String, Int> = emptyMap(),
    /** The letters printed on the shell beside the buttons ([labelsOnShell]). */
    val print: Int = 0xFF9A9AA6.toInt(),
    /** The A / B and Start / Select names printed on the shell under the controls, as the 8-bit handhelds had them. */
    val labelsOnShell: Boolean = false,
    val bar: Int = 0xFF3A3B42.toInt(),
    val shoulder: Int = 0xFF34353C.toInt(),
    val stickCap: Int = 0xFF3A3B42.toInt(),
    val cButton: Int = 0xFFD1A31C.toInt(),
    /** The power light on the bezel, or none. */
    val led: Int? = null,
    val grille: Grille = Grille.NONE,
    /** The bezel's lower right corner rounded wide, as the first handheld's was. */
    val wideCorner: Boolean = false,
    /** A recessed bowl under the face buttons. */
    val faceWell: Boolean = false,
)

/** Each system's skin. */
object SkinStyles {

    private fun c(v: Long) = v.toInt()

    private val NES = SkinStyle(
        shellTop = c(0xFF26272B), shellBottom = c(0xFF18191C), bezel = c(0xFF0D0D0F), dpad = c(0xFF0B0B0C),
        button = c(0xFFB3232C), accent = c(0xFFB3232C), print = c(0xFFC9484F), labelsOnShell = true,
        bar = c(0xFF3B3C42), led = c(0xFFE0262E),
    )

    private val SNES = SkinStyle(
        shellTop = c(0xFF2B2B31), shellBottom = c(0xFF1C1C21), bezel = c(0xFF0E0E11), dpad = c(0xFF151518),
        button = c(0xFF3A3A44),
        faces = mapOf("A" to c(0xFFB0323A), "B" to c(0xFFC49B26), "X" to c(0xFF2F5AAE), "Y" to c(0xFF2C8549)),
        bar = c(0xFF44444E), shoulder = c(0xFF3A3A44), faceWell = true,
    )

    private val GB = SkinStyle(
        shellTop = c(0xFF30322E), shellBottom = c(0xFF222420), bezel = c(0xFF363A47), dpad = c(0xFF0F0F11),
        button = c(0xFF7A1D4A), accent = c(0xFF7A1D4A), print = c(0xFF8592CF), labelsOnShell = true,
        bar = c(0xFF4A4C53), led = c(0xFFE0262E), grille = Grille.SLOTS, wideCorner = true,
    )

    private val GBC = SkinStyle(
        shellTop = c(0xFF2D2539), shellBottom = c(0xFF1E1828), bezel = c(0xFF0F0F12), dpad = c(0xFF101013),
        button = c(0xFF3B3A44), accent = c(0xFF3B3A44), print = c(0xFFB7A4D8), labelsOnShell = true,
        bar = c(0xFF3B3A44), led = c(0xFFE0262E), grille = Grille.DOTS,
    )

    private val GBA = SkinStyle(
        shellTop = c(0xFF2A2948), shellBottom = c(0xFF1C1B33), bezel = c(0xFF0E0E15), dpad = c(0xFF111118),
        button = c(0xFFB8B5C9), accent = c(0xFFB8B5C9), ink = c(0xFF2A2948), print = c(0xFFA9A6D2), labelsOnShell = true,
        bar = c(0xFF111118), shoulder = c(0xFF3C3A60), led = c(0xFF35D07F), grille = Grille.DOTS,
    )

    private val DS = SkinStyle(
        shellTop = c(0xFF25262B), shellBottom = c(0xFF17181B), bezel = c(0xFF0C0C0E), dpad = c(0xFF151517),
        button = c(0xFF303137), bar = c(0xFF303137), shoulder = c(0xFF2C2D33), led = c(0xFF35D07F),
        grille = Grille.DOTS, faceWell = true,
    )

    private val N3DS = SkinStyle(
        shellTop = c(0xFF1E2333), shellBottom = c(0xFF131623), bezel = c(0xFF0A0B10), dpad = c(0xFF12141C),
        button = c(0xFF2B3040),
        inks = mapOf("A" to c(0xFFE5555C), "B" to c(0xFFE8C14A), "X" to c(0xFF5A8CE8), "Y" to c(0xFF4CC17A)),
        bar = c(0xFF2B3040), shoulder = c(0xFF2A2F3F), stickCap = c(0xFF2F3445), led = c(0xFF4AA3FF), faceWell = true,
    )

    private val N64 = SkinStyle(
        shellTop = c(0xFF27272A), shellBottom = c(0xFF1A1A1C), bezel = c(0xFF0D0D0F), dpad = c(0xFF121214),
        button = c(0xFF2A8A46), accent = c(0xFF2A4FAE), cButton = c(0xFFCFA01B), bar = c(0xFFB02C2C),
        shoulder = c(0xFF38383D), stickCap = c(0xFF3C3C41), led = c(0xFFE0262E),
    )

    private val GC = SkinStyle(
        shellTop = c(0xFF2C2643), shellBottom = c(0xFF1E1A30), bezel = c(0xFF0E0C16), dpad = c(0xFF14121E),
        button = c(0xFF8E8C98), accent = c(0xFF2C9A5A), faces = mapOf("B" to c(0xFFB8333A)),
        inks = mapOf("X" to c(0xFF2C2643), "Y" to c(0xFF2C2643)),
        bar = c(0xFF8E8C98), shoulder = c(0xFF3D3659), stickCap = c(0xFF8E8C98), cButton = c(0xFFD1AD1A),
        led = c(0xFF35D07F),
    )

    private val VB = SkinStyle(
        shellTop = c(0xFF1D1214), shellBottom = c(0xFF120B0C), bezel = c(0xFF050505), dpad = c(0xFF0C0C0C),
        button = c(0xFFB3192A), accent = c(0xFFB3192A), print = c(0xFFD03A48), labelsOnShell = true,
        bar = c(0xFF2A1A1C), shoulder = c(0xFF2A1A1C), led = c(0xFFE0262E),
    )

    private val POKEMINI = SkinStyle(
        shellTop = c(0xFF1F2834), shellBottom = c(0xFF151B24), bezel = c(0xFF0B0E13), dpad = c(0xFF10141A),
        button = c(0xFF3A4556), accent = c(0xFF3A4556), print = c(0xFF8FB0D6), labelsOnShell = true,
        bar = c(0xFF3A4556), shoulder = c(0xFF2E3746), grille = Grille.DOTS,
    )

    private val WII = SkinStyle(
        shellTop = c(0xFF242528), shellBottom = c(0xFF19191B), bezel = c(0xFF0C0C0D), dpad = c(0xFF0F0F10),
        button = c(0xFF3A3B40), accent = c(0xFF3A3B40), bar = c(0xFF3A3B40), shoulder = c(0xFF303136),
        led = c(0xFF4AA3FF),
    )

    fun forSystem(systemId: String): SkinStyle = when (systemId) {
        "nes", "fds" -> NES
        "snes" -> SNES
        "gb" -> GB
        "gbc" -> GBC
        "gba" -> GBA
        "nds" -> DS
        "3ds" -> N3DS
        "n64" -> N64
        "gc" -> GC
        "vb" -> VB
        "pokemini" -> POKEMINI
        "wii" -> WII
        else -> SNES
    }
}
