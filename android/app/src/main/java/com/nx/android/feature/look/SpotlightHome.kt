package com.nx.android.feature.look

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.image.samplePixels
import com.nx.android.core.ui.components.cachedCover
import com.nx.android.core.ui.components.loadCover
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.nav.NavKey
import com.nx.android.core.ui.nav.OnNavKey
import com.nx.android.core.ui.theme.NxLook
import com.nx.android.domain.look.LookColors
import com.nx.android.domain.look.LookTint
import com.nx.android.domain.catalog.GameItem
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.switch2.ArtFace
import com.nx.android.feature.switch2.Face
import com.nx.android.feature.switch2.FocusFollower
import com.nx.android.feature.switch2.LocalShellInsets
import com.nx.android.feature.switch2.RecentPlays
import com.nx.android.feature.switch2.TileSnapFling
import com.nx.android.feature.switch2.anchorIndex
import com.nx.android.feature.switch2.keyOf
import com.nx.android.feature.switch2.rememberFace
import com.nx.android.feature.switch2.switchStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** The long side the backdrop's picture is decoded at. */
private const val BACKDROP_PX = 1600

/** What fills the screen behind a game. */
private sealed interface Scene {
    /** Not known yet: the plain ground. */
    data object Empty : Scene
    data class Art(val image: ImageBitmap, val wash: ImageBitmap?) : Scene
    data class AppIcon(val image: ImageBitmap, val wash: ImageBitmap?) : Scene
    /** No picture at all: soft shapes in the look's own colours. */
    data object Plain : Scene
}

/**
 * The Spotlight home: the focused game's art fills the screen and gives the page its colours, its name is set large
 * over it with Play and its options, and every game stands in one strip of square tiles at the foot.
 *
 * The strip moves a tile at a time, like the Switch 2 look's rail: the tile at its leading edge is the focused one.
 * A swipe over the art (up and down, or sideways) goes to the next game or the one before; a tap on the focused tile
 * plays it, on another brings it forward; a long press opens a game's options.
 *
 * @param tinting the app takes this home's colours (not while the Ports page has it in its own game's)
 * @param wideArt a wide picture for a game that has one (a port's or a Switch game's key art), else its cover is used
 */
@Composable
fun SpotlightHome(
    viewModel: GamesViewModel,
    focusedIndex: Int,
    onFocusChange: (Int) -> Unit,
    railFocused: Boolean,
    onLaunch: (GameItem) -> Unit,
    onOpenPorts: () -> Unit,
    wideArt: (GameItem) -> String?,
    tinting: Boolean = true,
) {
    val entries = RecentPlays.rememberEntries(viewModel.items)
    val last = (entries.size - 1).coerceAtLeast(0)
    val focusIdx = focusedIndex.coerceIn(0, last)
    val entry = entries.getOrNull(focusIdx)
    val view = LocalView.current
    val move by rememberUpdatedState { step: Int ->
        val to = (focusIdx + step).coerceIn(0, last)
        if (to != focusIdx) {
            view.switchStep(forward = step > 0, vertical = true)
            onFocusChange(to)
        }
    }
    OnNavKey(enabled = railFocused) { key ->
        when (key) {
            NavKey.Confirm -> when (entry) {
                is RecentPlays.RailEntry.Game -> onLaunch(entry.item)
                RecentPlays.RailEntry.AllPorts -> onOpenPorts()
                null -> {}
            }
            NavKey.Menu -> if (entry is RecentPlays.RailEntry.Game) viewModel.optionsKey = entry.item.key
            else -> {}
        }
    }

    val ground by animateColorAsState(Color(NxLook.tint.ground), tween(520), label = "spotlightGround")
    BoxWithConstraints(Modifier.fillMaxSize().drawBehind { drawRect(ground) }) {
        val layout = LocalWindowLayout.current
        val shell = LocalShellInsets.current
        val direction = LocalLayoutDirection.current
        val side = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal).asPaddingValues().calculateStartPadding(direction)
        val lead = side + if (layout.widthDp < 600f) 24.dp else 36.dp
        val short = layout.short
        val tile = when {
            short -> 68.dp
            layout.widthDp < 600f -> 84.dp
            else -> 104.dp
        }
        val wide = maxWidth > maxHeight * 0.92f
        val room = (maxWidth - lead - 24.dp).coerceAtMost(if (wide) maxWidth * 0.56f else 620.dp)

        // the backdrop follows a game the player has settled on, so a quick run along the strip is not a flicker of art
        val settled by produceState(entry, entry) {
            if (value != entry) delay(130)
            value = entry
        }
        Backdrop(viewModel, (settled as? RecentPlays.RailEntry.Game)?.item, wideArt, wide, tinting, ground = { ground })

        Column(Modifier.fillMaxSize().padding(top = shell.top, bottom = shell.bottom)) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        val step = 84.dp.toPx()
                        var run = Offset.Zero
                        detectDragGestures(onDragStart = { run = Offset.Zero }) { change, by ->
                            change.consume()
                            run += by
                            val along = if (abs(run.x) > abs(run.y)) -run.x else -run.y
                            if (abs(along) > step) {
                                move(if (along > 0) 1 else -1)
                                run = Offset.Zero
                            }
                        }
                    },
                contentAlignment = Alignment.BottomStart,
            ) {
                AnimatedContent(
                    targetState = entry,
                    contentKey = { it?.let(::keyOf) },
                    transitionSpec = {
                        (fadeIn(tween(220, delayMillis = 60)) + slideInVertically(tween(320, easing = FastOutSlowInEasing)) { it / 14 }) togetherWith fadeOut(tween(110))
                    },
                    label = "spotlightWords",
                ) { shown ->
                    Words(viewModel, shown, lead, room, short, onLaunch, onOpenPorts)
                }
            }
            Spacer(Modifier.height(if (short) 10.dp else 18.dp))
            Strip(viewModel, entries, focusIdx, tile, lead, onFocusChange, onLaunch, onOpenPorts)
        }
    }
}

/** The focused game's name, what it is, Play and its options. */
@Composable
private fun Words(
    viewModel: GamesViewModel,
    entry: RecentPlays.RailEntry?,
    lead: Dp,
    room: Dp,
    short: Boolean,
    onLaunch: (GameItem) -> Unit,
    onOpenPorts: () -> Unit,
) {
    val narrow = LocalWindowLayout.current.widthDp < 600f
    val tint = NxLook.tint
    Column(Modifier.padding(start = lead).width(room), verticalArrangement = Arrangement.spacedBy(if (short) 8.dp else 12.dp)) {
        val title: String
        val line: String
        when (entry) {
            is RecentPlays.RailEntry.Game -> { title = entry.item.title; line = gameLine(entry.item) }
            RecentPlays.RailEntry.AllPorts -> { title = stringResource(R.string.home_all_ports); line = stringResource(R.string.home_all_ports_note) }
            null -> return@Column
        }
        // soft shadows under the words: the art behind them is whatever the game's is
        val shade = Shadow(Color(tint.ground).copy(alpha = 0.7f), Offset(0f, 2f), 18f)
        FitTitle(
            title, max = if (short) 36 else if (narrow) 46 else 66, min = if (short) 22 else 28, lines = if (short) 1 else 2, width = room,
            style = TextStyle(shadow = shade),
        )
        Text(
            line, color = Color.White.copy(alpha = 0.92f), fontSize = if (narrow) 15.sp else 17.sp, fontWeight = FontWeight.Medium,
            maxLines = if (short) 1 else 2, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.copy(shadow = shade),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            val h = if (short) 48.dp else 56.dp
            when (entry) {
                is RecentPlays.RailEntry.Game -> {
                    val item = entry.item
                    val built = item is GameItem.Built
                    MainButton(
                        if (built) Icons.Filled.GridView else Icons.Filled.PlayArrow,
                        stringResource(if (built) R.string.home_open else R.string.games_play),
                        Color.White, Color(tint.ground), RoundedCornerShape(50), h,
                    ) { onLaunch(item) }
                    OptionsButton(Color(tint.raised).copy(alpha = 0.86f), CircleShape, h) { viewModel.optionsKey = item.key }
                }
                RecentPlays.RailEntry.AllPorts -> MainButton(
                    Icons.Filled.GridView, stringResource(R.string.home_open), Color.White, Color(tint.ground), RoundedCornerShape(50), h,
                ) { onOpenPorts() }
                null -> {}
            }
        }
    }
}

/** Every game as a square tile; the one at the leading edge is the focused one. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Strip(
    viewModel: GamesViewModel,
    entries: List<RecentPlays.RailEntry>,
    focusIdx: Int,
    tile: Dp,
    lead: Dp,
    onFocusChange: (Int) -> Unit,
    onLaunch: (GameItem) -> Unit,
    onOpenPorts: () -> Unit,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val gap = 14.dp
    val state = rememberSaveable(saver = LazyListState.Saver) { LazyListState(focusIdx) }
    val flinging = remember { mutableStateOf(false) }
    val dragged = state.interactionSource.collectIsDraggedAsState()
    val flick = with(density) { 400.dp.toPx() }
    val fling = remember(state, flick) { TileSnapFling(state, flick, maxTiles = 6, flinging = flinging) }
    val onFocus by rememberUpdatedState(onFocusChange)
    LaunchedEffect(state) {
        var before = state.anchorIndex()
        snapshotFlow { state.anchorIndex() }.distinctUntilChanged().drop(1).collect { index ->
            if (dragged.value || flinging.value) {
                view.switchStep(forward = index > before, vertical = false)
                onFocus(index)
            }
            before = index
        }
    }
    val step = with(density) { (tile + gap).toPx() }
    FocusFollower(state, focusIdx, entries.size, step) { dragged.value || flinging.value }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        LazyRow(
            state = state,
            modifier = Modifier.fillMaxWidth().height(tile + 16.dp),
            contentPadding = PaddingValues(start = lead, end = (maxWidth - lead - tile).coerceAtLeast(lead), top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(gap),
            flingBehavior = fling,
        ) {
            itemsIndexed(entries, key = { _, e -> keyOf(e) }) { index, entry ->
                val focused = index == focusIdx
                val on by animateFloatAsState(if (focused) 1f else 0f, tween(170), label = "tile")
                val corner = tile * 0.21f
                val item = (entry as? RecentPlays.RailEntry.Game)?.item
                val name = item?.title ?: stringResource(R.string.home_all_ports)
                Box(
                    Modifier
                        .size(tile)
                        .graphicsLayer { val s = 0.92f + 0.08f * on; scaleX = s; scaleY = s }
                        // the ring stands off the tile, all the way round
                        .drawBehind {
                            if (on > 0.01f) {
                                val out = 4.5.dp.toPx()
                                drawRoundRect(
                                    Color.White.copy(alpha = on), Offset(-out, -out), Size(size.width + out * 2, size.height + out * 2),
                                    CornerRadius(corner.toPx() + out), style = Stroke(3.dp.toPx()),
                                )
                            }
                        }
                        .clip(RoundedCornerShape(corner))
                        .background(Color(NxLook.tint.raised))
                        .combinedClickable(
                            onClickLabel = name,
                            onLongClickLabel = stringResource(R.string.home_options),
                            onLongClick = item?.let { { onFocusChange(index); viewModel.optionsKey = it.key } },
                            onClick = {
                                if (!focused) onFocusChange(index) else if (item != null) onLaunch(item) else onOpenPorts()
                            },
                        ),
                ) {
                    if (item != null) TileFace(viewModel, item, tile)
                    else Icon(Icons.Filled.GridView, name, Modifier.align(Alignment.Center).size(tile * 0.4f), tint = Color.White)
                    // the others stand back a little
                    if (on < 1f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - on }.background(Color(NxLook.tint.ground).copy(alpha = 0.24f)))
                }
            }
        }
    }
}

/** A square tile's face: the cover cropped to its upper middle, the app's icon, or the game's name. */
@Composable
internal fun androidx.compose.foundation.layout.BoxScope.TileFace(viewModel: GamesViewModel, item: GameItem, tile: Dp) {
    when (val f = rememberFace(viewModel, item)) {
        is Face.Art -> ArtFace(f.image, 0.dp, icons = true)
        is Face.AppIcon -> Image(f.image, item.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
        Face.Words -> Column(
            Modifier.fillMaxSize().background(Color(mediaOf(item).color)).padding(tile * 0.09f),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            val ink = Color(mediaOf(item).ink)
            Text(
                item.title, color = ink, fontSize = (tile.value / 7.2f).coerceIn(10f, 16f).sp, lineHeight = (tile.value / 6.3f).coerceIn(11.5f, 18f).sp,
                fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            Text(mediaOf(item).code, color = ink.copy(alpha = 0.8f), fontSize = 10.sp, lineHeight = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
        Face.Blank -> {}
    }
}

/**
 * The art behind everything. Wide art fills the window; a cover is tall, so on a wide window it stands whole at the
 * right, its left edge melting into a wash of its own colours, and on a narrow one it fills the width. The page's
 * ground rises over its foot, where the words and the strip are.
 */
@Composable
private fun Backdrop(viewModel: GamesViewModel, item: GameItem?, wideArt: (GameItem) -> String?, wide: Boolean, tinting: Boolean, ground: () -> Color) {
    val path = item?.let { wideArt(it) } ?: item?.let { viewModel.infoOf(it)?.art }
    val pkg = when (item) {
        is GameItem.App -> item.game.packageName
        is GameItem.Ported -> item.packageName
        else -> null
    }
    val known = viewModel.artReady
    val key = Triple(item?.key, path, known)
    var own by remember { mutableStateOf<LookTint?>(null) }
    // again when the player comes back from the Ports page, which had the app in its own game's colours
    LaunchedEffect(own, tinting) { if (tinting) own?.let(NxLook::tintFrom) }
    val scene by produceState<Pair<Any, Scene>>(key to Scene.Empty, key) {
        val image = path?.let { cachedCover(it)?.takeIf { c -> maxOf(c.width, c.height) >= 900 } ?: loadCover(it, BACKDROP_PX) }
        val next: Scene = when {
            image != null -> Scene.Art(image, withContext(Dispatchers.Default) { washOf(image) })
            pkg != null -> viewModel.apps.icon(pkg, 432)?.let { icon -> Scene.AppIcon(icon, withContext(Dispatchers.Default) { washOf(icon) }) } ?: Scene.Plain
            !known && item != null -> Scene.Empty
            else -> Scene.Plain
        }
        value = key to next
        val source = when (next) { is Scene.Art -> next.image; is Scene.AppIcon -> next.image; else -> null }
        if (source != null || next == Scene.Plain) {
            own = source?.let { withContext(Dispatchers.Default) { samplePixels(it)?.let(LookColors::of) } } ?: LookColors.DEFAULT
        }
    }
    AnimatedContent(
        targetState = scene,
        contentKey = { it.first to it.second::class },
        transitionSpec = { fadeIn(tween(420)) togetherWith fadeOut(tween(420)) },
        label = "backdrop",
        modifier = Modifier.fillMaxSize(),
    ) { (_, shown) ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            when (shown) {
                is Scene.Art -> {
                    val im = shown.image
                    if (im.width >= im.height * 1.25f) {
                        // the width of the window, over the upper part: the strip's part is the ground's anyway
                        Image(
                            im, null, Modifier.fillMaxWidth().fillMaxHeight(if (wide) 0.94f else 0.76f),
                            contentScale = ContentScale.Crop, filterQuality = FilterQuality.High,
                        )
                    } else {
                        // a cover has its name at the top, where the header is: it starts under the header, its edges
                        // melting into a wash of its own colours that goes on behind the header's words
                        Wash(shown.wash, ground)
                        val top = (LocalShellInsets.current.top - 30.dp).coerceAtLeast(0.dp)
                        val melt = Modifier
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, endY = 46.dp.toPx()), blendMode = BlendMode.DstIn)
                                if (wide) drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.42f to Color.Black), blendMode = BlendMode.DstIn)
                            }
                        if (wide) Image(
                            im, null,
                            Modifier.align(Alignment.TopEnd).padding(top = top).fillMaxHeight()
                                .aspectRatio(im.width.toFloat() / im.height, matchHeightConstraintsFirst = true).then(melt),
                            contentScale = ContentScale.Crop, filterQuality = FilterQuality.High,
                        ) else Image(
                            im, null, Modifier.padding(top = top).fillMaxWidth().fillMaxHeight(0.74f).then(melt),
                            contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -0.8f), filterQuality = FilterQuality.High,
                        )
                    }
                }
                is Scene.AppIcon -> {
                    Wash(shown.wash, ground)
                    val size = minOf(maxWidth, maxHeight) * 0.34f
                    Image(
                        shown.image, null,
                        Modifier.align(BiasAlignment(if (wide) 0.55f else 0f, if (wide) -0.2f else -0.46f)).size(size).clip(RoundedCornerShape(size * 0.22f)),
                        filterQuality = FilterQuality.High,
                    )
                }
                Scene.Plain -> Shapes()
                Scene.Empty -> {}
            }
        }
    }
    // the ground: a shade under the header, and up from the foot to behind the words
    Box(
        Modifier.fillMaxSize().drawBehind {
            val g = ground()
            drawRect(Brush.verticalGradient(0f to g.copy(alpha = 0.6f), 1f to g.copy(alpha = 0f), endY = size.height * 0.2f), size = Size(size.width, size.height * 0.2f))
            drawRect(
                Brush.verticalGradient(
                    0.30f to g.copy(alpha = 0f), 0.52f to g.copy(alpha = if (wide) 0.34f else 0.5f), 0.70f to g.copy(alpha = if (wide) 0.8f else 0.94f), 0.80f to g,
                ),
            )
            if (wide) drawRect(Brush.horizontalGradient(0f to g.copy(alpha = 0.72f), 0.62f to g.copy(alpha = 0f)))
        },
    )
}

@Composable
private fun Wash(wash: ImageBitmap?, ground: () -> Color) {
    if (wash != null) Image(wash, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
    Box(Modifier.fillMaxSize().drawBehind { drawRect(ground().copy(alpha = 0.5f)) })
}

/** No art: large quiet circles in the look's colours. */
@Composable
private fun Shapes() {
    val raised = Color(NxLook.tint.raised)
    val glow = Color(NxLook.tint.glow)
    Box(
        Modifier.fillMaxSize().drawBehind {
            val r = minOf(size.width, size.height)
            val c = Offset(size.width * 0.74f, size.height * 0.3f)
            drawCircle(raised, r * 0.52f, c)
            drawCircle(lerpTo(raised, glow, 0.16f), r * 0.36f, c)
            drawCircle(lerpTo(raised, glow, 0.36f), r * 0.2f, c)
        },
    )
}

private fun lerpTo(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)
