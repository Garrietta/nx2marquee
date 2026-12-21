package com.nx.android.data.ports

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nx.android.core.di.ApplicationCoroutineScope
import com.nx.android.core.storage.AppPaths
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Ports page's card art for the catalog's games (SteamGridDB's key art and logos, IGDB's screenshots), kept on
 * the phone: a card asks for its picture ([want]) and shows it once it is here ([path]); the page asks for the rest
 * of the list in the background ([prefetch], on Wi-Fi only). Each picture is kept small (about a thousand pixels
 * across), under the name of its first address: a card tries the addresses in order and keeps the first that
 * answers, so the next time it finds it at once.
 */
@Singleton
class PortArt @Inject constructor(
    @ApplicationContext private val ctx: Context,
    paths: AppPaths,
    @ApplicationCoroutineScope private val scope: CoroutineScope,
) {
    private companion object {
        const val WORKERS = 3
        const val MAX_BYTES = 12L * 1024 * 1024
        /** The widest a kept picture is (a card is at most about 600 dp across on the inner screen). */
        const val MAX_WIDE = 1280
        const val MAX_LOGO = 640
    }

    private val folder = File(paths.files, "catalog/port-art")

    /** The names of the pictures on the phone (read once, then kept up to date as pictures land). */
    var kept by mutableStateOf<Set<String>>(emptySet())
        private set

    /** The folder has been read: until then a card does not know yet whether its picture is here. */
    var ready by mutableStateOf(false)
        private set

    /** The addresses this run of the app asked for and got nothing from (asked again next time the app runs). */
    private val missed = ConcurrentHashMap.newKeySet<String>()
    private val queued = ConcurrentHashMap<String, List<String>>()
    private val queue = LinkedBlockingDeque<String>()
    private val running = AtomicInteger(0)

    init {
        scope.launch(Dispatchers.IO) {
            folder.mkdirs()
            val names = folder.list()?.filter { !it.endsWith(".part") }?.toSet().orEmpty()
            withContext(Dispatchers.Main.immediate) {
                kept = kept + names
                ready = true
            }
        }
    }

    /** The picture kept for [tries] (a card's addresses, first one first), or null when it is not on the phone. */
    fun path(tries: List<String>): String? {
        val key = tries.firstOrNull() ?: return null
        val name = name(key)
        return if (name in kept) File(folder, name).path else null
    }

    /** A card is on screen: its picture is fetched first (before the background's). */
    fun want(tries: List<String>) = enqueue(tries, first = true)

    /** The rest of the list, behind the cards on screen: only on Wi-Fi (or any network that is not metered). */
    fun prefetch(all: List<List<String>>) {
        if (metered()) return
        for (t in all) enqueue(t, first = false)
    }

    private fun enqueue(tries: List<String>, first: Boolean) {
        val key = tries.firstOrNull() ?: return
        if (name(key) in kept || key in missed) return
        if (queued.putIfAbsent(key, tries) != null) {
            // already waiting: a card now on screen moves it to the front
            if (first && queue.remove(key)) queue.addFirst(key)
            return
        }
        if (first) queue.addFirst(key) else queue.addLast(key)
        kick()
    }

    /** Starts a worker when fewer than [WORKERS] run. */
    private fun kick() {
        while (true) {
            val n = running.get()
            if (n >= WORKERS) return
            if (running.compareAndSet(n, n + 1)) break
        }
        scope.launch(Dispatchers.IO) {
            try {
                while (true) {
                    val next = queue.pollFirst() ?: break
                    val list = queued[next] ?: continue
                    val got = list.any { fetch(it, File(folder, name(next))) }
                    queued.remove(next)
                    if (got) {
                        val n = name(next)
                        withContext(Dispatchers.Main.immediate) { kept = kept + n }
                    } else {
                        missed += next
                    }
                }
            } finally {
                running.decrementAndGet()
                // a picture asked for while this worker was leaving
                if (queue.isNotEmpty()) kick()
            }
        }
    }

    /** One address into [out], made small; false when it gave no picture. */
    private fun fetch(url: String, out: File): Boolean {
        val tmp = File(out.path + ".part")
        val conn = runCatching {
            (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 25_000
                setRequestProperty("User-Agent", "nx2marquee")
            }
        }.getOrNull() ?: return false
        return try {
            if (conn.responseCode !in 200..299 || !conn.contentType.orEmpty().startsWith("image/")) return false
            if (conn.contentLengthLong > MAX_BYTES) return false
            folder.mkdirs()
            conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            if (tmp.length() <= 0) return false
            shrink(tmp, out, logo = url.endsWith(".png", ignoreCase = true) && "logo" in url)
        } catch (e: Exception) {
            false
        } finally {
            conn.disconnect()
            tmp.delete()
        }
    }

    /**
     * The downloaded picture, made no wider than a card needs, into [out]: a logo stays a PNG (its transparency),
     * everything else becomes a JPEG.
     */
    private fun shrink(from: File, out: File, logo: Boolean): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(from.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
        val max = if (logo) MAX_LOGO else MAX_WIDE
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= max) sample *= 2
        val bitmap = BitmapFactory.decodeFile(from.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return false
        val scaled = if (bitmap.width > max) {
            Bitmap.createScaledBitmap(bitmap, max, (bitmap.height.toLong() * max / bitmap.width).toInt().coerceAtLeast(1), true)
        } else bitmap
        val part = File(out.path + ".part2")
        val ok = part.outputStream().use { o ->
            if (logo) scaled.compress(Bitmap.CompressFormat.PNG, 100, o) else scaled.compress(Bitmap.CompressFormat.JPEG, 86, o)
        }
        if (scaled !== bitmap) scaled.recycle()
        bitmap.recycle()
        return ok && part.length() > 0 && part.renameTo(out)
    }

    private fun metered(): Boolean = runCatching {
        (ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).isActiveNetworkMetered
    }.getOrDefault(true)

    /** A picture's file name: the first address's hash (the extension does not matter to the decoder). */
    private fun name(url: String): String =
        MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) } + ".img"
}
