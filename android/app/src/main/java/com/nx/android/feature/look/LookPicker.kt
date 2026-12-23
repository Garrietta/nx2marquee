package com.nx.android.feature.look

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.core.ui.theme.ShelfRoom
import com.nx.android.core.ui.theme.lookFont
import com.nx.android.domain.look.AppLook
import com.nx.android.feature.switch2.switchTap

/** Settings > Look: each look as a small drawing of its home with its name in its own type; a tap puts it on. */
@Composable
fun LookPicker(look: AppLook, onLook: (AppLook) -> Unit) {
    val view = LocalView.current
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp)) {
        val across = if (maxWidth < 420.dp) 2 else 3
        val gap = 14.dp
        val cell = (maxWidth - gap * (across - 1)) / across
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            for (line in AppLook.entries.chunked(across)) Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (l in line) {
                    val on = l == look
                    val shape = RoundedCornerShape(16.dp)
                    Column(
                        Modifier.width(cell).clip(shape).clickable(role = Role.RadioButton) { view.switchTap(); onLook(l) }.semantics { selected = on },
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(0.92f)
                                .border(if (on) 3.dp else 1.dp, if (on) NxPalette.Accent else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.18f), shape)
                                .padding(6.dp).clip(RoundedCornerShape(11.dp)),
                        ) {
                            Box(
                                Modifier.fillMaxSize().drawBehind {
                                    when (l) {
                                        AppLook.SPOTLIGHT -> spotlight()
                                        AppLook.SHELF -> shelf()
                                        AppLook.SWITCH2 -> rail()
                                    }
                                },
                            )
                        }
                        Text(
                            lookName(l), fontFamily = lookFont(l), fontSize = 17.sp, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                        )
                        Text(
                            stringResource(
                                when (l) {
                                    AppLook.SPOTLIGHT -> R.string.look_spotlight_note
                                    AppLook.SHELF -> R.string.look_shelf_note
                                    AppLook.SWITCH2 -> R.string.look_switch2_note
                                },
                            ),
                            fontSize = 13.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.block(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float) =
    drawRoundRect(color, Offset(size.width * x, size.height * y), Size(size.width * w, size.height * h), CornerRadius(size.width * r))

private fun DrawScope.spotlight() {
    val ground = Color(0xFF07252E)
    drawRect(ground)
    // the art, whole and lit
    drawRect(Brush.verticalGradient(0f to Color(0xFF0D3B4C), 1f to Color(0xFF0F6A78), endY = size.height * 0.56f), size = Size(size.width, size.height * 0.56f))
    drawCircle(Color(0xFFE9B64A), size.width * 0.13f, Offset(size.width * 0.70f, size.height * 0.20f))
    block(Color(0xFF37B3AC), 0f, 0.33f, 1f, 0.09f, 0f)
    block(Color(0xFFEFE8D2), 0f, 0.44f, 1f, 0.05f, 0f)
    drawRect(Brush.verticalGradient(0f to ground.copy(alpha = 0f), 1f to ground, startY = size.height * 0.36f, endY = size.height * 0.56f), Offset(0f, size.height * 0.36f), Size(size.width, size.height * 0.21f))
    block(Color.White, 0.08f, 0.55f, 0.46f, 0.045f, 0.02f)
    block(Color.White, 0.08f, 0.63f, 0.66f, 0.085f, 0.05f)
    drawCircle(Color.White.copy(alpha = 0.25f), size.width * 0.045f, Offset(size.width * 0.83f, size.height * 0.672f))
    // the strip: covers in their own shapes, the picked one in the light
    var x = 0.08f
    for ((i, c) in listOf(0xFF0F6A78, 0xFFC4402A, 0xFF4A2A86, 0xFF5E9A3C, 0xFFB8791F).withIndex()) {
        val w = floatArrayOf(0.15f, 0.2f, 0.09f, 0.15f, 0.2f)[i]
        val h = if (i == 0) 0.15f else 0.12f
        if (i == 0) block(Color.White, x - 0.01f, 0.90f - h - 0.01f, w + 0.02f, h + 0.02f, 0.02f)
        block(Color(c), x, 0.90f - h, w, h, 0.014f)
        x += w + 0.035f
    }
    block(Color.White, 0.10f, 0.945f, 0.1f, 0.012f, 0.01f)
}

private fun DrawScope.shelf() {
    drawRect(Brush.verticalGradient(listOf(ShelfRoom.WallLight, ShelfRoom.WallDeep)))
    fun lamp(y: Float) {
        drawRect(
            Brush.verticalGradient(listOf(ShelfRoom.LampGlow.copy(alpha = 0.5f), ShelfRoom.LampGlow.copy(alpha = 0f)), startY = size.height * y, endY = size.height * (y + 0.16f)),
            Offset(0f, size.height * y), Size(size.width, size.height * 0.16f),
        )
        block(ShelfRoom.Lamp, 0.04f, y, 0.92f, 0.012f, 0.01f)
    }
    fun wood(y: Float, h: Float) {
        block(ShelfRoom.Wood, 0f, y, 1f, h, 0f)
        block(ShelfRoom.WoodEdge, 0f, y + h - 0.012f, 1f, 0.012f, 0f)
    }
    lamp(0.05f)
    listOf(0xFFC4402A, 0xFF1D5A3B).forEachIndexed { i, c -> block(Color(c), 0.07f + i * 0.095f, 0.21f, 0.08f, 0.25f, 0.01f) }
    block(Color(0xFF2E1A5C), 0.28f, 0.12f, 0.05f, 0.34f, 0.01f)
    block(Color(0xFF4A2A86), 0.32f, 0.12f, 0.26f, 0.34f, 0.01f)
    block(Color(0xFFE6417F), 0.32f, 0.33f, 0.26f, 0.13f, 0.01f)
    listOf(0xFF4C5E22, 0xFF6A3B86, 0xFFA51F33, 0xFF14535F).forEachIndexed { i, c -> block(Color(c), 0.64f + i * 0.09f, 0.22f, 0.075f, 0.24f, 0.01f) }
    // the drawer: the picked game's card, Play and the knob
    wood(0.45f, 0.2f)
    block(ShelfRoom.Paper, 0.06f, 0.51f, 0.46f, 0.09f, 0.015f)
    block(ShelfRoom.Ink, 0.09f, 0.54f, 0.28f, 0.025f, 0.01f)
    block(ShelfRoom.Yellow, 0.57f, 0.51f, 0.22f, 0.09f, 0.025f)
    drawCircle(ShelfRoom.Brass, size.width * 0.05f, Offset(size.width * 0.88f, size.height * 0.555f))
    lamp(0.70f)
    block(Color(0xFF14535F), 0.07f, 0.76f, 0.17f, 0.15f, 0.01f)
    listOf(0xFFB8791F, 0xFFE07A9A, 0xFF4C5E22, 0xFFA51F33, 0xFF6A3B86, 0xFF1C3E7A).forEachIndexed { i, c -> block(Color(c), 0.28f + i * 0.075f, 0.76f, 0.062f, 0.15f, 0.008f) }
    wood(0.90f, 0.05f)
    block(ShelfRoom.Plinth, 0f, 0.955f, 1f, 0.045f, 0f)
}

private fun DrawScope.rail() {
    drawRect(Color(0xFFEDEDEE))
    drawCircle(NxPalette.SwitchRed, size.width * 0.045f, Offset(size.width * 0.12f, size.height * 0.07f))
    // the picked row, in the console's ring
    val ring = Brush.linearGradient(listOf(Color(0xFFFF7A4A), Color(0xFFFF5AC8), Color(0xFF5B7BFF), Color(0xFF18C8FF)))
    drawRoundRect(ring, Offset(size.width * 0.05f, size.height * 0.14f), Size(size.width * 0.46f, size.width * 0.46f), CornerRadius(size.width * 0.065f))
    drawRoundRect(Color(0xFFEDEDEE), Offset(size.width * 0.063f, size.height * 0.14f + size.width * 0.013f), Size(size.width * 0.434f, size.width * 0.434f), CornerRadius(size.width * 0.055f))
    drawRoundRect(Color(0xFF0F6A78), Offset(size.width * 0.075f, size.height * 0.14f + size.width * 0.025f), Size(size.width * 0.41f, size.width * 0.41f), CornerRadius(size.width * 0.045f))
    drawCircle(Color(0xFFE9B64A), size.width * 0.06f, Offset(size.width * 0.37f, size.height * 0.26f))
    block(Color(0xFF6A4FA0), 0.57f, 0.16f, 0.2f, 0.035f, 0.01f)
    block(Color(0xFF0878B0), 0.57f, 0.22f, 0.34f, 0.04f, 0.015f)
    block(NxPalette.SwitchRed, 0.57f, 0.42f, 0.36f, 0.075f, 0.05f)
    block(Color.White, 0.57f, 0.51f, 0.36f, 0.06f, 0.05f)
    listOf(0xFFC4402A, 0xFF4A2A86).forEachIndexed { i, c ->
        val y = 0.62f + i * 0.22f
        block(Color(c), 0.075f, y, 0.2f, 0.184f, 0.03f)
        block(Color(0xFF8A8A8E), 0.33f, y + 0.045f, 0.16f, 0.03f, 0.01f)
        block(Color(0xFF1E1E20), 0.33f, y + 0.095f, 0.42f, 0.035f, 0.015f)
    }
    drawRect(Color(0xFFFAFAFB), Offset(0f, size.height * 0.87f), Size(size.width, size.height * 0.13f))
    for ((i, c) in listOf(0xFFF5A524, 0xFFE60012, 0xFF2D8CF0, 0xFF2B2B2E).withIndex()) {
        val at = Offset(size.width * (0.2f + i * 0.2f), size.height * 0.935f)
        drawCircle(Color(0xFFE3E3E6), size.width * 0.052f, at)
        drawCircle(Color(c), size.width * 0.022f, at)
    }
}
