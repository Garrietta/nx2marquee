package com.nx.android.feature.look

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import com.nx.android.R
import com.nx.android.domain.look.HeadMark
import com.nx.android.domain.look.HeadType
import com.nx.android.domain.look.SystemHead
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * The header of a game's icon ([SystemHead]): the system's own colours, its name and a small drawing of the machine. All of it is drawn
 * for the size it has, from plain shapes; its words are part of the picture, so the phone's text size does not move them.
 */

/** The letterings, read once. */
private object HeadTypes {
    private val kept = ConcurrentHashMap<HeadType, Typeface>()

    fun of(context: Context, type: HeadType): Typeface = kept.getOrPut(type) {
        val res = when (type) {
            HeadType.ROUND -> R.font.head_round
            HeadType.WIDE -> R.font.head_wide
            HeadType.SLANT -> R.font.head_slant
            HeadType.BLOCK -> R.font.head_block
            HeadType.TECH -> R.font.head_tech
            HeadType.MONO -> R.font.head_mono
            HeadType.PLAIN -> R.font.figtree
        }
        runCatching { context.resources.getFont(res) }.getOrNull() ?: Typeface.DEFAULT_BOLD
    }
}

/** The words as they stand on a header: the quieter ones, the name after them, and where they end. */
private class HeadWords(val lead: String, val name: String, val leadPaint: Paint, val namePaint: Paint, val from: Float, val nameAt: Float, val end: Float, val base: Float)

/** How far the words stand from the header's end, how tall their capitals are, and the least they may be, all in heights of the header. */
private const val PAD = 0.44f
private const val CAPITALS = 0.38f
private const val CAPITALS_SHORT = 0.46f
private const val LEAST = 0.27f

/** The words of [head] on a header [w] by [h] pixels: all of them where they fit, else (or on a [small] icon) the short ones. */
private fun wordsOf(context: Context, head: SystemHead, w: Float, h: Float, small: Boolean): HeadWords {
    fun paint(color: Int, alpha: Float) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = HeadTypes.of(context, head.type)
        if (head.type == HeadType.PLAIN) fontVariationSettings = "'wght' 800"
        letterSpacing = head.type.spread
        textSize = 100f
        this.color = color
        this.alpha = (255 * alpha).toInt()
    }
    val leadPaint = paint(head.ink, 0.8f)
    val namePaint = paint(head.word, 1f)
    val room = w - PAD * h * 2 - (if (head.mark.room > 0f) (head.mark.room * 0.92f + 0.2f) * h else 0f)
    // at a type size of 100: the capitals and the room between the two parts grow with it
    val capAt100 = 100f * head.type.cap
    fun wide(lead: String, name: String) = namePaint.measureText(name) + if (lead.isEmpty()) 0f else leadPaint.measureText(lead) + capAt100 * 0.62f
    fun fitted(lead: String, name: String, capitals: Float): Float = min(capitals * h / head.type.cap, 100f * room / wide(lead, name).coerceAtLeast(1f))
    var lead = if (small) "" else head.lead
    var name = if (small) head.short else head.name
    var size = fitted(lead, name, if (small) CAPITALS_SHORT else CAPITALS)
    if (size * head.type.cap < LEAST * h) {
        lead = ""
        name = head.short
        size = fitted(lead, name, CAPITALS)
    }
    leadPaint.textSize = size
    namePaint.textSize = size
    val from = PAD * h
    val nameAt = from + if (lead.isEmpty()) 0f else leadPaint.measureText(lead) + size * head.type.cap * 0.62f
    return HeadWords(lead, name, leadPaint, namePaint, from, nameAt, nameAt + namePaint.measureText(name), h / 2 + size * head.type.cap / 2)
}

/** The header itself, as large as its place. @param small its short name, for an icon too small for the whole one */
@Composable
internal fun IconHead(head: SystemHead, small: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    Spacer(
        modifier.clipToBounds().drawWithCache {
            val words = wordsOf(context, head, size.width, size.height, small)
            val ground = Brush.verticalGradient(listOf(Color(head.top), Color(head.low)))
            val line = max(1f, size.height * 0.03f)
            onDrawBehind {
                drawRect(ground)
                mark(head, words.end)
                drawIntoCanvas { canvas ->
                    if (words.lead.isNotEmpty()) canvas.nativeCanvas.drawText(words.lead, words.from, words.base, words.leadPaint)
                    canvas.nativeCanvas.drawText(words.name, words.nameAt, words.base, words.namePaint)
                }
                // light on its upper edge, and the edge the art begins under
                drawRect(Color.White.copy(alpha = 0.28f), size = Size(size.width, line))
                drawRect(Color.Black.copy(alpha = 0.2f), Offset(0f, size.height - line), Size(size.width, line))
            }
        },
    )
}

/** The machine's small drawing at the header's end; the words end at [end]. */
private fun DrawScope.mark(head: SystemHead, end: Float) {
    val w = size.width
    val h = size.height
    val right = w - PAD * h
    val mid = h / 2
    val colors = head.marks.map { Color(it) }
    val a = colors.first()
    val b = colors.getOrElse(1) { a }
    fun dot(x: Float, y: Float, r: Float, color: Color) = drawCircle(color, r * h, Offset(x, y))
    fun ring(x: Float, y: Float, r: Float, line: Float, color: Color) = drawCircle(color, r * h, Offset(x, y), style = Stroke(line * h))
    fun bar(x: Float, y: Float, wide: Float, tall: Float, color: Color, round: Float = 0f) =
        drawRoundRect(color, Offset(x, y), Size(wide * h, tall * h), CornerRadius(round * h))
    /** A slanted piece from the header's top to its foot: [over] further right at the top. */
    fun slanted(x: Float, wide: Float, over: Float, color: Color, from: Float = 0f, to: Float = 1f) = drawPath(
        Path().apply {
            moveTo(x + over * h, from * h); lineTo(x + (over + wide) * h, from * h); lineTo(x + wide * h, to * h); lineTo(x, to * h); close()
        },
        color,
    )
    when (head.mark) {
        HeadMark.LINES -> {
            val from = end + 0.38f * h
            drawRect(a, Offset(from, 0.375f * h), Size((w - from).coerceAtLeast(0f), 0.085f * h))
            drawRect(b, Offset(from, 0.545f * h), Size((w - from).coerceAtLeast(0f), 0.085f * h))
        }
        HeadMark.DOTS -> colors.reversed().forEachIndexed { i, c -> dot(right - (0.13f + i * 0.36f) * h, mid, 0.13f, c) }
        HeadMark.ARC -> {
            drawOval(a.copy(alpha = 0.55f), Offset(w * 0.60f, h * 0.25f), Size(w * 0.84f, h * 3f))
            drawOval(a.copy(alpha = 0.35f), Offset(w * 0.74f, h * 0.40f), Size(w * 0.68f, h * 3f))
        }
        HeadMark.SCREENS -> {
            bar(right - 0.62f * h, mid - 0.305f * h, 0.62f, 0.27f, a, 0.06f)
            bar(right - 0.62f * h, mid + 0.035f * h, 0.62f, 0.27f, b, 0.06f)
        }
        HeadMark.WIDE_SCREEN -> {
            bar(right - 0.86f * h, mid - 0.325f * h, 0.86f, 0.29f, a, 0.06f)
            bar(right - 0.72f * h, mid + 0.035f * h, 0.58f, 0.27f, b, 0.06f)
        }
        HeadMark.PLUS_MINUS -> {
            val c = a.copy(alpha = 0.92f)
            bar(right - 0.34f * h, mid - 0.0525f * h, 0.34f, 0.105f, c)
            bar(right - 0.2225f * h, mid - 0.17f * h, 0.105f, 0.1175f, c)
            bar(right - 0.2225f * h, mid + 0.0525f * h, 0.105f, 0.1175f, c)
            bar(right - 0.80f * h, mid - 0.0525f * h, 0.306f, 0.105f, c)
        }
        HeadMark.GLOW -> {
            drawRect(Brush.verticalGradient(listOf(a.copy(alpha = 0f), a.copy(alpha = 0.4f)), startY = 0.35f * h, endY = h), Offset(0f, 0.35f * h), Size(w, 0.65f * h))
            drawRect(a, Offset(0f, 0.9f * h), Size(w, 0.1f * h))
        }
        HeadMark.GAMEPAD -> {
            val c = a.copy(alpha = 0.9f)
            drawRoundRect(c, Offset(right - 1.12f * h, mid - 0.27f * h), Size(1.12f * h, 0.54f * h), CornerRadius(0.2f * h), Stroke(0.07f * h))
            bar(right - 0.85f * h, mid - 0.15f * h, 0.58f, 0.3f, c, 0.04f)
        }
        HeadMark.PORTS -> repeat(4) { ring(right - (0.14f + it * 0.37f) * h, mid, 0.115f, 0.07f, a.copy(alpha = 0.85f)) }
        HeadMark.BARS -> colors.forEachIndexed { i, c -> slanted(w - (1.22f - i * 0.26f) * h, 0.265f, 0.3f, c) }
        HeadMark.DIAMOND -> {
            val x = right - 0.34f * h
            val o = 0.215f * h
            dot(x - o, mid, 0.125f, b); dot(x, mid - o, 0.125f, b)
            dot(x + o, mid, 0.125f, a); dot(x, mid + o, 0.125f, a)
        }
        HeadMark.OLD_PAD -> {
            val from = end + 0.42f * h
            val wide = (right - 1.28f * h - from) / h
            if (wide > 0.2f) {
                bar(from, 0.30f * h, wide, 0.13f, b.copy(alpha = 0.55f))
                bar(from, 0.57f * h, wide, 0.13f, b.copy(alpha = 0.55f))
            }
            repeat(2) { i ->
                dot(right - (0.24f + i * 0.56f) * h, mid, 0.24f, b)
                dot(right - (0.24f + i * 0.56f) * h, mid, 0.175f, a)
            }
        }
        HeadMark.DISC -> {
            val x = right - 0.05f * h
            ring(x, mid, 0.70f, 0.2f, a.copy(alpha = 0.25f))
            for (r in floatArrayOf(0.82f, 0.58f, 0.2f)) ring(x, mid, r, 0.05f, a.copy(alpha = 0.9f))
        }
        HeadMark.TOWERS -> floatArrayOf(0.3f, 0.55f, 0.4f, 0.8f, 0.62f, 0.95f, 0.5f, 0.72f).forEachIndexed { i, tall ->
            val x = w - (0.22f + (8 - i) * 0.17f) * h
            drawRect(Brush.verticalGradient(listOf(b, a), startY = (1f - tall) * h, endY = h), Offset(x, (1f - tall) * h), Size(0.115f * h, tall * h))
        }
        HeadMark.WAVE -> {
            val from = min(end + 0.3f * h, w - 1.2f * h)
            listOf(Triple(0.85f, 0.055f, 0f), Triple(0.5f, 0.04f, 0.8f), Triple(0.28f, 0.03f, 1.5f)).forEachIndexed { j, (alpha, line, shift) ->
                val path = Path()
                for (i in 0..48) {
                    val x = from + (w + 4 - from) * i / 48
                    val y = h * (0.55f - j * 0.09f + 0.20f * sin(i / 48f * 4.4f + shift))
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, a.copy(alpha = alpha), style = Stroke(line * h))
            }
        }
        HeadMark.SLANT -> {
            slanted(w - 2.05f * h, 0.9f, 0.55f, a.copy(alpha = 0.5f))
            slanted(w - h, 0.35f, 0.55f, a.copy(alpha = 0.35f))
        }
        HeadMark.BALL -> {
            val at = Offset(w - 0.62f * h, mid)
            drawRect(Brush.radialGradient(0f to b, 0.28f to a, 1f to a.copy(alpha = 0f), center = at, radius = 1.2f * h), Offset(w - 1.9f * h, 0f), Size(1.9f * h, h))
        }
        HeadMark.RING -> repeat(4) { i ->
            val r = 0.27f * h
            val x = right - 0.32f * h
            drawArc(
                if (i == 2) b else a, i * 90f + 8f, 74f, useCenter = false, topLeft = Offset(x - r, mid - r), size = Size(r * 2, r * 2), style = Stroke(0.12f * h),
            )
        }
        HeadMark.VENTS -> for (i in 0 until 9) for (j in 0 until 4)
            dot(w - (0.2f + i * 0.24f) * h, (0.14f + j * 0.24f) * h, 0.065f, a.copy(alpha = (0.95f - i * 0.11f).coerceAtLeast(0f)))
        HeadMark.GRID -> {
            val line = max(1f, 0.022f * h)
            for (i in 0 until 14) drawRect(a.copy(alpha = (0.85f - i * 0.06f).coerceAtLeast(0f)), Offset(w - (0.25f * i + 0.12f) * h, 0f), Size(line, h))
            val fade = Brush.horizontalGradient(listOf(a.copy(alpha = 0f), a.copy(alpha = 0.85f)), startX = w - 3.4f * h, endX = w)
            for (j in 1..3) drawRect(fade, Offset(w - 3.4f * h, j * 0.25f * h), Size(3.4f * h, line))
        }
        HeadMark.SQUARES -> colors.reversed().forEachIndexed { i, c -> bar(right - (0.26f + i * 0.34f) * h, mid - 0.13f * h, 0.26f, 0.26f, c, 0.05f) }
        HeadMark.PLANET -> {
            val x = right - 0.5f * h
            dot(x, mid, 0.25f, a)
            withTransform({ rotate(-20f, Offset(x, mid)) }) {
                drawOval(a, Offset(x - 0.56f * h, mid - 0.17f * h), Size(1.12f * h, 0.34f * h), style = Stroke(0.07f * h))
            }
        }
        HeadMark.TRIANGLE -> drawPath(
            Path().apply {
                moveTo(right - 0.23f * h, mid - 0.22f * h); lineTo(right, mid + 0.18f * h); lineTo(right - 0.46f * h, mid + 0.18f * h); close()
            },
            a,
        )
        HeadMark.WOOD -> for (j in 0 until 7) {
            val path = Path()
            for (i in 0..40) {
                val y = h * (0.05f + j * 0.155f + 0.05f * sin(i * 0.33f + j * 1.3f) + 0.03f * sin(i * 0.9f + j))
                if (i == 0) path.moveTo(0f, y) else path.lineTo(w * i / 40, y)
            }
            drawPath(path, a.copy(alpha = 0.5f), style = Stroke(0.035f * h))
        }
        HeadMark.RAINBOW -> {
            val from = end + 0.4f * h
            colors.forEachIndexed { i, c -> drawRect(c, Offset(from, (0.2f + i * 0.12f) * h), Size((w - from).coerceAtLeast(0f), 0.1f * h)) }
        }
        HeadMark.CLAWS -> repeat(3) { slanted(w - (1.25f - it * 0.36f) * h, 0.09f, 0.42f, a, 0.06f, 0.94f) }
        HeadMark.SCAN -> {
            val fade = Brush.horizontalGradient(listOf(a.copy(alpha = 0f), a.copy(alpha = 0.6f)), startX = w * 0.45f, endX = w)
            for (j in 0 until 6) drawRect(fade, Offset(w * 0.45f, (0.1f + j * 0.155f) * h), Size(w * 0.55f, 0.05f * h))
        }
        HeadMark.STICK -> {
            drawRoundRect(a, Offset(right - 0.6f * h, mid - 0.3f * h), Size(0.6f * h, 0.6f * h), CornerRadius(0.14f * h), Stroke(0.07f * h))
            dot(right - 0.3f * h, mid, 0.17f, a)
        }
        HeadMark.PIXELS -> listOf("..##.#", ".#.###", "##.#.#", ".###.#").forEachIndexed { j, row ->
            row.forEachIndexed { i, on ->
                if (on == '#') drawRect((if ((i + j) % 3 != 0) a else b).copy(alpha = 0.35f + 0.65f * i / 6), Offset(w - (6 - i) * 0.25f * h, j * 0.25f * h), Size(0.25f * h, 0.25f * h))
            }
        }
        HeadMark.CURSOR -> bar(end + 0.12f * h, mid + 0.17f * h, 0.3f, 0.09f, a)
        HeadMark.DISK -> {
            bar(right - 0.58f * h, mid - 0.29f * h, 0.58f, 0.58f, a, 0.06f)
            bar(right - 0.43f * h, mid - 0.29f * h, 0.28f, 0.2f, b)
            bar(right - 0.46f * h, mid + 0.05f * h, 0.35f, 0.05f, b)
        }
        HeadMark.SHAPES -> {
            bar(right - 1.28f * h, mid - 0.16f * h, 0.32f, 0.32f, a, 0.04f)
            drawPath(
                Path().apply {
                    moveTo(right - 0.66f * h, mid - 0.19f * h); lineTo(right - 0.46f * h, mid + 0.17f * h); lineTo(right - 0.86f * h, mid + 0.17f * h); close()
                },
                b,
            )
            dot(right - 0.2f * h, mid, 0.17f, colors.getOrElse(2) { a })
        }
        HeadMark.KEYS -> for (j in 0 until 2) for (i in 0 until 4)
            bar(right - (0.26f + i * 0.32f + j * 0.12f) * h, mid + (-0.29f + j * 0.32f) * h, 0.26f, 0.26f, a.copy(alpha = 1f - i * 0.18f), 0.05f)
        HeadMark.APPS -> for (i in 0 until 2) for (j in 0 until 2) bar(right - (0.27f + i * 0.33f) * h, mid + (-0.30f + j * 0.33f) * h, 0.27f, 0.27f, a, 0.07f)
        HeadMark.WINDOW -> {
            drawRoundRect(a, Offset(right - 0.78f * h, mid - 0.28f * h), Size(0.78f * h, 0.56f * h), CornerRadius(0.08f * h), Stroke(0.06f * h))
            bar(right - 0.78f * h, mid - 0.16f * h, 0.78f, 0.06f, a)
        }
    }
}
