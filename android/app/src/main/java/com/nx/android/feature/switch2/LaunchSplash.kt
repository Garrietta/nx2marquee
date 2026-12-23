package com.nx.android.feature.switch2

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.theme.NxLook
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.core.ui.theme.ShelfRoom
import com.nx.android.domain.catalog.GameItem
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.look.CoverFace
import com.nx.android.feature.look.ItemBox
import com.nx.android.feature.look.Plank
import com.nx.android.feature.look.StandIn
import com.nx.android.feature.look.Maple
import com.nx.android.feature.look.mediaOf
import com.nx.android.feature.look.plank
import com.nx.android.feature.look.shelfWall
import kotlinx.coroutines.delay

/** How long the launch stays up: about what a game takes to put its own first picture there. */
private const val STAY_MS = 1600

/**
 * The launch: the game that was started, as its look has it, while it starts behind it. Spotlight: its cover with the
 * light on it. Shelf: its box set down on a shelf of its own. Switch 2: its tile on the console's black. A thin bar fills
 * over about a second and a half; Back hides it early. The caller fades it in and out (GamesOverlays).
 */
@Composable
fun SwitchLaunchSplash(viewModel: GamesViewModel, item: GameItem, onDone: () -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val filled = remember(item.key) { Animatable(0f) }
    val arrived = remember(item.key) { Animatable(0f) }
    LaunchedEffect(item.key) { arrived.animateTo(1f, tween(460, easing = FastOutSlowInEasing)) }
    LaunchedEffect(item.key) { filled.animateTo(1f, tween(STAY_MS, easing = LinearEasing)) }
    LaunchedEffect(item.key) {
        delay(STAY_MS.toLong())
        onDone()
    }
    val ground = when {
        NxLook.shelf -> Modifier.shelfWall(ShelfRoom.Niche, ShelfRoom.Plinth)
        NxLook.spotlight -> Modifier.background(Brush.radialGradient(listOf(NxPalette.Surface, NxPalette.Background)))
        else -> Modifier.background(Color.Black)
    }
    BoxWithConstraints(Modifier.fillMaxSize().then(ground), contentAlignment = Alignment.Center) {
        val box = mediaOf(item).box
        val tall = minOf(maxHeight * 0.46f, 380.dp)
        // at one scale for every game, as on its shelf
        val scale = minOf(tall.value / 190f, maxWidth.value * 0.8f / box.across)
        val room = maxWidth
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(26.dp)) {
            if (NxLook.shelf) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.fillMaxWidth().height(Plank).plank(Maple.board(), 420f))
                Box(
                    Modifier.offset(y = StandIn - Plank).graphicsLayer {
                        // set down from a hand's breadth above
                        translationY = (arrived.value - 1f) * 46.dp.toPx()
                        alpha = (arrived.value * 2f).coerceAtMost(1f)
                    },
                ) { ItemBox(viewModel, item, scale, px = 1100) }
            } else {
                val shape = if (NxLook.spotlight) (box.width / box.height).coerceIn(0.6f, 1.45f) else 1f
                val h = if (NxLook.spotlight) minOf(tall, room * 0.72f / shape) else 168.dp
                val w = h * shape
                Box(
                    Modifier
                        .graphicsLayer { val s = 0.9f + 0.1f * arrived.value; scaleX = s; scaleY = s; alpha = (arrived.value * 2f).coerceAtMost(1f) }
                        .size(w, h).clip(RoundedCornerShape(if (NxLook.spotlight) 8.dp else 18.dp)).background(NxPalette.Surface),
                ) { CoverFace(viewModel, item, w, h) }
            }
            Text(
                item.title, color = Color.White, fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 32.dp).widthIn(max = 460.dp),
            )
            Text(stringResource(R.string.home_launching), color = Color.White.copy(alpha = 0.76f), fontSize = 15.sp, modifier = Modifier.offset(y = (-16).dp))
        }
        val line = if (NxLook.shelf) ShelfRoom.Lamp else Color.White
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp).size(width = minOf(room * 0.5f, 260.dp), height = 3.dp).drawBehind {
                val round = CornerRadius(size.height / 2)
                drawRoundRect(line.copy(alpha = 0.22f), cornerRadius = round)
                drawRoundRect(line, size = Size(size.width * filled.value, size.height), cornerRadius = round)
            },
        )
    }
}
