package com.nx.android.feature.switch2

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PhotoSizeSelectLarge
import androidx.compose.material.icons.filled.PhotoSizeSelectSmall
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.image.Pictures
import com.nx.android.core.ui.components.CapsuleButton
import com.nx.android.core.ui.components.QuietButton
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.data.catalog.PosterSearch
import com.nx.android.domain.catalog.GameItem
import com.nx.android.domain.catalog.PosterHit
import com.nx.android.domain.catalog.WebImages
import com.nx.android.domain.look.IconArt
import com.nx.android.domain.look.IconFrame
import com.nx.android.domain.look.SystemHead
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.look.GameTile
import com.nx.android.feature.look.LookChip
import com.nx.android.feature.look.TILE_CORNER
import com.nx.android.feature.look.TileHead
import com.nx.android.feature.look.headOf
import com.nx.android.feature.look.rememberIconLook
import com.nx.android.feature.look.systemIdOf
import com.nx.android.feature.look.systemNameOf
import java.io.File
import kotlin.math.ln
import kotlin.math.pow
import kotlinx.coroutines.launch

/** A picture on its way to be a game's icon: the file, its shape, the part of it to begin with and where it came from. */
private class Framing(val file: File, val shape: Float, val start: IconFrame, val source: String?)

/**
 * The picture on a game's icon. Every picture there is for the name is shown as the icon it would make, under the system's own header; a tap
 * brings it up large to be moved and zoomed ([FrameStep]), and only "Use this icon" sets it. The first one is the icon as it is now, to be
 * framed anew. Google Images, what was copied and the phone's photos go the same way.
 */
@Composable
internal fun IconBody(viewModel: GamesViewModel, game: GameItem, narrow: Boolean, typing: Typing, onDismiss: () -> Unit, modifier: Modifier) {
    val ctx = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    var term by rememberSaveable(game.key) { mutableStateOf(game.title) }
    var query by rememberSaveable(game.key) { mutableStateOf(game.title) }
    var google by rememberSaveable(game.key) { mutableStateOf(false) }
    var square by rememberSaveable { mutableStateOf(false) }
    // the picture being fetched (its address, or what stands for one), and the one being framed
    var coming by remember(game.key) { mutableStateOf<String?>(null) }
    var framing by remember(game.key) { mutableStateOf<Framing?>(null) }
    var saving by remember { mutableStateOf(false) }
    val low = headOf(game).low
    val result by produceState<PosterSearch?>(null, game.key, query) {
        value = null
        value = viewModel.searchIcons(game, query, low)
    }
    val now = viewModel.infoOf(game)?.shown
    val nowLook = rememberIconLook(viewModel.icons, now, game)

    fun say(text: Int) = Toast.makeText(ctx, ctx.getString(text), Toast.LENGTH_SHORT).show()
    fun search() {
        focus.clearFocus()
        google = false
        query = term.trim().ifEmpty { game.title }
    }
    /** Fetches a picture and brings it up to be framed. */
    fun bring(what: String, source: String?, fetch: suspend () -> File?) {
        if (coming != null) return
        coming = what
        scope.launch {
            val file = fetch()
            val look = file?.let { viewModel.icons.worked(it.path, systemIdOf(game), systemNameOf(game)) }
            coming = null
            if (file == null || look == null) say(R.string.icon_failed) else framing = Framing(file, look.shape, look.frame, source)
        }
    }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) bring("photo", "Photos") { viewModel.pullFrom(uri, low) }
    }

    Box(modifier) {
        // (under the picture being framed the page stays as it was, for the way back)
        Column(if (framing != null) Modifier.fillMaxSize().graphicsLayer { alpha = 0f }.clearAndSetSemantics { } else Modifier.fillMaxSize()) {
            if (!typing.bare) {
                NameField(term, { term = it }, ::search, typing)
                Spacer(Modifier.height(10.dp))
            }
            if (google) {
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    GoogleImages(
                        address = WebImages.googleIconUrl(query, square),
                        onPick = { hit -> if (framing == null) bring(hit.url, hit.source) { viewModel.pull(hit, low, small = true) } },
                        onBack = { google = false }, closes = false, typing = typing, modifier = Modifier.fillMaxSize(),
                    )
                    if (coming != null) Waiting()
                }
                if (typing.bare) return@Column
                Spacer(Modifier.height(6.dp))
                GoogleHint(stringResource(R.string.icon_google_hint))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PickerWay(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.icon_all)) { google = false }
                    Spacer(Modifier.weight(1f))
                    LookChip(stringResource(R.string.icon_square_only), square) { square = !square }
                }
                return@Column
            }
            val r = result
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = if (narrow) 100.dp else 124.dp),
                contentPadding = PaddingValues(top = 2.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                if (now != null && nowLook != null) item(key = "now") {
                    HitTile(
                        stringResource(R.string.icon_now), busy = false, enabled = coming == null, strong = true,
                        onClick = { framing = Framing(File(now.path), nowLook.shape, nowLook.frame, now.source) },
                    ) { side -> GameTile(viewModel, game, side) }
                }
                if (r != null) items(r.hits, key = { it.source + it.url }) { hit ->
                    val from = if (hit.source == WebImages.SOURCE) stringResource(R.string.poster_source_web) else hit.source
                    HitTile(
                        if (hit.width > 0 && hit.height > 0) "$from · ${hit.width}×${hit.height}" else from, busy = coming == hit.url, enabled = coming == null,
                        onClick = { bring(hit.url, hit.source) { viewModel.pull(hit, low) } },
                    ) { side -> HitArt(viewModel, game, r.thumbs[hit], hit.name, side) }
                } else item(key = "searching", span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.fillMaxWidth().padding(top = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = NxPalette.FocusCyan)
                        Spacer(Modifier.height(10.dp))
                        Text(stringResource(R.string.icon_searching), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                }
                if (r != null && r.hits.isEmpty()) item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        if (r.reached) stringResource(R.string.icon_none_found, query) else stringResource(R.string.poster_offline),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp),
                    )
                }
                if (r != null && !r.steamGridReady) item(key = "key", span = { GridItemSpan(maxLineSpan) }) { KeyHint(stringResource(R.string.icon_steamgrid_hint)) }
            }
            PickerWays {
                PickerWay(Icons.Filled.Search, stringResource(R.string.picker_google)) { focus.clearFocus(); google = true }
                PickerWay(Icons.Filled.PhotoLibrary, stringResource(R.string.picker_photos), enabled = coming == null) {
                    photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                PickerWay(Icons.Filled.ContentPaste, stringResource(R.string.poster_paste), enabled = coming == null) {
                    val (uri, link) = copied(ctx)
                    when {
                        uri != null -> bring("copy", "Photos") { viewModel.pullFrom(uri, low) }
                        link != null -> bring(link, "Link") { viewModel.pull(PosterHit(link, link, game.title, "Link"), low) }
                        else -> Toast.makeText(ctx, ctx.getString(R.string.poster_paste_empty), Toast.LENGTH_LONG).show()
                    }
                }
                if (viewModel.infoOf(game)?.icon?.picked == true) PickerWay(Icons.Filled.AutoAwesome, stringResource(R.string.icon_auto)) {
                    viewModel.clearIcon(game)
                    say(R.string.icon_auto_done)
                    onDismiss()
                }
            }
        }
        framing?.let { picture ->
            FrameStep(game, picture, saving, onBack = { framing = null }) { frame ->
                saving = true
                scope.launch {
                    val ok = viewModel.useIcon(game, picture.file, frame, picture.source)
                    saving = false
                    say(if (ok) R.string.icon_set else R.string.icon_failed)
                    if (ok) onDismiss()
                }
            }
        }
    }
}

/** Nothing under this is touched through it. */
@Composable
private fun Modifier.untouched(): Modifier = clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}

/** A picture is being fetched over Google's page. */
@Composable
private fun BoxScope.Waiting() {
    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.45f)).untouched(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Color.White)
    }
}

/** One icon of the picker, and a line on it. */
@Composable
private fun HitTile(line: String, busy: Boolean, enabled: Boolean, strong: Boolean = false, onClick: () -> Unit, tile: @Composable BoxScope.(Dp) -> Unit) {
    val view = LocalView.current
    // (the line belongs to the tile: a tap on it is one on the picture)
    Column(Modifier.clip(RoundedCornerShape(10.dp)).clickable(enabled = enabled, role = Role.Button) { view.switchTap(); onClick() }.padding(bottom = 3.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f)) {
            val side = maxWidth
            Box(Modifier.size(side).clip(RoundedCornerShape(side * TILE_CORNER)).background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))) {
                tile(side)
                if (busy) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                }
            }
        }
        Text(
            line, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (strong) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 5.dp),
        )
    }
}

/** A picture that was found, as the icon it would make. */
@Composable
private fun BoxScope.HitArt(viewModel: GamesViewModel, game: GameItem, thumb: String?, name: String, side: Dp) {
    val px = with(LocalDensity.current) { side.roundToPx() }
    val id = systemIdOf(game)
    val image by produceState<ImageBitmap?>(null, thumb, px) {
        value = thumb?.let { path ->
            viewModel.icons.worked(path, id, systemNameOf(game))?.let { look -> Pictures.part(path, look.window(), px, (px / SystemHead.ART + 0.5f).toInt()) }
        }
    }
    val top = side * SystemHead.SHARE
    image?.let {
        Image(it, name, Modifier.padding(top = top).size(side, side - top), contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.High)
    }
    TileHead(headOf(game), side)
}

/** What a tap beside the slider zooms by. */
private const val ZOOM_STEP = 0.1f

@Composable
private fun ZoomStep(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val view = LocalView.current
    IconButton(onClick = { view.switchTap(); onClick() }, enabled = enabled) {
        Icon(icon, label, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * The picture that is to be a game's icon, large and under its header, and the rest of it faint round it: a finger moves it, two fingers or
 * the slider zoom it. It always fills the icon.
 */
@Composable
private fun FrameStep(game: GameItem, picture: Framing, saving: Boolean, onBack: () -> Unit, onUse: (IconFrame) -> Unit) {
    val view = LocalView.current
    val shape = picture.shape
    val most = remember(picture) { IconArt.widest(shape) }
    var frame by remember(picture) { mutableStateOf(IconArt.kept(picture.start, shape)) }
    val image by produceState<ImageBitmap?>(null, picture) { value = Pictures.load(picture.file.path, 1600) }
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().untouched(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.icon_frame_title), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        Text(
            stringResource(R.string.icon_frame_hint), fontSize = 13.5.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 3.dp, bottom = 10.dp),
        )
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).clipToBounds(), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth * 0.8f, maxHeight - 20.dp, 340.dp).coerceAtLeast(96.dp)
            val top = side * SystemHead.SHARE
            val px = with(LocalDensity.current) { side.toPx() }
            val move = stringResource(R.string.icon_frame_title)
            Box(
                Modifier.fillMaxSize().semantics { contentDescription = move }.pointerInput(picture, px) {
                    // the middle of the place the art has, under the header
                    val middle = Offset(size.width / 2f, size.height / 2f + px * SystemHead.SHARE / 2)
                    detectTransformGestures { at, pan, zoom, _ ->
                        val wide = (frame.wide / zoom).coerceIn(most / IconArt.MOST, most)
                        // what is under the fingers stays under them
                        val across = (at.x - middle.x) / px
                        val down = (at.y - middle.y) / px
                        frame = IconArt.kept(
                            IconFrame(
                                frame.x + across * (frame.wide - wide) - pan.x / px * wide,
                                frame.y + (down * (frame.wide - wide) - pan.y / px * wide) * shape, wide,
                            ),
                            shape,
                        )
                    }
                },
            )
            // the whole picture, faint, where it goes on past the icon
            image?.let { im ->
                Spacer(
                    Modifier.size(side, side - top).graphicsLayer { translationY = top.toPx() / 2 }.drawBehind {
                        val wide = size.width / frame.wide
                        val tall = wide / shape
                        drawImage(
                            im, dstOffset = IntOffset((size.width / 2 - frame.x * wide).toInt(), (size.height / 2 - frame.y * tall).toInt()),
                            dstSize = IntSize(wide.toInt(), tall.toInt()), alpha = 0.22f, filterQuality = FilterQuality.Low,
                        )
                    },
                )
            }
            val round = RoundedCornerShape(side * TILE_CORNER)
            Box(Modifier.size(side).shadow(12.dp, round).clip(round).background(NxPalette.Surface)) {
                image?.let { im ->
                    Spacer(
                        Modifier.padding(top = top).size(side, side - top).drawBehind {
                            val cut = IconArt.window(frame, shape)
                            drawImage(
                                im, srcOffset = IntOffset((cut.left * im.width).toInt(), (cut.top * im.height).toInt()),
                                srcSize = IntSize((cut.wide * im.width).toInt().coerceAtLeast(1), (cut.tall * im.height).toInt().coerceAtLeast(1)),
                                dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.High,
                            )
                        },
                    )
                }
                TileHead(headOf(game), side)
                if (image == null || saving) CircularProgressIndicator(color = NxPalette.FocusCyan, modifier = Modifier.align(Alignment.Center))
            }
        }
        // even steps of the slider are even steps of the zoom
        fun zoom() = (ln(most / frame.wide) / ln(IconArt.MOST)).coerceIn(0f, 1f)
        fun zoomTo(to: Float) {
            frame = IconArt.kept(frame.copy(wide = most / IconArt.MOST.pow(to.coerceIn(0f, 1f))), shape)
        }
        var track by remember { mutableIntStateOf(0) }
        // every picture begins with the slider at its end: a finger that comes down beside it moves it as well
        val beside = rememberDraggableState { by -> if (track > 0) zoomTo(zoom() + by / track) }
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp).draggable(beside, Orientation.Horizontal, enabled = image != null && !saving),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val zoomWord = stringResource(R.string.icon_zoom)
            val ink = MaterialTheme.colorScheme.onBackground
            ZoomStep(Icons.Filled.PhotoSizeSelectSmall, stringResource(R.string.icon_zoom_out), zoom() > 0f) { zoomTo(zoom() - ZOOM_STEP) }
            Slider(
                value = zoom(), onValueChange = ::zoomTo, enabled = image != null && !saving,
                colors = SliderDefaults.colors(inactiveTrackColor = ink.copy(alpha = 0.16f), inactiveTickColor = ink.copy(alpha = 0.4f)),
                modifier = Modifier.weight(1f).onSizeChanged { track = it.width }.semantics { contentDescription = zoomWord },
            )
            ZoomStep(Icons.Filled.PhotoSizeSelectLarge, stringResource(R.string.icon_zoom_in), zoom() < 1f) { zoomTo(zoom() + ZOOM_STEP) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            QuietButton(stringResource(R.string.common_back), { view.switchTap(); onBack() }, enabled = !saving)
            Spacer(Modifier.width(12.dp))
            CapsuleButton(stringResource(R.string.icon_use), { view.switchTap(); onUse(frame) }, Modifier.weight(1f), enabled = !saving && image != null)
        }
    }
}
