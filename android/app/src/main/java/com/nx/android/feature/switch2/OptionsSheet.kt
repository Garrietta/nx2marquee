package com.nx.android.feature.switch2

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.nav.NavKey
import com.nx.android.core.ui.nav.OnNavKey
import com.nx.android.core.ui.nav.UiInput
import com.nx.android.core.ui.theme.NxLook
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.core.ui.theme.ShelfRoom
import com.nx.android.domain.catalog.GameItem
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.look.CoverFace
import com.nx.android.feature.look.GameTile
import com.nx.android.feature.look.Maple
import com.nx.android.feature.look.TILE_CORNER
import com.nx.android.feature.look.gameLine
import com.nx.android.feature.look.mapleChip
import com.nx.android.feature.look.mediaOf

/** A sheet's paper and ink in the look that is on. */
private class SheetInk(val ground: Color, val ink: Color, val soft: Color, val corner: Dp)

@Composable
private fun sheetInk(): SheetInk =
    if (NxLook.shelf) SheetInk(ShelfRoom.Paper, ShelfRoom.Ink, ShelfRoom.InkSoft, 14.dp)
    else SheetInk(NxPalette.Surface, MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.onSurfaceVariant, 26.dp)

/** One row of the options. */
private class Option(val icon: ImageVector, val label: String, val act: () -> Unit)

/**
 * A game's options, in every look: Play, Details, Change icon (Change box art on the Shelf), Rename, On Discover (a port), Remove from Home. Removing
 * takes the game off the home only: it stays in the library.
 *
 * The sheet comes up from the window's foot, with the game's cover, name and line at its top, and goes the same way. A
 * gamepad goes up and down it, A takes the lit row, B or Start closes it.
 * [item] is the game whose options are open, null when none are.
 */
@Composable
fun SwitchOptionsPopup(
    viewModel: GamesViewModel,
    item: GameItem?,
    onDismiss: () -> Unit,
    onPlay: (GameItem) -> Unit,
    onDetails: (GameItem) -> Unit,
    onArt: (GameItem) -> Unit,
    onRename: (GameItem) -> Unit,
    onOpenOnDiscover: (GameItem) -> Unit,
    onRemoveFromHome: (GameItem) -> Unit,
) {
    val shown = rememberLatest(item)
    BackHandler(enabled = item != null, onBack = onDismiss)
    AnimatedVisibility(visible = item != null, enter = fadeIn(tween(160)), exit = fadeOut(tween(200))) {
        val game = shown ?: return@AnimatedVisibility
        val tone = sheetInk()
        val options = listOfNotNull(
            if (game is GameItem.Built) null else Option(Icons.Filled.PlayArrow, stringResource(R.string.games_play)) { onPlay(game) },
            Option(Icons.Filled.Info, stringResource(R.string.ui_nav_details)) { onDetails(game) },
            Option(Icons.Filled.Wallpaper, stringResource(if (NxLook.shelf) R.string.art_change_box else R.string.art_change_icon)) { onArt(game) },
            Option(Icons.Filled.Edit, stringResource(R.string.games_rename)) { onRename(game) },
            if (game is GameItem.Ported) Option(Icons.Filled.TravelExplore, stringResource(R.string.games_on_discover)) { onOpenOnDiscover(game) } else null,
            Option(Icons.Filled.RemoveCircleOutline, stringResource(R.string.home_remove_from_home)) { onRemoveFromHome(game) },
        )
        var at by remember(game.key) { mutableIntStateOf(0) }
        OnNavKey(enabled = item != null) { key ->
            when (key) {
                NavKey.Up -> at = (at - 1).coerceAtLeast(0)
                NavKey.Down -> at = (at + 1).coerceAtMost(options.lastIndex)
                NavKey.Confirm -> options.getOrNull(at)?.act?.invoke()
                NavKey.Menu -> onDismiss()
                else -> {}
            }
        }
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                Modifier
                    .animateEnterExit(
                        enter = slideInVertically(spring(dampingRatio = 0.88f, stiffness = 460f, visibilityThreshold = IntOffset.VisibilityThreshold)) { it / 2 },
                        exit = slideOutVertically(tween(180, easing = FastOutLinearInEasing)) { it / 2 },
                    )
                    .widthIn(max = 540.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = tone.corner, topEnd = tone.corner))
                    .background(tone.ground)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
            ) {
                // the shelf's paper hangs from a strip of its wood
                if (NxLook.shelf) Box(Modifier.fillMaxWidth().height(7.dp).mapleChip(Maple.board()) { 1f })
                // a short screen (the cover screen on its side) or large type: the options scroll
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, top = 18.dp, bottom = 12.dp)
                        .windowInsetsPadding(WindowInsets.navigationBars),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // the game as this look shows it: its box's front, or its icon
                        if (NxLook.shelf) {
                            val tall = 76.dp
                            val wide = tall * mediaOf(game).box.let { (it.width / it.height).coerceIn(0.6f, 1.45f) }
                            Box(Modifier.size(wide, tall).clip(RoundedCornerShape(6.dp)).background(tone.ink.copy(alpha = 0.1f))) { CoverFace(viewModel, game, wide, tall) }
                        } else {
                            val side = 88.dp
                            Box(Modifier.size(side).clip(RoundedCornerShape(side * TILE_CORNER)).background(tone.ink.copy(alpha = 0.1f))) { GameTile(viewModel, game, side) }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(game.title, color = tone.ink, fontSize = 20.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(gameLine(game), color = tone.soft, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                        }
                    }
                    options.forEachIndexed { i, option -> OptionRow(option, tone, lit = UiInput.byPad && i == at) }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
private fun OptionRow(option: Option, tone: SheetInk, lit: Boolean) {
    val shape = RoundedCornerShape(12.dp)
    // on a short screen the options scroll: the lit one stays in sight
    val sight = remember { BringIntoViewRequester() }
    LaunchedEffect(lit) { if (lit) sight.bringIntoView() }
    Row(
        Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(sight)
            .clip(shape)
            .then(if (lit) Modifier.background(tone.ink.copy(alpha = 0.1f)).border(2.5.dp, if (NxLook.shelf) ShelfRoom.Brass else NxPalette.Accent, shape) else Modifier)
            .clickable(role = Role.Button, onClick = option.act)
            .heightIn(min = 52.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(option.icon, null, Modifier.size(24.dp), tint = tone.ink)
        Text(option.label, color = tone.ink, fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
