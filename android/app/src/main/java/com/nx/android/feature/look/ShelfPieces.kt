package com.nx.android.feature.look

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.components.cachedCover
import com.nx.android.core.ui.components.loadCover
import com.nx.android.core.ui.theme.ShelfRoom
import com.nx.android.data.catalog.GameArt
import com.nx.android.domain.look.BoxFit
import com.nx.android.domain.look.BoxSize
import com.nx.android.domain.look.ShelfForm
import com.nx.android.domain.look.ShelfMedia
import com.nx.android.domain.ports.PortSystems
import com.nx.android.feature.games.GameItem
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.switch2.Face
import com.nx.android.feature.switch2.rememberFace

/*
 * What stands in the Shelf look's room: the planks, and the games' boxes, front out or spine out, each at its real size
 * (domain/look/BoxSize.kt) times the shelf's scale (dp a millimetre). All of it is drawn flat, with a shade where a real
 * one has an edge.
 */

/** A plank's front, and the shade it throws on the wall under it. */
internal val PlankFace = 20.dp
internal val PlankEdge = 7.dp
private val PlankShade = 22.dp

/** The plank under a row of games: the wood, its darker lower edge, and the soft shade under it. */
internal fun Modifier.plank(): Modifier = drawBehind {
    val face = PlankFace.toPx()
    val edge = PlankEdge.toPx()
    drawRect(ShelfRoom.Wood, size = Size(size.width, face))
    // two lines of grain, barely there
    drawRect(ShelfRoom.WoodEdge.copy(alpha = 0.22f), Offset(0f, face * 0.3f), Size(size.width, 1.dp.toPx()))
    drawRect(ShelfRoom.WoodEdge.copy(alpha = 0.16f), Offset(0f, face * 0.72f), Size(size.width, 1.dp.toPx()))
    drawRect(ShelfRoom.WoodEdge, Offset(0f, face), Size(size.width, edge))
    val top = face + edge
    drawRect(
        Brush.verticalGradient(listOf(Color(0x660A1826), Color(0x000A1826)), startY = top, endY = top + PlankShade.toPx()),
        Offset(0f, top), Size(size.width, PlankShade.toPx()),
    )
}

/** Turns what it holds a quarter to the right, as the words on a spine are, and takes the room it has then. */
internal fun Modifier.sideways(): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(Constraints(maxWidth = constraints.maxHeight, maxHeight = constraints.maxWidth))
    layout(p.height, p.width) {
        p.placeWithLayer(-(p.width - p.height) / 2, (p.width - p.height) / 2) { rotationZ = 90f }
    }
}

/** The mark round the focused game: a yellow line standing a little off it. */
internal fun Modifier.shelfMark(on: () -> Float, corner: Dp): Modifier = drawWithContent {
    drawContent()
    val a = on()
    if (a > 0.01f) {
        val out = 3.5.dp.toPx()
        drawRoundRect(
            ShelfRoom.Yellow.copy(alpha = a), Offset(-out, -out), Size(size.width + out * 2, size.height + out * 2),
            CornerRadius(corner.toPx() + out), style = Stroke(3.dp.toPx()),
        )
    }
}

/** What a tap and a long press do on a game that stands on a shelf. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.onShelf(title: String, onClick: () -> Unit, onLongClick: (() -> Unit)?): Modifier = combinedClickable(
    onClickLabel = title,
    onLongClickLabel = if (onLongClick != null) stringResource(R.string.home_options) else null,
    onLongClick = onLongClick,
    onClick = onClick,
).semantics { contentDescription = title }

/** A type size that goes with a box, not with the phone's font size: it is printed on the box. */
@Composable
private fun printed(size: Dp): TextUnit = with(LocalDensity.current) { size.toSp() }

/** A box with its spine out: the name down it, the system's code at its foot where there is room for one. */
@Composable
internal fun Spine(title: String, media: ShelfMedia, scale: Float, modifier: Modifier = Modifier) {
    val width = (media.box.depth * scale).dp
    val height = (media.box.height * scale).dp
    val ink = Color(media.ink)
    val round = if (media.form == ShelfForm.CASE) 2.dp else 0.5.dp
    val foot = width >= 15.dp
    val edge = width * 0.13f
    Box(
        modifier
            .size(width, height)
            .clip(RoundedCornerShape(topStart = round, topEnd = round))
            .background(Color(media.color))
            .drawBehind {
                // the light on its left edge, the shade on its right
                drawRect(Color.White.copy(alpha = 0.26f), size = Size((size.width * 0.07f).coerceAtLeast(1.dp.toPx()), size.height))
                val shade = edge.toPx()
                drawRect(Color.Black.copy(alpha = if (media.ink == -1) 0.24f else 0.13f), Offset(size.width - shade, 0f), Size(shade, size.height))
            }
            .clearAndSetSemantics { },
    ) {
        val letters = (width * 0.7f).coerceAtMost(15.dp)
        Box(Modifier.fillMaxSize().padding(top = 9.dp, bottom = if (foot) 24.dp else 6.dp, end = edge), contentAlignment = Alignment.TopCenter) {
            Text(
                title, color = ink, fontSize = printed(letters), lineHeight = printed(letters * 1.16f), fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.sideways(),
            )
        }
        if (foot) Text(
            media.code, color = ink, fontSize = printed(minOf(width / (media.code.length.coerceAtLeast(2) * 0.86f), 10.dp)), lineHeight = printed(11.dp),
            fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(end = edge, bottom = 8.dp),
        )
    }
}

/**
 * A box with its front out, turned a little so that its depth shows on the left. A scan of the real front ([scan])
 * covers it as the printed sheet does; any other [picture] goes under a band with the system's name.
 *
 * @param empty what the front shows without a picture, given the room there is
 */
@Composable
internal fun GameBox(
    media: ShelfMedia, label: String, scale: Float, name: String, picture: ImageBitmap?, scan: Boolean, modifier: Modifier = Modifier,
    empty: @Composable BoxScope.(Dp, Dp) -> Unit,
) {
    val box = media.box
    val plastic = media.form == ShelfForm.CASE
    val side = (box.depth * BoxSize.TURN * scale).dp
    val width = (box.width * scale).dp
    val height = (box.height * scale).dp
    val hinge = (box.hinge * scale).dp
    val top = (box.top * scale).dp
    val color = Color(media.color)
    val front = scan && picture != null && box.isFront(picture.width.toFloat() / picture.height)
    val band = if (front) top else maxOf((12f * scale).dp, top, 12.dp)
    val frame = if (plastic) (2.6f * scale).dp.coerceAtLeast(2.dp) else 0.dp
    val round = if (plastic) 4.dp else 1.dp
    Box(
        modifier
            .size(side + width, height)
            // the shade it throws on the wall, to its right: a thick box throws a longer one
            .drawBehind {
                val far = (6f + box.depth * 0.4f).dp.toPx()
                val from = 8.dp.toPx()
                drawRect(
                    Brush.horizontalGradient(listOf(Color(0x52061019), Color(0x00061019)), startX = size.width, endX = size.width + far),
                    Offset(size.width - 1f, from), Size(far, size.height - from),
                )
            },
    ) {
        // its side: the spine, seen from the front
        Box(
            Modifier.size(side + 1.dp, height).clip(RoundedCornerShape(topStart = round / 2)).background(color)
                .drawBehind {
                    drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.46f), Color.Black.copy(alpha = 0.28f))))
                },
        )
        Box(
            Modifier.align(Alignment.TopEnd).size(width, height).clip(RoundedCornerShape(topStart = 1.dp, topEnd = round, bottomEnd = 1.dp)).background(color),
        ) {
            // a jewel case's hinge: ridges down its left
            if (box.hinge > 0f) Box(
                Modifier.size(hinge, height).background(Color(0xFF14161B)).drawBehind {
                    for (i in 1..3) drawRect(Color.White.copy(alpha = 0.10f), Offset(size.width * i / 4f, 0f), Size(1.dp.toPx(), size.height))
                },
            )
            if (band > 0.dp) Text(
                label, color = Color(media.ink), fontSize = printed((band * 0.62f).coerceAtMost(14.dp)), lineHeight = printed(band * 0.9f),
                fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
                modifier = Modifier.fillMaxWidth().padding(start = hinge).height(band).wrapContentHeight(Alignment.CenterVertically),
            )
            val inX = if (front) 0.dp else frame
            val inBottom = if (front) 0.dp else frame
            val w = width - hinge - inX * 2
            val h = height - band - inBottom
            Box(
                Modifier.padding(start = hinge + inX, top = band).size(w, h).clip(RoundedCornerShape(if (plastic && !front) 2.dp else 0.dp)).background(ShelfRoom.Well),
            ) {
                when {
                    picture == null -> empty(w, h)
                    front -> Image(picture, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
                    else -> PictureOnBox(picture, name, w, h)
                }
            }
            // the light along the edge where the front meets the side
            Box(Modifier.size(1.dp, height).background(Color.White.copy(alpha = 0.22f)))
        }
    }
}

/** Any picture on a front of [w] by [h]: filling it when their shapes are close, else whole on its own colours. */
@Composable
private fun BoxScope.PictureOnBox(image: ImageBitmap, name: String, w: Dp, h: Dp) {
    val shape = image.width.toFloat() / image.height
    val fit = BoxFit.of(shape / (w / h))
    if (fit == BoxFit.FILL) {
        Image(image, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
        return
    }
    val wash = remember(image) { washOf(image) }
    if (wash != null) Image(wash, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
    Box(Modifier.matchParentSize().background(ShelfRoom.Ink.copy(alpha = 0.42f)))
    if (fit == BoxFit.UPRIGHT) {
        Image(image, null, Modifier.matchParentSize(), contentScale = ContentScale.Fit, filterQuality = FilterQuality.High)
        return
    }
    // (the sides of very wide art go: whole it would be a strip)
    val tall = w / shape.coerceAtMost(1.6f)
    val rest = h - tall
    Column(Modifier.matchParentSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Image(image, null, Modifier.size(w, tall), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
        if (rest > 34.dp) Box(Modifier.padding(horizontal = 5.dp)) { FaceWords(name, w, top = 7.dp, room = rest - 12.dp) }
    }
}

/** A game of the home as its box: the scan of the real one, the player's own cover, the art that was found, or its name. */
@Composable
internal fun ItemBox(viewModel: GamesViewModel, item: GameItem, scale: Float, modifier: Modifier = Modifier) {
    val media = mediaOf(item)
    val url = viewModel.boxScanUrl(item)
    LaunchedEffect(url) { if (url != null) viewModel.wantBoxScan(url) }
    val scan = url?.let { viewModel.boxScan(it) }
    // a cover the player picked is kept uncut beside the card's copy of it
    val path = scan ?: viewModel.infoOf(item)?.takeIf { it.picked }?.art?.let { it + GameArt.WHOLE }
    val image by produceState(path?.let { cachedCover(it) }, path) { value = path?.let { loadCover(it, BOX_PX) } }
    val face = rememberFace(viewModel, item)
    val own = image?.takeIf { scan == null || media.box.isFront(it.width.toFloat() / it.height) }
    GameBox(media, shortSystem(item), scale, item.title, own ?: (face as? Face.Art)?.image, scan = own != null && scan != null, modifier) { w, h ->
        when (face) {
            is Face.AppIcon -> Column(
                Modifier.matchParentSize().background(face.tone?.let { lerp(it, ShelfRoom.Well, 0.62f) } ?: ShelfRoom.Well).padding(6.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val icon = minOf(w * 0.44f, h * 0.42f)
                Image(face.image, null, Modifier.size(icon).clip(RoundedCornerShape(icon * 0.22f)), filterQuality = FilterQuality.High)
                FaceWords(item.title, w, top = 8.dp, room = h - icon - 24.dp)
            }
            Face.Words -> NameOnBox(item.title, w, h)
            else -> {}
        }
    }
}

/** A box no picture was found for: its name on the wall's colour. */
@Composable
internal fun BoxScope.NameOnBox(name: String, w: Dp, h: Dp) {
    Box(Modifier.matchParentSize().background(ShelfRoom.Button).padding(6.dp), contentAlignment = Alignment.Center) { FaceWords(name, w, room = h - 12.dp) }
}

internal fun shortSystem(item: GameItem): String = PortSystems.shortName(systemIdOf(item), systemNameOf(item))

/** The long side a box's picture is read at: the picked game's box is about 700 px tall. */
internal const val BOX_PX = 720

/** @param room how tall the words may stand */
@Composable
internal fun FaceWords(title: String, width: Dp, top: Dp = 0.dp, room: Dp = Dp.Infinity) {
    // no larger than its longest word fits: a word is never cut in two
    val word = title.split(' ', '-').maxOf { it.length }.coerceAtLeast(1)
    val s = minOf((width.value / 8f).coerceIn(11f, 26f), (width.value - 22f) / (word * 0.66f)).coerceAtLeast(7.5f)
    val lines = if (room == Dp.Infinity) 5 else (room.value / (s * 1.14f)).toInt().coerceIn(1, 5)
    Text(
        title, color = Color.White, fontSize = printed(s.dp), lineHeight = printed((s * 1.14f).dp), fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
        maxLines = lines, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = top),
    )
}
