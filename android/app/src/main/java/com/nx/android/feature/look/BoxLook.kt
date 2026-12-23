package com.nx.android.feature.look

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.nx.android.data.catalog.GameArt
import com.nx.android.domain.look.BoxPaint
import com.nx.android.domain.look.LookColors
import com.nx.android.domain.look.ShelfMedia
import com.nx.android.feature.games.GameItem
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.switch2.Face
import com.nx.android.feature.switch2.rememberFace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Where a box's picture came from: that says how close to the box's shape it must be to pass for its whole front. */
internal enum class BoxSource { SCAN, PICKED, ART }

/** What a picture makes of its box: whether it is the whole printed front, and the colours it gives the sides. */
internal data class BoxLook(val front: Boolean, val paint: BoxPaint?)

/** Worked out once a session for each picture and system: a few numbers each. */
private val looks = LruCache<String, BoxLook>(1500)

private fun keyOf(path: String, media: ShelfMedia, source: BoxSource) = "$path|${media.code}|$source"

private fun workOut(image: ImageBitmap, media: ShelfMedia, source: BoxSource): BoxLook {
    val px = samplePixels(image) ?: return BoxLook(source == BoxSource.SCAN, null)
    val shape = image.width.toFloat() / image.height
    val printed = media.sheet.printedOn(px, SAMPLE)
    val front = when (source) {
        BoxSource.SCAN -> media.box.isFront(shape)
        // the player chose it for this box: one of the box's own shape goes on as it is
        BoxSource.PICKED -> media.box.isFront(shape, 0.05f) || printed && media.box.isFront(shape)
        // found art is a front only when the system's strip is on it
        BoxSource.ART -> printed && media.box.isFront(shape)
    }
    return BoxLook(front, LookColors.paint(px, SAMPLE, media.sheet, printed))
}

/** The look [image] (kept under [path]) gives a box; null until it is worked out. */
@Composable
internal fun rememberBoxLook(path: String?, image: ImageBitmap?, media: ShelfMedia, source: BoxSource): BoxLook? {
    val key = if (path == null || image == null) null else keyOf(path, media, source)
    val look by produceState(key?.let { looks.get(it) }, key) {
        value = if (key == null || image == null) null else looks.get(key)
            ?: withContext(Dispatchers.Default) { workOut(image, media, source) }.also { looks.put(key, it) }
    }
    return look
}

/**
 * The colours of a game's spine, from the same picture its front would show, read as a small copy: a shelf of spines
 * must not decode a hundred posters.
 */
@Composable
internal fun rememberSpinePaint(viewModel: GamesViewModel, item: GameItem, media: ShelfMedia): BoxPaint? {
    if (media.sheet.plainSpine) return null
    val scan = viewModel.boxScanUrl(item)?.let { viewModel.boxScan(it) }
    val info = viewModel.infoOf(item)
    val art = info?.art
    val from = remember(scan, art, info?.picked) {
        listOfNotNull(
            scan?.let { it to BoxSource.SCAN },
            art?.takeIf { info.picked }?.let { it + GameArt.WHOLE to BoxSource.PICKED },
            art?.let { it to BoxSource.ART },
        )
    }
    val found by produceState(from.firstNotNullOfOrNull { (path, source) -> looks.get(keyOf(path, media, source)) }, from, media) {
        value = from.firstNotNullOfOrNull { (path, source) ->
            val key = keyOf(path, media, source)
            looks.get(key) ?: withContext(Dispatchers.IO) { small(path)?.let { workOut(it, media, source) } }?.also { looks.put(key, it) }
        }
    }
    if (from.isNotEmpty()) return found?.paint
    // no picture: the app's own icon, if it is one
    val icon = (rememberFace(viewModel, item) as? Face.AppIcon)?.image
    return rememberBoxLook("icon:${item.key}", icon, media, BoxSource.ART)?.paint
}

private fun small(path: String): ImageBitmap? = runCatching {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, o)
    var sample = 1
    while (minOf(o.outWidth, o.outHeight) / (sample * 2) >= SAMPLE * 2) sample *= 2
    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}.getOrNull()
