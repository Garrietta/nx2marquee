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

/** Decoded covers, shared by every screen (about 48 MB of them). */
private val covers = object : LruCache<String, ImageBitmap>(48 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
}

/** A cover already decoded (no disk read): what a card shows on its first frame, before [loadCover] answers. */
fun cachedCover(path: String): ImageBitmap? = covers.get(path)

/** A cover from a file on the phone, decoded off the main thread at about [maxPx] on its long side. */
suspend fun loadCover(path: String, maxPx: Int = 512): ImageBitmap? {
    covers.get(path)?.let { return it }
    return withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
        }.getOrNull()?.also { covers.put(path, it) }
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
    val image by produceState<ImageBitmap?>(path?.let { covers.get(it) }, path) {
        value = path?.let { loadCover(it) }
    }
    val bitmap = image
    when {
        bitmap != null -> Image(bitmap, null, modifier, contentScale = contentScale)
        path == null -> placeholder()
        else -> Unit // still decoding: the cover is on its way, the name would only flash
    }
}
