package com.nx.android.core.ui.components

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A decoded cover, the size it was asked at, and whether that is all the file has. */
private class Decoded(val image: ImageBitmap, val maxPx: Int, val whole: Boolean) {
    fun serves(px: Int) = whole || maxPx >= px
}

/** Decoded covers, shared by every screen (about 48 MB of them). */
private val covers = object : LruCache<String, Decoded>(48 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Decoded) = value.image.width * value.image.height * 4
}

/** A cover already decoded, at whatever size (no disk read): a card's first frame, before [loadCover] answers. */
fun cachedCover(path: String): ImageBitmap? = covers.get(path)?.image

/**
 * A cover from a file on the phone, decoded off the main thread to at least [maxPx] on its long side (or all the
 * file has). One already decoded is used only when it is large enough: a list's thumbnail never ends up stretched
 * over the home's card.
 */
suspend fun loadCover(path: String, maxPx: Int = 512): ImageBitmap? {
    covers.get(path)?.takeIf { it.serves(maxPx) }?.let { return it.image }
    return withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
                ?.let { Decoded(it, maxPx, whole = sample == 1) }
        }.getOrNull()?.also { covers.put(path, it) }?.image
    }
}

/**
 * A game's cover, nothing while it loads, or [placeholder] when there is none.
 */
@Composable
fun CoverImage(
    path: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    placeholder: @Composable () -> Unit,
) {
    val image by produceState<ImageBitmap?>(path?.let { cachedCover(it) }, path) {
        value = path?.let { loadCover(it) }
    }
    val bitmap = image
    when {
        bitmap != null -> Image(bitmap, null, modifier, contentScale = contentScale)
        path == null -> placeholder()
        else -> Unit // still decoding: the cover is on its way, the name would only flash
    }
}
