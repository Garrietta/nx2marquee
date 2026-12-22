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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.theme.ShelfRoom
import com.nx.android.domain.look.ShelfMedia
import com.nx.android.feature.games.GameItem
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.switch2.Face
import com.nx.android.feature.switch2.rememberFace

/*
 * What stands in the Shelf look's room: the planks, the cases (front out or spine out) and the cartridges. All of it
 * is drawn flat, with a shade where a real one has an edge.
 */

/** A plank's front, and the shade it throws on the wall under it. */
internal val PlankFace = 20.dp
internal val PlankEdge = 7.dp
private val PlankShade = 22.dp

/** A case's front, taller than wide as a real one is. */
internal const val CASE_RATIO = 1.52f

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

/** A case with its spine out: the name down it, the system's code at its foot. */
@Composable
internal fun Spine(title: String, media: ShelfMedia, width: Dp, height: Dp, modifier: Modifier = Modifier) {
    val ink = Color(media.ink)
    Box(
        modifier
            .size(width, height)
            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
            .background(Color(media.color))
            .drawBehind {
                // the light on its left edge, the shade on its right
                drawRect(Color.White.copy(alpha = 0.26f), size = Size(2.dp.toPx(), size.height))
                val shade = 6.dp.toPx()
                drawRect(Color.Black.copy(alpha = if (media.ink == -1) 0.24f else 0.13f), Offset(size.width - shade, 0f), Size(shade, size.height))
            }
            .clearAndSetSemantics { },
    ) {
        Box(Modifier.fillMaxSize().padding(top = 11.dp, bottom = 25.dp, end = 6.dp), contentAlignment = Alignment.TopCenter) {
            Text(
                title, color = ink, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.sideways(),
            )
        }
        Text(
            media.code, color = ink, fontSize = if (media.code.length > 3) 7.5.sp else 9.sp, lineHeight = 10.sp, fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(end = 6.dp, bottom = 9.dp),
        )
    }
}

/** A case with its front out: the frame in its system's colour, the system's name along the top, [face] in it. */
@Composable
internal fun CaseFront(media: ShelfMedia, label: String, width: Dp, modifier: Modifier = Modifier, face: @Composable BoxScope.() -> Unit) {
    val height = width * CASE_RATIO
    val band = (height * 0.085f).coerceAtLeast(13.dp)
    val shape: Shape = RoundedCornerShape(topStart = 5.dp, topEnd = 7.dp, bottomStart = 1.dp, bottomEnd = 1.dp)
    Box(
        modifier
            .size(width, height)
            // the shade it throws on the wall, to its right
            .drawBehind {
                val far = 12.dp.toPx()
                drawRect(
                    Brush.horizontalGradient(listOf(Color(0x52061019), Color(0x00061019)), startX = size.width, endX = size.width + far),
                    Offset(size.width - 1f, 8.dp.toPx()), Size(far, size.height - 8.dp.toPx()),
                )
            }
            .clip(shape)
            .background(Color(media.color))
            .drawBehind { drawRect(Color.Black.copy(alpha = if (media.ink == -1) 0.26f else 0.14f), size = Size(5.dp.toPx(), size.height)) },
    ) {
        Text(
            label, color = Color(media.ink), fontSize = (height.value * 0.036f).coerceIn(8.5f, 13f).sp, lineHeight = (height.value * 0.05f).coerceIn(10f, 17f).sp,
            fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
            modifier = Modifier.fillMaxWidth().height(band).padding(start = 5.dp, top = (band - 13.dp).coerceAtLeast(0.dp) / 2),
        )
        Box(
            Modifier.fillMaxSize().padding(start = 10.dp, end = 5.dp, top = band, bottom = 5.dp).clip(RoundedCornerShape(2.dp)).background(ShelfRoom.Well),
            content = face,
        )
    }
}

/** A cartridge: a block in its colour with the game's picture as its label. */
@Composable
internal fun Cartridge(media: ShelfMedia, width: Dp, height: Dp, modifier: Modifier = Modifier, face: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 2.dp, bottomEnd = 2.dp)
    Box(
        modifier
            .size(width, height)
            .clip(shape)
            .background(Color(media.color))
            .drawBehind {
                drawRect(Color.White.copy(alpha = 0.24f), size = Size(size.width, 3.dp.toPx()))
                val shade = 5.dp.toPx()
                drawRect(Color.Black.copy(alpha = 0.2f), Offset(size.width - shade, 0f), Size(shade, size.height))
            },
    ) {
        Box(
            Modifier.fillMaxSize().padding(start = 11.dp, end = 14.dp, top = 14.dp, bottom = 11.dp).clip(RoundedCornerShape(4.dp)).background(ShelfRoom.Well),
            content = face,
        )
    }
}

/** A game's picture inside a case or on a cartridge: its cover, its app's icon, or its name set on the wall's colour. */
@Composable
internal fun BoxScope.ShelfFace(viewModel: GamesViewModel, item: GameItem, width: Dp, label: Boolean = false) {
    when (val f = rememberFace(viewModel, item)) {
        is Face.Art -> Image(
            f.image, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop,
            alignment = if (label) androidx.compose.ui.BiasAlignment(0f, -0.35f) else Alignment.Center, filterQuality = FilterQuality.High,
        )
        is Face.AppIcon -> Column(
            Modifier.matchParentSize().background(f.tone?.let { androidx.compose.ui.graphics.lerp(it, ShelfRoom.Well, 0.62f) } ?: ShelfRoom.Well).padding(6.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(f.image, null, Modifier.size(width * 0.42f).clip(RoundedCornerShape(width * 0.09f)), filterQuality = FilterQuality.High)
            if (!label) FaceWords(item.title, width, top = 8.dp)
        }
        Face.Words -> Box(Modifier.matchParentSize().background(ShelfRoom.Button).padding(if (label) 4.dp else 8.dp), contentAlignment = Alignment.Center) {
            FaceWords(item.title, width, small = label)
        }
        Face.Blank -> {}
    }
}

@Composable
internal fun FaceWords(title: String, width: Dp, top: Dp = 0.dp, small: Boolean = false) {
    // no larger than its longest word fits: a word is never cut in two
    val word = title.split(' ', '-').maxOf { it.length }.coerceAtLeast(1)
    val s = minOf(if (small) 10f else (width.value / 8f).coerceIn(12f, 26f), (width.value - 34f) / (word * 0.66f)).coerceAtLeast(8f)
    Text(
        title, color = Color.White, fontSize = s.sp, lineHeight = (s * 1.14f).sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
        maxLines = if (small) 3 else 5, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = top),
    )
}
