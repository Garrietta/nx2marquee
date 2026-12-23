package com.nx.android.feature.handheld

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.design.Detents
import com.nx.android.core.design.GameTint
import com.nx.android.core.design.LocalInks
import com.nx.android.core.design.Wide
import com.nx.android.core.design.keyClick
import com.nx.android.core.design.shelfTick
import com.nx.android.domain.line.Line
import com.nx.android.domain.line.Stop
import com.nx.android.feature.look.sideways

/** The bench's part at the spine's foot. */
private val BenchHeight = 56.dp

/**
 * The library's own spine, printed down the side of the screen as a box's is: its stops from top to bottom, the one in sight in the
 * picked game's colour. A tap goes there, and a thumb run down it goes through them all. The bench is at its foot.
 *
 * @param tint the picked game's colour
 * @param mark something on the bench wants the player (the building tools are not ready)
 */
@Composable
internal fun Spine(line: Line, at: Stop?, tint: GameTint, width: Dp, mark: Boolean, onGo: (Stop) -> Unit, onBench: () -> Unit, modifier: Modifier = Modifier) {
    val inks = LocalInks.current
    val view = LocalView.current
    val places = remember(line.stops.map { it.stop }) { mutableStateMapOf<Stop, ClosedFloatingPointRange<Float>>() }
    val go by rememberUpdatedState(onGo)
    Column(modifier.width(width).fillMaxHeight().background(inks.print)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().pointerInput(Unit) {
                var last: Stop? = null
                detectVerticalDragGestures(onDragStart = { last = null }) { change, _ ->
                    val stop = places.entries.firstOrNull { change.position.y in it.value }?.key ?: return@detectVerticalDragGestures
                    if (stop != last) {
                        last = stop
                        view.shelfTick()
                        go(stop)
                    }
                }
            },
        ) {
            for (stop in line.stops) {
                val on = stop.stop == at
                val grow by animateFloatAsState(if (on) 1.5f else 1f, Detents.open(), label = "stop")
                val ground by animateColorAsState(if (on) tint.color else inks.print, Detents.move(), label = "stopGround")
                val ink = if (on) tint.ink else inks.onPrint
                val name = stopName(stop.stop)
                Box(
                    Modifier.weight(grow).fillMaxWidth().background(ground)
                        .onGloballyPositioned { c -> c.positionInParent().y.let { places[stop.stop] = it..(it + c.size.height) } }
                        .clickable(remember { MutableInteractionSource() }, null) { view.keyClick(); go(stop.stop) }
                        .clearAndSetSemantics {
                            role = Role.Tab
                            selected = on
                            contentDescription = if (stop.stop == Stop.NOW) name else "$name, ${stop.count}"
                            onClick { go(stop.stop); true }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(Modifier.sideways(up = true), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(name, color = ink, style = if (on) Wide.style(15.5.sp, 800, 130) else Wide.style(12.5.sp, 700, 100), maxLines = 1, softWrap = false)
                        if (stop.stop != Stop.NOW) Text("${stop.count}", color = ink.copy(alpha = 0.78f), style = Wide.style(11.sp, 600, 90), maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        val bench = stringResource(R.string.hand_bench)
        Box(
            Modifier.fillMaxWidth().height(BenchHeight)
                .drawBehind { drawRect(inks.onPrint.copy(alpha = 0.22f), Offset.Zero, Size(size.width, 1.dp.toPx())) }
                .clickable(role = Role.Button, onClickLabel = bench) { view.keyClick(); onBench() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Handyman, bench, Modifier.size(22.dp), tint = inks.onPrint)
            if (mark) Box(Modifier.align(Alignment.TopEnd).offset((-7).dp, 10.dp).size(9.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color(0xFFFFB02E)))
        }
    }
}
