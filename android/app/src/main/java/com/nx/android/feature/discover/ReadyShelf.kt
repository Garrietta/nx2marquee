package com.nx.android.feature.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nx.android.R
import com.nx.android.core.ui.components.StatusDot
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.domain.discover.CatalogGame
import com.nx.android.domain.discover.ContentKind
import com.nx.android.domain.discover.LinkedFile
import com.nx.android.domain.discover.SourceKind
import java.io.File

/**
 * The library's second shelf: the games the player can port now - a base game's file is in one of
 * their sources and the game is not in the library yet ([DiscoverViewModel.readyToPort]).
 *
 * It sits under the library's own games where the window is tall enough (the cover screen held
 * upright, the inner screen either way). Each tile is a game: its status for Android, its name, where
 * its file is, and the one action - Port when the dump is on this phone, Download when it is not; a tap
 * on the tile opens the game on the Discover page.
 *
 * @param onPortFile a dump on this phone goes to the builds page
 */
@Composable
fun ReadyShelf(
    viewModel: DiscoverViewModel,
    onOpenGame: (String) -> Unit,
    onSeeAll: () -> Unit,
    onPortFile: (File) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ready = viewModel.readyToPort
    if (ready.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.lib_ready_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                ready.size.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onSeeAll) {
                Text(stringResource(R.string.lib_ready_see_all), style = MaterialTheme.typography.labelLarge)
            }
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            // the last tile scrolls clear of the assistant's button in the corner
            contentPadding = PaddingValues(end = 80.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(ready.take(MAX_TILES), key = { it.titleId }) { game ->
                val local = viewModel.localBase(game.titleId)
                val remote = viewModel.filesOf(game.titleId).firstOrNull {
                    it.content == ContentKind.BASE && it.file.kind != SourceKind.LOCAL
                }
                val file = local ?: viewModel.filesOf(game.titleId).firstOrNull { it.content == ContentKind.BASE }
                ReadyTile(
                    game = game,
                    file = file,
                    progress = file?.let { viewModel.downloads.active[it.file.key]?.fraction },
                    busy = file?.let { it.file.key in viewModel.downloads.active } == true,
                    onOpen = { onOpenGame(game.titleId) },
                    onAct = {
                        when {
                            local != null -> onPortFile(File(local.file.location))
                            file != null && file.archive && file.file.kind == SourceKind.LOCAL ->
                                viewModel.act(game, file, onPortFile)
                            remote != null -> viewModel.act(game, remote, onPortFile)
                            else -> onOpenGame(game.titleId)
                        }
                    },
                )
            }
        }
    }
}

/**
 * The shelf as one line, for a short window (a phone or the cover screen on its side) where a row of
 * tiles does not fit under the library: how many games are ready, and the way to them.
 */
@Composable
fun ReadyLine(viewModel: DiscoverViewModel, onSeeAll: () -> Unit, modifier: Modifier = Modifier) {
    val count = viewModel.readyToPort.size
    if (count == 0) return
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.10f))
            .clickable(onClick = onSeeAll)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StatusDot(NxPalette.Ready, size = 8.dp)
        Text(
            stringResource(R.string.lib_ready_line, count),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
        )
        Icon(Icons.Filled.ArrowForward, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A ready game's tile: status, name, where its file is, and its action. */
@Composable
private fun ReadyTile(
    game: CatalogGame,
    file: LinkedFile?,
    progress: Float?,
    busy: Boolean,
    onOpen: () -> Unit,
    onAct: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    val local = file?.file?.kind == SourceKind.LOCAL && file.archive.not()
    Box(
        Modifier
            .width(168.dp)
            .height(112.dp)
            .clip(shape)
            .background(NxPalette.Surface.copy(alpha = 0.72f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClick = onOpen),
    ) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusDot(readinessColor(game.readiness), size = 7.dp)
                Text(
                    stringResource(readinessLabel(game)),
                    style = MaterialTheme.typography.labelSmall,
                    color = readinessColor(game.readiness),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                game.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                file?.let { SourceChip(sourceLabel(it.file), it.file.kind) }
                Spacer(Modifier.weight(1f))
                if (!busy) {
                    // the one action: Port a dump on this phone, Download one from elsewhere
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (local) NxPalette.Cream else NxPalette.Cream.copy(alpha = 0.16f))
                            .clickable(onClick = onAct),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (local) Icons.Filled.PlayArrow else Icons.Filled.Download,
                            stringResource(if (local) R.string.discover_port else R.string.common_download),
                            Modifier.size(18.dp),
                            tint = if (local) NxPalette.Background else NxPalette.Cream,
                        )
                    }
                }
            }
        }
        if (busy) {
            val p = progress
            if (p != null) {
                LinearProgressIndicator(
                    progress = { p },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
                    color = NxPalette.Building,
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
                    color = NxPalette.Building,
                )
            }
        }
    }
}

/** The shelf shows this many; "See all" opens the rest on the Discover page. */
private const val MAX_TILES = 12
