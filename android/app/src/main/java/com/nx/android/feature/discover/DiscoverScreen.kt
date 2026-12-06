package com.nx.android.feature.discover

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.nx.android.R
import com.nx.android.core.ui.components.Hint
import com.nx.android.core.ui.components.QuietButton
import com.nx.android.core.ui.components.StatusDot
import com.nx.android.core.ui.components.sizeText
import com.nx.android.core.ui.nav.NavKey
import com.nx.android.core.ui.nav.OnNavKey
import com.nx.android.core.ui.theme.GlassPanel
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.data.discover.DownloadProgress
import com.nx.android.domain.discover.CatalogGame
import com.nx.android.domain.discover.ContentKind
import com.nx.android.domain.discover.DiscoverFilter
import com.nx.android.domain.discover.DiscoverMatcher
import com.nx.android.domain.discover.LinkedFile
import com.nx.android.domain.discover.MatchBy
import com.nx.android.domain.discover.Readiness
import com.nx.android.domain.discover.SourceError
import com.nx.android.domain.discover.SourceFile
import com.nx.android.domain.discover.SourceKind
import com.nx.android.domain.discover.SourceStatus
import com.nx.android.feature.filepicker.PickerRequest
import java.io.File

/**
 * The Discover page: every game the porter knows - the list the builds page's "supported games"
 * cover shows - searchable, with what the player has for each: the dumps on this phone, in their own
 * Premiumize cloud and on their own server, tied to the game by title ID or by name (Marquee's
 * library search and file linking, on nx2Arm's catalog).
 *
 * The list is on the left, the selected game on the right: its status for Android, its files with
 * the way to each (download, unpack, port), and the three things a port needs. The sources page
 * opens in place of the two (it is a tab's content: the top bar stays above it).
 *
 * @param onPort a dump on this phone goes to the builds page as its target
 */
@Composable
fun DiscoverRoute(
    onPort: (File) -> Unit,
    onRequest: (PickerRequest) -> Unit,
    navActive: Boolean,
    viewModel: DiscoverViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    // one-shot words (a download landed / failed, a URL that is not one): said once, then cleared
    LaunchedEffect(viewModel.noticeSeq) {
        val word = when (val n = viewModel.notice) {
            is DiscoverViewModel.Notice.Downloaded -> context.getString(R.string.discover_downloaded, n.name)
            is DiscoverViewModel.Notice.Failed -> context.getString(R.string.discover_download_failed, n.name, n.reason)
            DiscoverViewModel.Notice.BadServerUrl -> context.getString(R.string.discover_bad_url)
            DiscoverViewModel.Notice.FileGone -> context.getString(R.string.discover_file_gone)
            null -> null
        }
        if (word != null) {
            Toast.makeText(context, word, Toast.LENGTH_LONG).show()
            viewModel.clearNotice()
        }
    }
    if (viewModel.sourcesOpen) {
        SourcesPage(viewModel, onRequest, onClose = { viewModel.sourcesOpen = false })
    } else {
        DiscoverScreen(viewModel, onPort, navActive)
    }
}

@Composable
private fun DiscoverScreen(viewModel: DiscoverViewModel, onPort: (File) -> Unit, navActive: Boolean) {
    val shown = viewModel.shown
    val selected = viewModel.selected
    val listState = rememberLazyListState()

    // the gamepad: up and down walk the list, the confirm key takes the selected game's first action
    OnNavKey(enabled = navActive) { key ->
        when (key) {
            NavKey.Up -> viewModel.move(-1)
            NavKey.Down -> viewModel.move(1)
            NavKey.Confirm -> selected?.let { game ->
                viewModel.primaryLink(game)?.let { viewModel.act(game, it, onPort) }
            }
            else -> {}
        }
    }
    // the selected row stays in sight when the gamepad moves it
    LaunchedEffect(selected?.titleId) {
        val index = shown.indexOfFirst { it.titleId == selected?.titleId }
        val visible = listState.layoutInfo.visibleItemsInfo
        if (index >= 0 && visible.isNotEmpty() && (index < visible.first().index || index > visible.last().index)) {
            listState.animateScrollToItem(index)
        }
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = viewModel.query,
                onValueChange = { viewModel.query = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text(stringResource(R.string.discover_search_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, null, Modifier.size(18.dp)) },
                singleLine = true,
            )
            for (f in DiscoverFilter.entries) {
                Pill(stringResource(filterLabel(f)), selected = viewModel.filter == f) { viewModel.filter = f }
            }
            if (viewModel.refreshing) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                }
            } else {
                IconButton(onClick = { viewModel.refresh() }, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Filled.Refresh,
                        stringResource(R.string.discover_refresh),
                        Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            QuietButton(stringResource(R.string.discover_sources), onClick = { viewModel.sourcesOpen = true })
        }
        SummaryLine(viewModel)
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1.25f).fillMaxHeight()) {
                when {
                    viewModel.loading -> Hint(stringResource(R.string.discover_loading))
                    viewModel.games.isEmpty() -> Hint(stringResource(R.string.builds_game_list_empty))
                    shown.isEmpty() -> Hint(stringResource(R.string.discover_no_match))
                    else -> LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(shown, key = { it.titleId }) { game ->
                            GameRow(
                                game = game,
                                links = viewModel.filesOf(game.titleId),
                                inLibrary = viewModel.inLibrary(game.titleId),
                                selected = game.titleId == selected?.titleId,
                                onClick = { viewModel.select(game.titleId) },
                            )
                        }
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                if (selected != null) {
                    GameDetail(viewModel, selected, onPort)
                }
            }
        }
    }
}

/** The counts, and a word for every source that gave no list. */
@Composable
private fun SummaryLine(viewModel: DiscoverViewModel) {
    val noSources = viewModel.sources.servers.isEmpty() && !viewModel.sources.premiumizeLinked &&
        viewModel.sources.folders.isEmpty()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Hint(
            stringResource(R.string.discover_summary, viewModel.games.size, viewModel.ported, viewModel.withFiles),
            Modifier.weight(1f),
        )
        val failed = viewModel.snapshot.statuses.filter { it.error != null }
        for (s in failed.take(3)) {
            Text(
                "${statusName(s)}: ${stringResource(errorLabel(s.error))}",
                style = MaterialTheme.typography.bodySmall,
                color = NxPalette.Danger,
                fontSize = 11.sp,
                maxLines = 1,
            )
        }
        if (noSources) {
            Text(
                stringResource(R.string.discover_add_sources),
                style = MaterialTheme.typography.bodySmall,
                color = NxPalette.Brand,
                fontSize = 12.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { viewModel.sourcesOpen = true }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

/** One game of the list: its status dot, its name and title ID, and where its files are. */
@Composable
private fun GameRow(
    game: CatalogGame,
    links: List<LinkedFile>,
    inLibrary: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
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
        StatusDot(readinessColor(game.readiness))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                game.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    game.titleId,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                )
                Text(
                    stringResource(readinessLabel(game)),
                    style = MaterialTheme.typography.bodySmall,
                    color = readinessColor(game.readiness),
                    fontSize = 11.sp,
                    maxLines = 1,
                )
                if (inLibrary) {
                    Text(
                        stringResource(R.string.discover_in_library),
                        style = MaterialTheme.typography.bodySmall,
                        color = NxPalette.Ready,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
            }
        }
        val sources = DiscoverMatcher.sources(links)
        if (sources.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (s in sources.take(3)) SourceChip(sourceLabel(s), s.kind)
            }
        }
    }
}

/** The selected game: what the port can do with it, its files, and what the player still needs. */
@Composable
private fun GameDetail(viewModel: DiscoverViewModel, game: CatalogGame, onPort: (File) -> Unit) {
    val links = viewModel.filesOf(game.titleId)
    val scroll = rememberScrollState()
    GlassPanel(modifier = Modifier.fillMaxSize(), contentPadding = 16.dp) {
        Column(Modifier.verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(game.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusDot(readinessColor(game.readiness), size = 8.dp)
                Text(
                    stringResource(readinessLabel(game)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = readinessColor(game.readiness),
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    game.titleId,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (game.facts.isNotEmpty()) Hint(game.facts.joinToString(" · "))
            if (game.readiness == Readiness.PROFILE_ONLY) Hint(stringResource(R.string.discover_profile_only_note))
            if (viewModel.inLibrary(game.titleId)) {
                Text(
                    stringResource(R.string.discover_in_library_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = NxPalette.Ready,
                )
            }

            Text(
                stringResource(R.string.discover_files_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (links.isEmpty()) {
                Hint(stringResource(R.string.discover_no_files))
            } else {
                for (link in links) {
                    FileRow(
                        link = link,
                        progress = viewModel.downloads.active[link.file.key],
                        onAct = { viewModel.act(game, link, onPort) },
                        onCancel = { viewModel.cancel(link) },
                    )
                }
                val folder = remember(game.titleId) { viewModel.downloads.folderOf(game).absolutePath }
                Hint(stringResource(R.string.discover_folder_hint, folder), size = 11.sp)
            }

            Text(
                stringResource(R.string.discover_steps_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp),
            )
            val dumpHere = links.any { it.file.kind == SourceKind.LOCAL && it.content == ContentKind.BASE && !it.archive }
            Step(dumpHere, stringResource(R.string.discover_step_dump))
            Step(viewModel.keysReady, stringResource(R.string.discover_step_keys))
            Step(viewModel.inLibrary(game.titleId), stringResource(R.string.discover_step_port))
        }
    }
}

/** One file of the game: what it is, where it is, and the one thing to do with it. */
@Composable
private fun FileRow(link: LinkedFile, progress: DownloadProgress?, onAct: () -> Unit, onCancel: () -> Unit) {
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
            KindTag(link.content)
            Text(
                link.file.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SourceChip(sourceLabel(link.file), link.file.kind)
            link.file.sizeBytes?.takeIf { it > 0 }?.let { Hint(sizeText(it), size = 11.sp) }
            if (link.by == MatchBy.NAME) Hint(stringResource(R.string.discover_by_name), size = 11.sp)
            if (link.archive) Hint(stringResource(R.string.discover_zip), size = 11.sp)
            Spacer(Modifier.weight(1f))
            when {
                progress != null -> TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.common_cancel), fontSize = 12.sp)
                }
                link.file.kind == SourceKind.LOCAL && link.archive ->
                    SmallCapsule(stringResource(R.string.discover_unpack), primary = false, onClick = onAct)
                link.file.kind == SourceKind.LOCAL && link.content == ContentKind.BASE ->
                    SmallCapsule(stringResource(R.string.discover_port), primary = true, onClick = onAct)
                link.file.kind == SourceKind.LOCAL ->
                    Hint(stringResource(R.string.discover_beside_base), size = 11.sp)
                else -> SmallCapsule(stringResource(R.string.common_download), primary = false, onClick = onAct)
            }
        }
        if (progress != null) {
            val fraction = progress.fraction
            if (fraction != null) {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                    color = NxPalette.Building,
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(4.dp), color = NxPalette.Building)
            }
            val amount = if (progress.total > 0) "${sizeText(progress.done)} / ${sizeText(progress.total)}" else sizeText(progress.done)
            Hint(
                if (progress.unpacking) stringResource(R.string.discover_unpacking, amount)
                else stringResource(R.string.discover_downloading, amount),
                size = 11.sp,
            )
        }
    }
}

/** One of the three things a port needs, ticked when it is there. */
@Composable
private fun Step(done: Boolean, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            if (done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
            null,
            Modifier.size(16.dp),
            tint = if (done) NxPalette.Ready else NxPalette.Unbuilt,
        )
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (done) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A filter: the app's selection pill (cream when chosen, the quiet ground otherwise). */
@Composable
internal fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) NxPalette.Cream else NxPalette.Surface.copy(alpha = 0.7f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

/** Where a file is: a small tinted capsule (this phone green, the cloud orange, a server cream). */
@Composable
private fun SourceChip(text: String, kind: SourceKind) {
    val color = when (kind) {
        SourceKind.LOCAL -> NxPalette.Ready
        SourceKind.PREMIUMIZE -> NxPalette.Brand
        SourceKind.SERVER -> NxPalette.Cream
    }
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** What a file is: base game, update or DLC. */
@Composable
private fun KindTag(kind: ContentKind) {
    val text = stringResource(
        when (kind) {
            ContentKind.BASE -> R.string.discover_kind_base
            ContentKind.UPDATE -> R.string.discover_kind_update
            ContentKind.DLC -> R.string.discover_kind_dlc
        },
    )
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** A row's action: a small capsule, cream for the main one (Port), quiet for the rest. */
@Composable
private fun SmallCapsule(text: String, primary: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
        colors = if (primary) {
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        } else {
            ButtonDefaults.buttonColors(
                containerColor = NxPalette.Cream.copy(alpha = 0.16f),
                contentColor = NxPalette.Cream,
            )
        },
        modifier = Modifier.height(32.dp),
    ) {
        Text(text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

/** A source's name on the page: this phone and Premiumize by kind, a server by its own name. */
@Composable
internal fun sourceLabel(file: SourceFile): String = when (file.kind) {
    SourceKind.LOCAL -> stringResource(R.string.discover_source_local)
    SourceKind.PREMIUMIZE -> stringResource(R.string.discover_source_premiumize)
    SourceKind.SERVER -> file.sourceName
}

@Composable
internal fun statusName(status: SourceStatus): String = when (status.kind) {
    SourceKind.LOCAL -> stringResource(R.string.discover_source_local)
    SourceKind.PREMIUMIZE -> stringResource(R.string.discover_source_premiumize)
    SourceKind.SERVER -> status.name
}

internal fun errorLabel(error: SourceError?): Int = when (error) {
    SourceError.AUTH -> R.string.discover_error_auth
    SourceError.NOT_A_LISTING -> R.string.discover_error_listing
    SourceError.HTTP -> R.string.discover_error_http
    SourceError.NETWORK, null -> R.string.discover_error_network
}

private fun filterLabel(filter: DiscoverFilter): Int = when (filter) {
    DiscoverFilter.ALL -> R.string.discover_filter_all
    DiscoverFilter.PORTED -> R.string.discover_filter_ported
    DiscoverFilter.HAS_FILES -> R.string.discover_filter_files
    DiscoverFilter.READY -> R.string.discover_filter_ready
}

/** One status color per kind of row, the same palette the library and the builds page use. */
private fun readinessColor(readiness: Readiness): Color = when (readiness) {
    Readiness.PLAYABLE -> NxPalette.Ready
    Readiness.IN_PROGRESS -> NxPalette.Building
    Readiness.EXPERIMENTAL -> NxPalette.Brand
    Readiness.PROFILE_ONLY -> NxPalette.Unbuilt
}

private fun readinessLabel(game: CatalogGame): Int = when (game.readiness) {
    Readiness.PLAYABLE -> R.string.discover_status_playable
    Readiness.EXPERIMENTAL -> R.string.discover_status_experimental
    Readiness.PROFILE_ONLY -> R.string.discover_status_profile
    Readiness.IN_PROGRESS -> if (game.status == "boots") R.string.discover_status_boots else R.string.discover_status_wip
}
