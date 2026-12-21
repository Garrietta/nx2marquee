package com.nx.android.feature.player

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.nx.android.domain.emulation.skin.Fill
import com.nx.android.domain.emulation.skin.Pen
import com.nx.android.domain.emulation.skin.Shape

/** The skin painter's pen on Android's canvas. */
class CanvasPen(private val canvas: Canvas) : Pen {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val path = Path()
    private val rect = RectF()
    private val radii = FloatArray(8)

    private fun build(shape: Shape): Path {
        path.reset()
        path.fillType = Path.FillType.EVEN_ODD
        for (part in shape.parts) when (part) {
            is Shape.RoundRect -> {
                rect.set(part.l, part.t, part.r, part.b)
                for (i in 0 until 4) { radii[2 * i] = part.radii[i]; radii[2 * i + 1] = part.radii[i] }
                path.addRoundRect(rect, radii, Path.Direction.CW)
            }
            is Shape.Circle -> path.addCircle(part.cx, part.cy, part.r, Path.Direction.CW)
            is Shape.Polygon -> {
                val p = part.points
                path.moveTo(p[0], p[1])
                var i = 2
                while (i < p.size) { path.lineTo(p[i], p[i + 1]); i += 2 }
                path.close()
            }
        }
        return path
    }

    private fun shader(f: Fill): Shader? = when (f) {
        is Fill.Solid -> null
        is Fill.Linear -> LinearGradient(f.x0, f.y0, f.x1, f.y1, f.colors, f.stops, Shader.TileMode.CLAMP)
        is Fill.Radial -> RadialGradient(f.cx, f.cy, f.r.coerceAtLeast(0.01f), f.colors, f.stops, Shader.TileMode.CLAMP)
    }

    override fun fill(shape: Shape, fill: Fill) {
        paint.style = Paint.Style.FILL
        paint.shader = shader(fill)
        paint.color = if (fill is Fill.Solid) fill.color else 0xFFFFFFFF.toInt()
        canvas.drawPath(build(shape), paint)
        paint.shader = null
    }

    override fun stroke(shape: Shape, width: Float, color: Int) {
        paint.style = Paint.Style.STROKE
        paint.shader = null
        paint.strokeWidth = width
        paint.color = color
        canvas.drawPath(build(shape), paint)
    }

    override fun text(s: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean) {
        text.textSize = size
        text.color = color
        text.isFakeBoldText = false
        canvas.drawText(s, x, y - (text.descent() + text.ascent()) / 2f, text)
    }

    override fun save() { canvas.save() }
    override fun restore() { canvas.restore() }
    override fun rotate(degrees: Float, px: Float, py: Float) = canvas.rotate(degrees, px, py)
    override fun translate(dx: Float, dy: Float) = canvas.translate(dx, dy)
}
