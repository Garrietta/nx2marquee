package com.nx.android.feature.switch2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.max

/**
 * The home's ground, after the Switch 2's: a wide soft arc rising from the lower left (a pale sky blue on Basic
 * White, a deep teal on Basic Black) and a warm glow in the top right corner, under the rail and the dock.
 */
@Composable
fun HomeBackdrop(dark: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val big = max(w, h)
        // the warm corner
        drawCircle(
            Brush.radialGradient(
                listOf(if (dark) Color(0x66501A1E) else Color(0x80F7D6D6), Color.Transparent),
                center = Offset(w, 0f), radius = big * 0.6f,
            ),
            radius = big * 0.6f, center = Offset(w, 0f),
        )
        // the arc: a great circle whose top edge crosses the screen low on the left and high on the right
        val center = Offset(w * 0.32f, h + big * 0.42f)
        val radius = big * 0.95f
        drawCircle(
            Brush.verticalGradient(
                if (dark) listOf(Color(0xFF14303B), Color(0xFF0D1C24)) else listOf(Color(0xFFDCEEF8), Color(0xFFC3E2F3)),
                startY = center.y - radius, endY = h,
            ),
            radius = radius, center = center, alpha = if (dark) 0.75f else 0.85f,
        )
    }
}
