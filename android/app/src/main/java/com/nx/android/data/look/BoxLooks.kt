package com.nx.android.data.look

import android.graphics.Bitmap
import com.nx.android.core.di.ApplicationCoroutineScope
import com.nx.android.core.image.Pictures
import com.nx.android.core.image.SAMPLE
import com.nx.android.core.image.samplePixels
import com.nx.android.core.storage.AppPaths
import com.nx.android.core.store.Cells
import com.nx.android.core.store.Settling
import com.nx.android.core.store.WholeFile
import com.nx.android.domain.look.BoxLook
import com.nx.android.domain.look.BoxLookText
import com.nx.android.domain.look.BoxSource
import com.nx.android.domain.look.ShelfMedia
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * What each cover makes of its game's box ([BoxLook]): worked out once from a small copy of the picture and kept on the phone, so
 * the next start draws every box in its own colours before a single picture is decoded.
 */
@Singleton
class BoxLooks @Inject constructor(
    paths: AppPaths,
    @ApplicationCoroutineScope private val scope: CoroutineScope,
) {
    private val store = WholeFile(File(paths.files, "catalog/box-looks.txt"), backup = null)
    private val known = Cells<String, BoxLook?>(null)
    private val asked = ConcurrentHashMap.newKeySet<String>()
    private val read = CompletableDeferred<Unit>()
    private val saving = Settling(scope, settleMs = 2_500) {
        // the looks of pictures that are gone go with them
        store.write { BoxLookText.write(known.all().filterKeys { it.startsWith(ICON) || File(it.substringBefore('|')).isFile }.mapNotNull { (k, v) -> v?.let { k to it } }.toMap()) }
    }

    init {
        scope.launch(Dispatchers.IO) {
            store.read(BoxLookText::parse)?.let(known::putAll)
            read.complete(Unit)
        }
    }

    private fun key(picture: String, media: ShelfMedia, source: BoxSource) = "$picture|${media.code}|$source"

    /** The look the picture at [picture] (a file's path, or an app's icon: [icon]) gives a box of [media]; null until it is known. Main thread, as state. */
    fun of(picture: String, media: ShelfMedia, source: BoxSource): BoxLook? = known[key(picture, media, source)]

    /** Asks for that look once; [small] is a copy whose pixels can be read. */
    fun want(picture: String, media: ShelfMedia, source: BoxSource, small: suspend () -> Bitmap? = { Pictures.small(picture, SAMPLE * 2) }) {
        val key = key(picture, media, source)
        if (known.peek(key) != null || !asked.add(key)) return
        scope.launch(Dispatchers.Default) {
            read.await()
            if (known.peek(key) != null) return@launch
            val bitmap = small()
            val pixels = bitmap?.let(::samplePixels)
            if (pixels == null) {
                asked.remove(key)   // not there yet, or half written: the next card that shows it asks again
                return@launch
            }
            known[key] = BoxLook.of(pixels, SAMPLE, bitmap.width.toFloat() / bitmap.height, media, source)
            saving.soon()
        }
    }

    companion object {
        private const val ICON = "icon:"

        /** The name an app's icon is known by here. */
        fun icon(packageName: String): String = ICON + packageName
    }
}
