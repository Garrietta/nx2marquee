package com.nx.android.feature.handheld

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.design.Detents
import com.nx.android.core.design.GameTint
import com.nx.android.core.design.HandKey
import com.nx.android.core.design.KeyLabel
import com.nx.android.core.design.LocalInks
import com.nx.android.core.design.PlateText
import com.nx.android.core.design.Wide
import com.nx.android.domain.line.Click
import com.nx.android.domain.line.LineGame

/*
 * The part of the home under the thumb: the picked game's title on a plate of its own colour, as its spine would read lying on its
 * side, the one line of facts, and the stick between its two keys.
 */

/** The title plate. The title rolls the way the stick went; the plate takes the next game's colour as it does. */
@Composable
internal fun TitlePlate(game: LineGame?, tint: GameTint, moved: Moved, height: Dp, modifier: Modifier = Modifier) {
    val ground by animateColorAsState(tint.color, Detents.move(), label = "plate")
    Row(
        modifier.fillMaxWidth().height(height).background(ground).padding(horizontal = 16.dp).clipToBounds()
            .clearAndSetSemantics {
                // said as the stick moves: the shelves themselves are out of the way of a screen reader's focus then
                liveRegion = LiveRegionMode.Polite
                contentDescription = game?.let { "${it.title}, ${it.system}" }.orEmpty()
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AnimatedContent(
            targetState = game?.let { it.key to it.title },
            transitionSpec = {
                val way = if (moved.dy != 0) moved.dy else moved.dx
                if (moved.dy != 0) {
                    slideInVertically(Detents.move()) { it * way / 2 } + fadeIn(tween(Detents.PRESS)) togetherWith slideOutVertically(Detents.move()) { -it * way / 2 } + fadeOut(tween(Detents.PRESS)) using SizeTransform(clip = false)
                } else fadeIn(tween(Detents.PRESS)) togetherWith fadeOut(tween(Detents.PRESS / 2)) using SizeTransform(clip = false)
            },
            contentKey = { it?.first },
            label = "title",
            modifier = Modifier.weight(1f).fillMaxHeight(),
            contentAlignment = Alignment.CenterStart,
        ) { shown -> Box(Modifier.fillMaxHeight().fillMaxWidth(), contentAlignment = Alignment.CenterStart) { if (shown != null) PlateText(shown.second, tint.ink, 24.dp, Modifier.fillMaxWidth()) } }
        if (game != null) Text(mediaOf(game).code, color = tint.ink.copy(alpha = 0.86f), style = Wide.style(12.sp, 800, 120), maxLines = 1, softWrap = false)
    }
}

/** The line of facts: the first is the one that matters before the push. */
@Composable
internal fun Facts(facts: List<String>, modifier: Modifier = Modifier) {
    val inks = LocalInks.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        facts.forEachIndexed { i, fact ->
            Text(
                fact, color = if (i == 0) inks.print else inks.soft, fontSize = 13.5.sp, lineHeight = 17.sp, fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = if (i == 0) Modifier.weight(1f, fill = false) else Modifier,
            )
        }
    }
}

/** The stick between its two keys. */
@Composable
internal fun Controls(
    game: LineGame?, tint: GameTint, progress: (() -> Float?)?, turned: Boolean, stick: Dp, key: Dp,
    onClick: (Click) -> Unit, onPush: () -> Unit, onFind: () -> Unit, onTurn: () -> Unit, modifier: Modifier = Modifier,
) {
    val verb = game?.let { verbWord(it.verb) }.orEmpty()
    val words = StickWords(
        push = if (game == null) "" else stringResource(R.string.hand_push_word, verb, game.title),
        next = stringResource(R.string.hand_next), previous = stringResource(R.string.hand_previous),
        down = stringResource(R.string.hand_down), up = stringResource(R.string.hand_up),
    )
    val find = stringResource(R.string.hand_find)
    val turn = stringResource(if (turned) R.string.hand_turn_back else R.string.hand_turn)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        HandKey(find, onFind, Modifier.size(key, 66.dp)) { KeyLabel(Icons.Filled.Search, find) }
        StickKnob(
            tint, game?.let { verbIcon(it.verb) } ?: Icons.Filled.Search, verb, words, progress, onClick, onPush, stick,
        )
        HandKey(turn, onTurn, Modifier.size(key, 66.dp), held = turned, enabled = game != null) {
            KeyLabel(if (turned) Icons.AutoMirrored.Filled.Undo else Icons.Filled.FlipCameraAndroid, turn)
        }
    }
}

/** What a gamepad's buttons do here, in the stick's place while one is in the player's hands. */
@Composable
internal fun PadHints(verb: String, turned: Boolean, modifier: Modifier = Modifier) {
    val inks = LocalInks.current
    val hints = listOf(
        listOf("A") to verb, listOf("Y") to stringResource(if (turned) R.string.hand_turn_back else R.string.hand_turn),
        listOf("X") to stringResource(R.string.hand_find), listOf("L", "R") to stringResource(R.string.hand_pad_stops),
    )
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        for ((caps, word) in hints) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (cap in caps) Box(Modifier.size(23.dp).clip(CircleShape).background(inks.print), contentAlignment = Alignment.Center) {
                Text(cap, color = inks.onPrint, style = Wide.style(12.sp, 800, 100), maxLines = 1)
            }
            Text(word, color = inks.print, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

/** The deck's own edge: the shell's light along it, and the shade it throws on the shelves beside it. */
internal fun Modifier.deckEdge(light: Color, shade: Color, side: Boolean, left: Boolean): Modifier = drawBehind {
    val deep = 14.dp.toPx()
    val line = 1.dp.toPx()
    if (!side) {
        drawRect(Brush.verticalGradient(listOf(shade.copy(alpha = 0f), shade), startY = -deep, endY = 0f), Offset(0f, -deep), Size(size.width, deep), alpha = 0.55f)
        drawRect(light, size = Size(size.width, line))
    } else if (left) {
        drawRect(Brush.horizontalGradient(listOf(shade, shade.copy(alpha = 0f)), startX = size.width, endX = size.width + deep), Offset(size.width, 0f), Size(deep, size.height), alpha = 0.55f)
        drawRect(light, Offset(size.width - line, 0f), Size(line, size.height))
    } else {
        drawRect(Brush.horizontalGradient(listOf(shade.copy(alpha = 0f), shade), startX = -deep, endX = 0f), Offset(-deep, 0f), Size(deep, size.height), alpha = 0.55f)
        drawRect(light, size = Size(line, size.height))
    }
}
