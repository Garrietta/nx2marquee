package com.nx.android.feature.discover

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.nx.android.core.ui.nav.NavKey
import com.nx.android.core.ui.nav.OnNavKey
import com.nx.android.core.ui.theme.GlassPanel
import com.nx.android.core.ui.theme.NxLook
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.domain.discover.CatalogGame
import com.nx.android.domain.discover.ContentKind
import com.nx.android.domain.discover.DiscoverFilter
import com.nx.android.domain.discover.Readiness
import com.nx.android.domain.discover.SourceKind
import com.nx.android.domain.look.AppLook
import com.nx.android.domain.look.plain
import com.nx.android.feature.switch2.LocalShellInsets
import java.io.File

/**
 * The Ports page: every game the porter knows and every game another Android port plays (Marquee's
 * catalog: N64 recompilations, decompilations, PC source ports...) on the systems the player keeps on
 * (Settings > Ports), as a storefront after the Switch 2's eShop - cards of key art with a band in the
 * system maker's colour, the name and a tag for what the player can do - with what the player has for
 * each: the files on this phone, in their own Premiumize cloud and on their own server.
 *
 * It lays itself out for the screen ([LocalWindowLayout]): on a tablet-size screen (the shorter side at
 * least 600 dp: the unfolded phone or a tablet, either way up) a side bar with the lists and the systems; on
 * the folded phone the same as two rows of chips that scroll away with the page. Over both, the sheet's top row
 * is the store's bar ([storeBar]: red, or the chosen system's colour). A card opens the
 * game in the cards' place (its art on top, then what the page can do with it); Back returns to the cards.
 * The sources themselves are set in Settings > Game sources, the systems in Settings > Ports.
 *
 * @param onPort a dump on this phone goes to the builds page as its target
 * @param onOpenInLibrary a game already ported opens in the library
 * @param onOpenSystems Settings > Ports (which systems the page shows)
 */
@Composable
fun DiscoverRoute(
    onPort: (File) -> Unit,
    onOpenSources: () -> Unit,
    onOpenInLibrary: (String) -> Unit,
    navActive: Boolean,
    onOpenSystems: () -> Unit = onOpenSources,
    viewModel: DiscoverViewModel = hiltViewModel(),
) {
    // the page's one-shot words (a download landed or failed) are said by the shell (app/AppRoot.kt),
    // wherever the player is when the download ends
    // a port app installed or removed while the app was away: looked for again on the way back
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshInstalled() }
    LaunchedEffect(Unit) { viewModel.open() }
    DiscoverScreen(viewModel, onPort, onOpenSources, onOpenInLibrary, onOpenSystems, navActive)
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

/** A tablet-size screen: the shorter side is at least 600 dp (the unfolded phone or a tablet, either way up). */
internal val com.nx.android.core.ui.layout.WindowLayout.tablet: Boolean
    get() = minOf(widthDp, heightDp) >= 600f

@Composable
private fun DiscoverScreen(
    viewModel: DiscoverViewModel,
    onPort: (File) -> Unit,
    onOpenSources: () -> Unit,
    onOpenInLibrary: (String) -> Unit,
    onOpenSystems: () -> Unit,
    navActive: Boolean,
) {
    val layout = LocalWindowLayout.current
    val tablet = layout.tablet
    // the Spotlight and Shelf looks lay the page out their own way (LookPorts.kt); the rest is the same page
    val look = NxLook.look
    val classic = look.plain
    LaunchedEffect(classic) { if (classic) viewModel.family = null }
    val shown = viewModel.shown
    val selected = viewModel.selected
    val gridState = rememberLazyGridState()
    // the rows above the cards that scroll with them: the summary, and on the phone the two rows of chips
    val feature = shown.firstOrNull().takeIf { look == AppLook.SPOTLIGHT && !viewModel.searchOpen && viewModel.query.isEmpty() }
    val heads = if (!classic) lookHeads(feature != null) else if (tablet) 1 else 3
    // the cards per row (the grid works it out from its width): the gamepad's up and down move by a row
    var columns by remember { mutableIntStateOf(1) }
    val showingDetail = viewModel.detailOpen && selected != null
    BackHandler(enabled = !showingDetail && (viewModel.searchOpen || viewModel.query.isNotEmpty())) { viewModel.closeSearch() }
    BackHandler(enabled = showingDetail) { viewModel.closeDetail() }
    val chooseFilter: (DiscoverFilter) -> Unit = { f ->
        viewModel.filter = f
        viewModel.closeSearch()
        viewModel.closeDetail()
    }

    // the gamepad: the arrows walk the cards (up and down a row), confirm opens the game and then takes its first
    // action, back leaves the game
    OnNavKey(enabled = navActive) { key ->
        when (key) {
            NavKey.Up -> if (!showingDetail) viewModel.move(-columns)
            NavKey.Down -> if (!showingDetail) viewModel.move(columns)
            NavKey.Left -> if (!showingDetail) viewModel.move(-1)
            NavKey.Right -> if (!showingDetail) viewModel.move(1)
            NavKey.Confirm -> selected?.let { entry ->
                if (!viewModel.detailOpen) viewModel.select(entry.key)
                else when (entry) {
                    is DiscoverEntry.Switch -> viewModel.primaryLink(entry.game)?.let { viewModel.act(entry.game, it, onPort) }
                    // a port game: its first file that is not on its way already
                    is DiscoverEntry.Ported -> viewModel.portFilesOf(entry.game)
                        .firstOrNull { it.file.key !in viewModel.downloads.keys }
                        ?.let { viewModel.actPort(entry.game, it) }
                }
            }
            NavKey.Back -> { if (showingDetail) viewModel.closeDetail() }
            else -> {}
        }
    }
    // the card the gamepad is on stays in sight (whole: not only its edge)
    LaunchedEffect(viewModel.selectedId, viewModel.padFocus) {
        if (!viewModel.padFocus || viewModel.detailOpen) return@LaunchedEffect
        val index = shown.indexOfFirst { it.key == viewModel.selectedId }
        if (index < 0) return@LaunchedEffect
        val info = gridState.layoutInfo
        val card = info.visibleItemsInfo.firstOrNull { it.index == index + heads }
        val inSight = card != null && card.offset.y >= info.viewportStartOffset &&
            card.offset.y + card.size.height <= info.viewportEndOffset
        if (!inSight) gridState.animateScrollToItem(index + heads)
    }
    // another list, system or search starts at its top
    LaunchedEffect(gridState) {
        snapshotFlow { listOf(viewModel.filter, viewModel.platform, viewModel.family, viewModel.query) }.drop(1).collect { gridState.scrollToItem(0) }
    }
    // the art of the list in the background, the cards on screen first (once the scrolling rests)
    LaunchedEffect(gridState, shown, viewModel.artReady) {
        if (!viewModel.artReady) return@LaunchedEffect
        // again once the addresses of the Switch games' store art are in
        snapshotFlow { gridState.firstVisibleItemIndex to viewModel.storeArtKnown }.collectLatest { (first, _) ->
            delay(600)
            viewModel.artInBackground((first - heads).coerceAtLeast(0))
        }
    }

    if (!classic) {
        if (showingDetail) {
            val shell = LocalShellInsets.current
            Box(Modifier.fillMaxSize().padding(top = shell.top, bottom = shell.bottom), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 860.dp).fillMaxSize().padding(horizontal = if (layout.widthDp < 600f) 16.dp else 28.dp)) {
                    StoreDetail(viewModel, selected!!, onPort, onOpenSources, onOpenInLibrary, banner = !layout.short)
                }
            }
        } else LookPorts(
            viewModel, gridState, feature, onColumns = { columns = it }, onFilter = chooseFilter,
            summary = { SummaryLine(viewModel, onOpenSources, onOpenSystems) },
            empty = emptyWord(viewModel),
        )
        return
    }

    val content = @Composable { modifier: Modifier ->
        Column(modifier) {
            if (showingDetail) {
                StoreDetail(viewModel, selected!!, onPort, onOpenSources, onOpenInLibrary, banner = !layout.short)
                return@Column
            }
            if (viewModel.searchOpen || viewModel.query.isNotEmpty()) {
                StoreSearchField(
                    viewModel,
                    Modifier.fillMaxWidth().padding(top = 10.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(50)),
                    onClose = { viewModel.closeSearch() },
                )
            }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val spacing = 14.dp
                // two across on the unfolded phone, either way up; three or four on a tablet
                val min = if (!tablet) 290.dp else if (maxWidth < 600.dp) 190.dp else 250.dp
                val fit = (((maxWidth + spacing) / (min + spacing)).toInt()).coerceIn(1, 4)
                LaunchedEffect(fit) { columns = fit }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(fit),
                    state = gridState,
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                    verticalArrangement = Arrangement.spacedBy(spacing),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp, start = 2.dp, end = 2.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val whole: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
                    if (!tablet) {
                        item(key = "lists", span = whole) { StoreListChips(viewModel, chooseFilter) }
                        item(key = "systems", span = whole) { StoreSystemChips(viewModel) }
                    }
                    item(key = "summary", span = whole) { SummaryLine(viewModel, onOpenSources, onOpenSystems) }
                    if (shown.isEmpty()) item(key = "nothing", span = whole) {
                        Hint(emptyWord(viewModel), Modifier.padding(vertical = 24.dp))
                    }
                    items(shown, key = { it.key }) { entry ->
                        StoreCard(
                            viewModel = viewModel,
                            entry = entry,
                            focused = viewModel.padFocus && entry.key == selected?.key,
                            onClick = { viewModel.select(entry.key) },
                        )
                    }
                }
            }
        }
    }

    if (tablet) {
        Row(Modifier.fillMaxSize()) {
            StoreRail(
                viewModel = viewModel,
                onSearch = { viewModel.searchOpen = true; viewModel.closeDetail() },
                onFilter = chooseFilter,
                onOpenSystems = onOpenSystems,
                modifier = Modifier.width(if (layout.widthDp < 840f) 204.dp else 236.dp),
            )
            Box(Modifier.fillMaxHeight().width(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
            content(Modifier.weight(1f).fillMaxHeight().padding(start = 16.dp, end = 16.dp))
        }
    } else {
        content(Modifier.fillMaxSize().padding(horizontal = layout.gutter))
    }
}

/** What the page says when its list is empty. */
@Composable
private fun emptyWord(viewModel: DiscoverViewModel): String = stringResource(
    when {
        viewModel.loading -> R.string.discover_loading
        viewModel.entries.isEmpty() -> R.string.builds_game_list_empty
        else -> R.string.discover_no_match
    },
)

/**
 * A game opened from its card, in the cards' place: the way back, then one page that scrolls whole - its art with the
 * system's band (not on a short screen: the cover screen on its side) and what can be done with it ([EntryDetail]).
 */
@Composable
private fun StoreDetail(
    viewModel: DiscoverViewModel,
    entry: DiscoverEntry,
    onPort: (File) -> Unit,
    onOpenSources: () -> Unit,
    onOpenInLibrary: (String) -> Unit,
    banner: Boolean,
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { viewModel.closeDetail() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back))
            }
            Text(
                viewModel.platformName(entry.platformId),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            EntryDetail(viewModel, entry, onPort, onOpenSources, onOpenInLibrary) {
                if (banner) BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val height = minOf(maxWidth * 9f / 16f, 320.dp)
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))) {
                        SystemBand(viewModel, entry.platformId, height = 22.dp)
                        StoreArtBox(viewModel, entry, Modifier.fillMaxWidth().height(height))
                    }
                }
            }
        }
    }
}

/**
 * How many games the page has and how many the player has files for, the games the systems they turned off hide (a tap
 * opens Settings > Ports); under it, only when there is something to say, a source that gave no list, or the way to add
 * the first one (a tap opens the sources).
 */
@Composable
private fun SummaryLine(viewModel: DiscoverViewModel, onOpenSources: () -> Unit, onOpenSystems: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(R.string.store_summary, viewModel.shown.size, viewModel.withFiles),
                style = MaterialTheme.typography.bodySmall,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (viewModel.hiddenGames > 0) SummaryLink(stringResource(R.string.store_hidden, viewModel.hiddenGames), NxPalette.Accent, onOpenSystems)
        }
        for (s in viewModel.snapshot.statuses.filter { it.error != null }.take(2)) {
            SummaryLink("${statusName(s)}: ${stringResource(errorLabel(s.error))}", NxPalette.Danger, onOpenSources)
        }
        if (!viewModel.hasSources) SummaryLink(stringResource(R.string.discover_add_sources), NxPalette.Brand, onOpenSources)
    }
}

@Composable
private fun SummaryLink(text: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick).padding(vertical = 4.dp),
    )
}

/** The selected game's detail: a Switch game's ([GameDetail]) or a port game's ([PortGameDetail]). */
@Composable
private fun EntryDetail(
    viewModel: DiscoverViewModel,
    entry: DiscoverEntry,
    onPort: (File) -> Unit,
    onOpenSources: () -> Unit,
    onOpenInLibrary: (String) -> Unit,
    header: @Composable () -> Unit,
) {
    when (entry) {
        is DiscoverEntry.Switch -> GameDetail(viewModel, entry.game, onPort, onOpenSources, onOpenInLibrary, header)
        is DiscoverEntry.Ported -> PortGameDetail(viewModel, entry.game, onOpenSources, header)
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
    header: @Composable () -> Unit = {},
) {
    val links = viewModel.filesOf(game.titleId)
    val scroll = remember(game.titleId) { androidx.compose.foundation.ScrollState(0) }
    val inLibrary = viewModel.inLibrary(game.titleId)
    GlassPanel(modifier = Modifier.fillMaxSize(), contentPadding = 16.dp) {
        Column(Modifier.verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            header()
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

            if (game.recomp) {
                val local = viewModel.localBase(game.titleId)
                com.nx.android.feature.recomp.RecompCard(
                    viewModel.recomp, game.titleId, viewModel.recompRequest(game),
                    onPorter = if (game.porter && local != null) ({ onPort(File(local.file.location)) }) else null,
                )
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
                        progress = viewModel.downloads.progressOf(link.file.key),
                        onAct = { viewModel.act(game, link, onPort) },
                        onCancel = { viewModel.cancel(link) },
                        // the engine's card above has the button; a second base game (another region) keeps its own
                        act = if (!game.recomp) R.string.discover_port
                        else if (link == viewModel.localBase(game.titleId)) null else R.string.recomp_build,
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
            if (game.recomp) ReadyStep(inLibrary || viewModel.recomp.isBuilt(game.titleId), stringResource(R.string.recomp_step_built))
            else ReadyStep(inLibrary, stringResource(R.string.discover_step_port))
        }
    }
}
