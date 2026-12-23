package com.nx.android.feature.switch2

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.core.image.Pictures
import com.nx.android.core.ui.components.loadCover
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.domain.catalog.GameItem
import com.nx.android.domain.catalog.GameSystems
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.look.systemColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * What a game's card shows, in every look: its cover, its app's icon, or its name. The covers are decoded away from the
 * main thread and kept by [Pictures]; a card that scrolls back in draws at once.
 */

/** The case's banner, as a share of the upright case's height: a thin band in its system's colour. */
internal const val BANNER_SHARE = 0.045f

/** The long side a cover is decoded at, and the size an app icon is drawn at. */
private const val ART_PX = 720
private const val ICON_PX = 288

/** What a game's card shows: its cover, its app's icon, or its name. */
internal sealed interface Face {
    /** Still loading: the bare case. */
    data object Blank : Face

    /** A cover; [ownBanner] when the cover carries the red case banner itself (a scan of the box). */
    data class Art(val image: ImageBitmap, val ownBanner: Boolean) : Face

    /**
     * An Android game or a port with no cover yet: a cover made for it — its launcher icon and its
     * name, on a ground tinted with the icon's own colour ([tone]; null for a black-and-white icon).
     */
    data class AppIcon(val image: ImageBitmap, val tone: Color?) : Face

    /** Nothing to draw: the same made-up cover, without an icon. */
    data object Words : Face
}

/** Whether a cover carries the case's banner itself, by its file: read once from a small copy (the pictures are [Pictures]'s). */
private val banners = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

/** An icon's own colour, by its app: worked out once. */
private val tones = java.util.concurrent.ConcurrentHashMap<String, java.util.Optional<Color>>()

/** The face a game had last, while its picture is still decoded: a card that scrolls back in draws at once. */
private fun keptFace(art: String?, px: Int = 0): Face? {
    val image = art?.let { com.nx.android.core.image.Pictures.cached(it, px) } ?: return null
    return banners[art]?.let { Face.Art(image, it) }
}

/** A game's face on its upright case, with the band along the case's top. */
@Composable
internal fun BoxScope.CaseFace(viewModel: GamesViewModel, item: GameItem, cardW: Dp, cardH: Dp) {
    val face = rememberFace(viewModel, item)
    val banner = cardH * BANNER_SHARE
    val ownBanner = (face as? Face.Art)?.ownBanner == true
    when (val f = face) {
        is Face.Art -> Image(
            f.image, null, Modifier.matchParentSize().padding(top = if (f.ownBanner) 0.dp else banner),
            contentScale = ContentScale.Crop, filterQuality = FilterQuality.High,
        )
        is Face.AppIcon -> MadeCover(item, f.image, f.tone, cardW, cardH, banner)
        Face.Words -> MadeCover(item, null, null, cardW, cardH, banner)
        Face.Blank -> {}
    }
    if (!ownBanner) Box(Modifier.align(Alignment.TopCenter).height(banner).fillMaxWidth().background(systemColor(item)))
}

/** A game's face: its cover, else its app's icon, else its name — from the session's cache when it is there. */
@Composable
internal fun rememberFace(viewModel: GamesViewModel, item: GameItem, px: Int = ART_PX): Face {
    val art = viewModel.infoOf(item)?.art
    val pkg = when (item) {
        is GameItem.App -> item.game.packageName
        is GameItem.Ported -> item.packageName
        else -> null
    }
    val key = art ?: pkg?.let { "icon:$it" }
    // until the kept art is read, a game without art may only be unknown yet: a blank face, not its name
    val known = viewModel.artReady
    val face by produceState<Face>(keptFace(art) ?: if (key == null && known) Face.Words else Face.Blank, key, known, px) {
        // one decoded for a smaller card serves the first frame, not the box it would be stretched over
        value = if (key == null) { if (known) Face.Words else Face.Blank } else keptFace(art, px) ?: loadFace(viewModel, art, pkg, px)
    }
    return face
}

/** The cover first, then the app's icon, then nothing to draw. */
private suspend fun loadFace(viewModel: GamesViewModel, art: String?, pkg: String?, px: Int = ART_PX): Face {
    if (art != null) {
        val image = loadCover(art, px)
        if (image != null) {
            val own = banners[art] ?: withContext(Dispatchers.Default) {
                Pictures.small(art, 96)?.let { hasOwnBanner(it.asImageBitmap()) } ?: false
            }.also { banners[art] = it }
            return Face.Art(image, own)
        }
    }
    if (pkg != null) {
        val icon = viewModel.apps.icon(pkg, ICON_PX)
        if (icon != null) {
            val tone = tones[pkg] ?: withContext(Dispatchers.Default) { java.util.Optional.ofNullable(toneOf(icon)) }.also { tones[pkg] = it }
            return Face.AppIcon(icon, tone.orElse(null))
        }
    }
    return Face.Words
}

/**
 * The cover the app makes for a game that has none (an Android game, a port without art yet, a ROM
 * not scraped): flat, like the Switch's own art — a ground tinted with the icon's colour (plain when
 * the icon has none), the icon, the game's name set large, and its system in small capitals at the
 * foot. Every card can be told apart at a glance, focused or not, and the text is always upright.
 */
@Composable
private fun BoxScope.MadeCover(
    item: GameItem,
    icon: ImageBitmap?,
    tone: Color?,
    cardW: Dp,
    cardH: Dp,
    banner: Dp,
) {
    val dark = NxPalette.Background.luminance() < 0.5f
    val ground = tone?.let { lerp(it, NxPalette.Surface, if (dark) 0.72f else 0.8f) } ?: NxPalette.Surface
    val ink = if (dark) Color(0xFFF5F5F7) else Color(0xFF111111)
    val system = railGroupName(item).uppercase()
    Box(Modifier.matchParentSize().background(ground))
    val titleSize = (cardW.value / 12f).coerceIn(12f, 20f)
    Column(
        Modifier
            .matchParentSize()
            .padding(top = banner)
            .padding(horizontal = cardW * 0.08f, vertical = cardH * 0.05f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        if (icon != null) {
            Image(icon, null, Modifier.size(cardW * 0.46f), filterQuality = FilterQuality.High)
            Spacer(Modifier.height(cardH * 0.045f))
        }
        Text(
            item.title, color = ink, fontSize = titleSize.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
            lineHeight = (titleSize * 1.2f).sp,
        )
        Spacer(Modifier.weight(1.3f))
        Text(
            system, color = ink.copy(alpha = 0.55f), fontSize = (titleSize * 0.58f).coerceAtLeast(10f).sp,
            fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Does the cover carry the case's red banner itself (a scan of the box front)? Then the card draws
 * no second one. A few rows near the top are sampled: mostly Nintendo red means a banner.
 */
private fun hasOwnBanner(image: ImageBitmap): Boolean {
    val w = image.width
    val h = image.height
    if (w < 8 || h < 8) return false
    return runCatching { redTop(image, w, h) }.getOrDefault(false)
}

private fun redTop(image: ImageBitmap, w: Int, h: Int): Boolean {
    val row = IntArray(w)
    val stride = (w / 40).coerceAtLeast(1)
    var red = 0
    var seen = 0
    for (share in floatArrayOf(0.012f, 0.03f, 0.05f)) {
        val y = (h * share).toInt().coerceIn(0, h - 1)
        image.readPixels(row, 0, y, w, 1)
        var x = 0
        while (x < w) {
            val c = row[x]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            seen++
            if (r > 150 && r - g > 80 && r - b > 70) red++
            x += stride
        }
    }
    return red >= seen * 0.6f
}

/**
 * An icon's own colour: the average of its vivid pixels (saturated and not dark), or null when the
 * icon is mostly black, white and grey — that card stays plain rather than going muddy.
 */
private fun toneOf(image: ImageBitmap): Color? = runCatching {
    val px = IntArray(image.width * image.height)
    image.readPixels(px)
    val hsv = FloatArray(3)
    var r = 0L
    var g = 0L
    var b = 0L
    var vivid = 0L
    var opaque = 0L
    var i = 0
    while (i < px.size) {
        val c = px[i]
        if (((c ushr 24) and 0xFF) > 200) {
            opaque++
            android.graphics.Color.colorToHSV(c, hsv)
            if (hsv[1] > 0.35f && hsv[2] > 0.3f) {
                r += (c shr 16) and 0xFF
                g += (c shr 8) and 0xFF
                b += c and 0xFF
                vivid++
            }
        }
        i += 2
    }
    if (opaque == 0L || vivid < opaque / 12) null
    else Color((r / vivid).toInt(), (g / vivid).toInt(), (b / vivid).toInt())
}.getOrNull()

/** A game's short platform name for its card and its options. */
internal fun railGroupName(item: GameItem): String = when (item) {
    is GameItem.Built -> "nx2arm"
    is GameItem.Rom -> GameSystems.byId(item.rom.systemId)?.name ?: item.rom.systemId
    is GameItem.App -> "Android"
    is GameItem.Ported -> item.game.platform
    is GameItem.Peanuts -> "Switch"
}
