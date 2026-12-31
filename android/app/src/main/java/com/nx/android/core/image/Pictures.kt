package com.nx.android.core.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.nx.android.core.common.Offstage
import com.nx.android.domain.look.Cut
import java.util.Collections
import java.util.WeakHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The covers on screen, decoded: one store for every page.
 *
 * - They live in the graphics memory ([Bitmap.Config.HARDWARE]): no copy in the app's own heap, and nothing to send to the
 *   graphics chip on the frame that first draws them. Code that reads pixels asks for [small]: to read them from there means
 *   to fetch the whole picture back, which holds up drawing and leaves a copy of it behind.
 * - A few are decoded at a time. A card that scrolled away before its turn takes its request with it.
 * - All of them go when the app leaves the screen ([Offstage]): the game that was started needs the memory more.
 */
object Pictures {
    private const val BUDGET = 64 * 1024 * 1024
    private const val PARTS_BUDGET = 32 * 1024 * 1024
    private const val AT_ONCE = 3

    private val decoders: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(AT_ONCE)

    /** A decoded picture, the size it was asked at, and whether that is all the file has. */
    private class Decoded(val image: ImageBitmap, val px: Int, val whole: Boolean) {
        fun serves(asked: Int) = whole || px >= asked
    }

    private val kept = object : LruCache<String, Decoded>(BUDGET) {
        override fun sizeOf(key: String, value: Decoded) = value.image.width * value.image.height * 4
    }

    /** Parts of pictures at the very size they are shown at: a home's icons ([part]). */
    private val parts = object : LruCache<String, ImageBitmap>(PARTS_BUDGET) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    /** Each picture's wash ([washOf]), made while its pixels were at hand; gone with the picture. */
    private val washes = Collections.synchronizedMap(WeakHashMap<ImageBitmap, ImageBitmap>())

    init {
        Offstage.whenHidden { kept.evictAll(); parts.evictAll() }
    }

    /** The soft wash of a picture from this store's colours; null for a picture that is not from here. */
    fun wash(image: ImageBitmap): ImageBitmap? = washes[image]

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
                // (a decode straight into the graphics memory goes the same two steps, and shows nobody the pixels in between)
                decode(path, sample)?.let { read ->
                    val wash = washOf(read)
                    val drawn = read.copy(Bitmap.Config.HARDWARE, false)
                    val image = (drawn ?: read).asImageBitmap()
                    if (drawn != null) read.recycle()
                    if (wash != null) washes[image] = wash
                    Decoded(image, px, whole = sample == 1)
                }
            }.getOrNull()?.also { kept.put(path, it) }?.image
        }
    }

    /** A small copy whose pixels can be read (at least [px] on its short side): for a cover's colours, never for the screen. */
    suspend fun small(path: String, px: Int): Bitmap? = withContext(decoders) {
        runCatching { decode(path, sampleFor(path, px, longSide = false)) }.getOrNull()
    }

    /** A picture's shape (its width over its height), from its file; null when it is no picture. Off the main thread. */
    fun shape(path: String): Float? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, size)
        return if (size.outWidth > 0 && size.outHeight > 0) size.outWidth.toFloat() / size.outHeight else null
    }

    private fun partKey(path: String, cut: Cut, w: Int, h: Int) = "$path|$cut|$w|$h"

    /** A part already made: an icon's first frame. */
    fun cachedPart(path: String, cut: Cut, w: Int, h: Int): ImageBitmap? = parts.get(partKey(path, cut, w, h))

    /**
     * [cut] of the picture in a file, [w] by [h]. An icon is a few centimetres of a picture that may be four times as large: shrunk here once
     * and well it is as sharp as it can be, and a tenth of the memory. A picture with clear places gets [behind] in them.
     */
    suspend fun part(path: String, cut: Cut, w: Int, h: Int, behind: Int = android.graphics.Color.WHITE): ImageBitmap? {
        if (w < 1 || h < 1) return null
        val key = partKey(path, cut, w, h)
        parts.get(key)?.let { return it }
        return withContext(decoders) {
            parts.get(key)?.let { return@withContext it }
            runCatching {
                val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, size)
                var sample = 1
                while (size.outWidth * cut.wide / (sample * 2) >= w && size.outHeight * cut.tall / (sample * 2) >= h) sample *= 2
                decode(path, sample)?.let { read ->
                    val made = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    val from = Rect(
                        (cut.left * read.width + 0.5f).toInt(), (cut.top * read.height + 0.5f).toInt(),
                        (cut.right * read.width + 0.5f).toInt().coerceAtMost(read.width), (cut.bottom * read.height + 0.5f).toInt().coerceAtMost(read.height),
                    )
                    Canvas(made).apply {
                        if (read.hasAlpha()) drawColor(behind)
                        drawBitmap(read, from, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
                    }
                    read.recycle()
                    val drawn = made.copy(Bitmap.Config.HARDWARE, false)
                    if (drawn != null) made.recycle()
                    (drawn ?: made).asImageBitmap()
                }
            }.getOrNull()?.also { parts.put(key, it) }
        }
    }

    private fun decode(path: String, sample: Int): Bitmap? =
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 })

    private fun sampleFor(path: String, px: Int, longSide: Boolean): Int {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, size)
        val side = if (longSide) maxOf(size.outWidth, size.outHeight) else minOf(size.outWidth, size.outHeight)
        var sample = 1
        while (side / (sample * 2) >= px) sample *= 2
        return sample
    }
}
