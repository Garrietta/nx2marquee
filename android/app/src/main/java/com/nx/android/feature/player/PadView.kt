package com.nx.android.feature.player

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.nx.android.domain.emulation.BuiltInSystem
import com.nx.android.domain.emulation.PadControl
import com.nx.android.domain.emulation.PadKind
import com.nx.android.domain.emulation.PadLayouts
import com.nx.android.domain.emulation.SkinLayout
import com.nx.android.domain.emulation.skin.PadState
import com.nx.android.domain.emulation.skin.SkinPainter
import com.nx.android.domain.emulation.skin.SkinStyles
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * The built-in player's touch pad, drawn as the console's skin: a dark take on the console's body around the game's
 * picture ([SkinPainter], [SkinStyles]), with the controls [PadLayouts] places for the screen's shape, played with
 * several fingers at once. A finger can slide from one button to the next. The picture's rectangle is left empty
 * (the game shows through, [onScreen] tells the player where it goes); a touch that starts there reaches the game
 * (the DS and 3DS touch screen), one on the shell does nothing. A two-screen console shows its screens apart, or one of
 * them large with the other small over its corner ([show]).
 */
@SuppressLint("ViewConstructor")
class PadView(
    context: Context,
    private val system: BuiltInSystem,
    private val out: Output,
    /** Where the skin puts the game's screens, in pixels: the picture (a two-screen console's top screen, or its large one) and the other. */
    private val onScreen: (RectF, RectF?) -> Unit,
) : View(context) {

    /** Where the pad's presses go. */
    interface Output {
        fun key(code: Int, down: Boolean)
        fun stick(source: Int, x: Float, y: Float)
        fun menu()

        /** The two screens change places. */
        fun swap()

        /** A finger on the game's touch screen while others hold the pad, in this view's pixels; lifted when not [down]. */
        fun touch(x: Float, y: Float, down: Boolean)
    }

    private val kind: PadKind = system.pad
    private val density = resources.displayMetrics.density
    private val painter = SkinPainter(SkinStyles.forSystem(system.systemId), density)
    private var skin: SkinLayout? = null
    private var controls: List<PadControl> = emptyList()

    /** One screen large, the other small over its corner; [swapped]: the touch screen is the large one. */
    private var one = false
    private var swapped = false

    /** The control each finger holds (sticks and the D-pad keep their finger until it lifts). */
    private val held = HashMap<Int, PadControl>()
    private val fingerAt = HashMap<Int, Pair<Float, Float>>()
    /** The finger on the game's touch screen while the pad has the gesture (-1: none). */
    private var gameFinger = -1
    private val keysDown = HashSet<Int>()
    private val stickValues = HashMap<Int, Pair<Float, Float>>()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        lay(w, h)
    }

    /** How a two-screen console's screens are shown from now on. */
    fun show(one: Boolean, swapped: Boolean) {
        if (one == this.one && swapped == this.swapped) return
        this.one = one
        this.swapped = swapped
        if (width > 0 && height > 0) lay(width, height)
    }

    private fun lay(w: Int, h: Int) {
        releaseAll()
        val layout = PadLayouts.skin(kind, system.aspect, w / density, h / density, system.dual, one, swapped)
        skin = layout
        controls = layout.controls
        fun px(b: com.nx.android.domain.emulation.Box) = RectF(b.left * density, b.top * density, b.right * density, b.bottom * density)
        onScreen(px(layout.screen), (layout.second ?: layout.inset)?.let(::px))
        invalidate()
    }

    /** The screen that takes touches: the one, or a two-screen console's touch screen (its top screen is a picture only). */
    private fun touchScreen(): com.nx.android.domain.emulation.Box? = skin?.let { it.second ?: if (swapped) it.screen else it.inset ?: it.screen }

    /** Lets go of everything (the pad is hidden, the game paused). */
    fun releaseAll() {
        liftGameFinger()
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

    private fun barHit(c: PadControl, x: Float, y: Float): Boolean {
        if (c !is PadControl.Bar) return false
        // a leaning bar: the touch turned back into the bar's own frame
        val rad = Math.toRadians(-c.tilt.toDouble())
        val dx = x - c.x
        val dy = y - c.y
        val ux = (dx * kotlin.math.cos(rad) - dy * kotlin.math.sin(rad)).toFloat()
        val uy = (dx * kotlin.math.sin(rad) + dy * kotlin.math.cos(rad)).toFloat()
        return abs(ux) <= c.width / 2f + 8f && abs(uy) <= c.height / 2f + 8f
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val x = e.getX(i) / density
                val y = e.getY(i) / density
                val c = hit(x, y)
                if (c == null) {
                    fun on(b: com.nx.android.domain.emulation.Box?) = b != null && x >= b.left && x <= b.right && y >= b.top && y <= b.bottom
                    // the top screen, small over the touch screen's corner: a tap brings it back to its place
                    if (swapped && on(skin?.inset)) {
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        out.swap()
                        return true
                    }
                    // the first finger on the picture: the touch belongs to the game under the pad; on the shell,
                    // to nothing
                    val onPicture = on(touchScreen())
                    if (e.actionMasked == MotionEvent.ACTION_DOWN && onPicture) return false
                    // a button is held already, so the gesture is this view's: the finger is handed on to the game
                    if (onPicture && gameFinger < 0) {
                        gameFinger = e.getPointerId(i)
                        out.touch(e.getX(i), e.getY(i), true)
                    }
                } else {
                    if (c is PadControl.Menu) {
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        out.menu()
                        return true
                    }
                    if (c is PadControl.Swap) {
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        out.swap()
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
                    if (id == gameFinger) {
                        out.touch(e.getX(i), e.getY(i), true)
                        continue
                    }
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
                if (id == gameFinger) liftGameFinger()
                held.remove(id)
                fingerAt.remove(id)
            }
            MotionEvent.ACTION_CANCEL -> {
                liftGameFinger()
                held.clear()
                fingerAt.clear()
            }
        }
        sync()
        return true
    }

    private fun liftGameFinger() {
        if (gameFinger < 0) return
        gameFinger = -1
        out.touch(0f, 0f, false)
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
                is PadControl.Menu, is PadControl.Swap -> Unit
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

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val layout = skin ?: return
        val dpads = HashMap<PadControl.Dpad, Set<Int>>()
        for ((id, c) in held) if (c is PadControl.Dpad) fingerAt[id]?.let { (x, y) -> dpads[c] = dpadKeys(c, x, y).toSet() }
        val state = PadState(held = held.values.toSet(), dpadKeys = dpads, sticks = HashMap(stickValues))
        painter.paint(CanvasPen(canvas), layout, width.toFloat(), height.toFloat(), state)
    }
}
