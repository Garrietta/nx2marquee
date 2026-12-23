package com.nx.android.feature.look

import androidx.compose.foundation.background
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
                                        AppLook.HANDHELD -> handheld()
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
                                    AppLook.HANDHELD -> R.string.look_handheld_note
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

private fun DrawScope.handheld() {
    val inks = com.nx.android.core.design.Inks.Day
    drawRect(inks.shell)
    block(inks.print, 0f, 0f, 0.1f, 0.6f, 0f)
    block(Color(0xFF0F5E78), 0f, 0f, 0.1f, 0.2f, 0f)
    for (y in listOf(0.07f, 0.35f)) block(inks.well, 0.1f, y, 0.9f, 0.24f, 0f)
    listOf(0xFF0F5E78, 0xFFC8391F, 0xFF3A1E78).forEachIndexed { i, c -> block(Color(c), 0.15f + i * 0.29f, 0.1f, 0.24f, 0.2f, 0.01f) }
    listOf(0xFF2E86AB, 0xFFEE5D8F, 0xFF3E5B2E, 0xFFD08C3A).forEachIndexed { i, c -> block(Color(c), 0.15f + i * 0.23f, 0.41f, 0.18f, 0.17f, 0.01f) }
    block(Color(0xFF0F5E78), 0f, 0.6f, 1f, 0.1f, 0f)
    block(Color.White, 0.06f, 0.63f, 0.5f, 0.04f, 0.01f)
    drawCircle(inks.wellShade, size.width * 0.15f, Offset(size.width * 0.5f, size.height * 0.85f))
    drawCircle(Color(0xFF0F5E78), size.width * 0.095f, Offset(size.width * 0.5f, size.height * 0.85f))
    block(inks.key, 0.1f, 0.8f, 0.17f, 0.1f, 0.04f)
    block(inks.key, 0.73f, 0.8f, 0.17f, 0.1f, 0.04f)
}

private fun DrawScope.spotlight() {
    val ground = Color(0xFF17263F)
    drawRect(Brush.verticalGradient(0f to Color(0xFF4E4A70), 0.5f to Color(0xFFE4785A), 0.78f to ground))
    drawCircle(Color(0xFFFFD79A), size.width * 0.15f, Offset(size.width * 0.66f, size.height * 0.32f))
    drawRect(Brush.verticalGradient(0.4f to ground.copy(alpha = 0f), 0.68f to ground))
    block(Color.White, 0.09f, 0.52f, 0.52f, 0.075f, 0.02f)
    block(Color.White, 0.09f, 0.63f, 0.26f, 0.075f, 0.05f)
    val tiles = listOf(0xFFF4A259, 0xFF2F8F8A, 0xFFC23B3B, 0xFF6A4FA0)
    tiles.forEachIndexed { i, c -> block(Color(c), 0.09f + i * 0.23f, 0.77f, 0.19f, 0.17f, 0.045f) }
}

private fun DrawScope.shelf() {
    drawRect(ShelfRoom.Wall)
    fun plank(y: Float) {
        block(ShelfRoom.Wood, 0f, y, 1f, 0.05f, 0f)
        block(ShelfRoom.WoodEdge, 0f, y + 0.05f, 1f, 0.02f, 0f)
    }
    listOf(0xFFD4000F, 0xFF5B6470).forEachIndexed { i, c -> block(Color(c), 0.07f + i * 0.09f, 0.19f, 0.075f, 0.33f, 0.01f) }
    block(Color(0xFFD4000F), 0.29f, 0.09f, 0.34f, 0.43f, 0.015f)
    block(Color(0xFFF4A259), 0.32f, 0.14f, 0.29f, 0.36f, 0.01f)
    listOf(0xFF4A3F86, 0xFFE9EDF1, 0xFF107C10).forEachIndexed { i, c -> block(Color(c), 0.67f + i * 0.09f, 0.21f, 0.075f, 0.31f, 0.01f) }
    plank(0.52f)
    listOf(0xFF6A4FA0, 0xFFC9CDD6, 0xFF237A75, 0xFFC23B3B).forEachIndexed { i, c -> block(Color(c), 0.07f + i * 0.225f, 0.69f, 0.18f, 0.17f, 0.025f) }
    plank(0.86f)
}

private fun DrawScope.rail() {
    drawRect(Color(0xFFF2F2F2))
    block(NxPalette.SwitchRed, 0.08f, 0.08f, 0.1f, 0.09f, 0.05f)
    listOf(0xFFF4A259, 0xFF2F8F8A, 0xFF6A4FA0).forEachIndexed { i, c ->
        block(Color.White, 0.08f + i * 0.36f, 0.25f, 0.32f, 0.44f, 0.02f)
        block(NxPalette.SwitchRed, 0.08f + i * 0.36f, 0.25f, 0.32f, 0.03f, 0.01f)
        block(Color(c), 0.08f + i * 0.36f, 0.28f, 0.32f, 0.41f, 0.01f)
    }
    for (i in 0..3) drawCircle(Color.White, size.width * 0.06f, Offset(size.width * (0.26f + i * 0.16f), size.height * 0.85f))
}
