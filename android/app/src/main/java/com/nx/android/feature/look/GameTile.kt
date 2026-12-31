package com.nx.android.feature.look

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nx.android.core.image.Pictures
import com.nx.android.data.look.IconLooks
import com.nx.android.domain.catalog.GameItem
import com.nx.android.domain.catalog.IconPicture
import com.nx.android.domain.look.Cut
import com.nx.android.domain.look.IconLook
import com.nx.android.domain.look.SystemHead
import com.nx.android.domain.look.SystemHeads
import com.nx.android.feature.games.GamesViewModel

/** An icon's corners, as a share of its width: a console's. */
internal const val TILE_CORNER = 0.103f

/** From this width on an icon's header has the system's whole name on it. */
private val WholeName = 132.dp

/** The header of a game's system. */
@Composable
internal fun headOf(item: GameItem): SystemHead {
    val id = systemIdOf(item)
    val name = systemNameOf(item)
    return remember(id, name) { SystemHeads.of(id, name) }
}

/**
 * A game as a console's home has it, [w] by [h]: its art, edge to edge, under the header of its system. The art is the icon's own, which the
 * player picks apart from the Shelf's box art; until then it is the cover with what is only a box's left out ([IconLook]).
 */
@Composable
internal fun BoxScope.GameTile(viewModel: GamesViewModel, item: GameItem, w: Dp, h: Dp = w) {
    val head = headOf(item)
    val top = w * SystemHead.SHARE
    TileArt(viewModel, item, head, w, h - top, Modifier.padding(top = top).size(w, h - top))
    TileHead(head, w)
}

/** The header over a tile [w] wide, and its shade on the art under it. */
@Composable
internal fun BoxScope.TileHead(head: SystemHead, w: Dp) {
    val top = w * SystemHead.SHARE
    Box(
        Modifier.padding(top = top).fillMaxWidth().height(top * 0.28f)
            .drawBehind { drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.28f), Color.Transparent))) },
    )
    IconHead(head, small = w < WholeName, Modifier.fillMaxWidth().height(top))
}

/** What a tile has under its header. */
private sealed interface TileFace {
    /** On its way: the bare ground. */
    data object Coming : TileFace
    data class Picture(val image: ImageBitmap) : TileFace

    /** No picture at all: the game's name. */
    data object Name : TileFace
}

@Composable
private fun BoxScope.TileArt(viewModel: GamesViewModel, item: GameItem, head: SystemHead, w: Dp, h: Dp, modifier: Modifier) {
    val density = LocalDensity.current
    val wide = with(density) { w.roundToPx() }.coerceAtLeast(1)
    val high = with(density) { h.roundToPx() }.coerceAtLeast(1)
    val icon = viewModel.infoOf(item)?.shown
    val look = rememberIconLook(viewModel.icons, icon, item)
    val cut = look?.window(w / h)
    val pkg = item.packageName
    // until the kept art is read, a game without any may only be unknown yet
    val known = viewModel.artReady
    val face by produceState<TileFace>(
        icon?.path?.let { path -> cut?.let { Pictures.cachedPart(path, it, wide, high) } }?.let(TileFace::Picture) ?: TileFace.Coming,
        icon?.path, cut, pkg, known, wide, high,
    ) {
        val image = when {
            icon != null -> if (cut == null) return@produceState else Pictures.part(icon.path, cut, wide, high)
            !known -> return@produceState
            else -> null
        } ?: pkg?.let { viewModel.apps.iconArt(it, wide, high) }
        value = image?.let(TileFace::Picture) ?: TileFace.Name
    }
    when (val f = face) {
        is TileFace.Picture -> Image(f.image, null, modifier, contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.High)
        TileFace.Name -> NameArt(item.title, head, w, h, modifier)
        TileFace.Coming -> Box(modifier.background(Color(head.low).copy(alpha = 0.35f)))
    }
}

/** How [icon]'s picture goes on the tile: as the player framed it, else as it goes by itself; null until that is known. */
@Composable
internal fun rememberIconLook(looks: IconLooks, icon: IconPicture?, item: GameItem): IconLook? {
    if (icon == null) return null
    val frame = icon.frame
    if (frame != null && icon.shape > 0f) return remember(icon) { IconLook(icon.shape, Cut.ALL, frame) }
    val id = systemIdOf(item)
    val name = systemNameOf(item)
    LaunchedEffect(icon.path, id) { looks.want(icon.path, id, name) }
    return looks.of(icon.path, id)
}

/** A game nobody has a picture of: its name, large, on its system's own colours. */
@Composable
internal fun NameArt(title: String, head: SystemHead, w: Dp, h: Dp, modifier: Modifier) {
    val low = Color(head.low)
    Box(
        modifier.background(Brush.verticalGradient(listOf(lerp(low, Color.Black, 0.10f), lerp(low, Color.Black, 0.34f)))).padding(horizontal = w * 0.07f),
        contentAlignment = Alignment.Center,
    ) {
        // no larger than its longest word fits; part of the picture, so not of the phone's text size
        val word = title.split(' ', '-').maxOf { it.length }.coerceAtLeast(1)
        val size = minOf(w * 0.135f, w * 0.86f / (word * 0.62f)).coerceAtLeast(7.dp)
        val lines = (h * 0.9f / (size * 1.12f)).toInt().coerceIn(1, 4)
        val type = with(LocalDensity.current) { size.toSp() }
        Text(
            title, color = Color(head.ink), fontSize = type, lineHeight = type * 1.12f, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
            maxLines = lines, overflow = TextOverflow.Ellipsis,
        )
    }
}
