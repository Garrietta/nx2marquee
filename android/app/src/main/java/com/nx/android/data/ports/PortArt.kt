package com.nx.android.data.ports

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nx.android.core.common.sha1Hex
import com.nx.android.core.di.ApplicationCoroutineScope
import com.nx.android.core.storage.AppPaths
import com.nx.android.core.store.Cells
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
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
        /** The widest a kept picture is (a card is a phone's width at most; hundreds of games are kept). */
        const val MAX_WIDE = 1080
        const val MAX_LOGO = 560
        /** A picture no host has is asked for again after this long, one the network kept from coming after a minute. */
        const val GONE = 6 * 60 * 60 * 1000L
        const val RETRY = 60_000L
        /** Before a picture's key: its full-size copy's. */
        const val LARGE = "large:"
    }

    private val folder = File(paths.files, "catalog/port-art")

    /**
     * The pictures on the phone by their files' names, a state for each: one that lands redraws the card that waits for it,
     * not every card of the page.
     */
    private val kept = Cells<String, Boolean>(false)

    /** The addresses' file names, worked out once each: a card asks for its own every time it is drawn. */
    private val names = ConcurrentHashMap<String, String>()

    /** The folder has been read: until then a card does not know yet whether its picture is here. */
    var ready by mutableStateOf(false)
        private set

    /** The pictures that did not come, and when each may be asked for again. */
    private val missed = ConcurrentHashMap<String, Long>()
    private val queued = ConcurrentHashMap<String, List<String>>()
    private val queue = LinkedBlockingDeque<String>()
    private val running = AtomicInteger(0)
    /** The first few pictures of a run are noted with their size (library.log). */
    private val noted = AtomicInteger(0)

    init {
        scope.launch(Dispatchers.IO) {
            folder.mkdirs()
            // what an app closed half way through a picture left behind
            folder.listFiles()?.forEach { if (!it.name.endsWith(".img")) it.delete() }
            val here = folder.list()?.associateWith { true }.orEmpty()
            withContext(Dispatchers.Main.immediate) {
                kept.putAll(here)
                ready = true
            }
        }
    }

    /** The picture kept for [tries] (a card's addresses, first one first), or null when it is not on the phone. */
    fun path(tries: List<String>): String? {
        val key = tries.firstOrNull() ?: return null
        val large = name(LARGE + key)
        if (kept[large]) return File(folder, large).path
        val small = name(key)
        return if (kept[small]) File(folder, small).path else null
    }

    /** A card is on screen: its picture is fetched first (before the background's). */
    fun want(tries: List<String>) {
        // the small copies are quick, and soft on a card as wide as the phone: on Wi-Fi the card being looked at gets the
        // full picture too, kept beside the small one (only those looked at: together they are gigabytes)
        val key = tries.firstOrNull() ?: return
        val full = tries.getOrNull(1)
        if (full != null && "/hero_thumb/" in key && !metered()) enqueue(listOf(LARGE + key, full), first = true)
        // last, so that it is the first in line
        enqueue(tries, first = true)
    }

    /** The rest of the list, behind the cards on screen: only on Wi-Fi (or any network that is not metered). */
    fun prefetch(all: List<List<String>>) {
        if (metered()) return
        for (t in all) enqueue(t, first = false)
    }

    private fun enqueue(tries: List<String>, first: Boolean) {
        val key = tries.firstOrNull() ?: return
        if (kept.peek(name(key)) || (missed[key] ?: 0L) > System.currentTimeMillis()) return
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
                    var answered = true
                    val got = list.filterNot { it.startsWith(LARGE) }.any { url ->
                        val r = fetch(url, File(folder, name(next)))
                        if (r == Fetched.NO_NETWORK) answered = false
                        r == Fetched.YES
                    }
                    queued.remove(next)
                    if (got) {
                        kept[name(next)] = true
                    } else {
                        missed[next] = System.currentTimeMillis() + if (answered) GONE else RETRY
                    }
                }
            } finally {
                running.decrementAndGet()
                // a picture asked for while this worker was leaving
                if (queue.isNotEmpty()) kick()
            }
        }
    }

    private enum class Fetched { YES, NO, NO_NETWORK }

    /** One address into [out], made small: whether it gave a picture, or could not be asked at all. */
    private fun fetch(url: String, out: File): Fetched {
        val tmp = File(out.path + ".part")
        val conn = runCatching {
            (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 25_000
                setRequestProperty("User-Agent", "nx2marquee")
            }
        }.getOrNull() ?: return Fetched.NO
        return try {
            if (conn.responseCode !in 200..299 || !conn.contentType.orEmpty().startsWith("image/")) return Fetched.NO
            if (conn.contentLengthLong > MAX_BYTES) return Fetched.NO
            folder.mkdirs()
            conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            if (tmp.length() <= 0) return Fetched.NO
            if (noted.getAndIncrement() < 8) {
                val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(tmp.path, b)
                com.nx.android.core.storage.MarqueeLog.note(
                    ctx, "library.log", "store art: ${b.outWidth}x${b.outHeight}, ${tmp.length() / 1024} KB from ${url.substringAfter("://").substringBeforeLast('/')}",
                )
            }
            if (shrink(tmp, out, logo = url.endsWith(".png", ignoreCase = true) && "logo" in url)) Fetched.YES else Fetched.NO
        } catch (e: java.io.IOException) {
            Fetched.NO_NETWORK
        } catch (e: Exception) {
            Fetched.NO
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
        val shownWide = if (logo) bounds.outWidth else minOf(bounds.outWidth, bounds.outHeight * 2)
        while (shownWide / (sample * 2) >= max) sample *= 2
        val whole = BitmapFactory.decodeFile(from.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return false
        // key art is three times as wide as it is tall and a card shows its middle: only that is kept
        val bitmap = if (!logo && whole.width > whole.height * 2) {
            val w = whole.height * 2
            Bitmap.createBitmap(whole, (whole.width - w) / 2, 0, w, whole.height).also { if (it !== whole) whole.recycle() }
        } else whole
        val scaled = if (bitmap.width > max) {
            Bitmap.createScaledBitmap(bitmap, max, (bitmap.height.toLong() * max / bitmap.width).toInt().coerceAtLeast(1), true)
        } else bitmap
        val part = File(out.path + ".part2")
        val ok = part.outputStream().use { o ->
            if (logo) scaled.compress(Bitmap.CompressFormat.PNG, 100, o) else scaled.compress(Bitmap.CompressFormat.JPEG, 82, o)
        }
        if (scaled !== bitmap) scaled.recycle()
        bitmap.recycle()
        return ok && part.length() > 0 && part.renameTo(out)
    }

    private fun metered(): Boolean = runCatching {
        (ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).isActiveNetworkMetered
    }.getOrDefault(true)

    /** A picture's file name: the first address's hash (the extension does not matter to the decoder). */
    private fun name(url: String): String = names.getOrPut(url) { sha1Hex(url) + ".img" }
}
