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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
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
import com.nx.android.data.look.BoxLooks
import com.nx.android.domain.look.BoxFit
import com.nx.android.domain.look.BoxLook
import com.nx.android.domain.look.BoxPaint
import com.nx.android.domain.look.BoxSize
import com.nx.android.domain.look.BoxSource
import com.nx.android.domain.look.BoxWrap
import com.nx.android.domain.look.ShelfForm
import com.nx.android.domain.look.ShelfMedia
import com.nx.android.domain.look.StripSide
import com.nx.android.domain.ports.PortSystems
import com.nx.android.domain.catalog.GameItem
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.switch2.Face
import com.nx.android.feature.switch2.rememberFace

/*
 * What stands on the Shelf look's planks (ShelfWood.kt): the games' boxes, front out or spine out, each at its real size
 * (domain/look/BoxSize.kt) times the shelf's scale (dp a millimetre). They are drawn flat, with the light a lamp over
 * them would give: brighter at the top, rounded on a spine, a gleam across a front.
 */

private val Warm = Color(0xFFFFECC8)

/** The light on a spine: it is a little round, and the lamp is over it. */
private fun Modifier.spineLight(): Modifier = if ("light" in Cut) this else drawWithCache {
    val round = Brush.horizontalGradient(
        0f to Color.Black.copy(alpha = 0.40f), 0.22f to Color.White.copy(alpha = 0.20f), 0.46f to Color.White.copy(alpha = 0.04f), 1f to Color.Black.copy(alpha = 0.33f),
    )
    val lamp = Brush.verticalGradient(
        0f to Warm.copy(alpha = 0.36f), 0.22f to Warm.copy(alpha = 0f), 0.23f to Color.Black.copy(alpha = 0f), 1f to Color.Black.copy(alpha = 0.20f),
    )
    onDrawWithContent {
        drawContent()
        drawRect(round)
        drawRect(lamp)
    }
}

/** The light on a front: warm from above, and a gleam across it ([gloss]: 1 for a plastic case, less for cardboard). */
private fun Modifier.frontLight(gloss: Float): Modifier = if ("light" in Cut) this else drawWithCache {
    // across at 22 degrees, as a window's light falls
    val dx = 0.927f
    val dy = 0.375f
    val half = (size.width * dx + size.height * dy) / 2
    val mid = Offset(size.width / 2, size.height / 2)
    fun white(a: Float) = Color.White.copy(alpha = a * gloss)
    val gleam = Brush.linearGradient(
        0f to white(0.34f), 0.26f to white(0f), 0.62f to white(0f), 0.74f to white(0.12f), 0.82f to white(0f),
        start = mid - Offset(dx * half, dy * half), end = mid + Offset(dx * half, dy * half),
    )
    val lamp = Brush.verticalGradient(0f to Warm.copy(alpha = 0.22f), 0.34f to Warm.copy(alpha = 0f))
    val line = 1.dp.toPx()
    onDrawWithContent {
        drawContent()
        drawRect(gleam)
        drawRect(lamp)
        drawRect(Color.White.copy(alpha = 0.17f), Offset(line / 2, line / 2), Size(size.width - line, size.height - line), style = Stroke(line))
    }
}

/**
 * What a box throws on its surroundings: a soft shade on the wall to its right that reaches [far] beyond it (none: there is
 * no wall), and a dark line where it stands.
 */
private fun Modifier.standing(far: Dp): Modifier = if ("stand" in Cut) this else drawWithCache {
    val soft = 7.dp.toPx()
    val reach = far.toPx()
    // (a blurred rectangle is worked out by formula, not by a blur: it costs what a gradient does)
    val wall = if (reach <= 0f || "shade" in Cut) null else android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = ShelfRoom.Night.copy(alpha = 0.62f).toArgb()
        maskFilter = android.graphics.BlurMaskFilter(soft, android.graphics.BlurMaskFilter.Blur.NORMAL)
    }
    val foot = 3.5.dp.toPx()
    val contact = Brush.verticalGradient(listOf(ShelfRoom.Umber.copy(alpha = 0.55f), ShelfRoom.Umber.copy(alpha = 0f)), startY = size.height, endY = size.height + foot)
    onDrawBehind {
        if (wall != null) drawIntoCanvas { it.nativeCanvas.drawRect(size.width * 0.2f, 13.dp.toPx(), size.width + reach - soft, size.height - soft * 0.4f, wall) }
        drawRect(contact, Offset(0f, size.height - 0.5f), Size(size.width, foot))
    }
}

/** Turns what it holds a quarter to the right, as the words on a spine are ([up]: to the left), and takes the room it has then. */
internal fun Modifier.sideways(up: Boolean = false): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(Constraints(maxWidth = constraints.maxHeight, maxHeight = constraints.maxWidth))
    layout(p.height, p.width) {
        p.placeWithLayer(-(p.width - p.height) / 2, (p.width - p.height) / 2) { rotationZ = if ("turn" in Cut) 0f else if (up) -90f else 90f }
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

/** The size a name is printed at down a side with [room] for it: as large as [most], smaller when it is long, still readable. */
private fun fitted(name: String, most: Dp, room: Dp): Dp = minOf(most, room / (name.length.coerceAtLeast(1) * 0.6f)).coerceAtLeast(minOf(most, maxOf(most * 0.54f, 7.dp)))

/** The ground of a box's side: the cover's colour with a little of its edge in it, or the system's own ([BoxWrap.plainSpine]). */
private fun sideBrush(media: ShelfMedia, paint: BoxPaint?): Brush =
    if (paint == null || media.sheet.plainSpine) SolidColor(Color(media.color)) else Brush.verticalGradient(paint.bands.map { Color(it) })

private fun sideInk(media: ShelfMedia, paint: BoxPaint?): Color = Color(if (paint == null || media.sheet.plainSpine) media.ink else paint.ink)

/** A strip along the front's top goes on over the spine: as tall there, with the system's code. */
private fun capOf(media: ShelfMedia): Float = media.sheet.let { if (it.side == StripSide.TOP && !it.plainSpine) it.share + it.bow * 0.5f else 0f }

/**
 * A box with its spine out: the name down it, on the colours of its cover ([paint]); the system's code on the strip at
 * its top, or at its foot, where there is room for one.
 */
@Composable
internal fun Spine(title: String, media: ShelfMedia, scale: Float, paint: BoxPaint?, modifier: Modifier = Modifier) {
    val width = (media.box.depth * scale).dp
    val height = (media.box.height * scale).dp
    val ink = sideInk(media, paint)
    val round = if (media.form == ShelfForm.CASE) 2.dp else 0.5.dp
    val room = width >= 15.dp
    val cap = height * capOf(media)
    val foot = room && cap == 0.dp && media.code.isNotEmpty()
    val shell = media.sheet.shell?.let { Color(it) }
    val ground = remember(media, paint) { sideBrush(media, paint) }
    Box(
        modifier
            .size(width, height)
            .standing(0.dp)
            .clip(RoundedCornerShape(topStart = round, topEnd = round))
            .spineLight()
            .background(ground)
            .drawBehind {
                if (cap > 0.dp) drawRect(Color(media.sheet.color), size = Size(size.width, cap.toPx()))
                // the case's plastic shows round the sheet
                if (shell != null) {
                    val rim = 1.5.dp.toPx()
                    drawRect(shell, size = Size(size.width, rim))
                    drawRect(shell, Offset(0f, size.height - rim), Size(size.width, rim))
                }
            }
            .clearAndSetSemantics { },
    ) {
        val letters = fitted(title, (width * 0.7f).coerceAtMost(15.dp), height - (if (cap > 0.dp) cap + 6.dp else 9.dp) - if (foot) 24.dp else 6.dp)
        Box(
            Modifier.fillMaxSize().padding(top = if (cap > 0.dp) cap + 6.dp else 9.dp, bottom = if (foot) 24.dp else 6.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Text(
                title, color = ink, fontSize = printed(letters), lineHeight = printed(letters * 1.16f), fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.sideways(),
            )
        }
        val code = @Composable { color: Color, modifier: Modifier ->
            Text(
                media.code, color = color, fontSize = printed(minOf(width / (media.code.length.coerceAtLeast(2) * 1.02f), 10.dp)), lineHeight = printed(11.dp),
                fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, modifier = modifier,
            )
        }
        if (foot) code(ink, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 8.dp))
        else if (room && cap >= 11.dp) code(Color(media.sheet.ink), Modifier.fillMaxWidth().height(cap).wrapContentHeight(Alignment.CenterVertically))
    }
}

/**
 * A box with its front out, turned a little so that its depth shows on the left, in the colours of its cover. A picture
 * that is a whole printed front covers it as the real sheet does; any other goes beside the system's own strip.
 *
 * @param look what the [picture] makes of the box; null while that is not known yet: the picture waits for it
 * @param onWall it stands before a wall, which takes its shade
 * @param empty what the front shows without a picture, given the room there is
 */
@Composable
internal fun GameBox(
    media: ShelfMedia, label: String, scale: Float, name: String, picture: ImageBitmap?, look: BoxLook?, modifier: Modifier = Modifier,
    onWall: Boolean = true, empty: @Composable BoxScope.(Dp, Dp) -> Unit,
) {
    val box = media.box
    val wrap = media.sheet
    val paint = look?.paint
    val side = (box.depth * BoxSize.TURN * scale).dp
    val width = (box.width * scale).dp
    val height = (box.height * scale).dp
    val hinge = (box.hinge * scale).dp
    val top = (box.top * scale).dp
    val front = picture != null && look?.front == true
    val plastic = wrap.shell != null
    val shell = Color(wrap.shell ?: media.color)
    val frame = if (plastic && !front) (2.2f * scale).dp.coerceAtLeast(2.dp) else 0.dp
    val round = if (plastic) 4.dp else 1.dp
    val ground = remember(media, paint) { sideBrush(media, paint) }
    Box(
        modifier
            .size(side + width, height)
            // a thick box throws a longer shade
            .standing(if (onWall) (14f + box.depth * 0.42f).dp else 0.dp),
    ) {
        // its side: the spine, seen from the front
        val cap = height * capOf(media)
        Box(
            Modifier.size(side + 1.dp, height).clip(RoundedCornerShape(topStart = round / 2)).background(ground)
                .drawWithContent {
                    if (cap > 0.dp) drawRect(Color(wrap.color), size = Size(size.width, cap.toPx()))
                    if (plastic) {
                        val rim = 1.5.dp.toPx()
                        drawRect(shell, size = Size(size.width, rim))
                        drawRect(shell, Offset(0f, size.height - rim), Size(size.width, rim))
                    }
                    drawContent()
                    // turned from the light
                    drawRect(
                        Brush.horizontalGradient(
                            0f to Color.Black.copy(alpha = 0.48f), 0.62f to Color.Black.copy(alpha = 0.18f), 1f to Color.White.copy(alpha = 0.12f), endX = size.width,
                        ),
                    )
                }
                .clearAndSetSemantics { },
        ) {
            if (side >= 8.dp && name.isNotEmpty()) {
                val letters = fitted(name, (side * 0.62f).coerceAtMost(15.dp), height - cap - 13.dp)
                Box(Modifier.fillMaxSize().padding(top = cap + 7.dp, bottom = 6.dp, end = 1.dp), contentAlignment = Alignment.TopCenter) {
                    Text(
                        name, color = sideInk(media, paint), fontSize = printed(letters), lineHeight = printed(letters * 1.16f), fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.sideways(),
                    )
                }
            }
        }
        Box(
            Modifier.align(Alignment.TopEnd).size(width, height).clip(RoundedCornerShape(topStart = 1.dp, topEnd = round, bottomEnd = 1.dp)).frontLight(if (plastic) 1f else 0.5f).background(shell),
        ) {
            // a jewel case's hinge: ridges down its left
            if (box.hinge > 0f) Box(
                Modifier.size(hinge, height).background(Color(0xFF14161B)).drawBehind {
                    for (i in 1..3) drawRect(Color.White.copy(alpha = 0.10f), Offset(size.width * i / 4f, 0f), Size(1.dp.toPx(), size.height))
                },
            )
            // the plastic over the sheet, where a case has some (PlayStation 3)
            if (top >= 13.dp) Text(
                label, color = Color(media.sheet.color), fontSize = printed((top * 0.62f).coerceAtMost(14.dp)), lineHeight = printed(top * 0.9f),
                fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
                modifier = Modifier.fillMaxWidth().padding(start = hinge).height(top).wrapContentHeight(Alignment.CenterVertically),
            )
            val above = maxOf(top, frame)
            val w = width - hinge - frame * 2
            val h = height - above - frame
            Box(
                Modifier.padding(start = hinge + frame, top = above).size(w, h).clip(RoundedCornerShape(if (frame > 0.dp) 2.dp else 0.dp)).background(ShelfRoom.Well),
            ) {
                if (front && picture != null) Image(picture, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
                else Sheet(wrap, label, w, h) { aw, ah ->
                    if (picture == null) empty(aw, ah) else if (look != null) PictureOnBox(picture, name, aw, ah)
                }
            }
        }
    }
}

/** A printed front of [w] by [h] made up here: the system's strip where its real boxes have it, and the art in the rest. */
@Composable
private fun BoxScope.Sheet(wrap: BoxWrap, label: String, w: Dp, h: Dp, art: @Composable BoxScope.(Dp, Dp) -> Unit) {
    val words = wrap.words ?: label.uppercase()
    val across = wrap.side == StripSide.TOP
    val strip = when (wrap.side) {
        StripSide.TOP -> h * wrap.share
        StripSide.TAB -> 0.dp
        else -> w * wrap.share
    }
    val aw = if (across) w else w - strip
    val ah = if (across) h - strip else h
    Box(Modifier.align(if (wrap.side == StripSide.LEFT || across) Alignment.BottomEnd else Alignment.BottomStart).size(aw, ah)) { art(aw, ah) }
    if (label.isEmpty()) return
    if (wrap.side == StripSide.TAB) {
        Text(
            words, color = Color(wrap.ink), fontSize = printed((w * 0.062f).coerceIn(6.5.dp, 12.dp)), lineHeight = printed((w * 0.08f).coerceIn(8.dp, 15.dp)),
            fontWeight = FontWeight.ExtraBold, letterSpacing = 0.4.sp, maxLines = 1, softWrap = false,
            modifier = Modifier.background(Color(wrap.color), RoundedCornerShape(bottomEnd = 3.dp)).padding(horizontal = 5.dp, vertical = 2.dp).clearAndSetSemantics { },
        )
        return
    }
    val bow = (if (across) h else w) * wrap.bow
    Box(
        Modifier.align(if (wrap.side == StripSide.RIGHT) Alignment.TopEnd else Alignment.TopStart)
            .size(if (across) w else strip, if (across) strip else h)
            .drawBehind {
                val b = bow.toPx()
                val shape = Path().apply {
                    if (across) {
                        lineTo(size.width, 0f); lineTo(size.width, size.height)
                        quadraticBezierTo(size.width / 2, size.height + b * 2, 0f, size.height)
                    } else if (wrap.side == StripSide.LEFT) {
                        lineTo(size.width, 0f)
                        quadraticBezierTo(size.width + b * 2, size.height / 2, size.width, size.height)
                        lineTo(0f, size.height)
                    } else addRect(Rect(Offset.Zero, size))
                    close()
                }
                drawPath(shape, Color(wrap.color))
                // cardboard's strips are printed as brushed metal
                if (!across && wrap.shell == null) drawPath(
                    shape, Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.42f), Color.Black.copy(alpha = 0.20f)), endX = size.width + b),
                )
            }
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        val long = if (across) w else h
        val size = minOf(strip * 0.56f, long * 0.9f / (words.length.coerceAtLeast(3) * 0.74f), 22.dp)
        if (size >= 5.dp) Text(
            words, color = Color(wrap.ink), fontSize = printed(size), lineHeight = printed(size * 1.16f), fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.2.sp, textAlign = if (across && wrap.bow <= 0f) TextAlign.Start else TextAlign.Center, maxLines = 1, softWrap = false,
            modifier = if (across) Modifier.fillMaxWidth().padding(horizontal = w * 0.05f) else Modifier.sideways(up = true),
        )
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
    val wash = rememberWash(image)
    if (wash != null) Image(wash, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
    Box(Modifier.matchParentSize().background(ShelfRoom.Ink.copy(alpha = 0.42f)))
    if (fit == BoxFit.UPRIGHT) {
        Image(image, null, Modifier.matchParentSize(), contentScale = ContentScale.Fit, filterQuality = FilterQuality.High)
        return
    }
    val tall = w / shape.coerceAtMost(2f)
    val rest = h - tall
    Column(Modifier.matchParentSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Image(image, null, Modifier.size(w, tall), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
        if (rest > 34.dp) Box(Modifier.padding(horizontal = 5.dp)) { FaceWords(name, w, top = 7.dp, room = rest - 12.dp) }
    }
}

/**
 * A game of the home as its box: the scan of the real one, the player's own cover, the art that was found, or its name.
 *
 * @param px the long side its picture is read at
 * @param onPaint told the colours the cover gives the box, once they are known
 */
@Composable
internal fun ItemBox(
    viewModel: GamesViewModel, item: GameItem, scale: Float, modifier: Modifier = Modifier, px: Int = BOX_PX, onWall: Boolean = true,
    onPaint: ((BoxPaint) -> Unit)? = null,
) {
    val media = mediaOf(item)
    val url = viewModel.boxScanUrl(item)
    LaunchedEffect(url) { if (url != null) viewModel.wantBoxScan(url) }
    val scan = url?.let { viewModel.boxScan(it) }
    // a cover the player picked is kept uncut beside the card's copy of it
    val info = viewModel.infoOf(item)
    val whole = info?.takeIf { it.picked }?.art?.let { it + GameArt.WHOLE }
    val path = scan ?: whole
    val image by produceState(path?.let { cachedCover(it) }, path, px) { value = path?.let { loadCover(it, px) } }
    val face = rememberFace(viewModel, item, px)
    val own = image?.takeIf { scan == null || media.box.isFront(it.width.toFloat() / it.height) }
    val picture = own ?: (face as? Face.Art)?.image
    val source = if (own == null) BoxSource.ART else if (scan != null) BoxSource.SCAN else BoxSource.PICKED
    // an app that has only its icon: the sides take the icon's colour
    val icon = (face as? Face.AppIcon)?.image
    val look = if (picture == null) rememberBoxLook(viewModel.looks, item.packageName?.takeIf { icon != null }?.let(BoxLooks::icon), media, BoxSource.ART, icon)
    else rememberBoxLook(viewModel.looks, if (own != null) path else info?.art, media, source)
    if (onPaint != null) LaunchedEffect(look) { look?.paint?.let(onPaint) }
    GameBox(media, shortSystem(item), scale, item.title, picture, look, modifier, onWall) { w, h ->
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
