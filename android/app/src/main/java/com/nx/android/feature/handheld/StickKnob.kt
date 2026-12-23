package com.nx.android.feature.handheld

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.core.design.Detents
import com.nx.android.core.design.GameTint
import com.nx.android.core.design.LocalInks
import com.nx.android.core.design.Wide
import com.nx.android.domain.line.Click
import com.nx.android.domain.line.Stick
import kotlin.math.hypot
import kotlinx.coroutines.launch

/** What the stick says to a screen reader: what a push does, and its four ways. */
internal data class StickWords(val push: String, val next: String, val previous: String, val down: String, val up: String)

/**
 * The one control of the home: a knob in a sunk ring. Slid, it goes through the games as a rotary knob goes through its detents
 * ([Stick]); pushed, it does the next thing for the game under it - [verb] says which. Its face is the game's own colour.
 *
 * @param progress how much of the game is here, drawn round the ring while it is coming
 * @param size the ring's
 */
@Composable
internal fun StickKnob(
    tint: GameTint, icon: ImageVector, verb: String, words: StickWords, progress: (() -> Float?)?,
    onClick: (Click) -> Unit, onPush: () -> Unit, size: Dp, modifier: Modifier = Modifier,
) {
    val inks = LocalInks.current
    val scope = rememberCoroutineScope()
    val stick = remember { Stick() }
    val at = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var held by remember { mutableStateOf(false) }
    var lean by remember { mutableStateOf<Click?>(null) }
    val click by rememberUpdatedState(onClick)
    val push by rememberUpdatedState(onPush)
    val down = animateFloatAsState(if (held) 1f else 0f, Detents.press(), label = "knob")
    // held far out, it goes on by itself
    LaunchedEffect(held) { while (held) withFrameMillis { now -> stick.tick(now)?.let(click) } }
    Box(
        modifier
            .size(size)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val first = awaitFirstDown(requireUnconsumed = false)
                    first.consume()
                    stick.down(first.position.x.toDp().value, first.position.y.toDp().value)
                    held = true
                    var pushed = false
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: break
                        change.consume()
                        // (the lift counts as well: the last of a quick slide comes with it)
                        stick.move(change.position.x.toDp().value, change.position.y.toDp().value).forEach(click)
                        if (!change.pressed) {
                            pushed = stick.up()
                            break
                        }
                        lean = stick.lean
                        if (stick.moved) {
                            // the knob goes with the thumb as far as its ring lets it, and mostly along the way it is counting
                            var by = change.position - first.position
                            by = if (stick.lean?.dy == 0) Offset(by.x, by.y * 0.25f) else Offset(by.x * 0.25f, by.y)
                            val far = hypot(by.x, by.y).coerceAtLeast(1f)
                            val reach = far.coerceAtMost(28.dp.toPx())
                            scope.launch { at.snapTo(by / far * reach) }
                        }
                    }
                    stick.up()
                    held = false
                    lean = null
                    scope.launch { at.animateTo(Offset.Zero, spring(dampingRatio = 0.62f, stiffness = 900f)) }
                    if (pushed) push()
                }
            }
            .clearAndSetSemantics {
                role = Role.Button
                contentDescription = words.push
                onClick { push(); true }
                customActions = listOf(
                    CustomAccessibilityAction(words.next) { click(Click(1, 0)); true },
                    CustomAccessibilityAction(words.previous) { click(Click(-1, 0)); true },
                    CustomAccessibilityAction(words.down) { click(Click(0, 1)); true },
                    CustomAccessibilityAction(words.up) { click(Click(0, -1)); true },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        // the ring: sunk into the shell, its four ways marked, the one the stick leans to lit
        Box(
            Modifier.fillMaxSize().drawBehind {
                val r = this.size.minDimension / 2 - 4.dp.toPx()
                drawCircle(inks.shellLight, r + 1.dp.toPx(), center + Offset(0f, 1.5.dp.toPx()))
                drawCircle(Brush.radialGradient(0f to inks.wellShade, 0.62f to inks.wellShade, 1f to inks.well, center = center - Offset(0f, r * 0.12f), radius = r * 1.1f), r)
                val arrow = Path().apply {
                    val w = 7.5.dp.toPx()
                    val top = center.y - r + 6.dp.toPx()
                    moveTo(center.x, top); lineTo(center.x + w, top + 9.dp.toPx()); lineTo(center.x - w, top + 9.dp.toPx()); close()
                }
                val ways = listOf(Click(0, -1), Click(1, 0), Click(0, 1), Click(-1, 0))
                ways.forEachIndexed { i, way -> rotate(90f * i) { drawPath(arrow, inks.print.copy(alpha = if (lean == way) 1f else 0.42f)) } }
                val part = progress?.invoke()
                if (part != null) {
                    val line = Stroke(5.dp.toPx(), cap = StrokeCap.Butt)
                    val inset = 1.dp.toPx() + line.width / 2
                    val box = Size(this.size.width - inset * 2, this.size.height - inset * 2)
                    drawArc(inks.faint, 0f, 360f, false, Offset(inset, inset), box, style = line)
                    drawArc(inks.print, -90f, 360f * part.coerceIn(0f, 1f), false, Offset(inset, inset), box, style = line)
                }
            },
        )
        Box(
            Modifier
                .size(size * 0.63f)
                .graphicsLayer {
                    translationX = at.value.x
                    translationY = at.value.y
                    val s = 1f - 0.05f * down.value
                    scaleX = s
                    scaleY = s
                }
                .drawBehind {
                    val r = this.size.minDimension / 2
                    // the shade it throws, shorter when it is down
                    val drop = (8f - 5f * down.value).dp.toPx()
                    drawCircle(Brush.radialGradient(0.72f to inks.shade, 1f to Color.Transparent, center = center + Offset(0f, drop), radius = r * 1.16f), r * 1.16f, center + Offset(0f, drop))
                    drawCircle(
                        Brush.radialGradient(0f to lerp(tint.color, Color.White, 0.3f), 0.5f to tint.color, 1f to lerp(tint.color, Color.Black, 0.2f), center = center - Offset(r * 0.26f, r * 0.44f), radius = r * 1.6f), r,
                    )
                    drawCircle(Color.White.copy(alpha = 0.32f), r - 0.75.dp.toPx(), style = Stroke(1.5.dp.toPx()), alpha = 0.7f)
                    drawCircle(tint.ink.copy(alpha = 0.26f), r - 8.dp.toPx(), style = Stroke(1.5.dp.toPx()))
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Icon(icon, null, Modifier.size(30.dp), tint = tint.ink)
                Text(verb, color = tint.ink, style = Wide.label(14.sp, close = verb.length > 7), maxLines = 1, softWrap = false)
            }
        }
    }
}
