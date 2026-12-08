package com.nx.android.feature.switch2

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.components.CoverImage
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.nav.NavKey
import com.nx.android.core.ui.nav.OnNavKey
import com.nx.android.core.ui.theme.GlassSheet
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.domain.catalog.GameSystems
import com.nx.android.feature.games.GameItem
import com.nx.android.feature.games.GamesViewModel
import kotlinx.coroutines.delay

/** The Switch 2 case's footprint: 104 × 170 mm, about 1:1.63. The cards keep it in both postures. */
private const val CARD_RATIO = 170f / 104f

/**
 * The Switch home's game rail: the player's games as game-box cards, most-recent first, in the
 * physical case's ratio.
 *
 * The rail turns with the window, the way the box turns: upright, a vertical scroll of WIDE cards
 * (the box on its side, its art turned with it); on its side, a horizontal scroll of TALL cards.
 * The focused card is the hero — 1.065× with a slow-pulsing cyan ring and its title above the
 * card's top-left edge. A tap launches; a long press opens the options. The last card is always
 * "All Ports", the whole library.
 */
@Composable
fun SwitchRail(
    viewModel: GamesViewModel,
    focusedIndex: Int,
    onFocusChange: (Int) -> Unit,
    railFocused: Boolean,
    onLaunch: (GameItem) -> Unit,
    onOpenPorts: () -> Unit,
) {
    val ctx = LocalContext.current
    val layout = LocalWindowLayout.current
    val portrait = layout.portrait
    val entries = RecentPlays.entries(ctx, viewModel.items)
    val focusIdx = focusedIndex.coerceIn(0, (entries.size - 1).coerceAtLeast(0))
    val listState = rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val titleH = 24.dp
        val gap = if (portrait) 16.dp else 20.dp
        val cardW: Dp
        val cardH: Dp
        if (portrait) {
            // smaller, centered with margins — the next cards peek below
            cardW = maxWidth * 0.78f
            cardH = cardW * (104f / 170f)
        } else {
            // much larger, near the full height of the tile area — about three across
            cardH = maxHeight - titleH - 12.dp
            cardW = cardH * CARD_RATIO
        }
        // the focused card sits in the middle of the rail, the way the Switch centers its hero
        val itemMain = if (portrait) titleH + cardH + gap else cardW + gap
        val viewportMain = if (portrait) maxHeight else maxWidth
        val centerOffsetPx = with(density) {
            if (viewportMain > itemMain) -((viewportMain - itemMain).toPx() / 2).toInt() else 0
        }
        LaunchedEffect(focusIdx, entries.size) {
            listState.animateScrollToItem(focusIdx, scrollOffset = centerOffsetPx)
        }
        // the gamepad's Confirm launches the focused card (the shell's arrow handler moves the
        // focus; the launch lives here, where the rail is)
        OnNavKey(enabled = railFocused) { key ->
            if (key == NavKey.Confirm) {
                when (val entry = entries.getOrNull(focusIdx)) {
                    is RecentPlays.RailEntry.Game -> onLaunch(entry.item)
                    RecentPlays.RailEntry.AllPorts -> onOpenPorts()
                    null -> {}
                }
            }
        }
        val keyOf: (RecentPlays.RailEntry) -> String = { entry ->
            when (entry) {
                is RecentPlays.RailEntry.Game -> entry.item.key
                RecentPlays.RailEntry.AllPorts -> "all-ports"
            }
        }
        if (portrait) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                itemsIndexed(entries, key = { _, entry -> keyOf(entry) }) { index, entry ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        when (entry) {
                            is RecentPlays.RailEntry.Game -> GameBoxFrame(
                                title = entry.item.title, focused = railFocused && index == focusIdx,
                                cardW = cardW, cardH = cardH, portrait = true,
                                onClick = { onFocusChange(index); onLaunch(entry.item) },
                                onLongClick = { onFocusChange(index); viewModel.optionsKey = entry.item.key },
                            ) { GameBoxArt(viewModel, entry.item, portrait = true) }
                            RecentPlays.RailEntry.AllPorts -> GameBoxFrame(
                                title = stringResource(R.string.home_all_ports),
                                focused = railFocused && index == focusIdx,
                                cardW = cardW, cardH = cardH, portrait = true,
                                onClick = { onFocusChange(index); onOpenPorts() },
                                onLongClick = null,
                            ) { AllPortsArt() }
                        }
                    }
                }
            }
        } else {
            LazyRow(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                itemsIndexed(entries, key = { _, entry -> keyOf(entry) }) { index, entry ->
                    when (entry) {
                        is RecentPlays.RailEntry.Game -> GameBoxFrame(
                            title = entry.item.title, focused = railFocused && index == focusIdx,
                            cardW = cardW, cardH = cardH, portrait = false,
                            onClick = { onFocusChange(index); onLaunch(entry.item) },
                            onLongClick = { onFocusChange(index); viewModel.optionsKey = entry.item.key },
                        ) { GameBoxArt(viewModel, entry.item, portrait = false) }
                        RecentPlays.RailEntry.AllPorts -> GameBoxFrame(
                            title = stringResource(R.string.home_all_ports),
                            focused = railFocused && index == focusIdx,
                            cardW = cardW, cardH = cardH, portrait = false,
                            onClick = { onFocusChange(index); onOpenPorts() },
                            onLongClick = null,
                        ) { AllPortsArt() }
                    }
                }
            }
        }
    }
}

/**
 * One rail item: the title above the card (only while focused, its space always reserved so the
 * rail never shifts) and the card itself — scaled up with a pulsing cyan ring while focused.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GameBoxFrame(
    title: String,
    focused: Boolean,
    cardW: Dp,
    cardH: Dp,
    portrait: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    content: @Composable BoxScope.() -> Unit,
) {
    val scale by animateFloatAsState(
        if (focused) 1.065f else 1f,
        tween(180, easing = FastOutSlowInEasing),
        label = "focusScale",
    )
    val pulse = focusPulseAlpha(focused)
    val corner = cardW * 0.025f
    val ringColor = if (focused) NxPalette.FocusCyan.copy(alpha = pulse) else Color.Transparent
    Column {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = if (portrait) 16.sp else 19.sp,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(cardW).height(24.dp).alpha(if (focused) 1f else 0f),
        )
        Box(
            Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
                .padding(4.dp)
                .border(3.dp, ringColor, RoundedCornerShape(corner + 4.dp)),
        ) {
            Box(
                Modifier.width(cardW).height(cardH).clip(RoundedCornerShape(corner))
                    .background(NxPalette.Surface)
                    .combinedClickable(onClick = onClick, onLongClick = onLongClick),
                content = content,
            )
        }
    }
}

/** The focus ring's slow pulse; still when the card is not focused. */
@Composable
private fun focusPulseAlpha(focused: Boolean): Float {
    if (!focused) return 1f
    val transition = rememberInfiniteTransition(label = "focusPulse")
    return transition.animateFloat(
        0.55f, 1f,
        infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "pulse",
    ).value
}

/** A game's box art, with the Switch's red banner — the box's left edge upright, its top on its side. */
@Composable
private fun BoxScope.GameBoxArt(viewModel: GamesViewModel, item: GameItem, portrait: Boolean) {
    val info = viewModel.infoOf(item)
    CoverImage(
        info?.art,
        Modifier.fillMaxSize().graphicsLayer {
            if (portrait) {
                // the art turns with the box: a quarter turn, scaled so the turned art still covers
                rotationZ = 90f
                scaleX = CARD_RATIO
                scaleY = CARD_RATIO
            }
        },
    ) {
        // no cover yet: the system and the title, upright, over the card's ground
        Column(
            Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                railGroupName(item), color = NxPalette.Brand, fontSize = 12.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                item.title, color = MaterialTheme.colorScheme.onBackground, fontSize = 13.sp,
                textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
        }
    }
    if (portrait) {
        Box(Modifier.align(Alignment.CenterStart).width(10.dp).fillMaxHeight().background(NxPalette.SwitchRed))
    } else {
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(10.dp).background(NxPalette.SwitchRed))
    }
}

/** The trailing "All Ports" card: a grid icon and the label, on the card's ground. */
@Composable
private fun BoxScope.AllPortsArt() {
    Column(
        Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Filled.GridView, stringResource(R.string.home_all_ports),
            Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.home_all_ports),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}

/** A game's short platform name for its card and its options. */
private fun railGroupName(item: GameItem): String = when (item) {
    is GameItem.Built -> "nx2arm"
    is GameItem.Rom -> GameSystems.byId(item.rom.systemId)?.name ?: item.rom.systemId
    is GameItem.App -> "Android"
    is GameItem.Ported -> item.game.platform
}

/**
 * The long-press options for a game: Play, Details, On Discover (a port), Remove from Home.
 * Removing takes the game off the home rail only — it stays in Ports.
 */
@Composable
fun SwitchOptionsPopup(
    item: GameItem,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onDetails: () -> Unit,
    onOpenOnDiscover: () -> Unit,
    onRemoveFromHome: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        GlassSheet(
            Modifier.fillMaxWidth(0.92f).widthIn(max = 440.dp).padding(bottom = 24.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
            alpha = 0.96f,
        ) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(railGroupName(item), color = NxPalette.Brand, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                if (item !is GameItem.Built) {
                    OptionRow(Icons.Filled.PlayArrow, stringResource(R.string.games_play), onPlay)
                }
                OptionRow(Icons.Filled.Info, stringResource(R.string.ui_nav_details), onDetails)
                if (item is GameItem.Ported) {
                    OptionRow(Icons.Filled.TravelExplore, stringResource(R.string.games_on_discover), onOpenOnDiscover)
                }
                OptionRow(Icons.Filled.RemoveCircleOutline, stringResource(R.string.home_remove_from_home), onRemoveFromHome)
            }
        }
    }
}

@Composable
private fun OptionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onBackground)
        Text(label, style = MaterialTheme.typography.titleMedium)
    }
}

/**
 * The launch splash: the game's art full-screen under a scrim, its title, and a bar that fills
 * over about a second and a half while the game starts behind it. Back hides it early.
 */
@Composable
fun SwitchLaunchSplash(item: GameItem, artPath: String?, onDone: () -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var target by remember { mutableFloatStateOf(0f) }
    val progress by animateFloatAsState(target, tween(1600, easing = LinearEasing), label = "launch")
    LaunchedEffect(item.key) {
        target = 1f
        delay(1600)
        onDone()
    }
    Box(Modifier.fillMaxSize().background(NxPalette.Background)) {
        artPath?.let { CoverImage(it, Modifier.fillMaxSize()) {} }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                item.title, style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.home_launching), color = Color.White.copy(alpha = 0.8f))
            Spacer(Modifier.height(20.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth(0.6f),
                color = NxPalette.FocusCyan,
                trackColor = Color.White.copy(alpha = 0.25f),
            )
        }
    }
}
