package com.nx.android.feature.player

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.nx.android.domain.emulation.PadControl
import com.nx.android.domain.emulation.PadKind
import com.nx.android.domain.emulation.PadLayouts
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * The built-in player's touch pad: the controls [PadLayouts] places for the system, drawn in the Switch's
 * plain style (white outlines, the main button in red) and played with several fingers at once. A finger
 * can slide from one button to the next. A touch that starts on no control is not taken: it reaches the
 * game under the pad (the DS and 3DS touch screen).
 */
@SuppressLint("ViewConstructor")
class PadView(context: Context, private val kind: PadKind, private val out: Output) : View(context) {

    /** Where the pad's presses go. */
    interface Output {
        fun key(code: Int, down: Boolean)
        fun stick(source: Int, x: Float, y: Float)
        fun menu()
    }

    private val density = resources.displayMetrics.density
    private var controls: List<PadControl> = emptyList()

    /** The control each finger holds (sticks and the D-pad keep their finger until it lifts). */
    private val held = HashMap<Int, PadControl>()
    private val fingerAt = HashMap<Int, Pair<Float, Float>>()
    private val keysDown = HashSet<Int>()
    private val stickValues = HashMap<Int, Pair<Float, Float>>()

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = Color.argb(200, 255, 255, 255)
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.argb(70, 20, 20, 24) }
    private val pressedFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.argb(140, 255, 255, 255) }
    private val accentFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.argb(150, 230, 0, 18) }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val rect = RectF()
    private val path = Path()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        releaseAll()
        controls = PadLayouts.layout(kind, w / density, h / density)
        invalidate()
    }

    /** Lets go of everything (the pad is hidden, the game paused). */
    fun releaseAll() {
        for (k in keysDown) out.key(k, false)
        keysDown.clear()
        for (s in stickValues.keys) out.stick(s, 0f, 0f)
        stickValues.clear()
        held.clear()
        fingerAt.clear()
        invalidate()
    }

    // ---- touch ----

    private fun hit(xDp: Float, yDp: Float): PadControl? =
        controls.filter { hypot(xDp - it.x, yDp - it.y) <= it.reach || barHit(it, xDp, yDp) }
            .minByOrNull { hypot(xDp - it.x, yDp - it.y) }

    private fun barHit(c: PadControl, x: Float, y: Float): Boolean =
        c is PadControl.Bar && abs(x - c.x) <= c.width / 2f + 8f && abs(y - c.y) <= c.height / 2f + 8f

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val x = e.getX(i) / density
                val y = e.getY(i) / density
                val c = hit(x, y)
                if (c == null) {
                    // the first finger on no control: the touch belongs to the game under the pad
                    if (e.actionMasked == MotionEvent.ACTION_DOWN) return false
                } else {
                    if (c is PadControl.Menu) {
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        out.menu()
                        return true
                    }
                    held[e.getPointerId(i)] = c
                    fingerAt[e.getPointerId(i)] = x to y
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.pointerCount) {
                    val id = e.getPointerId(i)
                    val x = e.getX(i) / density
                    val y = e.getY(i) / density
                    val c = held[id] ?: continue
                    fingerAt[id] = x to y
                    // a finger on a button may slide onto the next one; sticks and the D-pad keep it
                    if (c is PadControl.Button || c is PadControl.StickButton || c is PadControl.Bar) {
                        val now = hit(x, y)
                        if (now != null && now != c && now !is PadControl.Menu &&
                            (now is PadControl.Button || now is PadControl.StickButton)
                        ) {
                            held[id] = now
                            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        }
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val id = e.getPointerId(e.actionIndex)
                held.remove(id)
                fingerAt.remove(id)
            }
            MotionEvent.ACTION_CANCEL -> {
                held.clear()
                fingerAt.clear()
            }
        }
        sync()
        return true
    }

    /** Works out what is pressed from where the fingers are, and sends what changed. */
    private fun sync() {
        val keys = HashSet<Int>()
        val sticks = HashMap<Int, Pair<Float, Float>>()
        for ((id, c) in held) {
            val (x, y) = fingerAt[id] ?: continue
            when (c) {
                is PadControl.Button -> keys += c.key
                is PadControl.Bar -> keys += c.key
                is PadControl.Dpad -> keys += dpadKeys(c, x, y)
                is PadControl.Stick -> {
                    var dx = (x - c.x) / c.radius
                    var dy = (y - c.y) / c.radius
                    val len = sqrt(dx * dx + dy * dy)
                    if (len > 1f) { dx /= len; dy /= len }
                    sticks[c.source] = dx to dy
                }
                is PadControl.StickButton -> {
                    val (sx, sy) = sticks[c.source] ?: (0f to 0f)
                    sticks[c.source] = (sx + c.dx).coerceIn(-1f, 1f) to (sy + c.dy).coerceIn(-1f, 1f)
                }
                is PadControl.Menu -> Unit
            }
        }
        for (k in keysDown - keys) out.key(k, false)
        for (k in keys - keysDown) out.key(k, true)
        keysDown.clear(); keysDown += keys
        for (s in stickValues.keys - sticks.keys) out.stick(s, 0f, 0f)
        for ((s, v) in sticks) if (stickValues[s] != v) out.stick(s, v.first, v.second)
        stickValues.clear(); stickValues += sticks
        invalidate()
    }

    /** The D-pad's directions for a finger: eight ways, nothing near the centre. */
    private fun dpadKeys(c: PadControl.Dpad, x: Float, y: Float): List<Int> {
        val dx = x - c.x
        val dy = y - c.y
        if (hypot(dx, dy) < c.radius * 0.18f) return emptyList()
        val angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))   // 0 right, 90 down
        val (up, down, left, right) = c.keys
        val dirs = ArrayList<Int>(2)
        if (angle > -67.5 && angle < 67.5) dirs += right
        if (angle > 22.5 && angle < 157.5) dirs += down
        if (angle > 112.5 || angle < -112.5) dirs += left
        if (angle > -157.5 && angle < -22.5) dirs += up
        return dirs
    }

    // ---- drawing ----

    private fun pressed(c: PadControl): Boolean = held.values.any { it == c }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = density
        for (c in controls) {
            val x = c.x * d
            val y = c.y * d
            when (c) {
                is PadControl.Button -> {
                    val r = c.radius * d
                    canvas.drawCircle(x, y, r, if (pressed(c)) pressedFill else if (c.accent) accentFill else fill)
                    canvas.drawCircle(x, y, r, line)
                    label(canvas, c.label, x, y, r * 0.8f)
                }
                is PadControl.StickButton -> {
                    val r = c.radius * d
                    canvas.drawCircle(x, y, r, if (pressed(c)) pressedFill else fill)
                    canvas.drawCircle(x, y, r, line)
                    label(canvas, c.label, x, y, r * 0.75f)
                }
                is PadControl.Bar -> {
                    rect.set(x - c.width * d / 2, y - c.height * d / 2, x + c.width * d / 2, y + c.height * d / 2)
                    val r = c.height * d / 2
                    canvas.drawRoundRect(rect, r, r, if (pressed(c)) pressedFill else fill)
                    canvas.drawRoundRect(rect, r, r, line)
                    label(canvas, c.label, x, y, c.height * d * 0.42f)
                }
                is PadControl.Dpad -> drawDpad(canvas, c, x, y)
                is PadControl.Stick -> {
                    val r = c.radius * d
                    canvas.drawCircle(x, y, r, fill)
                    canvas.drawCircle(x, y, r, line)
                    val v = stickValues[c.source]?.takeIf { held.values.any { h -> h == c } }
                    val kx = x + (v?.first ?: 0f) * r * 0.55f
                    val ky = y + (v?.second ?: 0f) * r * 0.55f
                    canvas.drawCircle(kx, ky, r * 0.45f, if (v != null) pressedFill else fill)
                    canvas.drawCircle(kx, ky, r * 0.45f, line)
                    if (c.label.isNotEmpty()) label(canvas, c.label, kx, ky, r * 0.4f)
                }
                is PadControl.Menu -> {
                    val r = c.radius * d
                    canvas.drawCircle(x, y, r, fill)
                    canvas.drawCircle(x, y, r, line)
                    // three short lines
                    val half = r * 0.42f
                    for (k in -1..1) canvas.drawLine(x - half, y + k * r * 0.3f, x + half, y + k * r * 0.3f, line)
                }
            }
        }
    }

    private fun drawDpad(canvas: Canvas, c: PadControl.Dpad, x: Float, y: Float) {
        val r = c.radius * density
        val t = r * 0.36f
        path.reset()
        path.moveTo(x - t, y - r); path.lineTo(x + t, y - r); path.lineTo(x + t, y - t); path.lineTo(x + r, y - t)
        path.lineTo(x + r, y + t); path.lineTo(x + t, y + t); path.lineTo(x + t, y + r); path.lineTo(x - t, y + r)
        path.lineTo(x - t, y + t); path.lineTo(x - r, y + t); path.lineTo(x - r, y - t); path.lineTo(x - t, y - t); path.close()
        canvas.drawPath(path, fill)
        canvas.drawPath(path, line)
        // the pressed arms
        val id = held.entries.firstOrNull { it.value == c }?.key
        val at = id?.let { fingerAt[it] }
        if (at != null) {
            val keys = dpadKeys(c, at.first, at.second)
            val (up, down, left, right) = c.keys
            if (up in keys) { rect.set(x - t, y - r, x + t, y - t); canvas.drawRect(rect, pressedFill) }
            if (down in keys) { rect.set(x - t, y + t, x + t, y + r); canvas.drawRect(rect, pressedFill) }
            if (left in keys) { rect.set(x - r, y - t, x - t, y + t); canvas.drawRect(rect, pressedFill) }
            if (right in keys) { rect.set(x + t, y - t, x + r, y + t); canvas.drawRect(rect, pressedFill) }
        }
    }

    private fun label(canvas: Canvas, s: String, x: Float, y: Float, size: Float) {
        text.textSize = size.coerceAtMost(15f * density)
        canvas.drawText(s, x, y - (text.descent() + text.ascent()) / 2f, text)
    }
}
