package com.nx.android.data.discover

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nx.android.DownloadService
import com.nx.android.core.di.ApplicationCoroutineScope
import com.nx.android.domain.discover.CatalogGame
import com.nx.android.domain.discover.DiscoverFiles
import com.nx.android.domain.discover.LinkedFile
import com.nx.android.domain.discover.SourceKind
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How far one download is. [total] is 0 when the server did not say. */
data class DownloadProgress(
    val done: Long,
    val total: Long,
    val unpacking: Boolean = false,
) {
    val fraction: Float? get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
}

/** A download that ended: the file's key and name, and how it ended. */
data class DownloadEnded(val key: String, val name: String, val result: DownloadResult)

/** How a download ended. */
sealed interface DownloadResult {
    /** The dump is on the phone: [file] is what the builds page is handed. */
    data class Done(val file: File) : DownloadResult

    data class Failed(val reason: String) : DownloadResult

    data object Cancelled : DownloadResult
}

/**
 * The game files on their way to the phone: one transfer per file, each in the background, with a
 * foreground service ([DownloadService]) keeping the process alive while any of them runs - a dump is
 * gigabytes, and Android stops a background process long before that.
 *
 * A file lands in its game's own folder under the downloads folder ([DiscoverFiles.gameFolderName]),
 * so a base game, its update and its DLC sit side by side where the porter looks for them. The bytes
 * go to a .part file first and it is put in place only when whole; a transfer that is cut off is
 * resumed where it stopped (a Range request), a few times, and the .part file of a failed one stays
 * for the next try. A .zip is unpacked after the download: the dumps in it come out into the same
 * folder and the zip goes.
 *
 * The state is the one copy: the Discover page and the service's notification both read it.
 */
@Singleton
class GameDownloads @Inject constructor(
    @ApplicationContext private val ctx: Context,
    @ApplicationCoroutineScope private val scope: CoroutineScope,
    private val sources: DiscoverSources,
    private val premiumize: PremiumizeClient,
) {

    private companion object {
        const val RETRIES = 3
        const val PROGRESS_EVERY_MS = 250L
        const val CUT_SHORT = "the download was cut short"
    }

    /** The transfers on their way, by the file's key ([com.nx.android.domain.discover.SourceFile.key]). */
    var active by mutableStateOf<Map<String, DownloadProgress>>(emptyMap())
        private set

    /** The names of the files on their way (the notification says what is downloading). */
    var names by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    /** The last download that ended, and the counter that lets the page hear the same outcome twice. */
    var lastResult by mutableStateOf<DownloadEnded?>(null)
        private set
    var resultSeq by mutableIntStateOf(0)
        private set

    private val cancelled = ConcurrentHashMap<String, Boolean>()

    /**
     * The transfers write their progress from their own threads and the page starts and ends them on
     * the main one: every change of [active] and [names] goes through this lock, and a progress write
     * for a transfer that already ended is dropped (it must not bring the ended one back).
     */
    private val lock = Any()

    private fun begin(key: String, name: String, progress: DownloadProgress): Boolean = synchronized(lock) {
        if (key in active) return false
        cancelled[key] = false
        active = active + (key to progress)
        names = names + (key to name)
        true
    }

    private fun progress(key: String, progress: DownloadProgress) = synchronized(lock) {
        if (key in active) active = active + (key to progress)
    }

    private fun end(key: String): String = synchronized(lock) {
        val name = names[key].orEmpty()
        active = active - key
        names = names - key
        cancelled.remove(key)
        name
    }

    /** The folder a game's files are written to. */
    fun folderOf(game: CatalogGame): File = File(sources.downloadRoot(), DiscoverFiles.gameFolderName(game))

    /** Starts the download of a file from a server or the Premiumize cloud (a second tap does nothing). */
    fun start(game: CatalogGame, link: LinkedFile) {
        val key = link.file.key
        if (link.file.kind == SourceKind.LOCAL) return
        if (!begin(key, link.file.name, DownloadProgress(0, link.file.sizeBytes ?: 0))) return
        DownloadService.sync(ctx)
        scope.launch {
            val result = try {
                fetch(game, link, key)
            } catch (e: Exception) {
                if (cancelled[key] == true) DownloadResult.Cancelled
                else DownloadResult.Failed(e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName)
            }
            finish(key, result)
        }
    }

    /**
     * A zip that is already on the phone: its dumps are unpacked into the game's folder (the zip
     * itself stays where the player keeps it).
     */
    fun unpackLocal(game: CatalogGame, link: LinkedFile) {
        val key = link.file.key
        if (!begin(key, link.file.name, DownloadProgress(0, 0, unpacking = true))) return
        DownloadService.sync(ctx)
        scope.launch {
            val result = try {
                val folder = folderOf(game).apply { mkdirs() }
                unzip(File(link.file.location), folder, key, deleteZip = false)
            } catch (e: Exception) {
                if (cancelled[key] == true) DownloadResult.Cancelled
                else DownloadResult.Failed(e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName)
            }
            finish(key, result)
        }
    }

    /** Calls a download off: it stops at the next chunk, and its .part file goes. */
    fun cancel(key: String) {
        cancelled[key] = true
    }

    private suspend fun finish(key: String, result: DownloadResult) {
        withContext(Dispatchers.Main) {
            val name = end(key)
            lastResult = DownloadEnded(key, name, result)
            resultSeq++
        }
        DownloadService.sync(ctx)
    }

    private fun fetch(game: CatalogGame, link: LinkedFile, key: String): DownloadResult {
        val folder = folderOf(game).apply { mkdirs() }
        var url = link.file.location
        var user = ""
        var pass = ""
        when (link.file.kind) {
            SourceKind.PREMIUMIZE -> url = premiumize.linkOf(sources.premiumizeKey(), link.file.location)
            SourceKind.SERVER -> sources.servers.firstOrNull { it.id == link.file.sourceId }?.let { s ->
                user = s.username
                pass = sources.passwordOf(s.id)
            }
            SourceKind.LOCAL -> return DownloadResult.Done(File(link.file.location))
        }
        val dest = File(folder, DiscoverFiles.safeName(link.file.name))
        transfer(url, user, pass, dest, key, link.file.sizeBytes ?: 0L)
        return if (link.archive) unzip(dest, folder, key, deleteZip = true) else DownloadResult.Done(dest)
    }

    /** The bytes of [url] into [dest]: a .part file first, resumed when the line drops. */
    private fun transfer(url: String, user: String, pass: String, dest: File, key: String, sizeHint: Long) {
        val part = File(dest.path + ".part")
        var attempt = 0
        var lastEmit = 0L
        try {
            while (true) {
                if (cancelled[key] == true) throw IOException("cancelled")
                val have = if (part.isFile) part.length() else 0L
                val headers = if (have > 0) mapOf("Range" to "bytes=$have-") else emptyMap()
                val conn = DiscoverHttp.open(url, user, pass, headers)
                try {
                    val code = conn.responseCode
                    // the part file is already whole (a transfer that ended right after its last byte)
                    if (code == 416 && have > 0) break
                    if (code == 401 || code == 403) throw IOException("HTTP $code: the server refused the credentials")
                    if (code !in 200..299) throw IOException("HTTP $code")
                    val append = code == 206 && have > 0
                    val start = if (append) have else 0L
                    val length = conn.contentLengthLong
                    val total = if (length > 0) start + length else sizeHint
                    var done = start
                    conn.inputStream.use { input ->
                        FileOutputStream(part, append).use { output ->
                            val buffer = ByteArray(256 * 1024)
                            while (true) {
                                if (cancelled[key] == true) throw IOException("cancelled")
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                done += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= PROGRESS_EVERY_MS) {
                                    lastEmit = now
                                    progress(key, DownloadProgress(done, total))
                                }
                            }
                        }
                    }
                    if (length > 0 && done < total) throw IOException(CUT_SHORT)
                    break
                } catch (e: IOException) {
                    if (cancelled[key] == true || e.message == "cancelled") throw e
                    if (e.message?.startsWith("HTTP") == true || ++attempt > RETRIES) throw e
                    Thread.sleep(1500L * attempt)
                } finally {
                    conn.disconnect()
                }
            }
        } catch (e: Exception) {
            if (cancelled[key] == true) part.delete()
            throw e
        }
        if (dest.exists() && !dest.delete()) throw IOException("the old file could not be replaced")
        if (!part.renameTo(dest)) throw IOException("the file could not be put in place")
    }

    /** The dumps of a zip into [folder]; the first one is what the builds page is handed. */
    private fun unzip(zip: File, folder: File, key: String, deleteZip: Boolean): DownloadResult {
        val out = ArrayList<File>()
        ZipFile(zip).use { archive ->
            val entries = archive.entries().toList()
            val picked = DiscoverFiles.dumpsInZip(entries.map { it.name })
            if (picked.isEmpty()) return DownloadResult.Failed("the zip holds no Switch dump (NSP, NSZ, XCI, XCZ)")
            val byName = entries.associateBy { it.name }
            val total = picked.sumOf { byName[it.first]?.size?.takeIf { s -> s > 0 } ?: 0L }
            var done = 0L
            var lastEmit = 0L
            progress(key, DownloadProgress(0, total, unpacking = true))
            for ((entryName, fileName) in picked) {
                val entry = byName[entryName] ?: continue
                val target = File(folder, fileName)
                val part = File(target.path + ".part")
                try {
                    archive.getInputStream(entry).use { input ->
                        FileOutputStream(part).use { output ->
                            val buffer = ByteArray(256 * 1024)
                            while (true) {
                                if (cancelled[key] == true) throw IOException("cancelled")
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                done += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= PROGRESS_EVERY_MS) {
                                    lastEmit = now
                                    progress(key, DownloadProgress(done, total, unpacking = true))
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    part.delete()
                    throw e
                }
                if (target.exists()) target.delete()
                if (!part.renameTo(target)) throw IOException("the file could not be put in place")
                out += target
            }
        }
        if (deleteZip) zip.delete()
        return DownloadResult.Done(out.first())
    }
}
