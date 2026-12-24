package com.nx.android.domain.emulation.skin

import com.nx.android.domain.emulation.Box
import com.nx.android.domain.emulation.PadControl
import com.nx.android.domain.emulation.PadLayouts
import com.nx.android.domain.emulation.SkinLayout
import kotlin.math.max
import kotlin.math.min

/** A paint: one colour, or a gradient between [colors] at [stops] (0..1). */
sealed interface Fill {
    data class Solid(val color: Int) : Fill
    data class Linear(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val colors: IntArray, val stops: FloatArray) : Fill
    data class Radial(val cx: Float, val cy: Float, val r: Float, val colors: IntArray, val stops: FloatArray) : Fill
}

/** A shape made of rounded rectangles, circles and polygons, filled even-odd (a shape inside another is a hole). */
class Shape {
    sealed interface Part
    /** Corner radii top left, top right, bottom right, bottom left. */
    data class RoundRect(val l: Float, val t: Float, val r: Float, val b: Float, val radii: FloatArray) : Part
    data class Circle(val cx: Float, val cy: Float, val r: Float) : Part
    data class Polygon(val points: FloatArray) : Part

    val parts = ArrayList<Part>()
    fun roundRect(l: Float, t: Float, r: Float, b: Float, radius: Float) = apply { parts += RoundRect(l, t, r, b, floatArrayOf(radius, radius, radius, radius)) }
    fun roundRect(l: Float, t: Float, r: Float, b: Float, radii: FloatArray) = apply { parts += RoundRect(l, t, r, b, radii) }
    fun circle(cx: Float, cy: Float, r: Float) = apply { parts += Circle(cx, cy, r) }
    fun polygon(vararg points: Float) = apply { parts += Polygon(points) }
}

/** What the painter draws on: Android's canvas in the app, an image in the previews. Pixels. */
interface Pen {
    fun fill(shape: Shape, fill: Fill)
    fun stroke(shape: Shape, width: Float, color: Int)
    fun text(s: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean = true)
    fun save()
    fun restore()
    fun rotate(degrees: Float, px: Float, py: Float)
    fun translate(dx: Float, dy: Float)
}

/** What the fingers are doing: the controls held, the D-pads' directions, the sticks' positions (-1..1). */
data class PadState(
    val held: Set<PadControl> = emptySet(),
    val dpadKeys: Map<PadControl.Dpad, Set<Int>> = emptyMap(),
    val sticks: Map<Int, Pair<Float, Float>> = emptyMap(),
)

/**
 * Draws a console's skin: the shell around the game's picture (never over it: the picture's rectangle is left
 * empty, the game shows through), the bezel, and the controls in the console's own colours, lit from above.
 */
class SkinPainter(private val style: SkinStyle, private val density: Float) {

    private fun dp(v: Float) = v * density

    fun paint(pen: Pen, layout: SkinLayout, w: Float, h: Float, state: PadState) {
        shell(pen, layout, w, h)
        // a clamshell's hinge under the top screen, when the touch screen is in the band below it
        if (layout.second != null && !layout.wings) hinge(pen, layout.screen, w)
        bezel(pen, layout.screen)
        layout.second?.let { bezel(pen, it, led = false) }
        layout.inset?.let { edge(pen, it) }
        layout.grille?.let { grille(pen, it) }
        for (c in layout.controls) wells(pen, c)
        for (c in layout.controls) control(pen, c, state)
    }

    // ---- the body ----

    private fun px(b: Box) = Box(dp(b.left), dp(b.top), dp(b.right), dp(b.bottom))

    private fun bezelRadii(): FloatArray {
        val r = dp(10f)
        return floatArrayOf(r, r, if (style.wideCorner) dp(40f) else r, r)
    }

    private fun shell(pen: Pen, layout: SkinLayout, w: Float, h: Float) {
        val body = Shape().roundRect(0f, 0f, w, h, 0f)
        for (b in listOfNotNull(layout.screen, layout.second)) {
            val hole = px(b)
            body.roundRect(hole.left, hole.top, hole.right, hole.bottom, 0f)
        }
        pen.fill(body, Fill.Linear(0f, 0f, 0f, h, intArrayOf(style.shellTop, style.shellBottom), floatArrayOf(0f, 1f)))
        // a soft light from the top left, as on moulded plastic
        pen.fill(body, Fill.Radial(w * 0.15f, h * 0.05f, max(w, h) * 0.9f, intArrayOf(argb(16, 255, 255, 255), argb(0, 255, 255, 255)), floatArrayOf(0f, 1f)))
        // a faint edge
        pen.stroke(Shape().roundRect(dp(1.5f), dp(1.5f), w - dp(1.5f), h - dp(1.5f), dp(18f)), dp(1f), argb(18, 255, 255, 255))
    }

    /** The hinge across the body under the top screen's bezel: a dark seam with its two knuckles at the edges. */
    private fun hinge(pen: Pen, screen: Box, w: Float) {
        val y = dp(screen.bottom + PadLayouts.BEZEL + 4f)
        val seam = dp(3f)
        pen.fill(Shape().roundRect(0f, y - seam, w, y + seam, 0f), Fill.Solid(argb(90, 0, 0, 0)))
        pen.fill(Shape().roundRect(0f, y + seam, w, y + seam + dp(1f), 0f), Fill.Solid(argb(20, 255, 255, 255)))
        val knuckle = dp(10f)
        for (x in listOf(0f, w - dp(56f))) {
            pen.fill(
                Shape().roundRect(x, y - knuckle / 2f, x + dp(56f), y + knuckle / 2f, knuckle / 2f),
                Fill.Linear(0f, y - knuckle / 2f, 0f, y + knuckle / 2f, intArrayOf(lighten(style.shellTop, 0.08f), darken(style.shellBottom, 0.25f)), floatArrayOf(0f, 1f)),
            )
        }
    }

    private fun bezel(pen: Pen, screen: Box, led: Boolean = true) {
        val s = px(screen)
        val o = px(screen.inflate(PadLayouts.BEZEL))
        val ring = Shape().roundRect(o.left, o.top, o.right, o.bottom, bezelRadii()).roundRect(s.left, s.top, s.right, s.bottom, 0f)
        // its drop onto the shell, then the frame
        pen.fill(Shape().roundRect(o.left, o.top + dp(2f), o.right, o.bottom + dp(2f), bezelRadii()).roundRect(s.left, s.top, s.right, s.bottom, 0f),
            Fill.Solid(argb(70, 0, 0, 0)))
        pen.fill(ring, Fill.Linear(0f, o.top, 0f, o.bottom, intArrayOf(lighten(style.bezel, 0.06f), style.bezel), floatArrayOf(0f, 1f)))
        pen.stroke(Shape().roundRect(o.left, o.top, o.right, o.bottom, bezelRadii()), dp(1f), argb(26, 255, 255, 255))
        pen.stroke(Shape().roundRect(s.left - dp(1f), s.top - dp(1f), s.right + dp(1f), s.bottom + dp(1f), dp(2f)), dp(1.5f), argb(140, 0, 0, 0))
        style.led?.takeIf { led }?.let { led ->
            val x = (o.left + s.left) / 2f
            val y = s.top + min(dp(26f), s.height() * 0.2f)
            pen.fill(Shape().circle(x, y, dp(8f)), Fill.Radial(x, y, dp(8f), intArrayOf(withAlpha(led, 110), withAlpha(led, 0)), floatArrayOf(0f, 1f)))
            pen.fill(Shape().circle(x, y, dp(2.6f)), Fill.Radial(x - dp(0.8f), y - dp(0.8f), dp(3f), intArrayOf(lighten(led, 0.5f), led), floatArrayOf(0f, 1f)))
        }
    }

    /** A thin dark line that sets a small screen off from the large one it lies over. */
    private fun edge(pen: Pen, screen: Box) {
        val s = px(screen)
        pen.stroke(Shape().roundRect(s.left - dp(0.75f), s.top - dp(0.75f), s.right, s.bottom, 0f), dp(1.5f), argb(200, 0, 0, 0))
    }

    private fun Box.height() = bottom - top

    private fun grille(pen: Pen, g: Box) {
        val b = px(g)
        val hole = argb(150, 0, 0, 0)
        val lip = argb(22, 255, 255, 255)
        when (style.grille) {
            Grille.SLOTS -> {
                // six slots leaning back, in the corner
                pen.save()
                pen.rotate(-28f, b.cx, b.cy)
                val n = 6
                val len = min(b.width, b.height()) * 0.9f
                val step = dp(9f)
                for (i in 0 until n) {
                    val x = b.cx + (i - (n - 1) / 2f) * step
                    val slot = Shape().roundRect(x - dp(2f), b.cy - len / 2f, x + dp(2f), b.cy + len / 2f, dp(2f))
                    pen.fill(Shape().roundRect(x - dp(2f), b.cy - len / 2f + dp(1f), x + dp(2f), b.cy + len / 2f + dp(1f), dp(2f)), Fill.Solid(lip))
                    pen.fill(slot, Fill.Solid(hole))
                }
                pen.restore()
            }
            Grille.DOTS -> {
                val r = dp(1.7f)
                val step = dp(7.5f)
                val cols = (b.width / step).toInt().coerceAtMost(7)
                val rows = (b.height() / step).toInt().coerceAtMost(6)
                val x0 = b.cx - (cols - 1) * step / 2f
                val y0 = b.cy - (rows - 1) * step / 2f
                val rad = min(cols, rows) * step / 2f + r
                for (i in 0 until cols) for (j in 0 until rows) {
                    val x = x0 + i * step
                    val y = y0 + j * step
                    // a round patch of holes
                    if ((x - b.cx) * (x - b.cx) + (y - b.cy) * (y - b.cy) > rad * rad * 1.15f) continue
                    pen.fill(Shape().circle(x, y + dp(0.7f), r), Fill.Solid(lip))
                    pen.fill(Shape().circle(x, y, r), Fill.Solid(hole))
                }
            }
            Grille.NONE -> Unit
        }
    }

    // ---- the controls ----

    /** The recesses the D-pad and the face buttons sit in. */
    private fun wells(pen: Pen, c: PadControl) {
        if (c is PadControl.Dpad) {
            val x = dp(c.x)
            val y = dp(c.y)
            val r = dp(c.radius) * 1.16f
            pen.fill(Shape().circle(x, y, r), Fill.Radial(x, y, r, intArrayOf(argb(90, 0, 0, 0), argb(60, 0, 0, 0), argb(0, 0, 0, 0)), floatArrayOf(0f, 0.8f, 1f)))
        }
    }

    private fun control(pen: Pen, c: PadControl, state: PadState) {
        val down = c in state.held
        when (c) {
            is PadControl.Dpad -> dpad(pen, c, state.dpadKeys[c].orEmpty())
            is PadControl.Button -> {
                val face = style.faces[c.label] ?: if (c.accent) style.accent else style.button
                // the letters: the style's own where they show on the face, else dark on a light face, light on a dark one
                val ink = style.inks[c.label]
                    ?: style.ink.takeIf { isLight(it) != isLight(face) }
                    ?: if (isLight(face)) argb(230, 30, 30, 40) else argb(235, 236, 236, 241)
                round(pen, dp(c.x), dp(c.y), dp(c.radius), face, down)
                if (style.labelsOnShell) {
                    pen.text(c.label, dp(c.x + c.radius * 0.72f), dp(c.y + c.radius + 13f), dp(12f), style.print)
                } else {
                    pen.text(c.label, dp(c.x), dp(c.y) + (if (down) dp(1.5f) else 0f), dp(c.radius * 0.78f).coerceAtMost(dp(17f)), ink)
                }
            }
            is PadControl.StickButton -> {
                round(pen, dp(c.x), dp(c.y), dp(c.radius), style.cButton, down)
                pen.text(c.label.removePrefix("C"), dp(c.x), dp(c.y) + (if (down) dp(1.5f) else 0f), dp(c.radius * 0.8f), argb(220, 40, 30, 0))
            }
            is PadControl.Bar -> bar(pen, c, down)
            is PadControl.Stick -> stick(pen, c, state.sticks[c.source]?.takeIf { down })
            is PadControl.Menu -> {
                val x = dp(c.x)
                val y = dp(c.y)
                val r = dp(c.radius)
                round(pen, x, y, r, mix(style.shellBottom, 0xFF000000.toInt(), 0.35f), down)
                val half = r * 0.42f
                for (k in -1..1) {
                    val ly = y + k * r * 0.28f + (if (down) dp(1.5f) else 0f)
                    pen.fill(Shape().roundRect(x - half, ly - dp(1f), x + half, ly + dp(1f), dp(1f)), Fill.Solid(argb(210, 236, 236, 241)))
                }
            }
            is PadControl.Swap -> {
                val x = dp(c.x)
                val y = dp(c.y) + (if (down) dp(1.5f) else 0f)
                val r = dp(c.radius)
                round(pen, x, dp(c.y), r, mix(style.shellBottom, 0xFF000000.toInt(), 0.35f), down)
                // the large screen, and the small one over its corner
                val ink = argb(210, 236, 236, 241)
                val hw = r * 0.46f
                val hh = r * 0.34f
                pen.stroke(Shape().roundRect(x - hw, y - hh, x + hw, y + hh, dp(1.5f)), dp(1.5f), ink)
                pen.fill(Shape().roundRect(x + hw * 0.08f, y + hh * 0.05f, x + hw, y + hh, dp(1f)), Fill.Solid(ink))
            }
        }
    }

    /** A round button: its shadow, a face lit from the top left, a rim. */
    private fun round(pen: Pen, x: Float, y: Float, r: Float, face: Int, down: Boolean) {
        val lift = if (down) dp(0.8f) else dp(2.6f)
        pen.fill(Shape().circle(x, y + lift, r), Fill.Solid(argb(110, 0, 0, 0)))
        val cy = y + if (down) dp(1.5f) else 0f
        val base = if (down) darken(face, 0.14f) else face
        pen.fill(
            Shape().circle(x, cy, r),
            Fill.Radial(x - r * 0.32f, cy - r * 0.38f, r * 1.45f, intArrayOf(lighten(base, 0.22f), base, darken(base, 0.2f)), floatArrayOf(0f, 0.55f, 1f)),
        )
        pen.stroke(Shape().circle(x, cy, r - dp(0.5f)), dp(1f), darken(face, 0.38f))
    }

    private fun dpad(pen: Pen, c: PadControl.Dpad, keys: Set<Int>) {
        val x = dp(c.x)
        val y = dp(c.y)
        val r = dp(c.radius)
        val t = r * 0.34f
        fun cross(dy: Float) = Shape().polygon(
            x - t, y - r + dy, x + t, y - r + dy, x + t, y - t + dy, x + r, y - t + dy, x + r, y + t + dy, x + t, y + t + dy,
            x + t, y + r + dy, x - t, y + r + dy, x - t, y + t + dy, x - r, y + t + dy, x - r, y - t + dy, x - t, y - t + dy,
        )
        pen.fill(cross(dp(2.6f)), Fill.Solid(argb(120, 0, 0, 0)))
        pen.fill(cross(0f), Fill.Linear(0f, y - r, 0f, y + r, intArrayOf(lighten(style.dpad, 0.16f), style.dpad, darken(style.dpad, 0.1f)), floatArrayOf(0f, 0.5f, 1f)))
        pen.stroke(cross(0f), dp(1f), argb(40, 255, 255, 255))
        // the pressed arms sink and darken
        val (up, dn, lf, rt) = c.keys
        val arm = argb(70, 0, 0, 0)
        if (up in keys) pen.fill(Shape().roundRect(x - t, y - r, x + t, y - t, dp(2f)), Fill.Solid(arm))
        if (dn in keys) pen.fill(Shape().roundRect(x - t, y + t, x + t, y + r, dp(2f)), Fill.Solid(arm))
        if (lf in keys) pen.fill(Shape().roundRect(x - r, y - t, x - t, y + t, dp(2f)), Fill.Solid(arm))
        if (rt in keys) pen.fill(Shape().roundRect(x + t, y - t, x + r, y + t, dp(2f)), Fill.Solid(arm))
        // the centre dimple and an arrow on each arm
        pen.fill(Shape().circle(x, y, t * 0.55f), Fill.Radial(x, y - t * 0.2f, t * 0.6f, intArrayOf(darken(style.dpad, 0.3f), lighten(style.dpad, 0.08f)), floatArrayOf(0f, 1f)))
        val a = t * 0.42f
        val m = r - t * 0.75f
        val ink = argb(60, 255, 255, 255)
        pen.fill(Shape().polygon(x, y - m - a, x - a, y - m + a * 0.4f, x + a, y - m + a * 0.4f), Fill.Solid(ink))
        pen.fill(Shape().polygon(x, y + m + a, x - a, y + m - a * 0.4f, x + a, y + m - a * 0.4f), Fill.Solid(ink))
        pen.fill(Shape().polygon(x - m - a, y, x - m + a * 0.4f, y - a, x - m + a * 0.4f, y + a), Fill.Solid(ink))
        pen.fill(Shape().polygon(x + m + a, y, x + m - a * 0.4f, y - a, x + m - a * 0.4f, y + a), Fill.Solid(ink))
    }

    private fun bar(pen: Pen, c: PadControl.Bar, down: Boolean) {
        val x = dp(c.x)
        val y = dp(c.y)
        val hw = dp(c.width) / 2f
        val hh = dp(c.height) / 2f
        val face = if (c.shoulder) style.shoulder else style.bar
        val radius = if (c.shoulder) dp(10f) else hh
        pen.save()
        if (c.tilt != 0f) pen.rotate(c.tilt, x, y)
        // start / select are slim pills on the shell, named under them; the shoulders are wide tabs
        val pillH = if (c.shoulder || !style.labelsOnShell) hh else hh * 0.55f
        val lift = if (down) dp(0.8f) else dp(2.2f)
        val dy = if (down) dp(1.2f) else 0f
        pen.fill(Shape().roundRect(x - hw, y - pillH + lift, x + hw, y + pillH + lift, min(radius, pillH)), Fill.Solid(argb(110, 0, 0, 0)))
        val base = if (down) darken(face, 0.14f) else face
        pen.fill(
            Shape().roundRect(x - hw, y - pillH + dy, x + hw, y + pillH + dy, min(radius, pillH)),
            Fill.Linear(0f, y - pillH, 0f, y + pillH, intArrayOf(lighten(base, 0.18f), base, darken(base, 0.12f)), floatArrayOf(0f, 0.5f, 1f)),
        )
        pen.stroke(Shape().roundRect(x - hw, y - pillH + dy, x + hw, y + pillH + dy, min(radius, pillH)), dp(1f), darken(face, 0.35f))
        if (!c.shoulder && style.labelsOnShell) {
            pen.text(c.label, x, y + pillH + dp(12f), dp(9.5f), style.print)
        } else {
            val ink = if (isLight(face)) argb(230, 30, 30, 40) else argb(235, 236, 236, 241)
            pen.text(c.label, x, y + dy, min(hh * 0.85f, dp(13f)), ink)
        }
        pen.restore()
    }

    private fun stick(pen: Pen, c: PadControl.Stick, at: Pair<Float, Float>?) {
        val x = dp(c.x)
        val y = dp(c.y)
        val r = dp(c.radius)
        // the well
        pen.fill(Shape().circle(x, y, r), Fill.Radial(x, y + r * 0.1f, r, intArrayOf(darken(style.shellBottom, 0.5f), darken(style.shellBottom, 0.3f), lighten(style.shellTop, 0.06f)), floatArrayOf(0f, 0.85f, 1f)))
        pen.stroke(Shape().circle(x, y, r - dp(0.5f)), dp(1f), argb(30, 255, 255, 255))
        // the cap, pushed where the finger is
        val kx = x + (at?.first ?: 0f) * r * 0.5f
        val ky = y + (at?.second ?: 0f) * r * 0.5f
        val kr = r * 0.58f
        val cap = if (c.label == "C") style.cButton else style.stickCap
        pen.fill(Shape().circle(kx, ky + dp(2.4f), kr), Fill.Solid(argb(120, 0, 0, 0)))
        pen.fill(Shape().circle(kx, ky, kr), Fill.Radial(kx - kr * 0.3f, ky - kr * 0.35f, kr * 1.4f, intArrayOf(lighten(cap, 0.24f), cap, darken(cap, 0.22f)), floatArrayOf(0f, 0.55f, 1f)))
        pen.stroke(Shape().circle(kx, ky, kr * 0.7f), dp(1f), argb(50, 0, 0, 0))
        pen.stroke(Shape().circle(kx, ky, kr - dp(0.5f)), dp(1f), darken(cap, 0.35f))
        if (c.label.isNotEmpty()) pen.text(c.label, kx, ky, kr * 0.7f, if (isLight(cap)) argb(220, 40, 30, 0) else style.ink)
    }

    // ---- colour ----

    companion object {
        fun argb(a: Int, r: Int, g: Int, b: Int): Int = (a shl 24) or (r shl 16) or (g shl 8) or b
        private fun ch(c: Int, s: Int) = (c shr s) and 0xFF
        fun withAlpha(c: Int, a: Int) = (c and 0x00FFFFFF) or (a shl 24)
        fun mix(a: Int, b: Int, t: Float): Int {
            fun m(s: Int) = (ch(a, s) + (ch(b, s) - ch(a, s)) * t).toInt().coerceIn(0, 255)
            return argb(m(24), m(16), m(8), m(0))
        }
        fun lighten(c: Int, t: Float) = mix(c, withAlpha(0xFFFFFF, ch(c, 24)), t)
        fun darken(c: Int, t: Float) = mix(c, withAlpha(0x000000, ch(c, 24)), t)
        fun isLight(c: Int) = (ch(c, 16) * 299 + ch(c, 8) * 587 + ch(c, 0) * 114) / 1000 > 140
    }
}
