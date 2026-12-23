package com.nx.android.feature.discover

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.components.Hint
import com.nx.android.core.ui.components.cachedCover
import com.nx.android.core.ui.components.loadCover
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.theme.NxLook
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.core.ui.theme.ShelfRoom
import com.nx.android.domain.discover.DiscoverFilter
import com.nx.android.domain.look.BoxPaint
import com.nx.android.domain.look.BoxSize
import com.nx.android.domain.look.BoxSizes
import com.nx.android.domain.look.LookColors
import com.nx.android.domain.look.ShelfMedias
import com.nx.android.domain.ports.SystemFamily
import com.nx.android.feature.look.FitTitle
import com.nx.android.feature.look.LookChip
import com.nx.android.feature.look.GameBox
import com.nx.android.feature.look.MainButton
import com.nx.android.feature.look.NameOnBox
import com.nx.android.feature.look.PlankEdge
import com.nx.android.feature.look.PlankFace
import com.nx.android.feature.look.plank
import com.nx.android.domain.look.BoxSource
import com.nx.android.feature.look.rememberBoxLook
import com.nx.android.core.image.samplePixels
import com.nx.android.feature.look.shelfMark
import com.nx.android.feature.switch2.LocalShellInsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * The Ports page in the Spotlight and Shelf looks. Spotlight: the first game's key art across the top, then cards of
 * key art on the art's own colour. Shelf: the shop, every game a case on a plank with a paper tag under it. Both have
 * the same chips: the lists, the makers in their colours, and a chosen maker's systems.
 */

/** How many rows of the grid come before the games: the feature (Spotlight), the chips, the counts. */
internal fun lookHeads(feature: Boolean): Int = if (feature) 3 else 2

/**
 * @param feature the game across the top (Spotlight, and not while searching)
 * @param onColumns the games in a row, for the gamepad's up and down
 */
@Composable
internal fun LookPorts(
    viewModel: DiscoverViewModel,
    state: LazyGridState,
    feature: DiscoverEntry?,
    onColumns: (Int) -> Unit,
    onFilter: (DiscoverFilter) -> Unit,
    summary: @Composable () -> Unit,
    empty: String,
) {
    val shell = LocalShellInsets.current
    val layout = LocalWindowLayout.current
    val shelf = NxLook.shelf
    val narrow = layout.widthDp < 600f
    val gutter = if (narrow) 22.dp else 32.dp
    val shown = viewModel.shown
    val searching = viewModel.searchOpen || viewModel.query.isNotEmpty()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val across = maxWidth
        val gap = 16.dp
        val fit = (if (shelf) (across / 156.dp).toInt() else ((across - gutter * 2 + gap) / (196.dp + gap)).toInt()).coerceIn(2, 7)
        LaunchedEffect(fit) { onColumns(fit) }
        // the shop's boxes, all at one scale: three ordinary ones across the folded phone, or two that lie on their sides
        val shop = remember(shown, across, fit) { ShopSizes.of(shown.map { ShelfMedias.of(it.platformId, viewModel.platformName(it.platformId)).box }.distinct(), across.value / fit) }
        val tall = if (layout.short) maxHeight * 0.86f else (maxHeight * 0.56f).coerceIn(300.dp, 520.dp)
        if (feature != null) FeatureArt(viewModel, feature, tall, state)
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (shelf) fit * 2 else fit),
            state = state,
            horizontalArrangement = if (shelf) Arrangement.Start else Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(if (shelf) 10.dp else 18.dp),
            contentPadding = PaddingValues(
                start = if (shelf) 0.dp else gutter, end = if (shelf) 0.dp else gutter,
                top = if (feature != null) 0.dp else shell.top + if (searching) 58.dp else 0.dp,
                bottom = shell.bottom + 28.dp,
            ),
            modifier = Modifier.fillMaxSize(),
        ) {
            val whole: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
            if (feature != null) item(key = "feature", span = whole) { FeatureWords(viewModel, feature, tall) }
            item(key = "chips", span = whole) { Chips(viewModel, onFilter, inset = if (shelf) gutter else 0.dp) }
            item(key = "summary", span = whole) { Box(Modifier.padding(horizontal = if (shelf) gutter else 0.dp)) { summary() } }
            if (shown.isEmpty()) item(key = "nothing", span = whole) { Hint(empty, Modifier.padding(horizontal = if (shelf) gutter else 0.dp, vertical = 24.dp)) }
            val place: (LazyGridItemSpanScope.(DiscoverEntry) -> GridItemSpan)? = if (!shelf) null else { entry ->
                GridItemSpan(if (shop.wide(ShelfMedias.of(entry.platformId, viewModel.platformName(entry.platformId)).box)) 3 else 2)
            }
            items(shown, key = { it.key }, span = place, contentType = { "game" }) { entry ->
                val focused = viewModel.padFocus && entry.key == viewModel.selected?.key
                if (shelf) ShopCell(viewModel, entry, shop, across, focused) { viewModel.select(entry.key) }
                else ArtCard(viewModel, entry, focused) { viewModel.select(entry.key) }
            }
        }
        // what scrolls away goes under the page's ground, not through the header's words; the soft edge below the header is
        // there only while something is under it (at rest it would lie over the chips)
        val ground = NxPalette.Background
        Box(
            Modifier.fillMaxWidth().height(shell.top + 14.dp).drawBehind {
                val gone = if (state.firstVisibleItemIndex > 0) Float.MAX_VALUE else state.firstVisibleItemScrollOffset.toFloat()
                val soft = 14.dp.toPx()
                if (feature == null || gone > (tall.toPx() - size.height) * 0.4f) {
                    drawRect(ground, size = Size(size.width, size.height - soft))
                    val edge = if (feature == null) (gone / soft).coerceIn(0f, 1f) else 1f
                    if (edge > 0f) drawRect(
                        Brush.verticalGradient(listOf(ground.copy(alpha = edge), ground.copy(alpha = 0f)), startY = size.height - soft, endY = size.height),
                        Offset(0f, size.height - soft), Size(size.width, soft),
                    )
                }
            },
        )
        if (searching) Box(
            Modifier.padding(top = shell.top).fillMaxWidth().background(ground).padding(horizontal = gutter).padding(bottom = 12.dp),
        ) { StoreSearchField(viewModel, Modifier.fillMaxWidth(), onClose = { viewModel.closeSearch() }) }
    }
}

/** The lists, then the makers in their own colours; a chosen maker's systems on a row under them. */
@Composable
private fun Chips(viewModel: DiscoverViewModel, onFilter: (DiscoverFilter) -> Unit, inset: Dp) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = inset),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val lists = listOf(DiscoverFilter.ALL, DiscoverFilter.READY, DiscoverFilter.HAS_FILES)
            for (f in lists) LookChip(
                if (f == DiscoverFilter.ALL) "${stringResource(R.string.look_all)} ${viewModel.entries.size}" else stringResource(filterLabel(f)),
                chosen = viewModel.filter == f && (f != DiscoverFilter.ALL || viewModel.family == null),
            ) {
                if (f == DiscoverFilter.ALL) viewModel.family = null
                onFilter(f)
            }
            for (family in viewModel.families) LookChip(
                stringResource(familyLabel(family)), chosen = viewModel.family == family, color = familyColor(family),
            ) { viewModel.family = if (viewModel.family == family) null else family }
        }
        val systems = viewModel.familyPlatforms
        if (viewModel.family != null && systems.size > 1) Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = inset),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (s in systems) LookChip("${s.name} ${s.count}", chosen = viewModel.platform == s.id) {
                viewModel.platform = if (viewModel.platform == s.id) null else s.id
            }
        }
    }
}

private fun familyLabel(family: SystemFamily): Int = when (family) {
    SystemFamily.NINTENDO -> R.string.set_family_nintendo
    SystemFamily.PLAYSTATION -> R.string.set_family_playstation
    SystemFamily.XBOX -> R.string.set_family_xbox
    SystemFamily.OTHER -> R.string.look_family_other
}

/** What the player can do with a game in a word or two, or what kind of port it is. */
@Composable
private fun stateWord(viewModel: DiscoverViewModel, entry: DiscoverEntry): String = storeTag(viewModel, entry)?.text ?: when (entry) {
    is DiscoverEntry.Switch -> stringResource(readinessLabel(entry.game))
    is DiscoverEntry.Ported -> stringResource(portTypeLabel(entry.game.type))
}

// ---- Spotlight ----------------------------------------------------------------------------------------------

/** The featured game's key art across the top, going up with the page; the page takes its colours. */
@Composable
private fun FeatureArt(viewModel: DiscoverViewModel, entry: DiscoverEntry, tall: Dp, state: LazyGridState) {
    LaunchedEffect(entry.key, viewModel.storeArtKnown) { viewModel.wantArt(entry) }
    val path by remember(entry) { derivedStateOf { viewModel.widePicture(entry) } }
    val image by produceState(path?.let { cachedCover(it) }, path) {
        val p = path
        value = if (p == null) null else loadCover(p, 1600)
        val pixels = value?.let { withContext(Dispatchers.Default) { samplePixels(it) } }
        if (pixels != null) NxLook.tintFrom(withContext(Dispatchers.Default) { LookColors.of(pixels) })
    }
    val ground = NxPalette.Background
    val band = viewModel.bandColor(entry.platformId)
    Box(
        Modifier.fillMaxWidth().height(tall + 40.dp).graphicsLayer {
            translationY = if (state.firstVisibleItemIndex == 0) -state.firstVisibleItemScrollOffset.toFloat() else -size.height
        },
    ) {
        val bmp = image
        if (bmp != null) Image(
            bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
            alignment = BiasAlignment(0f, if (bmp.width > bmp.height) 0f else -0.5f), filterQuality = FilterQuality.High,
        )
        else Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(band.copy(alpha = 0.55f), ground))))
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to ground.copy(alpha = 0.78f), 0.2f to ground.copy(alpha = 0.12f), 0.42f to ground.copy(alpha = 0.1f),
                    0.74f to ground.copy(alpha = 0.78f), 1f to ground,
                ),
            ),
        )
    }
}

@Composable
private fun FeatureWords(viewModel: DiscoverViewModel, entry: DiscoverEntry, tall: Dp) {
    val layout = LocalWindowLayout.current
    val narrow = layout.widthDp < 600f
    BoxWithConstraints(Modifier.fillMaxWidth().height(tall), contentAlignment = Alignment.BottomStart) {
        val room = (if (narrow) maxWidth else maxWidth * 0.66f).coerceAtMost(620.dp)
        val shade = Shadow(NxPalette.Background.copy(alpha = 0.8f), Offset(0f, 2f), 18f)
        val words = @Composable { modifier: Modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FitTitle(entry.name, max = if (narrow) 40 else 54, min = 26, lines = if (layout.short) 1 else 2, width = room, style = TextStyle(shadow = shade))
                Text(
                    "${viewModel.platformName(entry.platformId)} · ${stateWord(viewModel, entry)}", color = Color.White, fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.copy(shadow = shade),
                )
            }
        }
        val button = @Composable {
            MainButton(null, stringResource(R.string.look_see_game), Color.White, NxPalette.OnCream, RoundedCornerShape(50), 52.dp) { viewModel.select(entry.key) }
        }
        if (narrow) Column(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            words(Modifier.fillMaxWidth())
            button()
        } else Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
            words(Modifier.width(room))
            Spacer(Modifier.weight(1f))
            button()
        }
    }
}

/** A game as its key art, its system on the maker's colour in the corner, its name and its state under it. */
@Composable
private fun ArtCard(viewModel: DiscoverViewModel, entry: DiscoverEntry, focused: Boolean, onClick: () -> Unit) {
    LaunchedEffect(entry.key, viewModel.storeArtKnown) { viewModel.wantArt(entry) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = entry.name, onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp)).background(NxPalette.Surface)
                .then(if (focused) Modifier.border(3.dp, Color.White, RoundedCornerShape(16.dp)) else Modifier),
        ) {
            StoreArtBox(viewModel, entry, Modifier.fillMaxSize())
            Text(
                viewModel.platformShort(entry.platformId), color = Color.White, fontSize = 11.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(50)).background(viewModel.bandColor(entry.platformId))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            )
        }
        Text(
            entry.name, color = Color.White, fontSize = 16.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 9.dp),
        )
        val ready = storeTag(viewModel, entry)?.filled == true
        Text(
            stateWord(viewModel, entry), color = if (ready) NxPalette.Ready else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp, fontWeight = if (ready) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---- Shelf --------------------------------------------------------------------------------------------------

/**
 * How large the shop's boxes stand: [scale] dp a millimetre for all of them, [room] the height kept over a plank for the
 * tallest, [cell] an ordinary place's width.
 */
private class ShopSizes(val scale: Float, val room: Dp, private val cell: Float) {
    /** A box that lies on its side (Super Nintendo, Nintendo 64) takes half as much again. */
    fun wide(box: BoxSize): Boolean = box.across * scale > cell - 4f

    companion object {
        /** An ordinary place holds a jewel case, the widest box that stands upright. */
        fun of(boxes: List<BoxSize>, cell: Float): ShopSizes {
            val scale = ((cell - 14f) / 147f).coerceAtMost(1.1f)
            return ShopSizes(scale, ((boxes.maxOfOrNull { it.height } ?: BoxSizes.DVD.height) * scale).dp, cell)
        }
    }
}

private val TagGreen = Color(0xFF0D6B34)
private val TagBlue = Color(0xFF0053A6)
private val TagGrey = Color(0xFF4C5A68)

/** A game of the shop: its box on the plank, and the paper tag hung from the plank's edge. */
@Composable
private fun ShopCell(viewModel: DiscoverViewModel, entry: DiscoverEntry, sizes: ShopSizes, across: Dp, focused: Boolean, onClick: () -> Unit) {
    LaunchedEffect(entry.key, viewModel.storeArtKnown) { viewModel.wantBox(entry) }
    val tag = storeTag(viewModel, entry)
    Box(Modifier.fillMaxWidth().clickable(onClickLabel = entry.name, onClick = onClick)) {
        // the plank runs on to the wall, under the games after this one (each draws its own part over it)
        Box(
            Modifier.fillMaxWidth().padding(top = sizes.room + 8.dp).height(PlankFace + PlankEdge + 24.dp)
                .layout { measurable, constraints ->
                    val p = measurable.measure(constraints.copy(minWidth = across.roundToPx(), maxWidth = across.roundToPx()))
                    layout(constraints.maxWidth, p.height) { p.place(0, 0) }
                }.plank(),
        )
        Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.height(sizes.room), contentAlignment = Alignment.BottomCenter) {
                ShopBox(viewModel, entry, sizes.scale, Modifier.shelfMark({ if (focused) 1f else 0f }, 3.dp))
            }
            Column(
                Modifier.padding(top = 13.dp, start = 6.dp, end = 6.dp).fillMaxWidth().clip(RoundedCornerShape(3.dp)).background(ShelfRoom.Paper)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    entry.name, color = ShelfRoom.Ink, fontSize = 14.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    // (a short name stands in the middle of two lines' room: the tags of a shelf are all as tall)
                    modifier = Modifier.heightIn(min = with(LocalDensity.current) { 32.sp.toDp() }).wrapContentHeight(Alignment.CenterVertically),
                )
                Text(
                    stateWord(viewModel, entry), color = if (tag == null) TagGrey else if (tag.filled) TagGreen else TagBlue,
                    fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The game's box: the scan of the real one, else the art the store has, else its name. [px] and [onPaint] as in ItemBox. */
@Composable
internal fun ShopBox(
    viewModel: DiscoverViewModel, entry: DiscoverEntry, scale: Float, modifier: Modifier, px: Int = 512, onPaint: ((BoxPaint) -> Unit)? = null,
) {
    val media = ShelfMedias.of(entry.platformId, viewModel.platformName(entry.platformId))
    val url = viewModel.boxScanUrl(entry)
    LaunchedEffect(url) { if (url != null) viewModel.wantBoxScan(url) }
    val scan = url?.let { viewModel.boxScan(it) }
    val art by remember(entry) { derivedStateOf { viewModel.boxPicture(entry) } }
    val scanned by produceState(scan?.let { cachedCover(it) }, scan, px) { value = scan?.let { loadCover(it, px) } }
    val image by produceState(art?.let { cachedCover(it) }, art, px) { value = art?.let { loadCover(it, px) } }
    // a scan of another shape than the box (a download's square icon) is no better than the store's art
    val front = scanned?.takeIf { media.box.isFront(it.width.toFloat() / it.height) }
    val picture = front ?: image ?: scanned
    val look = rememberBoxLook(viewModel.looks, if (front == null && image != null) art else scan, media, if (front != null) BoxSource.SCAN else BoxSource.ART)
    if (onPaint != null) LaunchedEffect(look) { look?.paint?.let(onPaint) }
    GameBox(media, viewModel.platformShort(entry.platformId), scale, entry.name, picture, look, modifier) { w, h ->
        if (art == null && scan == null && !viewModel.artComing(entry)) NameOnBox(entry.name, w, h)
    }
}
