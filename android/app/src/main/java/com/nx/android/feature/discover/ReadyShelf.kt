package com.nx.android.feature.discover

import com.nx.android.data.ports.PortApps
import com.nx.android.domain.discover.SourceFile
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.material.icons.filled.Build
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
import com.nx.android.domain.discover.SourceKind
import java.io.File

/**
 * The library's second shelf: the games the player's sources make playable - the Switch games they can
 * port now (an Android profile, a base game's file in a source, not in the library yet:
 * [DiscoverViewModel.readyToPort]) and the games other Android ports play that they have a file for
 * ([DiscoverViewModel.readyPorts]).
 *
 * It sits under the library's own games where the window is tall enough (the cover screen held
 * upright, the inner screen either way). Each tile is a game: its status for Android, its name, where
 * its file is, and the one action - for a Switch game Port when the dump is on this phone, Download
 * when it is not; for a port's game Play when its app and file are on the phone, Get app when the file
 * is, Download when it is not. A tap on the tile opens the game on the Discover page.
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
    val ready = viewModel.readyEntries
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
            contentPadding = PaddingValues(end = 8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(ready.take(MAX_TILES), key = { it.key }) { entry ->
                when (entry) {
                    is DiscoverEntry.Switch -> SwitchTile(viewModel, entry.game, onOpenGame, onPortFile)
                    is DiscoverEntry.Ported -> PortTile(viewModel, entry, onOpenGame)
                }
            }
        }
    }
}

/** A Switch game ready to port: Port its dump on this phone, or Download it. */
@Composable
private fun SwitchTile(
    viewModel: DiscoverViewModel,
    game: CatalogGame,
    onOpenGame: (String) -> Unit,
    onPortFile: (File) -> Unit,
) {
    val local = viewModel.localBase(game.titleId)
    val remote = viewModel.filesOf(game.titleId).firstOrNull {
        it.content == ContentKind.BASE && it.file.kind != SourceKind.LOCAL
    }
    val file = local ?: viewModel.filesOf(game.titleId).firstOrNull { it.content == ContentKind.BASE }
    val here = file?.file?.kind == SourceKind.LOCAL && !file.archive
    ReadyTile(
        statusColor = readinessColor(game.readiness),
        status = stringResource(readinessLabel(game)),
        name = game.name,
        file = file?.file,
        primary = here,
        icon = if (here) Icons.Filled.PlayArrow else Icons.Filled.Download,
        actionLabel = stringResource(if (here) (if (game.recomp) R.string.recomp_build else R.string.discover_port) else R.string.common_download),
        progress = file?.let { viewModel.downloads.progressOf(it.file.key)?.fraction },
        busy = file?.let { it.file.key in viewModel.downloads.keys } == true,
        onOpen = { onOpenGame(game.titleId) },
        onAct = {
            when {
                local != null -> viewModel.act(game, local, onPortFile)
                file != null && file.archive && file.file.kind == SourceKind.LOCAL -> viewModel.act(game, file, onPortFile)
                remote != null -> viewModel.act(game, remote, onPortFile)
                else -> onOpenGame(game.titleId)
            }
        },
    )
}

/**
 * A port's game with a file in a source: Play when the port's app and the file are on the phone, Get app
 * when only the file is, Download when the file is elsewhere.
 */
@Composable
private fun PortTile(viewModel: DiscoverViewModel, entry: DiscoverEntry.Ported, onOpenGame: (String) -> Unit) {
    val game = entry.game
    val installed = viewModel.installedPort(game)
    val local = viewModel.localPortFile(game)
    val file = local ?: viewModel.portFilesOf(game).firstOrNull()
    val remote = file?.takeIf { it.file.kind != SourceKind.LOCAL }
    val port = installed?.first ?: game.ports.first()
    val fork = PortApps.preferredFork(port)
    val apkKey = fork?.let { viewModel.apkProgressKey(port, it) }
    val busyKey = when {
        remote != null && remote.file.key in viewModel.downloads.keys -> remote.file.key
        apkKey != null && apkKey in viewModel.downloads.keys -> apkKey
        else -> null
    }
    val play = installed != null && local != null
    val build = play && viewModel.toBuildHere(game)
    ReadyTile(
        statusColor = portColor(local != null, true),
        status = game.platform,
        name = game.title,
        file = file?.file,
        primary = play,
        icon = when {
            build -> Icons.Filled.Build
            play -> Icons.Filled.PlayArrow
            else -> Icons.Filled.Download
        },
        actionLabel = stringResource(
            when {
                build -> R.string.recomp_build
                play -> R.string.port_play
                remote != null -> R.string.common_download
                else -> R.string.port_get_app
            },
        ),
        progress = busyKey?.let { viewModel.downloads.progressOf(it)?.fraction },
        busy = busyKey != null,
        onOpen = { onOpenGame(entry.key) },
        onAct = {
            when {
                installed != null && local != null -> viewModel.openApp(installed.first, installed.second, local.file.location)
                remote != null -> viewModel.actPort(game, remote)
                fork != null -> viewModel.getApp(port, fork)
                else -> onOpenGame(entry.key)
            }
        },
    )
}

/**
 * The shelf as one line, for a short window (a phone or the cover screen on its side) where a row of
 * tiles does not fit under the library: how many games are ready, and the way to them.
 */
@Composable
fun ReadyLine(viewModel: DiscoverViewModel, onSeeAll: () -> Unit, modifier: Modifier = Modifier) {
    val count = viewModel.readyEntries.size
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

/** A ready game's tile: status, name, where its file is, and its one action. */
@Composable
private fun ReadyTile(
    statusColor: Color,
    status: String,
    name: String,
    file: SourceFile?,
    primary: Boolean,
    icon: ImageVector,
    actionLabel: String,
    progress: Float?,
    busy: Boolean,
    onOpen: () -> Unit,
    onAct: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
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
                StatusDot(statusColor, size = 7.dp)
                Text(
                    status,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                file?.let { SourceChip(sourceLabel(it), it.kind) }
                Spacer(Modifier.weight(1f))
                if (!busy) {
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (primary) NxPalette.Cream else NxPalette.Cream.copy(alpha = 0.16f))
                            .clickable(onClick = onAct),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, actionLabel, Modifier.size(18.dp), tint = if (primary) MaterialTheme.colorScheme.onPrimary else NxPalette.Cream)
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
