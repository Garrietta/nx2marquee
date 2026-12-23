package com.nx.android.feature.handheld

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.nx.android.core.design.GameTint
import com.nx.android.core.design.Inks
import com.nx.android.core.design.LocalInks
import com.nx.android.core.ui.components.cachedCover
import com.nx.android.core.ui.components.loadCover
import com.nx.android.domain.catalog.RommGame
import com.nx.android.domain.line.LineGame
import com.nx.android.domain.line.LineItem
import com.nx.android.domain.line.Stop
import com.nx.android.domain.look.BoxPaint
import com.nx.android.domain.look.BoxSource
import com.nx.android.domain.look.ShelfMedia
import com.nx.android.domain.look.ShelfMedias
import com.nx.android.domain.ports.PortSystems
import com.nx.android.feature.discover.DiscoverEntry
import com.nx.android.feature.discover.DiscoverViewModel
import com.nx.android.feature.discover.ShopBox
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.look.GameBox
import com.nx.android.feature.look.ItemBox
import com.nx.android.feature.look.NameOnBox
import com.nx.android.feature.look.rememberBoxLook

/*
 * A game on the line, as its box: at its real size, in the colours of its cover, and in the light it stands in. Light says how
 * close a game is to being played: lit, it plays now; dark, it does not yet; and one on its way fills with light from the bottom.
 */

/** The case or carton a game of the line stands in. */
internal fun mediaOf(game: LineGame): ShelfMedia = ShelfMedias.tinted(ShelfMedias.of(game.systemId, game.system), game.title)

/** A game's colour while its cover is not known: its console's own. */
internal fun plainTint(game: LineGame): GameTint = mediaOf(game).let { GameTint.of(Color(it.color), Color(it.ink)) }

/** The long side a box's picture is read at, for a box drawn this large: in steps, so that near sizes share one. */
internal fun pictureFor(px: Float): Int = ((px / 240f).toInt() + 1).coerceIn(1, 5) * 240

/** The game's box at [scale] dp a millimetre, whatever kind of game it is. Its cover's colour goes to [hand] for the controls. */
@Composable
internal fun LineBox(game: LineGame, scale: Float, games: GamesViewModel, shop: DiscoverViewModel, hand: HandState, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    val px = remember(game.systemId, scale, density) { mediaOf(game).box.let { pictureFor(maxOf(it.width, it.height) * scale * density) } }
    val paint: (BoxPaint) -> Unit = remember(game.key) {
        { p ->
            val tint = GameTint.of(Color(p.color), Color(p.ink))
            if (hand.tints[game.key] != tint) hand.tints[game.key] = tint
        }
    }
    when (val item = game.item) {
        is LineItem.Mine -> ItemBox(games, item.game, scale, modifier, px, paint)
        is LineItem.Switch -> CatalogBox(remember(item.game) { DiscoverEntry.Switch(item.game) }, scale, shop, modifier, px, paint)
        is LineItem.Ported -> CatalogBox(remember(item.game) { DiscoverEntry.Ported(item.game) }, scale, shop, modifier, px, paint)
        is LineItem.Server -> ServerBox(game, item.game, scale, games, modifier, px, paint)
    }
}

@Composable
private fun CatalogBox(entry: DiscoverEntry, scale: Float, shop: DiscoverViewModel, modifier: Modifier, px: Int, onPaint: (BoxPaint) -> Unit) {
    LaunchedEffect(entry.key, shop.storeArtKnown) { shop.wantBox(entry) }
    ShopBox(shop, entry, scale, modifier, px, onPaint)
}

/** A game on the player's server: the scan of its real box, else the server's own cover. */
@Composable
private fun ServerBox(game: LineGame, rom: RommGame, scale: Float, games: GamesViewModel, modifier: Modifier, px: Int, onPaint: (BoxPaint) -> Unit) {
    val media = remember(game.systemId, game.title) { mediaOf(game) }
    val url = games.boxScanUrl(rom)   // (null until the list of scans is read)
    LaunchedEffect(url) { if (url != null) games.wantBoxScan(url) }
    val scan = url?.let { games.boxScan(it) }
    val cover by produceState<String?>(null, rom.id) { value = games.romm.cover(rom) }
    val path = scan ?: cover
    val image by produceState(path?.let { cachedCover(it) }, path, px) { value = path?.let { loadCover(it, px) } }
    val look = rememberBoxLook(games.looks, path, media, if (scan != null) BoxSource.SCAN else BoxSource.ART)
    LaunchedEffect(look) { look?.paint?.let(onPaint) }
    GameBox(media, PortSystems.shortName(game.systemId, game.system), scale, game.title, image, look, modifier) { w, h -> NameOnBox(game.title, w, h) }
}

/** How much light [game] stands in: all of it, none, or as much of it as has come. It moves as a level does, not in jumps. */
@Composable
internal fun rememberLight(game: LineGame, progress: (LineGame) -> Float?): () -> Float {
    // a game that is held on its shelf while it comes is not lit by standing there: what it is doing says it
    val busy = game.busy.isNotEmpty()
    val level = when {
        busy -> progress(game) ?: 0f
        game.stop == Stop.READY -> 1f
        else -> 0f
    }
    val shown = animateFloatAsState(level, tween(if (busy) 500 else 260), label = "light")
    return { shown.value }
}

/** The dark over the part of a box that is not lit yet, and the bright line where the light has come to. */
internal fun Modifier.light(level: () -> Float, inks: Inks): Modifier = drawWithContent {
    drawContent()
    val l = level()
    if (l >= 1f) return@drawWithContent
    val y = size.height * (1f - l)
    drawRect(inks.unlit, size = Size(size.width, y))
    if (l > 0.004f) {
        val halo = 9.dp.toPx()
        drawRect(
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0f), Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0f)), startY = y - halo, endY = y + halo),
            Offset(0f, y - halo), Size(size.width, halo * 2),
        )
        val line = 2.dp.toPx()
        drawRect(Color.White, Offset(0f, y - line / 2), Size(size.width, line))
    }
}

/** The box under the stick: pulled a little out of its shelf, with the print's own line round it. */
@Composable
internal fun Modifier.underStick(on: Boolean): Modifier {
    val inks = LocalInks.current
    val out by animateFloatAsState(if (on) 1f else 0f, com.nx.android.core.design.Detents.move(), label = "lift")
    return graphicsLayer {
        translationY = -9.dp.toPx() * out
        val s = 1f + 0.03f * out
        scaleX = s
        scaleY = s
        transformOrigin = TransformOrigin(0.5f, 1f)
    }.drawWithContent {
        drawContent()
        if (out > 0.02f) {
            val gap = 3.5.dp.toPx()
            drawRoundRect(
                inks.print.copy(alpha = out), Offset(-gap, -gap), Size(size.width + gap * 2, size.height + gap * 2),
                CornerRadius(5.dp.toPx()), style = Stroke(3.dp.toPx()),
            )
        }
    }
}
