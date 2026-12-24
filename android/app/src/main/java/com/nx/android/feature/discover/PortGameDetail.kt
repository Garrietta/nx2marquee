package com.nx.android.feature.discover

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.components.CapsuleButton
import com.nx.android.core.ui.components.Hint
import com.nx.android.core.ui.components.QuietButton
import com.nx.android.core.ui.components.StatusDot
import com.nx.android.core.ui.components.sizeText
import com.nx.android.core.ui.theme.GlassPanel
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.data.discover.DownloadProgress
import com.nx.android.data.ports.PortApps
import com.nx.android.domain.discover.SourceKind
import com.nx.android.domain.ports.EnginePorts
import com.nx.android.domain.ports.MatchKind
import com.nx.android.domain.ports.Port
import com.nx.android.domain.ports.PortFileLink
import com.nx.android.domain.ports.PortGame
import com.nx.android.feature.recomp.PocketCard
import com.nx.android.feature.recomp.Swap2Card

/** The colour of a port game's dot: green when a file for it is on this phone, cream when one is elsewhere. */
internal fun portColor(local: Boolean, files: Boolean): Color = when {
    local -> NxPalette.Ready
    files -> NxPalette.Cream
    else -> NxPalette.Unbuilt
}

/** The catalog's port type as the page names it. */
internal fun portTypeLabel(type: String): Int = when (type.lowercase()) {
    "recomp" -> R.string.port_type_recomp
    "decomp" -> R.string.port_type_decomp
    "source-port" -> R.string.port_type_source_port
    else -> R.string.port_type_port
}

/** One port game of the list: its dot, its title, its platform and port type, and where its files are. */
@Composable
internal fun PortGameRow(
    viewModel: DiscoverViewModel,
    game: PortGame,
    selected: Boolean,
    maxChips: Int,
    onClick: () -> Unit,
) {
    val files = viewModel.portFilesOf(game)
    val installed = viewModel.installedPort(game) != null
    val shape = RoundedCornerShape(14.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) NxPalette.Cream.copy(alpha = 0.10f) else NxPalette.Surface.copy(alpha = 0.62f))
            .border(1.dp, if (selected) NxPalette.Cream.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        StatusDot(portColor(viewModel.localPortFile(game) != null, files.isNotEmpty()))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                game.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    game.platform,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                )
                Text(
                    if (viewModel.portHere(game) != null) stringResource(R.string.engine_in_marquee)
                    else if (installed) stringResource(R.string.port_app_installed)
                    else stringResource(portTypeLabel(game.type)),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (installed) NxPalette.Ready else NxPalette.Brand,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val sources = files.map { it.file }.distinctBy { it.sourceId }
        val hasMagnets = viewModel.portMagnetsOf(game).isNotEmpty()
        if (sources.isNotEmpty() || hasMagnets) {
            Spacer(Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                for (s in sources.take(maxChips)) SourceChip(sourceLabel(s), s.kind)
                if (hasMagnets) MagnetChip()
            }
        }
    }
}

/**
 * A port game: what the port is, its app (installed, or the way to get it), the player's files for it,
 * and what is still missing - the same three things Marquee's game page shows, in nx2Arm's panel.
 */
@Composable
internal fun PortGameDetail(viewModel: DiscoverViewModel, game: PortGame, onOpenSources: () -> Unit, header: @Composable () -> Unit = {}) {
    val files = viewModel.portFilesOf(game)
    val scroll = remember(game.key) { ScrollState(0) }
    val installed = viewModel.installedPort(game)
    val local = viewModel.localPortFile(game)
    GlassPanel(modifier = Modifier.fillMaxSize(), contentPadding = 16.dp) {
        Column(Modifier.verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            header()
            Text(game.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusDot(portColor(local != null, files.isNotEmpty()), size = 8.dp)
                Text(
                    stringResource(portTypeLabel(game.type)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NxPalette.Brand,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(game.platform, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (game.description.isNotBlank()) {
                var open by remember(game.key) { mutableStateOf(false) }
                Text(
                    game.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (open) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { open = !open },
                )
            }

            val here = viewModel.portHere(game)
            if (here != null) HerePart(viewModel, game, here, local)
            val apps = game.ports.filterNot(EnginePorts::inApp)
            if (apps.isNotEmpty()) {
                SectionTitle(stringResource(if (here == null) R.string.port_apps_title else R.string.engine_other_apps))
                for (port in apps) PortAppRow(viewModel, port)
                val engine = apps.firstOrNull { it.engine.isNotEmpty() }
                if (engine != null) when (engine.engine) {
                    EnginePorts.BANANA -> Hint(stringResource(if (engine.id in viewModel.apps.installed) R.string.engine_banana_play_note else R.string.engine_banana_note))
                    EnginePorts.FULLDEX -> Hint(stringResource(R.string.engine_fulldex_note))
                }
            }

            SectionTitle(stringResource(R.string.discover_files_title))
            if (files.isEmpty()) {
                Hint(stringResource(if (viewModel.portMagnetsOf(game).isEmpty()) R.string.port_no_files else R.string.discover_only_magnets))
                if (!viewModel.hasSources) QuietButton(stringResource(R.string.discover_add_sources), onClick = onOpenSources)
            } else {
                for (link in files) {
                    PortFileRow(
                        link = link,
                        appInstalled = installed != null && !viewModel.toBuildHere(game),
                        progress = viewModel.downloads.progressOf(link.file.key),
                        onAct = { viewModel.actPort(game, link) },
                        onCancel = { viewModel.cancelPort(link) },
                    )
                }
                val folder = remember(game.key) { viewModel.downloads.folderOf(game).absolutePath }
                Hint(stringResource(R.string.discover_folder_hint, folder), size = 12.5.sp)
            }
            MagnetLinks(viewModel.portMagnetsOf(game).map { it.file })

            // what the port reads, in the catalog's own words (never made up here)
            val needs = game.ports.firstOrNull()
            if (needs != null && (needs.requiredDump.isNotBlank() || needs.fileInstructions.isNotBlank())) {
                SectionTitle(stringResource(R.string.port_needs_title))
                if (needs.requiredDump.isNotBlank()) Hint(needs.requiredDump)
                if (needs.fileInstructions.isNotBlank()) {
                    Text(needs.fileInstructions, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else if (needs != null && !needs.hasFileInfo) {
                Hint(stringResource(R.string.port_no_file_info))
            }

            SectionTitle(stringResource(R.string.discover_steps_title))
            if (here == null) ReadyStep(installed != null, stringResource(R.string.port_step_app))
            ReadyStep(local != null, stringResource(R.string.port_step_file))
            if (here != null) ReadyStep(local != null && !viewModel.toBuildHere(game), stringResource(R.string.recomp_step_built))
            else ReadyStep(false, stringResource(if (game.ports.any { it.engine.isNotEmpty() }) R.string.engine_step_play else R.string.port_step_open))
        }
    }
}

/** What Marquee itself does with the game: Play once it is built, the offer to build it, or the file it needs first. */
@Composable
private fun HerePart(viewModel: DiscoverViewModel, game: PortGame, here: Port, local: PortFileLink?) {
    SectionTitle(stringResource(R.string.engine_here))
    val path = local?.file?.location
    if (path == null) {
        Hint(stringResource(R.string.engine_here_file))
        return
    }
    if (!viewModel.toBuildHere(game)) CapsuleButton(stringResource(R.string.port_play), { viewModel.openApp(here, "", path) }, Modifier.fillMaxWidth())
    if (here.engine == EnginePorts.N3DS) PocketCard(viewModel.queues.n3ds, path, game.title, onPick = null)
    else Swap2Card(viewModel.queues.switch2, path)
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
}

/** One port's app: its build (fork), and Open, Get or the download's progress. */
@Composable
private fun PortAppRow(viewModel: DiscoverViewModel, port: Port) {
    val pkg = viewModel.apps.installed[port.id]
    val fork = PortApps.preferredFork(port)
    val progress = fork?.let { viewModel.downloads.progressOf(viewModel.apkProgressKey(port, it)) }
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.04f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(port.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val line = listOfNotNull(
                    fork?.displayName?.takeIf { it.isNotBlank() && !it.equals(port.title, ignoreCase = true) },
                    fork?.latestTag?.takeIf { it.isNotBlank() },
                    fork?.latestAssetSize?.takeIf { it > 0 }?.let(::sizeText),
                ).joinToString(" · ")
                if (line.isNotEmpty()) Hint(line, size = 12.5.sp)
            }
            when {
                pkg != null -> SmallCapsule(stringResource(R.string.port_open_app), primary = true) { viewModel.openApp(port, pkg) }
                progress != null -> TextButton(onClick = { fork?.let { viewModel.downloads.cancel(viewModel.apkProgressKey(port, it)) } }) {
                    Text(stringResource(R.string.common_cancel), fontSize = 12.sp)
                }
                fork != null -> SmallCapsule(
                    stringResource(if (fork.latestAssetUrl.endsWith(".apk", ignoreCase = true)) R.string.port_get_app else R.string.port_releases),
                    primary = false,
                ) { viewModel.getApp(port, fork) }
                port.releasesUrl.isNotBlank() -> SmallCapsule(stringResource(if (port.engine.isNotEmpty()) R.string.port_get_app else R.string.port_releases), primary = false) {
                    viewModel.apps.openUrl(port.releasesUrl)
                }
            }
        }
        if (progress != null) TransferProgress(progress)
        if (pkg == null && fork != null && port.forks.size > 1) Hint(stringResource(R.string.port_forks, port.forks.size), size = 12.5.sp)
    }
}

/** One of the player's files for a port game, with its action. */
@Composable
private fun PortFileRow(
    link: PortFileLink,
    appInstalled: Boolean,
    progress: DownloadProgress?,
    onAct: () -> Unit,
    onCancel: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.04f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(link.file.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SourceChip(sourceLabel(link.file), link.file.kind)
            link.file.sizeBytes?.takeIf { it > 0 }?.let { Hint(sizeText(it), size = 12.5.sp) }
            // a match the format could not confirm says so, as Marquee labels it
            if (link.kind == MatchKind.NAME_ONLY) Hint(stringResource(R.string.discover_by_name), size = 12.5.sp)
            if (link.archive) Hint(stringResource(R.string.port_archive), size = 12.5.sp)
            Spacer(Modifier.weight(1f))
            when {
                progress != null -> TextButton(onClick = onCancel) { Text(stringResource(R.string.common_cancel), fontSize = 12.sp) }
                link.file.kind != SourceKind.LOCAL -> SmallCapsule(stringResource(R.string.common_download), primary = false, onClick = onAct)
                link.archive && link.file.name.endsWith(".zip", ignoreCase = true) ->
                    SmallCapsule(stringResource(R.string.discover_unpack), primary = false, onClick = onAct)
                link.archive -> Hint(stringResource(R.string.port_unpack_yourself), size = 12.5.sp)
                appInstalled -> SmallCapsule(stringResource(R.string.port_play), primary = true, onClick = onAct)
                else -> Hint(stringResource(R.string.port_on_phone), size = 12.5.sp)
            }
        }
        if (progress != null) TransferProgress(progress)
    }
}
