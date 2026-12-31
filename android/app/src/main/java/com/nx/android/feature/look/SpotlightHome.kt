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
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.image.Pictures
import com.nx.android.core.image.SAMPLE
import com.nx.android.core.image.samplePixels
import com.nx.android.core.ui.components.cachedCover
import com.nx.android.core.ui.components.loadCover
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.nav.NavKey
import com.nx.android.core.ui.nav.OnNavKey
import com.nx.android.core.ui.theme.NxLook
import com.nx.android.domain.catalog.GameItem
import com.nx.android.domain.look.IconArt
import com.nx.android.domain.look.IconLook
import com.nx.android.domain.look.LookColors
import com.nx.android.domain.look.LookTint
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.switch2.LocalShellInsets
import com.nx.android.feature.switch2.RecentPlays
import com.nx.android.feature.switch2.keyOf
import com.nx.android.feature.switch2.switchStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** The long side the backdrop's picture is decoded at. */
private const val BACKDROP_PX = 1600

/** The widest a game's art stands across the folded phone, its width over its height: a wider one would be a strip. */
private const val WIDEST_STAGE = 1.2f

/** The light of the lamp over the stage. */
private val Beam = Color(0xFFFFF7E0)

/** What is on the stage behind a game's words. */
private sealed interface Scene {
    /** Not known yet: the plain ground. */
    data object Empty : Scene

    /** The game's own art, of which [look] says what is only a box's: whole across the folded phone; elsewhere its icon stands in the light, over [wash]. */
    data class Cover(val image: ImageBitmap, val wash: ImageBitmap?, val look: IconLook) : Scene

    /** Key art, which has no name or frame of its own: it fills the stage. */
    data class Wide(val image: ImageBitmap) : Scene
    data class AppIcon(val image: ImageBitmap, val wash: ImageBitmap?) : Scene

    /** No picture at all: soft shapes in the look's own colours. */
    data object Plain : Scene
}

/** How the stage is set in this window. */
private enum class Stage {
    /** The folded phone: the art across the whole width, the words under it. */
    FULL,

    /** The unfolded phone held upright: the icon in the light above the words. */
    ABOVE,

    /** Wider than tall: the words on the left, the icon in the light on the right. */
    BESIDE,
}

/**
 * The Spotlight home: the focused game on a lit stage. Its art is shown whole and bright, the page takes its colours, and
 * under it stand its name, Play as wide as a thumb needs, its options, and every game in one strip of icons, each under its
 * system's header ([GameTile]). The art is the icon's own, which the player picks apart from the Shelf's box art.
 *
 * The strip moves a cover at a time: the one at its leading edge is the focused one, lit and a little larger. A swipe over
 * the art (up and down, or sideways) goes to the next game or the one before; a tap on the focused cover plays it, on
 * another brings it forward; a long press opens a game's options.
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
    val open = { e: RecentPlays.RailEntry? ->
        when (e) {
            is RecentPlays.RailEntry.Game -> onLaunch(e.item)
            RecentPlays.RailEntry.AllPorts -> onOpenPorts()
            null -> {}
        }
    }
    OnNavKey(enabled = railFocused) { key ->
        when (key) {
            NavKey.Confirm -> open(entry)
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
        val stage = when {
            !lookWide(layout) -> Stage.FULL
            maxWidth > maxHeight * 0.92f -> Stage.BESIDE
            else -> Stage.ABOVE
        }
        val lead = side + if (stage == Stage.FULL) 22.dp else 36.dp
        val short = layout.short
        val cover = if (short) 66.dp else if (stage == Stage.FULL) 86.dp else 104.dp
        val foot = shell.bottom + stripHeight(cover)

        // the backdrop follows a game the player has settled on, so a quick run along the strip is not a flicker of art
        val settled by produceState(entry, entry) {
            if (value != entry) delay(130)
            value = entry
        }
        // where the words begin, about: the art is bright down to there
        val words = foot + (if (short) 150.dp else 190.dp)
        Backdrop(viewModel, (settled as? RecentPlays.RailEntry.Game)?.item, wideArt, stage, maxHeight - words, tinting, ground = { ground })
        if (stage != Stage.FULL) OnStage(
            viewModel, (settled as? RecentPlays.RailEntry.Game)?.item, wideArt, onLaunch,
            // it stands on the strip's edge, or over the words
            if (stage == Stage.BESIDE) Modifier.align(Alignment.BottomEnd).padding(bottom = foot + 4.dp, end = 28.dp).fillMaxWidth(0.45f)
            else Modifier.align(Alignment.TopCenter).padding(top = shell.top + 26.dp).fillMaxWidth(0.8f),
            tall = if (stage == Stage.BESIDE) maxHeight - foot - shell.top - (if (short) 6.dp else 34.dp) else maxHeight - words - shell.top - 60.dp,
        )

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
                ) { shown -> Words(viewModel, shown, stage, lead, open = { open(shown) }) }
            }
            Strip(viewModel, entries, focusIdx, cover, lead, onFocusChange, open)
        }
    }
}

/** The strip's height: the covers, the focused one's growth, and the room over and under them. */
private fun stripHeight(cover: Dp): Dp = cover * GROWTH + if (cover < 80.dp) 22.dp else 36.dp

/** How much larger the focused cover is. */
private const val GROWTH = 1.13f

/** The focused game's name, what it is, Play and its options. */
@Composable
private fun Words(viewModel: GamesViewModel, entry: RecentPlays.RailEntry?, stage: Stage, lead: Dp, open: () -> Unit) {
    val layout = LocalWindowLayout.current
    val short = layout.short
    val full = stage == Stage.FULL
    val tint = NxLook.tint
    val item = (entry as? RecentPlays.RailEntry.Game)?.item
    if (entry == null) return
    val title = item?.title ?: stringResource(R.string.home_all_ports)
    val line = item?.let { gameLine(it) } ?: stringResource(R.string.home_all_ports_note)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val room = if (full) maxWidth - lead * 2 else maxWidth * (if (stage == Stage.BESIDE) 0.5f else 0.74f) - lead
        // soft shadows under the words: the art behind them is whatever the game's is
        val shade = Shadow(Color(tint.ground).copy(alpha = 0.7f), Offset(0f, 2f), 18f)
        Column(Modifier.padding(start = lead).width(room)) {
            FitTitle(
                title, max = if (short) 32 else if (full) 34 else 52, min = if (short) 22 else 26, lines = if (short) 1 else 2, width = room,
                style = TextStyle(shadow = shade),
            )
            Text(
                line, color = Color.White.copy(alpha = 0.9f), fontSize = if (full) 15.5.sp else 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium,
                maxLines = if (short) 1 else 2, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.copy(shadow = shade), modifier = Modifier.padding(top = 5.dp),
            )
            // what the game is, where there is room to read it
            val about = item?.let { viewModel.infoOf(it)?.synopsis }?.takeIf { !full && !short && it.isNotBlank() }
            if (about != null) Text(
                about, color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp, lineHeight = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = LocalTextStyle.current.copy(shadow = shade), modifier = Modifier.padding(top = 10.dp).width(minOf(room, 440.dp)),
            )
            Row(
                Modifier.padding(top = if (short) 10.dp else 16.dp).then(if (full) Modifier.fillMaxWidth() else Modifier),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                val h = if (short) 48.dp else 60.dp
                val opens = item == null || item is GameItem.Built
                MainButton(
                    if (opens) Icons.Filled.GridView else Icons.Filled.PlayArrow, stringResource(if (opens) R.string.home_open else R.string.games_play),
                    Color.White, Color(tint.ground), CircleShape, h, if (full) Modifier.weight(1f) else Modifier.width(if (short) 180.dp else 300.dp), open,
                )
                if (item != null) OptionsButton(Color.White.copy(alpha = 0.18f), CircleShape, h) { viewModel.optionsKey = item.key }
            }
        }
    }
}

// ---- the strip ----------------------------------------------------------------------------------------------

/** Every game as its icon; the one at the leading edge is the focused one. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Strip(
    viewModel: GamesViewModel,
    entries: List<RecentPlays.RailEntry>,
    focusIdx: Int,
    cover: Dp,
    lead: Dp,
    onFocusChange: (Int) -> Unit,
    open: (RecentPlays.RailEntry?) -> Unit,
) {
    val view = LocalView.current
    val state = rememberSaveable(saver = LazyListState.Saver) { LazyListState(focusIdx) }
    val dragged = state.interactionSource.collectIsDraggedAsState()
    val snap = rememberSnapFlingBehavior(state, SnapPosition.Start)
    val onFocus by rememberUpdatedState(onFocusChange)
    val fling = remember(snap) { WatchedFling(snap) { onFocus(state.leading()) } }
    // while the hand (or its fling) moves the strip the focus follows it, not the other way
    val led = { dragged.value || fling.running }
    LaunchedEffect(state) {
        var before = state.leading()
        snapshotFlow { state.leading() }.distinctUntilChanged().drop(1).collect { index ->
            if (led()) {
                view.switchStep(forward = index > before, vertical = false)
                onFocus(index)
            }
            before = index
        }
    }
    LaunchedEffect(state, focusIdx, entries.size) {
        // (a frame later: a launched game has just moved to the front)
        withFrameNanos { }
        if (!led()) state.leadTo(focusIdx)
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val glow = Color(NxLook.tint.glow)
        LazyRow(
            state = state,
            modifier = Modifier.fillMaxWidth().height(stripHeight(cover)),
            contentPadding = PaddingValues(start = lead, end = (maxWidth - lead - cover).coerceAtLeast(lead), bottom = if (cover < 80.dp) 8.dp else 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Bottom,
            flingBehavior = fling,
        ) {
            itemsIndexed(entries, key = { _, e -> keyOf(e) }) { index, entry ->
                val focused = index == focusIdx
                val on by animateFloatAsState(if (focused) 1f else 0f, tween(200, easing = FastOutSlowInEasing), label = "cover")
                val item = (entry as? RecentPlays.RailEntry.Game)?.item
                val name = item?.title ?: stringResource(R.string.home_all_ports)
                val corner = cover * TILE_CORNER
                Box(
                    Modifier
                        .size(cover)
                        .graphicsLayer {
                            val s = 1f + (GROWTH - 1f) * on
                            scaleX = s
                            scaleY = s
                            transformOrigin = TransformOrigin(0.5f, 1f)
                        }
                        // lit: a glow of the game's own colour round it, and a white line
                        .drawWithCache {
                            val r = 30.dp.toPx()
                            val light = softLight(
                                size.width / 2, size.height / 2, size.width / 2 + r, size.height / 2 + r,
                                0f to glow.copy(alpha = 0.7f), 0.55f to glow.copy(alpha = 0.42f), 1f to glow.copy(alpha = 0f),
                            )
                            val line = 2.2.dp.toPx()
                            val round = corner.toPx()
                            onDrawBehind {
                                if (on < 0.01f) return@onDrawBehind
                                drawRect(light, Offset(-r, -r), Size(size.width + r * 2, size.height + r * 2), alpha = on)
                                drawRoundRect(
                                    Color.White.copy(alpha = on), Offset(-line * 0.9f, -line * 0.9f), Size(size.width + line * 1.8f, size.height + line * 1.8f),
                                    CornerRadius(round + line), style = Stroke(line),
                                )
                            }
                        }
                        .clip(RoundedCornerShape(corner))
                        .background(Color(NxLook.tint.raised))
                        .combinedClickable(
                            onClickLabel = name,
                            onLongClickLabel = stringResource(R.string.home_options),
                            onLongClick = item?.let { { onFocusChange(index); viewModel.optionsKey = it.key } },
                            onClick = { if (focused) open(entry) else onFocusChange(index) },
                        )
                        .semantics { contentDescription = name },
                ) {
                    if (item != null) GameTile(viewModel, item, cover)
                    else Icon(Icons.Filled.GridView, null, Modifier.align(Alignment.Center).size(cover * 0.4f), tint = Color.White)
                    // the others stand back, out of the light
                    Box(Modifier.fillMaxSize().drawBehind { if (on < 1f) drawRect(Color.Black.copy(alpha = 0.34f * (1f - on))) })
                }
            }
        }
    }
}

/** A fling that says whether it is still running, and when it has [landed] (with the phone's animations off that is in one frame). */
private class WatchedFling(private val of: FlingBehavior, private val landed: () -> Unit) : FlingBehavior {
    var running = false
        private set

    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        running = true
        val left = try {
            with(of) { performFling(initialVelocity) }
        } finally {
            running = false
        }
        landed()
        return left
    }
}

/** The icon closest to the strip's leading edge. */
private fun LazyListState.leading(): Int = layoutInfo.visibleItemsInfo.minByOrNull { abs(it.offset) }?.index ?: firstVisibleItemIndex

/** Brings the cover at [index] to the leading edge: in one move when it is in sight, by the list's own way when it is not. */
private suspend fun LazyListState.leadTo(index: Int) {
    repeat(2) {
        val shown = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
        if (shown == null) animateScrollToItem(index)
        else if (abs(shown.offset) > 1) animateScrollBy(shown.offset.toFloat(), tween(300, easing = FastOutSlowInEasing))
        else return
    }
}

// ---- the stage ----------------------------------------------------------------------------------------------

/** The key art a game's stage is set with; null for a game that has none, and for one the player picked an icon for: that is its art then. */
private fun keyArt(viewModel: GamesViewModel, item: GameItem, wideArt: (GameItem) -> String?): String? =
    if (viewModel.infoOf(item)?.icon?.picked == true) null else wideArt(item)

/**
 * What is behind everything: key art over the whole stage; on the folded phone the game's art across the width, its edges
 * melting into a wash of its own colours; elsewhere that wash, for the icon that stands on it. The lamp's light is over
 * it, and the page's ground rises from the foot to where the words are.
 *
 * @param clear how far down the art is bright: the words begin there
 */
@Composable
private fun Backdrop(
    viewModel: GamesViewModel, item: GameItem?, wideArt: (GameItem) -> String?, stage: Stage, clear: Dp, tinting: Boolean, ground: () -> Color,
) {
    val wide = item?.let { keyArt(viewModel, it, wideArt) }
    val icon = item?.takeIf { wide == null }?.let { viewModel.infoOf(it)?.shown }
    val look = item?.let { rememberIconLook(viewModel.icons, icon, it) }
    val path = wide ?: icon?.path
    val pkg = item?.packageName?.takeIf { item is GameItem.App || item is GameItem.Ported }
    val known = viewModel.artReady
    val key = listOf(item?.key, path, look, known)
    var own by remember { mutableStateOf<LookTint?>(null) }
    // again when the player comes back from the Ports page, which had the app in its own game's colours
    LaunchedEffect(own, tinting) { if (tinting) own?.let(NxLook::tintFrom) }
    val scene by produceState<Pair<Any, Scene>>(key to Scene.Empty, key) {
        // (how the picture goes on an icon is still being worked out: the one before stays until then)
        if (icon != null && look == null) return@produceState
        val image = path?.let { cachedCover(it)?.takeIf { c -> maxOf(c.width, c.height) >= 900 } ?: loadCover(it, BACKDROP_PX) }
        val next: Scene = when {
            image != null && wide != null -> Scene.Wide(image)
            image != null && look != null -> Scene.Cover(image, withContext(Dispatchers.Default) { washOf(image) }, look)
            pkg != null -> viewModel.apps.icon(pkg, 432)?.let { icon -> Scene.AppIcon(icon, withContext(Dispatchers.Default) { washOf(icon) }) } ?: Scene.Plain
            !known && item != null -> Scene.Empty
            else -> Scene.Plain
        }
        value = key to next
        if (next == Scene.Empty) return@produceState
        // the game's colours, from a small copy of its art
        own = withContext(Dispatchers.Default) {
            val pixels = when (next) {
                is Scene.Cover, is Scene.Wide -> path?.let { Pictures.small(it, SAMPLE) }?.let { samplePixels(it) }
                is Scene.AppIcon -> samplePixels(next.image)
                else -> null
            }
            pixels?.let(LookColors::of) ?: LookColors.DEFAULT
        }
    }
    val header = LocalShellInsets.current.top
    AnimatedContent(
        targetState = scene,
        contentKey = { it.first to it.second::class },
        transitionSpec = { fadeIn(tween(420)) togetherWith fadeOut(tween(420)) },
        label = "backdrop",
        modifier = Modifier.fillMaxSize(),
    ) { (_, shown) ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            when (shown) {
                is Scene.Wide -> Image(
                    shown.image, null, Modifier.fillMaxWidth().fillMaxHeight(if (stage == Stage.BESIDE) 0.96f else 0.7f),
                    contentScale = ContentScale.Crop, filterQuality = FilterQuality.High,
                )
                is Scene.Cover -> {
                    Wash(shown.wash)
                    if (stage == Stage.FULL) {
                        // across the width from under the header, without what is only a box's: whole, unless it is much wider than tall
                        // or taller than the stage. Then it is the part about the middle of its icon
                        val look = shown.look
                        val top = (header - 14.dp).coerceAtLeast(0.dp)
                        val own = look.shape * look.art.wide / look.art.tall
                        val over = maxOf(own.coerceAtMost(WIDEST_STAGE), maxWidth / (maxHeight * 0.68f))
                        val cut = IconArt.window(look.frame.copy(wide = 1f), look.shape, over, look.art)
                        Spacer(
                            Modifier.padding(top = top).fillMaxWidth().height(maxWidth / over).softEnds(top = 30.dp, bottom = 90.dp).drawBehind {
                                val im = shown.image
                                drawImage(
                                    im,
                                    srcOffset = IntOffset((cut.left * im.width).toInt(), (cut.top * im.height).toInt()),
                                    srcSize = IntSize((cut.wide * im.width).toInt().coerceAtLeast(1), (cut.tall * im.height).toInt().coerceAtLeast(1)),
                                    dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.High,
                                )
                            },
                        )
                    }
                }
                is Scene.AppIcon -> {
                    Wash(shown.wash)
                    if (stage == Stage.FULL) {
                        val size = maxWidth * 0.46f
                        Image(
                            shown.image, null,
                            Modifier.align(BiasAlignment(0f, -1f)).padding(top = header + (clear - header - size).coerceAtLeast(0.dp) * 0.5f).size(size).clip(RoundedCornerShape(size * 0.22f)),
                            filterQuality = FilterQuality.High,
                        )
                    }
                }
                Scene.Plain -> if (stage == Stage.FULL) Shapes()
                Scene.Empty -> {}
            }
        }
    }
    Box(Modifier.fillMaxSize().stageLight(stage, clear, ground))
}

/** Lets a picture's upper and lower edges melt away. */
private fun Modifier.softEnds(top: Dp, bottom: Dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithCache {
        val t = top.toPx()
        val b = bottom.toPx()
        val from = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), endY = t)
        val to = Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - b, endY = size.height)
        onDrawWithContent {
            drawContent()
            drawRect(from, size = Size(size.width, t), blendMode = BlendMode.DstIn)
            drawRect(to, Offset(0f, size.height - b), Size(size.width, b), blendMode = BlendMode.DstIn)
        }
    }

/**
 * The beam: narrow at the lamp, wide on the floor, its edges softer the further down. Worked out once into a small picture and
 * drawn large: smoother than any path, for the price of an image.
 */
private val BeamPicture: ImageBitmap by lazy(LazyThreadSafetyMode.PUBLICATION) {
    val w = 128
    val h = 160
    val px = IntArray(w * h)
    for (y in 0 until h) {
        val down = y / (h - 1f)
        val half = 0.09f + 0.50f * down
        val edge = 0.05f + 0.20f * down
        val strength = 0.46f * (1f - down) * (1f - 0.35f * down)
        for (x in 0 until w) {
            val off = abs(x / (w - 1f) * 2f - 1f)
            val t = ((half + edge - off) / (edge * 2f)).coerceIn(0f, 1f)
            val a = strength * t * t * (3f - 2f * t)
            px[y * w + x] = ((a * 255f + 0.5f).toInt() shl 24) or 0xFFF7E0
        }
    }
    android.graphics.Bitmap.createBitmap(px, w, h, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** The lamp's light over the stage, and the page's ground: a shade behind the header, and up from the foot to the words. */
private fun Modifier.stageLight(stage: Stage, clear: Dp, ground: () -> Color): Modifier = drawWithCache {
    val w = size.width
    val h = size.height
    val head = 96.dp.toPx()
    val words = clear.toPx()
    val pool = softLight(w / 2, -h * 0.04f, w * 0.62f, h * 0.52f, 0f to Beam.copy(alpha = 0.26f), 0.5f to Beam.copy(alpha = 0.09f), 1f to Beam.copy(alpha = 0f))
    val mid = if (stage == Stage.BESIDE) w * 0.752f else w / 2
    val floor = if (stage == Stage.BESIDE) h * 0.78f else words * 1.02f
    val reach = if (stage == Stage.BESIDE) w * 0.27f else w * 0.44f
    onDrawBehind {
        val g = ground()
        drawRect(Brush.verticalGradient(listOf(g.copy(alpha = 0.62f), g.copy(alpha = 0f)), endY = head), size = Size(w, head))
        if (stage == Stage.FULL) drawRect(pool, blendMode = BlendMode.Screen)
        else drawImage(
            BeamPicture, dstOffset = IntOffset((mid - reach).toInt(), 0), dstSize = IntSize((reach * 2).toInt(), floor.toInt()),
            blendMode = BlendMode.Screen, filterQuality = FilterQuality.Medium,
        )
        if (stage == Stage.BESIDE) {
            drawRect(Brush.horizontalGradient(0f to g.copy(alpha = 0.88f), 0.34f to g.copy(alpha = 0.62f), 0.66f to g.copy(alpha = 0f), endX = w))
            drawRect(Brush.verticalGradient(0.44f to g.copy(alpha = 0f), 0.78f to g.copy(alpha = 0.86f), 0.9f to g))
        } else {
            val f = (words / h).coerceIn(0.2f, 0.8f)
            drawRect(Brush.verticalGradient((f - 0.18f).coerceAtLeast(0f) to g.copy(alpha = 0f), f - 0.07f to g.copy(alpha = 0.46f), f + 0.02f to g.copy(alpha = 0.86f), f + 0.13f to g))
        }
    }
}

/** The game's icon in the light, as large as there is room for. */
@Composable
private fun OnStage(
    viewModel: GamesViewModel, item: GameItem?, wideArt: (GameItem) -> String?, onLaunch: (GameItem) -> Unit, modifier: Modifier, tall: Dp,
) {
    // key art is the stage itself
    val shown = item?.takeIf { keyArt(viewModel, it, wideArt) == null }
    AnimatedContent(
        targetState = shown,
        contentKey = { it?.key },
        transitionSpec = {
            (fadeIn(tween(260, delayMillis = 80)) + slideInVertically(tween(380, easing = FastOutSlowInEasing)) { it / 9 }) togetherWith fadeOut(tween(140))
        },
        label = "onStage",
        modifier = modifier,
    ) { game ->
        BoxWithConstraints(Modifier.fillMaxWidth().height(tall.coerceAtLeast(90.dp)), contentAlignment = Alignment.BottomCenter) {
            if (game == null) return@BoxWithConstraints
            val side = minOf(maxHeight - 14.dp, maxWidth * 0.94f, 360.dp)
            val shape = RoundedCornerShape(side * TILE_CORNER)
            Box(
                Modifier
                    .padding(bottom = 14.dp)
                    // the light on the floor round its foot
                    .drawBehind {
                        val rx = size.width * 0.72f
                        val ry = 26.dp.toPx()
                        val pool = softLight(size.width / 2, size.height, rx, ry, 0f to Beam.copy(alpha = 0.36f), 0.6f to Beam.copy(alpha = 0.12f), 1f to Beam.copy(alpha = 0f))
                        drawRect(pool, Offset(size.width / 2 - rx, size.height - ry), Size(rx * 2, ry * 2))
                    }
                    .size(side)
                    .shadow(16.dp, shape)
                    .clip(shape)
                    .background(Color(NxLook.tint.raised))
                    .onShelf(game.title, onClick = { onLaunch(game) }, onLongClick = { viewModel.optionsKey = game.key }),
            ) { GameTile(viewModel, game, side) }
        }
    }
}

/** A picture's own colours, large and soft, over the whole window. */
@Composable
private fun Wash(wash: ImageBitmap?) {
    if (wash != null) Image(wash, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.26f)))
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
