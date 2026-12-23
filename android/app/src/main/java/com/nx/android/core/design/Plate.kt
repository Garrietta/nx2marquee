package com.nx.android.core.design

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.nx.android.R
import java.util.concurrent.ConcurrentHashMap

/**
 * The Handheld look's type. Anybody (Open Font License, assets/licenses) carries every name and label: its width is a dial from
 * half to one and a half, so a title is stretched or closed up to fill its plate instead of being cut off. Figtree, which the
 * Spotlight look brought, carries the sentences.
 */
object Wide {
    internal const val STEP = 10
    private val families = ConcurrentHashMap<Int, FontFamily>()

    /** Anybody at [weight] and [width] (50 to 150, to the nearest ten: each is a typeface of its own, made once). */
    @OptIn(ExperimentalTextApi::class)
    fun family(weight: Int = 700, width: Int = 110): FontFamily {
        val w = (width.coerceIn(MIN, MAX) + STEP / 2) / STEP * STEP
        return families.getOrPut(weight * 1000 + w) {
            FontFamily(
                Font(
                    R.font.anybody, FontWeight(weight),
                    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(w.toFloat())),
                ),
            )
        }
    }

    /** A name: a stop's, a page's. */
    fun name(size: TextUnit): TextStyle = style(size, 800, 130)

    /** A label on a key, a shelf or the spine; [close] for a long word on a small key. */
    fun label(size: TextUnit, close: Boolean = false): TextStyle = style(size, 700, if (close) 80 else 110)

    /** What stands beside a label and matters less: a count. */
    fun count(size: TextUnit): TextStyle = style(size, 500, 110)

    /** Any other setting: each weight and width is a typeface of its own, some milliseconds the first time. Three are enough beside the titles'. */
    fun style(size: TextUnit, weight: Int = 700, width: Int = 110): TextStyle =
        TextStyle(fontFamily = family(weight, width), fontWeight = FontWeight(weight), fontSize = size, lineHeight = size * 1.08f)

    const val MIN = 50
    const val MAX = 150

    /** Neither closed up nor stretched. */
    internal const val EVEN = 100
}

/** How a title was fitted to its plate. */
private data class Fitted(val width: Int, val size: Dp)

/** The titles fitted lately: the same few come round as the stick moves back and forth. */
private object Fits {
    private const val KEPT = 160

    /** A size that is reckoned, not measured: a hair less, for the letters are rounded to whole pixels each. */
    private const val SAFE = 0.975f
    private val kept = object : LinkedHashMap<String, Fitted>(KEPT, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Fitted>?): Boolean = size > KEPT
    }

    /** The widest setting [text] fits [room] at; a short name grows a little too, a very long one shrinks. */
    fun of(text: String, room: Float, size: Dp, weight: Int, density: Density, measurer: TextMeasurer): Fitted {
        val key = "$weight|${size.value}|${room.toInt()}|${density.density}|$text"
        kept[key]?.let { return it }
        fun across(width: Int): Float = with(density) {
            measurer.measure(text, Wide.style(size.toSp(), weight, width), softWrap = false, maxLines = 1).size.width.toFloat()
        }
        /** The widest setting between two that were measured: a letter's width goes evenly with the dial, and the one chosen is measured. */
        fun between(low: Int, narrow: Float, high: Int, wide: Float): Int {
            var width = low + ((high - low) * (room - narrow) / (wide - narrow)).toInt() / Wide.STEP * Wide.STEP
            while (width > low && across(width) > room) width -= Wide.STEP
            return width
        }
        val widest = across(Wide.MAX)
        val fit = if (widest <= room) Fitted(Wide.MAX, size * (room / widest * SAFE).coerceIn(1f, 1.22f)) else {
            val even = across(Wide.EVEN)
            if (even <= room) Fitted(between(Wide.EVEN, even, Wide.MAX, widest), size) else {
                val narrowest = across(Wide.MIN)
                if (narrowest <= room) Fitted(between(Wide.MIN, narrowest, Wide.EVEN, even), size) else Fitted(Wide.MIN, size * (room / narrowest * SAFE).coerceAtLeast(0.6f))
            }
        }
        kept[key] = fit
        return fit
    }
}

/** A name on one line, stretched to the room it is given. [size] is its size at rest: printed, so not the phone's font size. */
@Composable
fun PlateText(text: String, color: Color, size: Dp, modifier: Modifier = Modifier, weight: Int = 800) {
    val measurer = rememberTextMeasurer(0)
    val density = LocalDensity.current
    BoxWithConstraints(modifier.height(size * 1.5f), contentAlignment = Alignment.CenterStart) {
        val room = constraints.maxWidth.toFloat()
        val fit = remember(text, room, size, weight, density) { Fits.of(text, room - 1f, size, weight, density, measurer) }
        Text(
            text, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
            style = Wide.style(with(density) { fit.size.toSp() }, weight, fit.width),
        )
    }
}

/** The body's edge and the gaps between things (dp): inside a control, between controls, to an edge, between stops. */
object Gaps {
    val inside = 4.dp
    val between = 8.dp
    val edge = 16.dp
    val stops = 28.dp
}
