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

    /** The same control moved by [dx], [dy]. */
    fun moved(dx: Float, dy: Float): PadControl

    /** A cross; [keys] are up, down, left, right. */
    data class Dpad(override val x: Float, override val y: Float, val radius: Float, val keys: List<Int> = DPAD) : PadControl {
        override val reach: Float get() = radius * 1.2f
        override fun moved(dx: Float, dy: Float) = copy(x = x + dx, y = y + dy)
    }

    /** A round button. [accent]: the system's main button. */
    data class Button(
        override val x: Float, override val y: Float, val radius: Float, val label: String, val key: Int,
        val accent: Boolean = false,
    ) : PadControl {
        override val reach: Float get() = radius * 1.3f
        override fun moved(dx: Float, dy: Float) = copy(x = x + dx, y = y + dy)
    }

    /** A rounded bar (shoulders, Start, Select), turned by [tilt] degrees (the Game Boy's slanted Start and Select). */
    data class Bar(
        override val x: Float, override val y: Float, val width: Float, val height: Float, val label: String, val key: Int,
        val shoulder: Boolean = false, val tilt: Float = 0f,
    ) : PadControl {
        override val reach: Float get() = maxOf(width, height) / 2f * 1.15f
        override fun moved(dx: Float, dy: Float) = copy(x = x + dx, y = y + dy)
    }

    /** An analog stick on the runner's [source]. */
    data class Stick(override val x: Float, override val y: Float, val radius: Float, val source: Int, val label: String = "") : PadControl {
        override val reach: Float get() = radius * 1.35f
        override fun moved(dx: Float, dy: Float) = copy(x = x + dx, y = y + dy)
    }

    /** A button that pushes an analog stick one way (the N64's C buttons on the right stick). */
    data class StickButton(
        override val x: Float, override val y: Float, val radius: Float, val label: String,
        val source: Int, val dx: Float, val dy: Float,
    ) : PadControl {
        override val reach: Float get() = radius * 1.25f
        override fun moved(dx: Float, dy: Float) = copy(x = x + dx, y = y + dy)
    }

    /** Opens the player's menu. */
    data class Menu(override val x: Float, override val y: Float, val radius: Float) : PadControl {
        override val reach: Float get() = radius * 1.4f
        override fun moved(dx: Float, dy: Float) = copy(x = x + dx, y = y + dy)
    }

    /** Swaps a two-screen console's screens, where one of them is shown large ([PadLayouts.skin]'s `one`). */
    data class Swap(override val x: Float, override val y: Float, val radius: Float) : PadControl {
        override val reach: Float get() = radius * 1.4f
        override fun moved(dx: Float, dy: Float) = copy(x = x + dx, y = y + dy)
    }

    companion object {
        val DPAD = listOf(RetroKeys.UP, RetroKeys.DOWN, RetroKeys.LEFT, RetroKeys.RIGHT)
    }
}

/** A rectangle in dp. */
data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val cx: Float get() = (left + right) / 2f
    val cy: Float get() = (top + bottom) / 2f
    fun inflate(d: Float) = Box(left - d, top - d, right + d, bottom + d)
    fun intersects(o: Box) = left < o.right && o.left < right && top < o.bottom && o.top < bottom
}

/**
 * A system's skin on a screen: the game's picture ([screen], inside the skin's bezel of [BEZEL] dp), the controls
 * around it — never on it — and a free corner of the shell for a speaker grille ([grille], or none). [wings]: the
 * controls stand on both sides of the picture (a handheld held sideways); otherwise they are in a band under it.
 */
data class SkinLayout(
    val screen: Box,
    val wings: Boolean,
    val controls: List<PadControl>,
    val grille: Box?,
    /** A two-screen console's touch screen, apart from and smaller than the top one ([screen]); null for one screen. */
    val second: Box? = null,
    /** Where a two-screen console shows one screen large ([screen]): the other one, small over its corner. */
    val inset: Box? = null,
)

/**
 * Where a system's picture and touch controls go on a screen [w] x [h] dp, for every shape of screen the phone has
 * (the Fold's tall cover screen and its near-square inner one, either way round): the picture as large as the
 * controls leave it, with the controls in a band under it or on its two sides, whichever gives the larger picture.
 */
object PadLayouts {

    /** The skin's frame around the picture. */
    const val BEZEL = 12f
    private const val EDGE = 14f
    /** The top: clear of the camera's cut-out. */
    private const val TOP = 22f
    private const val ROW = 34f
    private const val GAP = 10f
    private const val BAR_H = 30f

    /**
     * @param one a two-screen console ([dual]) shows one screen as large as it can, the other small over its corner; [swapped]: the
     *   touch screen is the large one
     */
    fun skin(
        kind: PadKind, aspect: Float, w: Float, h: Float, dual: DualScreens? = null, one: Boolean = false, swapped: Boolean = false,
    ): SkinLayout {
        // every arrangement at every size of the controls; the largest picture wins, weighed against smaller controls
        val options = ArrayList<Pair<SkinLayout, Float>>()
        if (dual != null && one) {
            val large = if (swapped) dual.bottomAspect else dual.topAspect
            val small = if (swapped) dual.topAspect else dual.bottomAspect
            for (s in SIZES) {
                stacked(kind, large, w, h, s, swap = true)?.let { options += it to s }
                wings(kind, large, w, h, s, swap = true)?.let { options += it to s }
            }
            // (the large screen is what this is for: the controls give way sooner than where both are shown)
            val best = options.maxByOrNull { (skin, s) -> skin.screen.width * skin.screen.height * Math.pow(s.toDouble(), 0.6).toFloat() }?.first
                ?: stacked(kind, large, w, h, 0.6f, force = true, swap = true)!!
            return best.copy(inset = DualView.corner(best.screen, small))
        }
        for (s in SIZES) {
            if (dual != null) {
                dualStacked(kind, dual, w, h, s, between = true)?.let { options += it to s }
                dualStacked(kind, dual, w, h, s, between = false)?.let { options += it to s }
                dualWings(kind, dual, w, h, s)?.let { options += it to s }
            } else {
                stacked(kind, aspect, w, h, s)?.let { options += it to s }
                wings(kind, aspect, w, h, s)?.let { options += it to s }
            }
        }
        fun area(b: Box?) = if (b == null) 0f else b.width * b.height
        return options.maxByOrNull { (skin, s) -> (area(skin.screen) + area(skin.second)) * Math.pow(s.toDouble(), 0.75).toFloat() }?.first
            ?: stacked(kind, aspect, w, h, 0.6f, force = true)!!
    }

    /** How large the controls may be, the first the largest. */
    private val SIZES = listOf(1.15f, 1f, 0.9f, 0.8f, 0.72f)

    /** The touch screen's width against the top screen's: small, as asked (the top screen is the game's picture). */
    private const val SMALL = 0.5f

    // ---- two screens: the top one over the band, the touch screen small in it ----

    /**
     * The top screen across the top, the shoulders and the menu under it, then the touch screen centred between the
     * two hands ([between]) or above them, Start and Select at the bottom.
     */
    private fun dualStacked(kind: PadKind, d: DualScreens, w: Float, h: Float, s: Float, between: Boolean): SkinLayout? {
        val left = leftCluster(kind, s)
        val right = rightCluster(kind, s)
        val lb = boundsOf(left)
        val rb = boundsOf(right)
        if (lb.width + rb.width + 2 * EDGE + 40f > w) return null
        val barList = bars(kind)
        val clusterH = maxOf(lb.height, rb.height)
        val rowH = GAP + ROW + GAP
        val barsH = if (barList.isNotEmpty()) GAP + BAR_H else 0f
        // the touch screen is centred: each side of it must clear the wider hand
        val middle = w - 2 * (EDGE + 6f + maxOf(lb.width, rb.width) + GAP + BEZEL)
        var tw = w - 2 * (EDGE + BEZEL)
        while (tw >= 160f) {
            val th = tw / d.topAspect
            val bw = if (between) minOf(tw * SMALL, middle) else tw * SMALL
            if (bw < 110f) return null
            val bh = bw / d.bottomAspect
            val content = if (between) maxOf(bh + 2 * BEZEL, clusterH) else bh + 2 * BEZEL + GAP + clusterH
            if (TOP + 2 * BEZEL + th + rowH + content + barsH + EDGE <= h) {
                val top = Box((w - tw) / 2f, TOP + BEZEL, (w + tw) / 2f, TOP + BEZEL + th)
                val out = ArrayList<PadControl>()
                val rowY = top.bottom + BEZEL + GAP + ROW / 2f
                val (ls, rs) = shoulders(kind)
                val perSide = maxOf(ls.size, rs.size)
                if (perSide > 0) {
                    val barW = minOf(88f, (w / 2f - EDGE - 32f - 10f * perSide) / perSide)
                    out += shoulderBars(ls, EDGE, 1f, rowY, barW)
                    out += shoulderBars(rs, w - EDGE, -1f, rowY, barW)
                }
                out += PadControl.Menu(w / 2f, rowY, 17f)
                val areaTop = rowY + ROW / 2f + GAP
                val barsY = h - EDGE - BAR_H / 2f
                val areaBottom = if (barList.isNotEmpty()) barsY - BAR_H / 2f - GAP else h - EDGE
                val start = areaTop + (areaBottom - areaTop - content) / 2f
                val second: Box
                val handsY: Float
                if (between) {
                    val mid = start + content / 2f
                    second = Box((w - bw) / 2f, mid - bh / 2f, (w + bw) / 2f, mid + bh / 2f)
                    handsY = mid
                } else {
                    second = Box((w - bw) / 2f, start + BEZEL, (w + bw) / 2f, start + BEZEL + bh)
                    handsY = second.bottom + BEZEL + GAP + clusterH / 2f
                }
                out += left.at(EDGE + 6f - lb.left, handsY - lb.cy)
                out += right.at(w - EDGE - 6f - rb.right, handsY - rb.cy)
                val gap = 84f
                val first = w / 2f - gap * (barList.size - 1) / 2f
                barList.forEachIndexed { i, (label, key) ->
                    out += PadControl.Bar(first + i * gap, barsY, 66f, BAR_H, label, key, tilt = barTilt(kind))
                }
                return SkinLayout(top, wings = false, controls = out, grille = null, second = second)
            }
            tw *= 0.96f
        }
        return null
    }

    /** Held sideways: the two screens one over the other between the hands, the touch screen the smaller. */
    private fun dualWings(kind: PadKind, d: DualScreens, w: Float, h: Float, s: Float): SkinLayout? {
        val left = leftCluster(kind, s)
        val right = rightCluster(kind, s)
        val lb = boundsOf(left)
        val rb = boundsOf(right)
        val (ls, rs) = shoulders(kind)
        val barList = bars(kind)
        val wing = maxOf(lb.width, rb.width) + 2 * EDGE + 8f
        val need = EDGE + 4f + ROW + GAP + maxOf(lb.height, rb.height) + GAP + BAR_H + EDGE
        if (need > h) return null
        val small = 0.55f
        val maxW = w - 2 * wing - 2 * BEZEL
        val byHeight = (h - 2 * EDGE - 4 * BEZEL - GAP) / (1f / d.topAspect + small / d.bottomAspect)
        val tw = minOf(maxW, byHeight)
        if (tw < 160f) return null
        val th = tw / d.topAspect
        val bw = tw * small
        val bh = bw / d.bottomAspect
        val column = th + bh + 4 * BEZEL + GAP
        val y0 = (h - column) / 2f
        val top = Box((w - tw) / 2f, y0 + BEZEL, (w + tw) / 2f, y0 + BEZEL + th)
        val second = Box((w - bw) / 2f, top.bottom + 2 * BEZEL + GAP, (w + bw) / 2f, top.bottom + 2 * BEZEL + GAP + bh)
        val lw = Box(EDGE, EDGE, (w - tw) / 2f - BEZEL - EDGE, h - EDGE)
        val rw = Box((w + tw) / 2f + BEZEL + EDGE, EDGE, w - EDGE, h - EDGE)

        val out = ArrayList<PadControl>()
        val rowY = EDGE + ROW / 2f + 4f
        val menuR = 17f
        val perSide = maxOf(ls.size, rs.size, 1)
        val barW = minOf(88f, (rw.width - 2 * menuR - 12f - 10f * (perSide - 1)) / perSide)
        if (barW < 40f) return null
        out += shoulderBars(ls, lw.left, 1f, rowY, barW)
        out += shoulderBars(rs, rw.right, -1f, rowY, barW)
        out += PadControl.Menu(rw.left + menuR, rowY, menuR)
        val barsY = h - EDGE - BAR_H / 2f
        val areaTop = rowY + ROW / 2f + GAP
        val areaBottom = barsY - BAR_H / 2f - GAP
        val midY = (areaTop + areaBottom) / 2f + (areaBottom - areaTop) * 0.06f
        out += left.at(lw.cx - lb.cx, (midY - lb.cy).coerceIn(areaTop - lb.top, areaBottom - lb.bottom))
        out += right.at(rw.cx - rb.cx, (midY - rb.cy).coerceIn(areaTop - rb.top, areaBottom - rb.bottom))
        when (barList.size) {
            1 -> out += PadControl.Bar(rw.cx, barsY, 66f, BAR_H, barList[0].first, barList[0].second)
            2 -> {
                out += PadControl.Bar(lw.cx, barsY, 66f, BAR_H, barList[0].first, barList[0].second)
                out += PadControl.Bar(rw.cx, barsY, 66f, BAR_H, barList[1].first, barList[1].second)
            }
        }
        return SkinLayout(top, wings = true, controls = out, grille = null, second = second)
    }

    // ---- the parts ----

    /** The left hand's controls, around (0, 0). */
    private fun leftCluster(kind: PadKind, s: Float): List<PadControl> = when (kind) {
        PadKind.N3DS -> listOf(
            PadControl.Stick(0f, -32f * s, 46f * s, RetroSticks.LEFT),
            PadControl.Dpad(0f, 56f * s, 36f * s),
        )
        PadKind.N64, PadKind.GC -> listOf(
            PadControl.Stick(0f, -22f * s, 50f * s, RetroSticks.LEFT),
            PadControl.Dpad(8f * s, 70f * s, 32f * s),
        )
        PadKind.VB -> listOf(PadControl.Dpad(0f, 0f, 56f * s))
        else -> listOf(PadControl.Dpad(0f, 0f, 62f * s))
    }

    /** The right hand's controls, around (0, 0). */
    private fun rightCluster(kind: PadKind, s: Float): List<PadControl> {
        fun two(left: Pair<String, Int>, right: Pair<String, Int>) = listOf(
            PadControl.Button(-38f * s, 22f * s, 33f * s, left.first, left.second),
            PadControl.Button(38f * s, -22f * s, 33f * s, right.first, right.second, accent = true),
        )
        fun diamond() = listOf(
            PadControl.Button(0f, -50f * s, 27f * s, "X", RetroKeys.X),
            PadControl.Button(50f * s, 0f, 27f * s, "A", RetroKeys.A, accent = true),
            PadControl.Button(0f, 50f * s, 27f * s, "B", RetroKeys.B),
            PadControl.Button(-50f * s, 0f, 27f * s, "Y", RetroKeys.Y),
        )
        return when (kind) {
            PadKind.NES, PadKind.GB, PadKind.GBA -> two("B" to RetroKeys.B, "A" to RetroKeys.A)
            PadKind.SNES, PadKind.DS, PadKind.N3DS -> diamond()
            PadKind.POKEMINI -> two("B" to RetroKeys.B, "A" to RetroKeys.A) +
                PadControl.Button(-34f * s, -62f * s, 24f * s, "C", RetroKeys.R)
            // two D-pads; the right one is on L2 (up), L3 (down), R2 (left), R3 (right) in Beetle VB
            PadKind.VB -> listOf(
                PadControl.Dpad(0f, -14f * s, 50f * s, listOf(RetroKeys.L2, RetroKeys.L3, RetroKeys.R2, RetroKeys.R3)),
                PadControl.Button(-58f * s, 58f * s, 26f * s, "B", RetroKeys.B),
                PadControl.Button(30f * s, 66f * s, 26f * s, "A", RetroKeys.A, accent = true),
            )
            // A and B: RetroPad B and Y in Mupen64Plus-Next; the C buttons push the right stick
            PadKind.N64 -> {
                val cx = 36f * s
                val cy = -30f * s
                val d = 34f * s
                val r = 18f * s
                listOf(
                    PadControl.Button(-28f * s, 40f * s, 32f * s, "A", RetroKeys.B, accent = true),
                    PadControl.Button(-74f * s, -4f * s, 27f * s, "B", RetroKeys.Y),
                    PadControl.StickButton(cx, cy - d, r, "C\u25B2", RetroSticks.RIGHT, 0f, -1f),
                    PadControl.StickButton(cx, cy + d, r, "C\u25BC", RetroSticks.RIGHT, 0f, 1f),
                    PadControl.StickButton(cx - d, cy, r, "C\u25C0", RetroSticks.RIGHT, -1f, 0f),
                    PadControl.StickButton(cx + d, cy, r, "C\u25B6", RetroSticks.RIGHT, 1f, 0f),
                )
            }
            // Dolphin's GameCube pad: A on RetroPad A, B, X, Y as named, the C-stick on the right stick
            PadKind.GC -> listOf(
                PadControl.Button(0f, 0f, 36f * s, "A", RetroKeys.A, accent = true),
                PadControl.Button(-54f * s, 34f * s, 22f * s, "B", RetroKeys.B),
                PadControl.Button(62f * s, -14f * s, 24f * s, "X", RetroKeys.X),
                PadControl.Button(-10f * s, -64f * s, 24f * s, "Y", RetroKeys.Y),
                PadControl.Stick(-6f * s, 92f * s, 28f * s, RetroSticks.RIGHT, "C"),
            )
            // the sideways Wii Remote: 1 on RetroPad B, 2 on A, the remote's A on X and B on Y
            PadKind.WII -> listOf(
                PadControl.Button(-38f * s, 22f * s, 33f * s, "1", RetroKeys.B),
                PadControl.Button(38f * s, -22f * s, 33f * s, "2", RetroKeys.A, accent = true),
                PadControl.Button(-46f * s, -56f * s, 22f * s, "A", RetroKeys.X),
                PadControl.Button(50f * s, 54f * s, 22f * s, "B", RetroKeys.Y),
            )
        }
    }

    /** The shoulder buttons, each side from the outer edge inwards. */
    private fun shoulders(kind: PadKind): Pair<List<Pair<String, Int>>, List<Pair<String, Int>>> = when (kind) {
        PadKind.NES, PadKind.GB -> emptyList<Pair<String, Int>>() to emptyList()
        PadKind.GBA, PadKind.SNES, PadKind.DS, PadKind.VB -> listOf("L" to RetroKeys.L) to listOf("R" to RetroKeys.R)
        PadKind.N3DS -> listOf("L" to RetroKeys.L, "ZL" to RetroKeys.L2) to listOf("R" to RetroKeys.R, "ZR" to RetroKeys.R2)
        PadKind.POKEMINI -> listOf("SHAKE" to RetroKeys.L) to listOf("POWER" to RetroKeys.SELECT)
        PadKind.N64 -> listOf("L" to RetroKeys.L, "Z" to RetroKeys.L2) to listOf("R" to RetroKeys.R)
        PadKind.GC -> listOf("L" to RetroKeys.L2) to listOf("R" to RetroKeys.R2, "Z" to RetroKeys.R)
        PadKind.WII -> listOf("HOME" to RetroKeys.R3) to listOf("SHAKE" to RetroKeys.R2)
    }

    /** Start, Select and the like, left to right. */
    private fun bars(kind: PadKind): List<Pair<String, Int>> = when (kind) {
        PadKind.POKEMINI -> emptyList()
        PadKind.N64, PadKind.GC -> listOf("START" to RetroKeys.START)
        PadKind.WII -> listOf("\u2212" to RetroKeys.SELECT, "+" to RetroKeys.START)
        else -> listOf("SELECT" to RetroKeys.SELECT, "START" to RetroKeys.START)
    }

    /** The Game Boy's Start and Select lean, as on the console. */
    private fun barTilt(kind: PadKind): Float = if (kind == PadKind.GB) -25f else 0f

    private fun bounds(c: PadControl): Box = when (c) {
        is PadControl.Dpad -> Box(c.x - c.radius, c.y - c.radius, c.x + c.radius, c.y + c.radius)
        is PadControl.Button -> Box(c.x - c.radius, c.y - c.radius, c.x + c.radius, c.y + c.radius)
        is PadControl.Stick -> Box(c.x - c.radius, c.y - c.radius, c.x + c.radius, c.y + c.radius)
        is PadControl.StickButton -> Box(c.x - c.radius, c.y - c.radius, c.x + c.radius, c.y + c.radius)
        is PadControl.Menu -> Box(c.x - c.radius, c.y - c.radius, c.x + c.radius, c.y + c.radius)
        is PadControl.Swap -> Box(c.x - c.radius, c.y - c.radius, c.x + c.radius, c.y + c.radius)
        is PadControl.Bar -> {
            // a leaning bar's box: its corners turned
            val rad = Math.toRadians(c.tilt.toDouble())
            val cos = kotlin.math.abs(kotlin.math.cos(rad)).toFloat()
            val sin = kotlin.math.abs(kotlin.math.sin(rad)).toFloat()
            val hw = (c.width * cos + c.height * sin) / 2f
            val hh = (c.width * sin + c.height * cos) / 2f
            Box(c.x - hw, c.y - hh, c.x + hw, c.y + hh)
        }
    }

    fun boundsOf(c: PadControl): Box = bounds(c)

    private fun boundsOf(list: List<PadControl>): Box = list.map(::bounds).reduce { a, b ->
        Box(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom))
    }

    private fun List<PadControl>.at(dx: Float, dy: Float) = map { it.moved(dx, dy) }

    /** Shoulder bars from [edgeX] towards the middle ([dir] +1 from the left edge, -1 from the right). */
    private fun shoulderBars(list: List<Pair<String, Int>>, edgeX: Float, dir: Float, y: Float, barW: Float): List<PadControl> =
        list.mapIndexed { i, (label, key) ->
            PadControl.Bar(edgeX + dir * (barW / 2f + i * (barW + 10f)), y, barW, ROW, label, key, shoulder = true)
        }

    // ---- under the picture ----

    private fun stacked(kind: PadKind, aspect: Float, w: Float, h: Float, s: Float, force: Boolean = false, swap: Boolean = false): SkinLayout? {
        val left = leftCluster(kind, s)
        val right = rightCluster(kind, s)
        val lb = boundsOf(left)
        val rb = boundsOf(right)
        // the two hands side by side, with room between them
        if (!force && lb.width + rb.width + 2 * EDGE + 40f > w) return null
        val barList = bars(kind)
        val clusterH = maxOf(lb.height, rb.height)
        val band = GAP + ROW + GAP + clusterH + (if (barList.isNotEmpty()) GAP + BAR_H else 0f) + EDGE
        val maxW = w - 2 * (EDGE + BEZEL)
        val maxH = h - TOP - 2 * BEZEL - band
        if (!force && maxH < 120f) return null
        var picW = maxW
        var picH = picW / aspect
        if (picH > maxH) { picH = maxOf(maxH, 60f); picW = picH * aspect }
        val screen = Box((w - picW) / 2f, TOP + BEZEL, (w + picW) / 2f, TOP + BEZEL + picH)

        val out = ArrayList<PadControl>()
        val rowY = screen.bottom + BEZEL + GAP + ROW / 2f
        val (ls, rs) = shoulders(kind)
        val perSide = maxOf(ls.size, rs.size)
        // in the middle the menu, and beside it what swaps the screens
        val middle = if (swap) 54f else 32f
        if (perSide > 0) {
            val barW = minOf(88f, (w / 2f - EDGE - middle - 10f * perSide) / perSide)
            out += shoulderBars(ls, EDGE, 1f, rowY, barW)
            out += shoulderBars(rs, w - EDGE, -1f, rowY, barW)
        }
        out += PadControl.Menu(if (swap) w / 2f - 23f else w / 2f, rowY, 17f)
        if (swap) out += PadControl.Swap(w / 2f + 23f, rowY, 17f)

        val areaTop = rowY + ROW / 2f + GAP
        val barsY = h - EDGE - BAR_H / 2f
        val areaBottom = if (barList.isNotEmpty()) barsY - BAR_H / 2f - GAP else h - EDGE
        val midY = (areaTop + areaBottom) / 2f
        out += left.at(EDGE + 6f - lb.left, midY - lb.cy)
        out += right.at(w - EDGE - 6f - rb.right, midY - rb.cy)
        val gap = 84f
        val first = w / 2f - gap * (barList.size - 1) / 2f
        barList.forEachIndexed { i, (label, key) ->
            out += PadControl.Bar(first + i * gap, barsY, 66f, BAR_H, label, key, tilt = barTilt(kind))
        }

        // a speaker grille in the corner under the right hand, when the shell has room there
        val rightBox = boundsOf(right.at(w - EDGE - 6f - rb.right, midY - rb.cy))
        val barsRight = if (barList.isEmpty()) w / 2f else bounds(out.last()).right
        val grille = Box(maxOf(barsRight + 14f, w - EDGE - 78f), rightBox.bottom + 12f, w - EDGE - 4f, h - EDGE)
            .takeIf { it.width >= 44f && it.height >= 40f }
        return SkinLayout(screen, wings = false, controls = out, grille = grille)
    }

    // ---- on both sides ----

    private fun wings(kind: PadKind, aspect: Float, w: Float, h: Float, s: Float, swap: Boolean = false): SkinLayout? {
        val left = leftCluster(kind, s)
        val right = rightCluster(kind, s)
        val lb = boundsOf(left)
        val rb = boundsOf(right)
        val (ls, rs) = shoulders(kind)
        val barList = bars(kind)
        val wing = maxOf(lb.width, rb.width) + 2 * EDGE + 8f
        // a wing holds its hand's controls with the shoulders over them and a bar under them
        val need = EDGE + 4f + ROW + GAP + maxOf(lb.height, rb.height) + GAP + BAR_H + EDGE
        if (need > h) return null
        val maxW = w - 2 * wing - 2 * BEZEL
        if (maxW < 140f) return null
        var picH = h - 2 * (EDGE + BEZEL)
        var picW = picH * aspect
        if (picW > maxW) { picW = maxW; picH = picW / aspect }
        val screen = Box((w - picW) / 2f, (h - picH) / 2f, (w + picW) / 2f, (h + picH) / 2f)
        val lw = Box(EDGE, EDGE, screen.left - BEZEL - EDGE, h - EDGE)
        val rw = Box(screen.right + BEZEL + EDGE, EDGE, w - EDGE, h - EDGE)

        val out = ArrayList<PadControl>()
        val rowY = EDGE + ROW / 2f + 4f
        val menuR = 17f
        val perSide = maxOf(ls.size, rs.size, 1)
        // the menu sits at the inner end of the right wing's shoulder row
        val barW = minOf(88f, (rw.width - 2 * menuR - 12f - 10f * (perSide - 1)) / perSide)
        if (barW < 40f) return null
        out += shoulderBars(ls, lw.left, 1f, rowY, barW)
        out += shoulderBars(rs, rw.right, -1f, rowY, barW)
        out += PadControl.Menu(rw.left + menuR, rowY, menuR)
        // (across from the menu: the two wings are as wide as each other)
        if (swap) out += PadControl.Swap(lw.right - menuR, rowY, menuR)

        val barsY = h - EDGE - BAR_H / 2f
        val areaTop = rowY + ROW / 2f + GAP
        val areaBottom = barsY - BAR_H / 2f - GAP
        // the thumbs rest a little under the middle
        val midY = (areaTop + areaBottom) / 2f + (areaBottom - areaTop) * 0.06f
        val ly = (midY - lb.cy).coerceIn(areaTop - lb.top, areaBottom - lb.bottom)
        val ry = (midY - rb.cy).coerceIn(areaTop - rb.top, areaBottom - rb.bottom)
        out += left.at(lw.cx - lb.cx, ly)
        out += right.at(rw.cx - rb.cx, ry)
        when (barList.size) {
            1 -> out += PadControl.Bar(rw.cx, barsY, 66f, BAR_H, barList[0].first, barList[0].second, tilt = barTilt(kind))
            2 -> {
                out += PadControl.Bar(lw.cx, barsY, 66f, BAR_H, barList[0].first, barList[0].second, tilt = barTilt(kind))
                out += PadControl.Bar(rw.cx, barsY, 66f, BAR_H, barList[1].first, barList[1].second, tilt = barTilt(kind))
            }
        }
        return SkinLayout(screen, wings = true, controls = out, grille = null)
    }
}
