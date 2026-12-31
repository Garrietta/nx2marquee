package com.nx.android.data.look

import android.graphics.Bitmap
import com.nx.android.core.di.ApplicationCoroutineScope
import com.nx.android.core.image.Pictures
import com.nx.android.core.storage.AppPaths
import com.nx.android.core.store.Cells
import com.nx.android.core.store.Settling
import com.nx.android.core.store.WholeFile
import com.nx.android.domain.look.IconArt
import com.nx.android.domain.look.IconLook
import com.nx.android.domain.look.IconLookText
import com.nx.android.domain.look.ShelfMedias
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * How each picture goes on its game's icon by itself ([IconLook]): worked out once from a small copy of the picture and kept on the phone,
 * so the home opens on its icons as they were left.
 */
@Singleton
class IconLooks @Inject constructor(
    paths: AppPaths,
    @ApplicationCoroutineScope private val scope: CoroutineScope,
) {
    private val store = WholeFile(File(paths.files, "catalog/icon-looks.txt"), backup = null)
    private val known = Cells<String, IconLook?>(null)
    private val asked = ConcurrentHashMap.newKeySet<String>()
    private val read = CompletableDeferred<Unit>()
    private val saving = Settling(scope, settleMs = 2_500) {
        // the looks of pictures that are gone go with them
        store.write { IconLookText.write(known.all().filterKeys { File(it.substringBefore('|')).isFile }.mapNotNull { (k, v) -> v?.let { k to it } }.toMap()) }
    }

    init {
        scope.launch(Dispatchers.IO) {
            store.read(IconLookText::parse)?.let(known::putAll)
            read.complete(Unit)
        }
    }

    private fun key(picture: String, systemId: String) = "$picture|${ShelfMedias.idOf(systemId)}"

    /** How the picture at [picture] goes on an icon of the system; null until it is known. Main thread, as state. */
    fun of(picture: String, systemId: String): IconLook? = known[key(picture, systemId)]

    /** Asks for that once. */
    fun want(picture: String, systemId: String, systemName: String) {
        val key = key(picture, systemId)
        if (known.peek(key) != null || !asked.add(key)) return
        scope.launch(Dispatchers.Default) {
            read.await()
            if (known.peek(key) != null) return@launch
            val look = worked(picture, systemId, systemName)
            if (look == null) {
                asked.remove(key)   // not there yet, or half written: the next icon that shows it asks again
                return@launch
            }
            known[key] = look
            saving.soon()
        }
    }

    /** The same for a picture that is not a game's yet (one offered in the picker): worked out, and not kept. */
    suspend fun worked(picture: String, systemId: String, systemName: String): IconLook? = withContext(Dispatchers.Default) {
        val shape = Pictures.shape(picture) ?: return@withContext null
        val small = Pictures.small(picture, SIDE)?.let(::shrunk) ?: return@withContext null
        val pixels = IntArray(small.width * small.height)
        small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
        val id = ShelfMedias.idOf(systemId)
        IconArt.look(pixels, small.width, small.height, shape, id, ShelfMedias.of(systemId, systemName).sheet)
    }

    /** At [SIDE] on its short side, or as it is when it is smaller. */
    private fun shrunk(bitmap: Bitmap): Bitmap {
        val by = SIDE.toFloat() / minOf(bitmap.width, bitmap.height)
        if (by >= 1f) return bitmap
        return Bitmap.createScaledBitmap(bitmap, (bitmap.width * by + 0.5f).toInt().coerceAtLeast(1), (bitmap.height * by + 0.5f).toInt().coerceAtLeast(1), true)
    }

    private companion object {
        /** The short side of the copy a picture is looked at in. */
        const val SIDE = 96
    }
}
