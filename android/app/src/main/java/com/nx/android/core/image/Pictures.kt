package com.nx.android.core.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.nx.android.core.common.Offstage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The covers on screen, decoded: one store for every page.
 *
 * - They live in the graphics memory ([Bitmap.Config.HARDWARE]): no copy in the app's own heap, and nothing to send to the
 *   graphics chip on the frame that first draws them. Code that reads pixels asks for [small].
 * - A few are decoded at a time. A card that scrolled away before its turn takes its request with it.
 * - All of them go when the app leaves the screen ([Offstage]): the game that was started needs the memory more.
 */
object Pictures {
    private const val BUDGET = 96 * 1024 * 1024
    private const val AT_ONCE = 3

    private val decoders: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(AT_ONCE)

    /** A decoded picture, the size it was asked at, and whether that is all the file has. */
    private class Decoded(val image: ImageBitmap, val px: Int, val whole: Boolean) {
        fun serves(asked: Int) = whole || px >= asked
    }

    private val kept = object : LruCache<String, Decoded>(BUDGET) {
        override fun sizeOf(key: String, value: Decoded) = value.image.width * value.image.height * 4
    }

    init {
        Offstage.whenHidden { kept.evictAll() }
    }

    /** The picture already decoded, at whatever size (or at least as [load] would give it for [px]): a card's first frame. */
    fun cached(path: String, px: Int = 0): ImageBitmap? = kept.get(path)?.takeIf { it.serves(px) }?.image

    /**
     * The picture in a file on the phone, at least [px] on its long side (or all the file has). One already decoded is used
     * only when it is large enough: a thumbnail never ends up stretched over a large box.
     */
    suspend fun load(path: String, px: Int): ImageBitmap? {
        kept.get(path)?.takeIf { it.serves(px) }?.let { return it.image }
        return withContext(decoders) {
            // another card may have asked for the same while this one waited
            kept.get(path)?.takeIf { it.serves(px) }?.let { return@withContext it.image }
            runCatching {
                val sample = sampleFor(path, px, longSide = true)
                val bitmap = decode(path, sample, Bitmap.Config.HARDWARE) ?: decode(path, sample, Bitmap.Config.ARGB_8888)
                bitmap?.let { Decoded(it.asImageBitmap(), px, whole = sample == 1) }
            }.getOrNull()?.also { kept.put(path, it) }?.image
        }
    }

    /** A small copy whose pixels can be read (at least [px] on its short side): for a cover's colours, never for the screen. */
    suspend fun small(path: String, px: Int): Bitmap? = withContext(decoders) {
        runCatching { decode(path, sampleFor(path, px, longSide = false), Bitmap.Config.ARGB_8888) }.getOrNull()
    }

    private fun decode(path: String, sample: Int, config: Bitmap.Config): Bitmap? =
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = config })

    private fun sampleFor(path: String, px: Int, longSide: Boolean): Int {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, size)
        val side = if (longSide) maxOf(size.outWidth, size.outHeight) else minOf(size.outWidth, size.outHeight)
        var sample = 1
        while (side / (sample * 2) >= px) sample *= 2
        return sample
    }
}
