package com.nx.android.core.image

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap

/** The side of the small copy a picture's colours are read from. */
const val SAMPLE = 48

/** The picture's pixels in a copy of [SAMPLE] by [SAMPLE] (ARGB), or null when it cannot be read. Off the main thread. */
fun samplePixels(bitmap: Bitmap): IntArray? = runCatching {
    var from = readable(bitmap)
    // by halves first: one long step would read a few of the pixels only
    while (minOf(from.width, from.height) >= SAMPLE * 4) from = Bitmap.createScaledBitmap(from, from.width / 2, from.height / 2, true)
    val small = Bitmap.createScaledBitmap(from, SAMPLE, SAMPLE, true)
    IntArray(SAMPLE * SAMPLE).also { small.getPixels(it, 0, SAMPLE, 0, 0, SAMPLE, SAMPLE) }
}.getOrNull()

fun samplePixels(image: ImageBitmap): IntArray? = samplePixels(image.asAndroidBitmap())

/**
 * A picture shrunk to a few pixels and drawn large again: a soft wash of its colours, for the price of none (a real blur is
 * work on every frame, and Android 11 has none).
 */
fun washOf(bitmap: Bitmap): ImageBitmap? = runCatching {
    val tiny = Bitmap.createScaledBitmap(readable(bitmap), 7, 9, true)
    Bitmap.createScaledBitmap(tiny, 70, 90, true).asImageBitmap()
}.getOrNull()

/** The bitmap, or a copy the app can read when it lives in the graphics memory ([Pictures]): that copy is slow, never on the main thread. */
fun readable(bitmap: Bitmap): Bitmap =
    if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
