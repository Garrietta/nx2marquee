package com.nx.android.feature.switch2

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.nx.android.core.image.Pictures
import com.nx.android.core.ui.components.loadCover
import com.nx.android.domain.catalog.GameItem
import com.nx.android.feature.games.GamesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * What the front of a game's box shows (the Shelf, and small pictures of a box): its cover, its app's icon, or its name. The covers are
 * decoded away from the main thread and kept by [Pictures]; a card that scrolls back in draws at once. The icons of the other two looks
 * are drawn by feature/look/GameTile.kt.
 */

/** The long side a cover is decoded at, and the size an app icon is drawn at. */
private const val ART_PX = 720
private const val ICON_PX = 288

/** What a game's front shows: its cover, its app's icon, or its name. */
internal sealed interface Face {
    /** Still loading: the bare case. */
    data object Blank : Face
    data class Art(val image: ImageBitmap) : Face

    /** An Android game or a port with no cover yet: its launcher icon, and that one's own colour ([tone]; null for a black-and-white one). */
    data class AppIcon(val image: ImageBitmap, val tone: Color?) : Face

    /** Nothing to draw: its name. */
    data object Words : Face
}

/** An icon's own colour, by its app: worked out once. */
private val tones = java.util.concurrent.ConcurrentHashMap<String, java.util.Optional<Color>>()

/** The face a game had last, while its picture is still decoded: a card that scrolls back in draws at once. */
private fun keptFace(art: String?, px: Int = 0): Face? = art?.let { Pictures.cached(it, px) }?.let(Face::Art)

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
        if (image != null) return Face.Art(image)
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
