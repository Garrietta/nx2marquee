package com.nx.android.feature.discover

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.components.cachedCover
import com.nx.android.core.ui.components.loadCover
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.domain.discover.DiscoverFilter
import com.nx.android.domain.discover.DiscoverMatcher
import com.nx.android.domain.ports.PortSystems
import com.nx.android.domain.ports.SystemFamily

/*
 * The Ports page as a storefront, after the Switch 2's eShop: cards of key art with a band in the system maker's
 * colour, the game's name and a tag for what the player can do with it; on a tablet-size screen a side bar (a red
 * head, the lists, the systems), on the folded phone a top bar.
 */

/** A system maker's colour, the band of its cards: Nintendo red, PlayStation blue, Xbox green, grey for the rest. */
internal fun familyColor(family: SystemFamily): Color = when (family) {
    SystemFamily.NINTENDO -> NxPalette.SwitchRed
    SystemFamily.PLAYSTATION -> Color(0xFF0070D1)
    SystemFamily.XBOX -> Color(0xFF107C10)
    SystemFamily.OTHER -> Color(0xFF5F6368)
}

/** A system's band colour by the catalog's id. */
internal fun DiscoverViewModel.bandColor(platformId: String): Color =
    familyColor(PortSystems.family(platformId, platformName(platformId)))

/** A filled tag's ground: white text on it is readable in both themes. */
private val TagGreen = Color(0xFF188038)

/** The Switch 2's focus ring: blue to violet to pink, all the way round. */
private val FocusRing = Brush.sweepGradient(
    listOf(Color(0xFF2D8CF0), Color(0xFF8E6CF5), Color(0xFFF06BB0), Color(0xFF45C7F0), Color(0xFF2D8CF0)),
)

private val dark: Boolean get() = NxPalette.Surface.luminance() < 0.5f

// ---- the card ---------------------------------------------------------------------------------------------

/**
 * One game of the store: the band with its system, the key art (the logo over it where the catalog has one), the
 * name with a tag for what the player can do (ready to port or to play, has files, in the library), and a line of
 * what is known (its status for Android or its kind of port, where its files are).
 */
@Composable
internal fun StoreCard(
    viewModel: DiscoverViewModel,
    entry: DiscoverEntry,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(10.dp)
    LaunchedEffect(entry.key, viewModel.storeArtKnown) { viewModel.wantArt(entry) }
    Column(
        modifier
            .fillMaxWidth()
            .shadow(if (dark) 0.dp else 3.dp, shape, clip = false)
            .clip(shape)
            .background(NxPalette.Surface)
            .then(if (focused) Modifier.border(BorderStroke(3.dp, FocusRing), shape) else Modifier)
            .clickable(onClick = onClick),
    ) {
        SystemBand(viewModel, entry.platformId, height = 22.dp)
        StoreArtBox(viewModel, entry, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    entry.name,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                storeTag(viewModel, entry)?.let { tag ->
                    Spacer(Modifier.width(8.dp))
                    StoreTag(tag)
                }
            }
            MetaLine(viewModel, entry)
        }
    }
}

/** The band across the top of a card: the system's short name on its maker's colour. */
@Composable
internal fun SystemBand(viewModel: DiscoverViewModel, platformId: String, height: Dp) {
    Box(
        Modifier.fillMaxWidth().height(height).background(viewModel.bandColor(platformId)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            viewModel.platformShort(platformId),
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
            maxLines = 1,
        )
    }
}

/** A card's tag: what the player can do with the game, in the eShop's small capsule. */
internal data class StoreTagSpec(val text: String, val color: Color, val filled: Boolean)

@Composable
private fun storeTag(viewModel: DiscoverViewModel, entry: DiscoverEntry): StoreTagSpec? = when (entry) {
    is DiscoverEntry.Switch -> {
        val id = entry.game.titleId
        when {
            viewModel.inLibrary(id) -> StoreTagSpec(stringResource(R.string.store_tag_library), NxPalette.Ready, filled = false)
            entry.game.ported && DiscoverMatcher.hasBase(viewModel.filesOf(id)) ->
                StoreTagSpec(stringResource(R.string.discover_filter_ready), TagGreen, filled = true)
            viewModel.filesOf(id).isNotEmpty() -> StoreTagSpec(stringResource(R.string.discover_filter_files), NxPalette.Brand, filled = false)
            viewModel.magnetsOf(id).isNotEmpty() -> StoreTagSpec(stringResource(R.string.store_tag_magnet), NxPalette.Brand, filled = false)
            else -> null
        }
    }
    is DiscoverEntry.Ported -> {
        val game = entry.game
        val installed = viewModel.installedPort(game) != null
        val files = viewModel.portFilesOf(game).isNotEmpty()
        when {
            installed && viewModel.localPortFile(game) != null ->
                StoreTagSpec(stringResource(R.string.store_tag_play), TagGreen, filled = true)
            files -> StoreTagSpec(stringResource(R.string.discover_filter_files), NxPalette.Brand, filled = false)
            viewModel.portMagnetsOf(game).isNotEmpty() -> StoreTagSpec(stringResource(R.string.store_tag_magnet), NxPalette.Brand, filled = false)
            installed -> StoreTagSpec(stringResource(R.string.port_app_installed), NxPalette.Accent, filled = false)
            else -> null
        }
    }
}

@Composable
private fun StoreTag(tag: StoreTagSpec) {
    val shape = RoundedCornerShape(4.dp)
    Text(
        tag.text,
        color = if (tag.filled) Color.White else tag.color,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier
            .clip(shape)
            .then(if (tag.filled) Modifier.background(tag.color) else Modifier.border(1.dp, tag.color, shape))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** What is known about the game: its status for Android (a Switch game) or its kind of port, then where its files are. */
@Composable
private fun MetaLine(viewModel: DiscoverViewModel, entry: DiscoverEntry) {
    val (text, color) = when (entry) {
        is DiscoverEntry.Switch -> stringResource(readinessLabel(entry.game)) to readinessColor(entry.game.readiness)
        is DiscoverEntry.Ported -> {
            val type = stringResource(portTypeLabel(entry.game.type))
            val n = entry.game.ports.size
            (if (n > 1) "$type · ${stringResource(R.string.store_ports_count, n)}" else type) to NxPalette.Accent
        }
    }
    val sources = when (entry) {
        is DiscoverEntry.Switch -> DiscoverMatcher.sources(viewModel.filesOf(entry.game.titleId))
        is DiscoverEntry.Ported -> viewModel.portFilesOf(entry.game).map { it.file }.distinctBy { it.sourceId }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(
            text,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        for (s in sources.take(2)) SourceChip(sourceLabel(s), s.kind)
    }
}

/**
 * A card's picture. Wide art fills the card (Nintendo's own for a Switch game; a port's key art with its logo laid
 * over it, bottom left); box art (a poster, a port's cover) stands in the middle on a soft copy of itself. A game with
 * no art yet shows its name on its maker's colour; a picture still decoding shows nothing (no name flashing first).
 */
@Composable
internal fun StoreArtBox(viewModel: DiscoverViewModel, entry: DiscoverEntry, modifier: Modifier) {
    // worked out from the art stores but read as one value: a picture landing for another card does not draw this one
    val picture by remember(entry) {
        derivedStateOf {
            when (entry) {
                is DiscoverEntry.Switch -> viewModel.portArt.path(viewModel.switchWide(entry.game.titleId))
                    ?: viewModel.switchArt(entry.game.titleId)
                is DiscoverEntry.Ported -> viewModel.portArt.path(viewModel.cardArt(entry.game).picture)
            }
        }
    }
    val logo by remember(entry) {
        derivedStateOf { (entry as? DiscoverEntry.Ported)?.let { viewModel.portArt.path(viewModel.cardArt(it.game).logo) } }
    }
    val image by produceState(picture?.let { cachedCover(it) }, picture) {
        val path = picture
        if (path == null) value = null else loadCover(path, 960)?.let { value = it }
    }
    // a picture already decoded is there on the first frame; one that lands while the card is on screen fades in
    val shown by animateFloatAsState(if (image != null) 1f else 0f, tween(260), label = "storeArt")
    Box(modifier.background(if (dark) Color(0xFF1E1E21) else Color(0xFFE4E4E7))) {
        val bmp = image
        if (bmp == null || shown < 1f) {
            if (picture == null && !viewModel.artComing(entry)) NameCard(entry.name, viewModel.bandColor(entry.platformId))
        }
        if (bmp != null) Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown }) {
            if (bmp.width >= bmp.height * 1.3f) {
                Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium)
                logo?.let { LogoOver(it) }
            } else BoxArt(bmp)
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.LogoOver(path: String) {
    val logo by produceState(cachedCover(path), path) { value = loadCover(path, 640) }
    logo?.let {
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.35f))))
        Image(
            it, null,
            Modifier.align(Alignment.BottomStart).padding(12.dp).fillMaxWidth(0.5f).fillMaxHeight(0.42f),
            contentScale = ContentScale.Fit,
            alignment = Alignment.BottomStart,
        )
    }
}

@Composable
private fun BoxArt(bmp: ImageBitmap) {
    // the ground: the picture shrunk to a few pixels and drawn large, which is a blur for the price of none (a real one
    // on every card of the list is work for each frame of a scroll)
    val ground = remember(bmp) {
        runCatching {
            val soft = bmp.asAndroidBitmap()
            val tiny = android.graphics.Bitmap.createScaledBitmap(soft, 6, 8, true)
            android.graphics.Bitmap.createScaledBitmap(tiny, 48, 64, true).asImageBitmap()
        }.getOrNull()
    }
    Box(Modifier.fillMaxSize()) {
        if (ground != null) Image(ground, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.22f)))
        Image(
            bmp, null,
            Modifier.fillMaxHeight().padding(vertical = 10.dp).align(Alignment.Center)
                .shadow(8.dp, RoundedCornerShape(6.dp)).clip(RoundedCornerShape(6.dp)),
            contentScale = ContentScale.Fit,
        )
    }
}

@Composable
private fun NameCard(name: String, band: Color) {
    Box(
        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(band.copy(alpha = 0.92f), band.copy(alpha = 0.55f)))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name,
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(18.dp),
        )
    }
}

// ---- the side bar (a tablet-size screen) ------------------------------------------------------------------

/**
 * The store's side bar on a tablet-size screen (the unfolded phone, a tablet; either way up): the red head, the
 * search and the lists (all games, ready, has files, ported), then the systems the player keeps on (Settings >
 * Ports), and at the foot the ways to choose the systems, to the game sources and to read them again.
 */
@Composable
internal fun StoreRail(
    viewModel: DiscoverViewModel,
    searchOpen: Boolean,
    onSearch: () -> Unit,
    onFilter: (DiscoverFilter) -> Unit,
    onOpenSystems: () -> Unit,
    onOpenSources: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.width(240.dp).fillMaxHeight().background(NxPalette.Surface)) {
        StoreHead(viewModel, Modifier.fillMaxWidth())
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            RailEntry(Icons.Filled.Search, stringResource(R.string.store_search), selected = searchOpen, onClick = onSearch)
            for (f in listOf(DiscoverFilter.ALL, DiscoverFilter.READY, DiscoverFilter.HAS_FILES, DiscoverFilter.PORTED)) {
                RailEntry(
                    filterIcon(f),
                    stringResource(if (f == DiscoverFilter.ALL) R.string.store_all_games else filterLabel(f)),
                    selected = !searchOpen && viewModel.filter == f,
                    onClick = { onFilter(f) },
                )
            }
            Text(
                stringResource(R.string.store_systems),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 14.dp, top = 14.dp, bottom = 4.dp),
            )
            RailSystem(stringResource(R.string.discover_all_systems), viewModel.entries.size, null, viewModel.platform == null) {
                viewModel.platform = null
            }
            for (chip in viewModel.platforms) {
                RailSystem(chip.name, chip.count, viewModel.bandColor(chip.id), viewModel.platform == chip.id) {
                    viewModel.platform = if (viewModel.platform == chip.id) null else chip.id
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
            RailAction(Icons.Filled.FilterList, stringResource(R.string.store_choose_systems), onClick = onOpenSystems)
            RailAction(Icons.Filled.Tune, stringResource(R.string.discover_sources), onClick = onOpenSources)
            RailAction(Icons.Filled.Refresh, stringResource(R.string.discover_refresh), busy = viewModel.refreshing) { viewModel.refreshAll() }
        }
    }
}

/** The store's head colour: the chosen system's maker's, else the store's own red. */
@Composable
private fun headColor(viewModel: DiscoverViewModel): Color =
    animateColorAsState(viewModel.platform?.let { viewModel.bandColor(it) } ?: NxPalette.SwitchRed, tween(240), label = "storeHead").value

/** The store's head: the store's mark and its name, on [headColor]. */
@Composable
private fun StoreHead(viewModel: DiscoverViewModel, modifier: Modifier = Modifier) {
    Row(
        modifier.background(headColor(viewModel)).padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Storefront, null, Modifier.size(22.dp), tint = Color.White)
        Spacer(Modifier.width(10.dp))
        Text(
            stringResource(R.string.games_ports),
            color = Color.White,
            fontSize = 19.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

private fun filterIcon(f: DiscoverFilter): ImageVector = when (f) {
    DiscoverFilter.ALL -> Icons.Outlined.StarOutline
    DiscoverFilter.READY -> Icons.Filled.PlayCircle
    DiscoverFilter.HAS_FILES -> Icons.Filled.Folder
    DiscoverFilter.PORTED -> Icons.Filled.CheckCircle
}

/** A list of the side bar: the chosen one on a white card in the focus ring, a red bar at its left edge (the eShop's). */
@Composable
private fun RailEntry(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(
                if (selected) {
                    Modifier.shadow(if (dark) 0.dp else 2.dp, shape).clip(shape)
                        .background(if (dark) Color(0xFF3A3A3E) else Color.White)
                        .border(BorderStroke(2.5.dp, FocusRing), shape)
                } else Modifier.clip(shape),
            )
            .clickable(onClick = onClick)
            .padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.padding(start = 6.dp).width(4.dp).height(26.dp).clip(RoundedCornerShape(2.dp))
                .background(if (selected) NxPalette.SwitchRed else Color.Transparent),
        )
        Spacer(Modifier.width(10.dp))
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(12.dp))
        Text(
            label,
            fontSize = 16.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A system of the side bar: its maker's dot, its name and its number of games; the chosen one bold with a bar. */
@Composable
private fun RailSystem(name: String, count: Int, color: Color?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) (color ?: NxPalette.SwitchRed).copy(alpha = 0.12f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color ?: MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)))
        Spacer(Modifier.width(10.dp))
        Text(
            name,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text("$count", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RailAction(icon: ImageVector, label: String, busy: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = !busy, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        else Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---- the top bar (the folded phone) -------------------------------------------------------------------------

/**
 * The store's top bar on the folded phone (and any screen narrower than a tablet's): the red head with the search,
 * the refresh, the systems and the sources; under it the lists and the systems as rows of chips that scroll sideways.
 */
@Composable
internal fun StoreTopBar(
    viewModel: DiscoverViewModel,
    searchOpen: Boolean,
    onSearchOpen: (Boolean) -> Unit,
    onFilter: (DiscoverFilter) -> Unit,
    onOpenSystems: () -> Unit,
    onOpenSources: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(14.dp)).background(headColor(viewModel))
                .padding(start = 14.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (searchOpen) {
                StoreSearchField(viewModel, Modifier.weight(1f))
                IconButton(onClick = { viewModel.query = ""; onSearchOpen(false) }) {
                    Icon(Icons.Filled.Close, stringResource(R.string.common_close), tint = Color.White)
                }
            } else {
                Icon(Icons.Filled.Storefront, null, Modifier.size(22.dp), tint = Color.White)
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.games_ports),
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onSearchOpen(true) }) {
                    Icon(Icons.Filled.Search, stringResource(R.string.store_search), tint = Color.White)
                }
                if (viewModel.refreshing) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    }
                } else {
                    IconButton(onClick = { viewModel.refreshAll() }) {
                        Icon(Icons.Filled.Refresh, stringResource(R.string.discover_refresh), tint = Color.White)
                    }
                }
                IconButton(onClick = onOpenSystems) {
                    Icon(Icons.Filled.FilterList, stringResource(R.string.store_choose_systems), tint = Color.White)
                }
                IconButton(onClick = onOpenSources) {
                    Icon(Icons.Filled.Tune, stringResource(R.string.discover_sources), tint = Color.White)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (f in listOf(DiscoverFilter.ALL, DiscoverFilter.READY, DiscoverFilter.HAS_FILES, DiscoverFilter.PORTED)) {
                StoreChip(
                    stringResource(if (f == DiscoverFilter.ALL) R.string.store_all_games else filterLabel(f)),
                    selected = viewModel.filter == f,
                    color = NxPalette.SwitchRed,
                ) { onFilter(f) }
            }
        }
        if (viewModel.platforms.size > 1) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StoreChip(stringResource(R.string.discover_all_systems), viewModel.platform == null, Color(0xFF3C3C40)) {
                    viewModel.platform = null
                }
                for (chip in viewModel.platforms) {
                    StoreChip("${chip.name} ${chip.count}", viewModel.platform == chip.id, viewModel.bandColor(chip.id)) {
                        viewModel.platform = if (viewModel.platform == chip.id) null else chip.id
                    }
                }
            }
        }
    }
}

/** A chip of the top bar: the chosen one filled with its colour (a system's maker's), the rest outlined. */
@Composable
private fun StoreChip(text: String, selected: Boolean, color: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        text,
        fontSize = 13.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        modifier = Modifier
            .clip(shape)
            .background(if (selected) color else NxPalette.Surface)
            .border(1.dp, if (selected) color else MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

/** The search field: white on the red bar (the top bar) or on its own over the cards (the side bar's Search). */
@Composable
internal fun StoreSearchField(viewModel: DiscoverViewModel, modifier: Modifier = Modifier, onClose: (() -> Unit)? = null) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(
        modifier.height(38.dp).clip(RoundedCornerShape(50)).background(Color.White).padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, null, Modifier.size(18.dp), tint = Color(0xFF6B6B70))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (viewModel.query.isEmpty()) {
                Text(stringResource(R.string.discover_search_hint), fontSize = 15.sp, color = Color(0xFF8A8A8E), maxLines = 1)
            }
            BasicTextField(
                value = viewModel.query,
                onValueChange = { viewModel.query = it },
                singleLine = true,
                textStyle = TextStyle(fontSize = 15.sp, color = Color(0xFF111111)),
                cursorBrush = SolidColor(NxPalette.SwitchRed),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        if (onClose != null) {
            IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Filled.Close, stringResource(R.string.common_close), Modifier.size(18.dp), tint = Color(0xFF6B6B70))
            }
        }
    }
}
