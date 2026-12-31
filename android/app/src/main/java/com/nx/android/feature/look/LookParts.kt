package com.nx.android.feature.look

import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.image.Pictures
import com.nx.android.domain.catalog.GameSystems
import com.nx.android.domain.look.BoxFit
import com.nx.android.domain.look.BoxSource
import com.nx.android.domain.look.LookColors
import com.nx.android.domain.look.ShelfMedia
import com.nx.android.domain.look.ShelfMedias
import com.nx.android.domain.catalog.GameItem
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.switch2.Face
import com.nx.android.feature.switch2.RecentPlays
import com.nx.android.feature.switch2.rememberFace
import com.nx.android.feature.switch2.switchTap

/** The system a game is for, by the catalog's id ("android" for an app). */
internal fun systemIdOf(item: GameItem): String = when (item) {
    is GameItem.Built, is GameItem.Peanuts -> "switch"
    is GameItem.Rom -> item.rom.systemId
    is GameItem.App -> "android"
    is GameItem.Ported -> item.game.platformId.ifEmpty { "other" }
}

/** The system's name as the looks say it: the player's word for it, not the engine's. */
internal fun systemNameOf(item: GameItem): String = when (item) {
    is GameItem.Built, is GameItem.Peanuts -> "Switch"
    is GameItem.Rom -> GameSystems.byId(item.rom.systemId)?.name ?: item.rom.systemId
    is GameItem.App -> "Android"
    is GameItem.Ported -> item.game.platform.ifBlank { "Android" }
}

internal fun mediaOf(item: GameItem): ShelfMedia = ShelfMedias.tinted(ShelfMedias.of(systemIdOf(item), systemNameOf(item)), item.title)

/** A system's own colour, for white words: its boxes' where they are dark enough, a slate for the systems with white ones. */
internal fun systemColor(item: GameItem): Color {
    val media = ShelfMedias.of(systemIdOf(item), systemNameOf(item))
    return if (media.ink == LookColors.WHITE) Color(media.color) else Color(0xFF5B6470)
}

/** When a game was last played ("Played 2 hours ago"); null for one that was not. */
@Composable
internal fun playedLine(item: GameItem): String? {
    val at = RecentPlays.playedAt(LocalContext.current, item.key) ?: return null
    val now = System.currentTimeMillis()
    return if (now - at < DateUtils.MINUTE_IN_MILLIS) stringResource(R.string.look_played_now)
    else stringResource(
        R.string.home_played,
        DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString(),
    )
}

/** The line under a game's name: its system, and when it was last played ("Nintendo DS · Played 2 hours ago"). */
@Composable
internal fun gameLine(item: GameItem): String {
    // a port of an Android build says so: it is not the ROM
    val port = if (item is GameItem.Ported) stringResource(R.string.look_android_port) else null
    return listOfNotNull(systemNameOf(item), port, playedLine(item)).joinToString(" \u00b7 ")
}

/** [gameLine], then shorter ways to say it: the system by its letters ("GBA"), and the last play alone. */
@Composable
internal fun gameLines(item: GameItem): List<String> {
    val played = playedLine(item) ?: return listOf(gameLine(item))
    val code = mediaOf(item).code
    return listOfNotNull(gameLine(item), if (code.isEmpty()) null else "$code \u00b7 $played", played)
}

/** The first of the [ways] to draw one thing that gets the width it wants; the last when none does. Each way is a single piece. */
@Composable
internal fun FirstFit(ways: List<@Composable () -> Unit>, modifier: Modifier = Modifier) {
    Layout(contents = ways, modifier = modifier) { pieces, limits ->
        val each = pieces.map { it.first() }
        val piece = each.firstOrNull { it.maxIntrinsicWidth(limits.maxHeight) <= limits.maxWidth } ?: each.last()
        val placed = piece.measure(limits.copy(minWidth = 0, minHeight = 0))
        layout(placed.width.coerceAtLeast(limits.minWidth), placed.height.coerceAtLeast(limits.minHeight)) { placed.placeRelative(0, 0) }
    }
}

/**
 * A name as large as its room allows: the largest size, from [max] down to [min], at which it takes no more than
 * [lines] lines without breaking a word.
 */
@Composable
internal fun FitTitle(text: String, max: Int, min: Int, lines: Int, width: Dp, modifier: Modifier = Modifier, style: TextStyle = TextStyle()) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val font = androidx.compose.material3.MaterialTheme.typography.displaySmall.fontFamily
    val base = style.copy(fontFamily = font, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.02).em)
    val size = remember(text, max, min, lines, width, density, font) {
        val px = with(density) { width.roundToPx() }.coerceAtLeast(1)
        fun fits(s: Int): Boolean {
            val laid = measurer.measure(text, base.copy(fontSize = s.sp, lineHeight = (s * 1.04f).sp), constraints = Constraints(maxWidth = px))
            return laid.lineCount <= lines && laid.multiParagraph.minIntrinsicWidth <= px
        }
        // most names fit as they are; for the others by halves, in steps of two: what fits at one size fits at every smaller one
        if (fits(max)) max else {
            var low = 0
            var high = ((max - min) / 2 - 1).coerceAtLeast(0)
            while (low < high) {
                val mid = (low + high + 1) / 2
                if (fits(min + mid * 2)) low = mid else high = mid - 1
            }
            min + low * 2
        }
    }
    Text(
        text, modifier, color = Color.White, maxLines = lines, overflow = TextOverflow.Ellipsis,
        style = base.copy(fontSize = size.sp, lineHeight = (size * 1.04f).sp),
    )
}

/** The looks' main button: an icon and a word on a filled ground. */
@Composable
internal fun MainButton(
    icon: ImageVector?, label: String, ground: Color, ink: Color, shape: Shape, height: Dp,
    modifier: Modifier = Modifier, onClick: () -> Unit,
) {
    val view = LocalView.current
    Row(
        modifier
            .height(height)
            .clip(shape)
            .background(ground)
            .clickable(role = Role.Button) { view.switchTap(); onClick() }
            .padding(start = if (icon != null) 22.dp else 26.dp, end = 28.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(26.dp), tint = ink)
            Spacer(Modifier.width(6.dp))
        }
        Text(label, color = ink, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}

/** The button beside it: a game's options. */
@Composable
internal fun OptionsButton(ground: Color, shape: Shape, size: Dp, onClick: () -> Unit) {
    val view = LocalView.current
    val label = stringResource(R.string.home_options)
    Box(
        Modifier
            .size(size)
            .clip(shape)
            .background(ground)
            .clickable(role = Role.Button, onClickLabel = label) { view.switchTap(); onClick() },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Filled.MoreHoriz, label, Modifier.size(26.dp), tint = Color.White) }
}

/** The washes of pictures that are not files (the apps' icons), for as long as the picture is there. */
private val washes = java.util.Collections.synchronizedMap(java.util.WeakHashMap<ImageBitmap, ImageBitmap>())

/** A picture's soft wash ([com.nx.android.core.image.washOf]): a cover's was made as it was decoded, an icon's is made here. Off the main thread. */
internal fun washOf(image: ImageBitmap): ImageBitmap? = Pictures.wash(image) ?: washes[image]
    ?: com.nx.android.core.image.washOf(image.asAndroidBitmap())?.also { washes[image] = it }

/** [washOf] made off the main thread; null until it is there. */
@Composable
internal fun rememberWash(image: ImageBitmap): ImageBitmap? {
    val wash by androidx.compose.runtime.produceState(Pictures.wash(image) ?: washes[image], image) {
        value = Pictures.wash(image) ?: washes[image] ?: kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { washOf(image) }
    }
    return wash
}

/**
 * Fills a place as [ContentScale.Crop] does, with a picture that is [times] as wide as it should be ([BoxFit.stretch]): that is
 * undone on the way.
 */
@Immutable
internal data class Unstretched(private val times: Float) : ContentScale {
    override fun computeScaleFactor(srcSize: Size, dstSize: Size): ScaleFactor {
        val scale = maxOf(dstSize.width * times / srcSize.width, dstSize.height / srcSize.height)
        return ScaleFactor(scale / times, scale)
    }
}

/**
 * A picture in a frame [shape] wide for its height: it fills the frame when their shapes are close, and stands whole on a
 * wash of its own colours when they are not. A name on a cover is never cut.
 *
 * @param stretched how many times too wide the picture is ([BoxFit.stretch])
 */
@Composable
internal fun BoxScope.WholePicture(image: ImageBitmap, shape: Float, stretched: Float = 1f) {
    val over = image.width.toFloat() / image.height / stretched / shape
    if (over in 0.85f..1.18f) {
        Image(image, null, Modifier.matchParentSize(), contentScale = Unstretched(stretched), filterQuality = FilterQuality.High)
        return
    }
    rememberWash(image)?.let { Image(it, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High) }
    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.2f)))
    Image(image, null, Modifier.matchParentSize(), contentScale = ContentScale.Fit, filterQuality = FilterQuality.High)
}

/** What a game's cover shows in a frame [w] by [h]: its art, its app's icon, or its name on its system's colour. */
@Composable
internal fun BoxScope.CoverFace(viewModel: GamesViewModel, item: GameItem, w: Dp, h: Dp) {
    when (val f = rememberFace(viewModel, item)) {
        is Face.Art -> {
            // the scan of a box in another shape than the box's
            val media = mediaOf(item)
            val front = rememberBoxLook(viewModel.looks, viewModel.infoOf(item)?.art, media, BoxSource.ART)?.front == true
            WholePicture(f.image, w / h, if (front) BoxFit.stretch(media.box.over(f.image.width.toFloat() / f.image.height)) else 1f)
        }
        is Face.AppIcon -> WholePicture(f.image, w / h)
        Face.Words -> Column(
            Modifier.matchParentSize().background(Color(mediaOf(item).color)).padding(minOf(w, h) * 0.09f),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            val ink = Color(mediaOf(item).ink)
            val size = (minOf(w, h).value / 7.2f).coerceIn(10f, 17f)
            Text(
                item.title, color = ink, fontSize = size.sp, lineHeight = (size * 1.14f).sp, fontWeight = FontWeight.Bold,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            Text(mediaOf(item).code, color = ink.copy(alpha = 0.8f), fontSize = 10.sp, lineHeight = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
        Face.Blank -> {}
    }
}
