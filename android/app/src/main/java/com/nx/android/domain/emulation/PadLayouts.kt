package com.nx.android.domain.emulation

/**
 * The key codes the touch pad sends: Android's own (android.view.KeyEvent), which the runner maps to the libretro
 * RetroPad (libretrodroid's input.cpp): BUTTON_A is RetroPad A (the right face button), BUTTON_B RetroPad B (the
 * bottom one), X the top, Y the left - Nintendo's layout.
 */
object RetroKeys {
    const val UP = 19
    const val DOWN = 20
    const val LEFT = 21
    const val RIGHT = 22
    const val A = 96
    const val B = 97
    const val X = 99
    const val Y = 100
    const val L = 102
    const val R = 103
    const val L2 = 104
    const val R2 = 105
    const val L3 = 106
    const val R3 = 107
    const val START = 108
    const val SELECT = 109
}

/** The runner's analog sources (LibretroDroid.MOTION_SOURCE_*). */
object RetroSticks {
    const val LEFT = 1
    const val RIGHT = 2
}

/** One control of the touch pad, in dp from the pad's top left. */
sealed interface PadControl {
    val x: Float
    val y: Float

    /** How far from its centre a touch still counts as on it. */
    val reach: Float

    /** A cross; [keys] are up, down, left, right. */
    data class Dpad(override val x: Float, override val y: Float, val radius: Float, val keys: List<Int> = DPAD) : PadControl {
        override val reach: Float get() = radius * 1.2f
    }

    /** A round button. */
    data class Button(
        override val x: Float, override val y: Float, val radius: Float, val label: String, val key: Int,
        val accent: Boolean = false,
    ) : PadControl {
        override val reach: Float get() = radius * 1.3f
    }

    /** A rounded bar (shoulders, Start, Select). */
    data class Bar(override val x: Float, override val y: Float, val width: Float, val height: Float, val label: String, val key: Int) : PadControl {
        override val reach: Float get() = maxOf(width, height) / 2f * 1.15f
    }

    /** An analog stick on the runner's [source]. */
    data class Stick(override val x: Float, override val y: Float, val radius: Float, val source: Int, val label: String = "") : PadControl {
        override val reach: Float get() = radius * 1.35f
    }

    /** A button that pushes an analog stick one way (the N64's C buttons on the right stick). */
    data class StickButton(
        override val x: Float, override val y: Float, val radius: Float, val label: String,
        val source: Int, val dx: Float, val dy: Float,
    ) : PadControl {
        override val reach: Float get() = radius * 1.25f
    }

    /** Opens the player's menu. */
    data class Menu(override val x: Float, override val y: Float, val radius: Float) : PadControl {
        override val reach: Float get() = radius * 1.4f
    }

    companion object {
        val DPAD = listOf(RetroKeys.UP, RetroKeys.DOWN, RetroKeys.LEFT, RetroKeys.RIGHT)
    }
}

/**
 * Where a system's touch controls go on a screen [w] x [h] dp: the two clusters low in the corners, the shoulders
 * above them, Start and Select between. Landscape lays them over the picture's sides; portrait puts them in the
 * band under the picture ([bandHeight]).
 */
object PadLayouts {

    private const val EDGE = 22f
    private const val CLUSTER = 76f

    /** The height of the controls' band under the picture in portrait. */
    fun bandHeight(w: Float, h: Float): Float = (h * 0.42f).coerceIn(250f, 380f).coerceAtMost(h - w * 0.5f).coerceAtLeast(220f)

    fun layout(kind: PadKind, w: Float, h: Float): List<PadControl> {
        val portrait = h > w
        val bandTop = if (portrait) h - bandHeight(w, h) else 0f
        val bottom = h - EDGE
        // The two clusters' centres
        // portrait keeps the bottom row free for Start / Select, under the clusters
        val cy = if (portrait) bottom - 72f - CLUSTER else bottom - 26f - CLUSTER
        val lx = EDGE + CLUSTER
        val rx = w - EDGE - CLUSTER
        // The shoulders' row
        val shoulderY = if (portrait) minOf(bandTop + 26f, cy - CLUSTER - 52f) else EDGE + 22f
        val out = ArrayList<PadControl>()
        /** The shoulders: [left] from the left edge inwards, [right] from the right edge inwards. */
        fun shoulders(left: List<Pair<String, Int>>, right: List<Pair<String, Int>>) {
            // narrower bars when they would not fit beside the menu button in the middle
            val perSide = maxOf(left.size, right.size)
            val barW = minOf(88f, (w - 2 * EDGE - 64f) / (2 * perSide) - 10f)
            val step = barW + 10f
            left.forEachIndexed { i, (label, key) -> out += PadControl.Bar(EDGE + barW / 2f + i * step, shoulderY, barW, 38f, label, key) }
            right.forEachIndexed { i, (label, key) -> out += PadControl.Bar(w - EDGE - barW / 2f - i * step, shoulderY, barW, 38f, label, key) }
        }
        /** Start, Select and the like: in a row at the bottom centre. */
        fun centre(vararg bars: Pair<String, Int>) {
            val gap = 84f
            val first = w / 2f - gap * (bars.size - 1) / 2f
            bars.forEachIndexed { i, (label, key) -> out += PadControl.Bar(first + i * gap, bottom - 14f, 72f, 30f, label, key) }
        }
        fun diamond(top: String, right: String, bottom: String, left: String, r: Float = 27f, d: Float = 50f) {
            out += PadControl.Button(rx, cy - d, r, top, RetroKeys.X)
            out += PadControl.Button(rx + d, cy, r, right, RetroKeys.A, accent = true)
            out += PadControl.Button(rx, cy + d, r, bottom, RetroKeys.B)
            out += PadControl.Button(rx - d, cy, r, left, RetroKeys.Y)
        }
        fun twoButtons(left: Pair<String, Int>, right: Pair<String, Int>) {
            out += PadControl.Button(rx - 38f, cy + 22f, 33f, left.first, left.second)
            out += PadControl.Button(rx + 38f, cy - 22f, 33f, right.first, right.second, accent = true)
        }
        val dpad = PadControl.Dpad(lx, cy, 66f)
        when (kind) {
            PadKind.NES -> {
                out += dpad
                twoButtons("B" to RetroKeys.B, "A" to RetroKeys.A)
                centre("SELECT" to RetroKeys.SELECT, "START" to RetroKeys.START)
            }
            PadKind.GB -> {
                out += dpad
                twoButtons("B" to RetroKeys.B, "A" to RetroKeys.A)
                centre("SELECT" to RetroKeys.SELECT, "START" to RetroKeys.START)
            }
            PadKind.GBA -> {
                out += dpad
                twoButtons("B" to RetroKeys.B, "A" to RetroKeys.A)
                shoulders(listOf("L" to RetroKeys.L), listOf("R" to RetroKeys.R))
                centre("SELECT" to RetroKeys.SELECT, "START" to RetroKeys.START)
            }
            PadKind.SNES, PadKind.DS -> {
                out += dpad
                diamond("X", "A", "B", "Y")
                shoulders(listOf("L" to RetroKeys.L), listOf("R" to RetroKeys.R))
                centre("SELECT" to RetroKeys.SELECT, "START" to RetroKeys.START)
            }
            PadKind.N3DS -> {
                // the Circle Pad above the D-pad, as on the console
                out += PadControl.Stick(lx, cy - 30f, 50f, RetroSticks.LEFT)
                out += PadControl.Dpad(lx + 8f, cy + 60f, 40f)
                diamond("X", "A", "B", "Y")
                shoulders(listOf("L" to RetroKeys.L, "ZL" to RetroKeys.L2), listOf("R" to RetroKeys.R, "ZR" to RetroKeys.R2))
                centre("SELECT" to RetroKeys.SELECT, "START" to RetroKeys.START)
            }
            PadKind.VB -> {
                // two D-pads; the right one is on L2 (up), L3 (down), R2 (left), R3 (right) in Beetle VB
                out += PadControl.Dpad(lx, cy, 58f)
                out += PadControl.Dpad(rx, cy - 14f, 50f, listOf(RetroKeys.L2, RetroKeys.L3, RetroKeys.R2, RetroKeys.R3))
                out += PadControl.Button(rx - 58f, cy + 58f, 26f, "B", RetroKeys.B)
                out += PadControl.Button(rx + 30f, cy + 66f, 26f, "A", RetroKeys.A, accent = true)
                shoulders(listOf("L" to RetroKeys.L), listOf("R" to RetroKeys.R))
                centre("SELECT" to RetroKeys.SELECT, "START" to RetroKeys.START)
            }
            PadKind.POKEMINI -> {
                out += dpad
                twoButtons("B" to RetroKeys.B, "A" to RetroKeys.A)
                out += PadControl.Button(rx - 30f, cy - 72f, 24f, "C", RetroKeys.R)
                shoulders(listOf("SHAKE" to RetroKeys.L), listOf("POWER" to RetroKeys.SELECT))
            }
            PadKind.N64 -> {
                out += PadControl.Stick(lx, cy - 20f, 54f, RetroSticks.LEFT)
                out += PadControl.Dpad(lx + 10f, cy + 74f, 36f)
                // A and B: RetroPad B and Y in Mupen64Plus-Next; the C buttons push the right stick
                out += PadControl.Button(rx - 28f, cy + 40f, 32f, "A", RetroKeys.B, accent = true)
                out += PadControl.Button(rx - 74f, cy - 4f, 27f, "B", RetroKeys.Y)
                val cx = rx + 36f
                val cyC = cy - 30f
                out += PadControl.StickButton(cx, cyC - 34f, 18f, "C\u25B2", RetroSticks.RIGHT, 0f, -1f)
                out += PadControl.StickButton(cx, cyC + 34f, 18f, "C\u25BC", RetroSticks.RIGHT, 0f, 1f)
                out += PadControl.StickButton(cx - 34f, cyC, 18f, "C\u25C0", RetroSticks.RIGHT, -1f, 0f)
                out += PadControl.StickButton(cx + 34f, cyC, 18f, "C\u25B6", RetroSticks.RIGHT, 1f, 0f)
                shoulders(listOf("L" to RetroKeys.L, "Z" to RetroKeys.L2), listOf("R" to RetroKeys.R))
                centre("START" to RetroKeys.START)
            }
            PadKind.GC -> {
                out += PadControl.Stick(lx, cy - 20f, 54f, RetroSticks.LEFT)
                out += PadControl.Dpad(lx + 10f, cy + 74f, 36f)
                // Dolphin's GameCube pad: A on RetroPad A, B, X, Y as named, Z on R, the triggers on L2 / R2
                out += PadControl.Button(rx, cy, 36f, "A", RetroKeys.A, accent = true)
                out += PadControl.Button(rx - 54f, cy + 34f, 22f, "B", RetroKeys.B)
                out += PadControl.Button(rx + 62f, cy - 14f, 24f, "X", RetroKeys.X)
                out += PadControl.Button(rx - 10f, cy - 64f, 24f, "Y", RetroKeys.Y)
                out += PadControl.Stick(rx - 30f, cy + 84f, 30f, RetroSticks.RIGHT, "C")
                shoulders(listOf("L" to RetroKeys.L2), listOf("R" to RetroKeys.R2, "Z" to RetroKeys.R))
                centre("START" to RetroKeys.START)
            }
            PadKind.WII -> {
                // the sideways Wii Remote: 1 on RetroPad B, 2 on A, the remote's A on X and B on Y, shake on R2
                out += dpad
                out += PadControl.Button(rx - 38f, cy + 22f, 33f, "1", RetroKeys.B)
                out += PadControl.Button(rx + 38f, cy - 22f, 33f, "2", RetroKeys.A, accent = true)
                out += PadControl.Button(rx - 46f, cy - 56f, 22f, "A", RetroKeys.X)
                out += PadControl.Button(rx + 50f, cy + 54f, 22f, "B", RetroKeys.Y)
                shoulders(listOf("HOME" to RetroKeys.R3), listOf("SHAKE" to RetroKeys.R2))
                centre("\u2212" to RetroKeys.SELECT, "+" to RetroKeys.START)
            }
        }
        // The menu: top centre in landscape, between the shoulders in portrait
        out += PadControl.Menu(w / 2f, if (portrait) bandTop + 26f else EDGE + 20f, 20f)
        return out
    }
}
