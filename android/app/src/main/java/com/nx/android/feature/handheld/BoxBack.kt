package com.nx.android.feature.handheld

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.design.Detents
import com.nx.android.core.design.GameTint
import com.nx.android.core.design.LocalInks
import com.nx.android.core.design.Wide
import com.nx.android.core.design.keyClick
import com.nx.android.core.ui.components.sizeText
import com.nx.android.domain.catalog.GameItem
import com.nx.android.domain.catalog.GameSystems
import com.nx.android.domain.line.LineGame
import com.nx.android.domain.line.LineItem
import com.nx.android.domain.line.Verb
import com.nx.android.domain.look.BoxSize
import com.nx.android.feature.discover.DiscoverViewModel
import com.nx.android.feature.games.GamesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One of the words at the foot of a box's back: what else can be done with the game. */
internal class BackKey(val word: String, val onClick: () -> Unit)

/** How large a game's box can stand in a room of [w] by [h] (its back is read there: a small box stands larger than it is). */
internal fun roomFor(game: LineGame, w: Dp, h: Dp, most: Float = 2.5f): Float {
    val box = mediaOf(game).box
    return minOf(w.value / (box.width + box.depth * BoxSize.TURN), h.value / box.height, most)
}

/** The picked game's box, large, front or back: turned over, it shows what a real box's back does. */
@Composable
internal fun TurningBox(
    game: LineGame, tint: GameTint, turned: Boolean, scale: Float, games: GamesViewModel, shop: DiscoverViewModel, hand: HandState, progress: (LineGame) -> Float?,
    keys: List<BackKey>, played: String, modifier: Modifier = Modifier,
) {
    val inks = LocalInks.current
    val angle = animateFloatAsState(if (turned) 180f else 0f, Detents.turn(), label = "turn")
    val back by remember { derivedStateOf { angle.value > 90f } }
    val box = mediaOf(game).box
    val w = ((box.width + box.depth * BoxSize.TURN) * scale).dp
    val h = (box.height * scale).dp
    Box(
        modifier.size(w, h).graphicsLayer {
            rotationY = angle.value
            cameraDistance = 16f * density
            // it comes a little towards the eye as it turns
            val near = 1f - kotlin.math.abs(angle.value - 90f) / 90f
            scaleX = 1f + 0.05f * near
            scaleY = 1f + 0.05f * near
        },
    ) {
        if (!back) LineBox(game, scale, games, shop, hand, Modifier.light(rememberLight(game, progress), inks))
        else Box(Modifier.graphicsLayer { rotationY = 180f }) { Back(game, tint, games, keys, played, w, h) }
    }
}

/** The back of a box: what the game is, in the box's own colours, and what else can be done with it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Back(game: LineGame, tint: GameTint, games: GamesViewModel, keys: List<BackKey>, played: String, w: Dp, h: Dp) {
    val view = LocalView.current
    val item = (game.item as? LineItem.Mine)?.game
    val info = item?.let { games.infoOf(it) }
    val rom = (item as? GameItem.Rom)?.rom
    // the emulator is asked of Android: not while drawing
    val plays by produceState<String?>(null, rom) {
        value = rom?.let { r -> withContext(Dispatchers.IO) { GameSystems.byId(r.systemId)?.let { games.emulators.choiceFor(it)?.name } } }
    }
    val says = when {
        !info?.synopsis.isNullOrBlank() -> info?.synopsis.orEmpty()
        game.item is LineItem.Server -> game.item.game.summary?.takeIf { it.isNotBlank() } ?: stringResource(R.string.hand_step_get)
        game.item is LineItem.Ported && game.item.game.description.isNotBlank() -> game.item.game.description
        else -> ""
    }
    val step = when (game.verb) {
        Verb.BUILD -> stringResource(R.string.hand_step_build)
        Verb.GET -> stringResource(R.string.hand_step_get)
        Verb.INSTALL -> stringResource(R.string.hand_step_app)
        Verb.LOOK -> if (game.item is LineItem.Ported) stringResource(R.string.hand_need_port, game.item.game.ports.firstOrNull()?.title.orEmpty()) else stringResource(R.string.hand_need_switch)
        else -> ""
    }
    val facts = buildList {
        add(stringResource(R.string.hand_fact_system) to game.system)
        info?.year?.takeIf { it.isNotBlank() }?.let { add(stringResource(R.string.hand_fact_year) to it) }
        info?.genre?.takeIf { it.isNotBlank() }?.let { add(stringResource(R.string.hand_fact_kind) to it) }
        info?.publisher?.takeIf { it.isNotBlank() }?.let { add(stringResource(R.string.hand_fact_by) to it) }
        plays?.let { add(stringResource(R.string.hand_fact_app) to it) }
        if (item != null) add(stringResource(R.string.hand_fact_played) to played)
        (rom?.size ?: sizeOf(game))?.takeIf { it > 0 }?.let { add(stringResource(R.string.hand_fact_size) to sizeText(it)) }
        rom?.let { add(stringResource(R.string.hand_fact_file) to it.name) }
    }
    Column(
        Modifier.size(w, h).clip(RoundedCornerShape(3.dp)).background(tint.color)
            // the light across a printed sheet
            .drawBehind { drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent, Color.Black.copy(alpha = 0.10f)), Offset.Zero, Offset(size.width, size.height))) }
            .padding(start = 14.dp, end = 14.dp, top = 13.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(game.title, color = tint.ink, style = Wide.style(19.sp, 800, 100), maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (step.isNotEmpty()) Text(step, color = tint.ink, fontSize = 14.sp, lineHeight = 18.5.sp, fontWeight = FontWeight.SemiBold)
            if (says.isNotEmpty()) Text(says, color = tint.ink, fontSize = 13.sp, lineHeight = 17.5.sp, fontWeight = FontWeight.Medium)
            Box(Modifier.fillMaxWidth().height(1.5.dp).drawBehind { drawRect(tint.ink.copy(alpha = 0.4f), size = Size(size.width, size.height)) })
            for ((name, value) in facts) Row(Modifier.fillMaxWidth()) {
                Text(name, color = tint.ink.copy(alpha = 0.82f), fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.width(66.dp))
                Text(value, color = tint.ink, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
        }
        if (keys.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            for (key in keys) Box(
                Modifier.height(40.dp).clip(RoundedCornerShape(10.dp)).background(tint.ink.copy(alpha = 0.14f)).clickable(role = Role.Button) { view.keyClick(); key.onClick() }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text(key.word, color = tint.ink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
        }
    }
}
