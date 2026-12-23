package com.nx.android.core.ui.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.nx.android.core.image.Pictures

/** A cover already decoded, at whatever size (no disk read): a card's first frame, before [loadCover] answers. */
fun cachedCover(path: String): ImageBitmap? = Pictures.cached(path)

/** A cover from a file on the phone, decoded off the main thread to at least [maxPx] on its long side ([Pictures.load]). */
suspend fun loadCover(path: String, maxPx: Int = 512): ImageBitmap? = Pictures.load(path, maxPx)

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
