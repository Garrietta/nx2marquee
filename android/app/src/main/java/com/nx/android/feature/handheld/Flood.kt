package com.nx.android.feature.handheld

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.nx.android.core.design.GameTint
import com.nx.android.core.design.PlateText
import com.nx.android.domain.line.LineGame
import kotlin.math.hypot
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A game starting: its colour runs out from under the thumb over the whole screen, and its title stands on it until the game's own
 * screen covers it. The game is started while the colour runs ([onStart]), so the drawing costs the player no time.
 *
 * @param from where the push was given, on the screen
 * @param refused counts what the app had to say instead of starting a game: one more, and there is nothing to wait for
 * @param onDone nothing came to cover it (the emulator said no, or the player came back)
 */
@Composable
internal fun Flood(game: LineGame, tint: GameTint, from: Offset, refused: Int, onStart: () -> Unit, onDone: () -> Unit) {
    val run = remember(game.key) { Animatable(0f) }
    val title = remember(game.key) { Animatable(0f) }
    var gone by remember(game.key) { mutableStateOf(false) }
    val said by rememberUpdatedState(refused)
    val before = remember(game.key) { refused }
    LaunchedEffect(game.key) { run.animateTo(1f, tween(400, easing = CubicBezierEasing(0.5f, 0f, 0.2f, 1f))) }
    LaunchedEffect(game.key) {
        delay(140)
        onStart()
        title.animateTo(1f, tween(240))
        withTimeoutOrNull(2_600) { snapshotFlow { said }.first { it != before } }
        gone = true
        title.animateTo(0f, tween(180))
        onDone()
    }
    Box(
        Modifier.fillMaxSize()
            // nothing under it is touched while it is up
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            .graphicsLayer { alpha = if (gone) title.value else 1f }
            .drawBehind {
                val far = maxOf(hypot(from.x, from.y), hypot(size.width - from.x, from.y), hypot(from.x, size.height - from.y), hypot(size.width - from.x, size.height - from.y))
                drawCircle(tint.color, far * run.value, from)
            },
        contentAlignment = Alignment.Center,
    ) {
        PlateText(game.title, tint.ink, 42.dp, Modifier.fillMaxWidth().padding(horizontal = 28.dp).graphicsLayer { alpha = title.value; translationY = (1f - title.value) * 14.dp.toPx() })
    }
}
