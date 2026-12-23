package com.nx.android.feature.look

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.nx.android.domain.catalog.GameSystems
import com.nx.android.domain.look.ShelfMedia
import com.nx.android.domain.look.ShelfMedias
import com.nx.android.feature.games.GameItem
import com.nx.android.feature.switch2.RecentPlays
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

/** The line under a game's name: its system, and when it was last played ("Nintendo DS · Played 2 hours ago"). */
@Composable
internal fun gameLine(item: GameItem): String {
    val ctx = LocalContext.current
    val played = RecentPlays.playedAt(ctx, item.key)?.let { at ->
        val now = System.currentTimeMillis()
        if (now - at < DateUtils.MINUTE_IN_MILLIS) stringResource(R.string.look_played_now)
        else stringResource(
            R.string.home_played,
            DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString(),
        )
    }
    val system = systemNameOf(item)
    // a port of an Android build says so: it is not the ROM
    val port = if (item is GameItem.Ported) stringResource(R.string.look_android_port) else null
    return listOfNotNull(system, port, played).joinToString(" · ")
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
        var s = max
        while (s > min) {
            val laid = measurer.measure(text, base.copy(fontSize = s.sp, lineHeight = (s * 1.04f).sp), constraints = Constraints(maxWidth = px))
            val word = laid.multiParagraph.minIntrinsicWidth
            if (laid.lineCount <= lines && word <= px) break
            s -= 2
        }
        s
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
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(26.dp), tint = ink)
            Spacer(Modifier.width(6.dp))
        }
        Text(label, color = ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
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

/**
 * A picture shrunk to a few pixels and drawn large again: a soft wash of its colours, for the price of none (a real
 * blur is work on every frame, and Android 11 has none).
 */
internal fun washOf(image: ImageBitmap): ImageBitmap? = runCatching {
    val tiny = android.graphics.Bitmap.createScaledBitmap(readable(image), 7, 9, true)
    android.graphics.Bitmap.createScaledBitmap(tiny, 70, 90, true).asImageBitmap()
}.getOrNull()

/** The side of the small copy a picture's colours are read from. */
internal const val SAMPLE = 48

/** The picture's pixels, a small copy of them: what the look's colours are worked out from. */
internal fun samplePixels(image: ImageBitmap): IntArray? = runCatching {
    var from = readable(image)
    // by halves first: one long step would read a few of the pixels only
    while (minOf(from.width, from.height) >= SAMPLE * 4) from = android.graphics.Bitmap.createScaledBitmap(from, from.width / 2, from.height / 2, true)
    val small = android.graphics.Bitmap.createScaledBitmap(from, SAMPLE, SAMPLE, true)
    IntArray(SAMPLE * SAMPLE).also { small.getPixels(it, 0, SAMPLE, 0, 0, SAMPLE, SAMPLE) }
}.getOrNull()

private fun readable(image: ImageBitmap): android.graphics.Bitmap {
    val b = image.asAndroidBitmap()
    return if (b.config == android.graphics.Bitmap.Config.HARDWARE) b.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else b
}
