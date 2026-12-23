package com.nx.android.core.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** How far a key goes down, and how much of its side is seen. */
private val Travel = 3.dp
private val Side = 4.dp

/** A long groove from one side of the screen to the other: shaded under its upper edge, the shell's light on its lower one. */
fun Modifier.groove(inks: Inks): Modifier = drawBehind {
    val deep = 16.dp.toPx().coerceAtMost(size.height)
    drawRect(inks.well)
    drawRect(Brush.verticalGradient(listOf(inks.wellShade, inks.well), endY = deep), size = Size(size.width, deep))
    val lip = 2.dp.toPx()
    drawRect(inks.shellLight, Offset(0f, size.height - lip), Size(size.width, lip))
}

/** A sunk plate with round corners: it holds keys, rows or a round control. */
fun Modifier.well(inks: Inks, corner: Dp): Modifier = drawBehind {
    val r = CornerRadius(corner.toPx())
    drawRoundRect(inks.well, cornerRadius = r)
    drawRoundRect(
        Brush.verticalGradient(0f to inks.wellShade.copy(alpha = 0.9f), 1f to inks.wellShade.copy(alpha = 0f), endY = 22.dp.toPx().coerceAtMost(size.height)),
        cornerRadius = r,
    )
    drawRoundRect(inks.shellLight.copy(alpha = 0.7f), Offset(0f, 1.dp.toPx()), size, r, Stroke(1.dp.toPx()), alpha = 0.6f)
}

/** A key's face and its side, [down] of the way pressed (0 to 1). */
fun Modifier.keyFace(inks: Inks, corner: Dp, down: () -> Float, face: Color = inks.key, side: Color = inks.keySide): Modifier = drawBehind {
    // (a key of a choice that is not the chosen one lies flat in its well)
    if (face.alpha == 0f) return@drawBehind
    val r = CornerRadius(corner.toPx())
    val s = Side.toPx()
    val h = size.height - s
    drawRoundRect(side, Offset(0f, s), Size(size.width, h), r)
    val y = Travel.toPx() * down()
    drawRoundRect(face, Offset(0f, y), Size(size.width, h), r)
    val line = 1.dp.toPx()
    drawRoundRect(
        Brush.verticalGradient(listOf(inks.keyLight, inks.keyLight.copy(alpha = 0f)), startY = y, endY = y + h * 0.5f),
        Offset(line / 2, y + line / 2), Size(size.width - line, h - line), r, style = Stroke(line),
    )
}

/**
 * A key: it stands up from the shell and goes down under the thumb. [content] goes down with it.
 *
 * @param held it stays down (what it opened is open)
 * @param enabled a key that leads nowhere lies flat in the shell
 */
@Composable
fun HandKey(
    label: String, onClick: () -> Unit, modifier: Modifier = Modifier, corner: Dp = 18.dp, held: Boolean = false, enabled: Boolean = true,
    face: Color? = null, side: Color? = null, content: @Composable BoxScope.() -> Unit,
) {
    val inks = LocalInks.current
    val view = LocalView.current
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val down by animateFloatAsState(if (pressed || held) 1f else 0f, Detents.press(), label = "key")
    Box(
        modifier
            .then(if (enabled) Modifier.keyFace(inks, corner, { down }, face ?: inks.key, side ?: inks.keySide) else Modifier)
            .clickable(touch, null, enabled = enabled, onClickLabel = label, role = Role.Button) { view.keyClick(); onClick() }
            .padding(bottom = Side)
            .offset { IntOffset(0, (Travel.toPx() * down).toInt()) },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** What a key says: an icon over a word. */
@Composable
fun KeyLabel(icon: ImageVector, word: String, color: Color = LocalInks.current.print) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Icon(icon, null, Modifier.size(23.dp), tint = color)
        Text(word, color = color, style = Wide.style(12.5.sp, 700, 100), maxLines = 1, softWrap = false)
    }
}
