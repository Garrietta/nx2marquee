package com.nx.android.feature.discover

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.nx.android.R
import com.nx.android.core.ui.components.Hint
import com.nx.android.core.ui.components.QuietButton
import com.nx.android.core.ui.components.StatusDot
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.layout.WidthClass
import com.nx.android.core.ui.nav.NavKey
import com.nx.android.core.ui.nav.OnNavKey
import com.nx.android.core.ui.theme.GlassPanel
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.domain.discover.CatalogGame
import com.nx.android.domain.discover.ContentKind
import com.nx.android.domain.discover.DiscoverFilter
import com.nx.android.domain.discover.DiscoverMatcher
import com.nx.android.domain.discover.LinkedFile
import com.nx.android.domain.discover.Readiness
import com.nx.android.domain.discover.SourceKind
import java.io.File

/**
 * The Discover page: every game the porter knows and every game another Android port plays (Marquee's
 * catalog: N64 recompilations, decompilations, PC source ports...) - searchable, by platform - with
 * what the player has for each: the files on this phone, in their own Premiumize cloud and on their own
 * server (Marquee's library search and file linking, on nx2Arm's catalog and look).
 *
 * It lays itself out for the window ([LocalWindowLayout]): two panes - the list and the selected game
 * side by side - when there is the width for them (the inner screen either way, the cover screen on
 * its side); one pane on the cover screen held upright, where the list and the game take turns and
 * Back returns to the list. The sources themselves are set in Settings > Game sources.
 *
 * @param onPort a dump on this phone goes to the builds page as its target
 * @param onOpenInLibrary a game already ported opens in the library
 */
@Composable
fun DiscoverRoute(
    onPort: (File) -> Unit,
    onOpenSources: () -> Unit,
    onOpenInLibrary: (String) -> Unit,
    navActive: Boolean,
    viewModel: DiscoverViewModel = hiltViewModel(),
) {
    // the page's one-shot words (a download landed or failed) are said by the shell (app/AppRoot.kt),
    // wherever the player is when the download ends
    // a port app installed or removed while the app was away: looked for again on the way back
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshInstalled() }
    DiscoverScreen(viewModel, onPort, onOpenSources, onOpenInLibrary, navActive)
}

/** What a notice says (the Discover page and the shell both put it on screen). */
internal fun noticeText(context: android.content.Context, notice: DiscoverViewModel.Notice?): String? =
    when (notice) {
        is DiscoverViewModel.Notice.Downloaded -> context.getString(R.string.discover_downloaded, notice.name)
        is DiscoverViewModel.Notice.Failed -> context.getString(R.string.discover_download_failed, notice.name, notice.reason)
        DiscoverViewModel.Notice.BadServerUrl -> context.getString(R.string.discover_bad_url)
        DiscoverViewModel.Notice.FileGone -> context.getString(R.string.discover_file_gone)
        DiscoverViewModel.Notice.AllowInstalls -> context.getString(R.string.port_allow_installs)
        is DiscoverViewModel.Notice.AppGone -> context.getString(R.string.port_app_gone, notice.name)
        DiscoverViewModel.Notice.NoApk -> context.getString(R.string.port_no_apk)
        null -> null
    }

@Composable
private fun DiscoverScreen(
    viewModel: DiscoverViewModel,
    onPort: (File) -> Unit,
    onOpenSources: () -> Unit,
    onOpenInLibrary: (String) -> Unit,
    navActive: Boolean,
) {
    val layout = LocalWindowLayout.current
    val twoPane = layout.twoPane
    val shown = viewModel.shown
    val selected = viewModel.selected
    val listState = rememberLazyListState()
    // one pane: the game is on top of the list, and Back goes back to the list
    val showingDetail = !twoPane && viewModel.detailOpen && selected != null
    BackHandler(enabled = showingDetail) { viewModel.closeDetail() }

    // the gamepad: up and down walk the list, confirm takes the game's first action, back leaves the game
    OnNavKey(enabled = navActive) { key ->
        when (key) {
            NavKey.Up -> if (!showingDetail) viewModel.move(-1)
            NavKey.Down -> if (!showingDetail) viewModel.move(1)
            NavKey.Confirm -> selected?.let { entry ->
                if (!twoPane && !viewModel.detailOpen) viewModel.select(entry.key)
                else when (entry) {
                    is DiscoverEntry.Switch -> viewModel.primaryLink(entry.game)?.let { viewModel.act(entry.game, it, onPort) }
                    // a port game: its first file that is not on its way already
                    is DiscoverEntry.Ported -> viewModel.portFilesOf(entry.game)
                        .firstOrNull { it.file.key !in viewModel.downloads.active }
                        ?.let { viewModel.actPort(entry.game, it) }
                }
            }
            NavKey.Back -> if (showingDetail) viewModel.closeDetail()
            else -> {}
        }
    }
    // the selected row stays in sight when the gamepad moves it
    LaunchedEffect(selected?.key, showingDetail) {
        if (showingDetail) return@LaunchedEffect
        val index = shown.indexOfFirst { it.key == selected?.key }
        val visible = listState.layoutInfo.visibleItemsInfo
        if (index >= 0 && visible.isNotEmpty() && (index < visible.first().index || index > visible.last().index)) {
            listState.animateScrollToItem(index)
        }
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = layout.gutter, vertical = if (layout.short) 6.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(if (layout.short) 8.dp else 10.dp),
    ) {
        if (showingDetail) {
            // one pane, the game: its own header with the way back to the list
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { viewModel.closeDetail() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back))
                }
                Text(
                    stringResource(R.string.app_tab_discover),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                selected?.let { EntryDetail(viewModel, it, onPort, onOpenSources, onOpenInLibrary) }
            }
            return@Column
        }

        SearchAndFilters(viewModel, onOpenSources, compact = layout.widthClass == WidthClass.COMPACT)
        SummaryLine(viewModel, onOpenSources)
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1.25f).fillMaxHeight()) {
                when {
                    viewModel.loading -> Hint(stringResource(R.string.discover_loading))
                    viewModel.entries.isEmpty() -> Hint(stringResource(R.string.builds_game_list_empty))
                    shown.isEmpty() -> Hint(stringResource(R.string.discover_no_match))
                    else -> LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(shown, key = { it.key }) { entry ->
                            val maxChips = if (layout.widthClass == WidthClass.COMPACT) 2 else 3
                            val isSelected = twoPane && entry.key == selected?.key
                            when (entry) {
                                is DiscoverEntry.Switch -> GameRow(
                                    game = entry.game,
                                    links = viewModel.filesOf(entry.game.titleId),
                                    hasMagnets = viewModel.magnetsOf(entry.game.titleId).isNotEmpty(),
                                    inLibrary = viewModel.inLibrary(entry.game.titleId),
                                    selected = isSelected,
                                    maxChips = maxChips,
                                    onClick = { viewModel.select(entry.key) },
                                )
                                is DiscoverEntry.Ported -> PortGameRow(
                                    viewModel = viewModel,
                                    game = entry.game,
                                    selected = isSelected,
                                    maxChips = maxChips,
                                    onClick = { viewModel.select(entry.key) },
                                )
                            }
                        }
                    }
                }
            }
            if (twoPane) {
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    selected?.let { EntryDetail(viewModel, it, onPort, onOpenSources, onOpenInLibrary) }
                }
            }
        }
    }
}

/**
 * The search, the filters, the refresh and the way to the sources. One row where it fits; on a narrow
 * window the search has its own row and the filters scroll sideways under it.
 */
@Composable
private fun SearchAndFilters(viewModel: DiscoverViewModel, onOpenSources: () -> Unit, compact: Boolean) {
    val search = @Composable { modifier: Modifier ->
        OutlinedTextField(
            value = viewModel.query,
            onValueChange = { viewModel.query = it },
            modifier = modifier,
            placeholder = { Text(stringResource(R.string.discover_search_hint), maxLines = 1) },
            leadingIcon = { Icon(Icons.Filled.Search, null, Modifier.size(18.dp)) },
            singleLine = true,
        )
    }
    val trailing = @Composable {
        if (viewModel.refreshing) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            }
        } else {
            IconButton(onClick = { viewModel.refreshAll() }, modifier = Modifier.size(40.dp)) {
                Icon(
                    Icons.Filled.Refresh,
                    stringResource(R.string.discover_refresh),
                    Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onOpenSources, modifier = Modifier.size(40.dp)) {
            Icon(
                Icons.Filled.Tune,
                stringResource(R.string.discover_sources),
                Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (compact) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            search(Modifier.weight(1f))
            trailing()
        }
        PlatformChips(viewModel)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (f in DiscoverFilter.entries) {
                Pill(stringResource(filterLabel(f)), selected = viewModel.filter == f) { viewModel.filter = f }
            }
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            search(Modifier.weight(1f))
            for (f in DiscoverFilter.entries) {
                Pill(stringResource(filterLabel(f)), selected = viewModel.filter == f) { viewModel.filter = f }
            }
            trailing()
        }
        PlatformChips(viewModel)
    }
}

/**
 * The platforms, as one sideways-scrolling row: every system, the Switch (the porter's own and the
 * Switch ports), then the others by how many games each has.
 */
@Composable
private fun PlatformChips(viewModel: DiscoverViewModel) {
    val chips = viewModel.platforms
    if (chips.size < 2) return
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Pill(stringResource(R.string.discover_all_systems), selected = viewModel.platform == null) { viewModel.platform = null }
        for (chip in chips) {
            Pill("${chip.name} ${chip.count}", selected = viewModel.platform == chip.id) {
                viewModel.platform = if (viewModel.platform == chip.id) null else chip.id
            }
        }
    }
}

/** The counts, and a word for every source that gave no list (a tap on it opens the sources). */
@Composable
private fun SummaryLine(viewModel: DiscoverViewModel, onOpenSources: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Hint(
            stringResource(R.string.discover_summary, viewModel.entries.size, viewModel.ported, viewModel.withFiles),
            Modifier.weight(1f),
        )
        val failed = viewModel.snapshot.statuses.filter { it.error != null }
        for (s in failed.take(2)) {
            Text(
                "${statusName(s)}: ${stringResource(errorLabel(s.error))}",
                style = MaterialTheme.typography.bodySmall,
                color = NxPalette.Danger,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(onClick = onOpenSources),
            )
        }
        if (!viewModel.hasSources) {
            Text(
                stringResource(R.string.discover_add_sources),
                style = MaterialTheme.typography.bodySmall,
                color = NxPalette.Brand,
                fontSize = 12.sp,
                maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onOpenSources)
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
    hasMagnets: Boolean,
    inLibrary: Boolean,
    selected: Boolean,
    maxChips: Int,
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
                    stringResource(if (inLibrary) R.string.discover_in_library else readinessLabel(game)),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (inLibrary) NxPalette.Ready else readinessColor(game.readiness),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val sources = DiscoverMatcher.sources(links)
        if (sources.isNotEmpty() || hasMagnets) {
            Spacer(Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                for (s in sources.take(maxChips)) SourceChip(sourceLabel(s), s.kind)
                if (hasMagnets) MagnetChip()
            }
        }
    }
}

/** The selected game's detail: a Switch game's ([GameDetail]) or a port game's ([PortGameDetail]). */
@Composable
private fun EntryDetail(
    viewModel: DiscoverViewModel,
    entry: DiscoverEntry,
    onPort: (File) -> Unit,
    onOpenSources: () -> Unit,
    onOpenInLibrary: (String) -> Unit,
) {
    when (entry) {
        is DiscoverEntry.Switch -> GameDetail(viewModel, entry.game, onPort, onOpenSources, onOpenInLibrary)
        is DiscoverEntry.Ported -> PortGameDetail(viewModel, entry.game, onOpenSources)
    }
}

/** The selected Switch game: what the port can do with it, its files, and what the player still needs. */
@Composable
private fun GameDetail(
    viewModel: DiscoverViewModel,
    game: CatalogGame,
    onPort: (File) -> Unit,
    onOpenSources: () -> Unit,
    onOpenInLibrary: (String) -> Unit,
) {
    val links = viewModel.filesOf(game.titleId)
    val scroll = remember(game.titleId) { androidx.compose.foundation.ScrollState(0) }
    val inLibrary = viewModel.inLibrary(game.titleId)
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
            if (inLibrary) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.discover_in_library_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = NxPalette.Ready,
                        modifier = Modifier.weight(1f),
                    )
                    SmallCapsule(stringResource(R.string.discover_open_in_library), primary = true) {
                        onOpenInLibrary(game.titleId)
                    }
                }
            }

            Text(
                stringResource(R.string.discover_files_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (links.isEmpty()) {
                Hint(stringResource(if (viewModel.magnetsOf(game.titleId).isEmpty()) R.string.discover_no_files else R.string.discover_only_magnets))
                if (!viewModel.hasSources) QuietButton(stringResource(R.string.discover_add_sources), onClick = onOpenSources)
            } else {
                for (link in links) {
                    GameFileRow(
                        link = link,
                        progress = viewModel.downloads.active[link.file.key],
                        onAct = { viewModel.act(game, link, onPort) },
                        onCancel = { viewModel.cancel(link) },
                    )
                }
                val folder = remember(game.titleId) { viewModel.downloads.folderOf(game).absolutePath }
                Hint(stringResource(R.string.discover_folder_hint, folder), size = 11.sp)
            }
            MagnetLinks(viewModel.magnetsOf(game.titleId).map { it.file })

            Text(
                stringResource(R.string.discover_steps_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp),
            )
            val dumpHere = links.any { it.file.kind == SourceKind.LOCAL && it.content == ContentKind.BASE && !it.archive }
            ReadyStep(dumpHere, stringResource(R.string.discover_step_dump))
            ReadyStep(viewModel.keysReady, stringResource(R.string.discover_step_keys))
            ReadyStep(inLibrary, stringResource(R.string.discover_step_port))
        }
    }
}
