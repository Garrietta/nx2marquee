package com.nx.android.data.discover

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nx.android.DownloadService
import com.nx.android.core.common.toHex
import com.nx.android.core.di.ApplicationCoroutineScope
import com.nx.android.core.store.Cells
import com.nx.android.domain.discover.CatalogGame
import com.nx.android.domain.discover.DiscoverFiles
import com.nx.android.domain.discover.LinkedFile
import com.nx.android.domain.discover.SourceKind
import com.nx.android.domain.ports.Port
import com.nx.android.domain.ports.PortFileLink
import com.nx.android.domain.ports.PortGame
import com.nx.android.domain.ports.PortGames
import com.nx.android.domain.ports.PortMatcher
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
        /** What stays free on the phone after a download: Android and the games need some room too. */
        const val SPARE = 200L * 1024 * 1024
    }

    /**
     * The transfers on their way, by the file's key ([com.nx.android.domain.discover.SourceFile.key]): it changes when one
     * starts or ends. How far each is has a state of its own ([progressOf]), which moves four times a second: a page that only
     * asks whether something is on its way is not drawn again for every step of it.
     */
    var keys by mutableStateOf<Set<String>>(emptySet())
        private set
    private val moving = Cells<String, DownloadProgress?>(null)

    /** How far the transfer [key] is; null when there is none. Main thread, as state. */
    fun progressOf(key: String): DownloadProgress? = moving[key]

    /** Every transfer's progress, for what adds them up (the activity bar). Main thread, as state. */
    fun all(): List<DownloadProgress> = keys.mapNotNull { moving[it] }

    /** The same from any thread, without following it (the notification). */
    fun now(): List<DownloadProgress> = keys.mapNotNull { moving.peek(it) }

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
     * the main one: every change of [keys] and [names] goes through this lock, and a progress write
     * for a transfer that already ended is dropped (it must not bring the ended one back).
     */
    private val lock = Any()

    private fun begin(key: String, name: String, progress: DownloadProgress): Boolean = synchronized(lock) {
        if (key in keys) return false
        cancelled[key] = false
        moving[key] = progress
        keys = keys + key
        names = names + (key to name)
        true
    }

    private fun progress(key: String, progress: DownloadProgress) = synchronized(lock) {
        if (key in keys) moving[key] = progress
    }

    private fun end(key: String): String = synchronized(lock) {
        val name = names[key].orEmpty()
        keys = keys - key
        moving[key] = null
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

    // ---- the games other Android ports play, and the port apps ----

    /** The folder a port game's files are written to: "<title> (<platform>)" under the downloads folder. */
    fun folderOf(game: PortGame): File = File(sources.downloadRoot(), DiscoverFiles.safeName(PortGames.folderName(game), "game"))

    /**
     * Downloads a port game's file from a server or the cloud into the game's folder. A .zip that holds
     * a file in the port's own format has that one file taken out (Marquee's single-entry extraction,
     * [PortMatcher.extractZipEntry]) and the zip goes; any other archive stays as it is.
     */
    fun startPortFile(game: PortGame, port: Port, link: PortFileLink) {
        val file = link.file
        if (file.kind == SourceKind.LOCAL) return
        inBackground(file.key, file.name, DownloadProgress(0, file.sizeBytes ?: 0)) { key ->
            val folder = folderOf(game).apply { mkdirs() }
            val (url, user, pass) = remote(file.kind, file.sourceId, file.location)
            val dest = File(folder, DiscoverFiles.safeName(file.name))
            transfer(url, user, pass, dest, key, file.sizeBytes ?: 0L)
            if (dest.name.endsWith(".zip", ignoreCase = true)) {
                val entry = PortMatcher.inspectZip(dest, port)
                val out = entry?.let { PortMatcher.extractZipEntry(dest, it, folder) }
                if (out != null) {
                    dest.delete()
                    return@inBackground DownloadResult.Done(out)
                }
            }
            DownloadResult.Done(dest)
        }
    }

    /**
     * A zip on this phone: the port's file is taken out of it into the game's folder (the zip stays
     * where the player keeps it); a zip without one says so.
     */
    fun unpackPortLocal(game: PortGame, port: Port, link: PortFileLink) {
        inBackground(link.file.key, link.file.name, DownloadProgress(0, 0, unpacking = true)) {
            val zip = File(link.file.location)
            val entry = PortMatcher.inspectZip(zip, port)
                ?: return@inBackground DownloadResult.Failed("the archive holds no ${port.fileExtensions.joinToString("/").ifEmpty { "game" }} file for ${port.title}")
            val out = PortMatcher.extractZipEntry(zip, entry, folderOf(game).apply { mkdirs() })
                ?: return@inBackground DownloadResult.Failed("the file could not be taken out of the archive")
            DownloadResult.Done(out)
        }
    }

    /**
     * Downloads a port app's APK (its fork's release asset, as the catalog lists it) into the app's
     * cache, where the installer is handed it ([apkFile]). When the catalog gives a SHA-256 the file must
     * match it, or it is deleted - the same rule Marquee keeps.
     */
    fun startApk(key: String, name: String, url: String, size: Long, sha256: String) {
        inBackground(key, name, DownloadProgress(0, size)) { k ->
            val dest = apkFile(name)
            dest.parentFile?.mkdirs()
            transfer(url, "", "", dest, k, size)
            if (sha256.isNotBlank() && !Sha256.matches(dest, sha256)) {
                dest.delete()
                return@inBackground DownloadResult.Failed("the download did not match the catalog's checksum, so it was not installed")
            }
            DownloadResult.Done(dest)
        }
    }

    /**
     * Downloads [url] into [dest] with the server's own [headers] (a RomM server's token), in the
     * background with the others (the same notification, resume and cancel); [after] turns the finished
     * file into the result (unpacking it, adding it to the library). A second start of [key] does nothing.
     */
    fun startTo(
        key: String,
        name: String,
        url: String,
        headers: Map<String, String>,
        size: Long,
        dest: File,
        after: (File) -> DownloadResult = { DownloadResult.Done(it) },
    ) {
        inBackground(key, name, DownloadProgress(0, size)) { k ->
            dest.parentFile?.mkdirs()
            transfer(url, "", "", dest, k, size, headers)
            after(dest)
        }
    }

    /** Shows that [key]'s finished download is being unpacked (the progress bar turns to "unpacking"). */
    fun unpacking(key: String) = progress(key, DownloadProgress(0, 0, unpacking = true))

    /** Where a port app's APK is kept until it is installed (the FileProvider shares this folder). */
    fun apkFile(name: String): File = File(File(ctx.cacheDir, "port-apks"), DiscoverFiles.safeName(name, "port.apk"))

    /** One transfer in the background under [key] (a second start of the same key does nothing). */
    private fun inBackground(key: String, name: String, start: DownloadProgress, work: (String) -> DownloadResult) {
        if (!begin(key, name, start)) return
        DownloadService.sync(ctx)
        scope.launch {
            val result = try {
                work(key)
            } catch (e: Exception) {
                if (cancelled[key] == true) DownloadResult.Cancelled
                else DownloadResult.Failed(e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName)
            }
            finish(key, result)
        }
    }

    /** The URL and the credentials a remote file is fetched with. */
    private fun remote(kind: SourceKind, sourceId: String, location: String): Triple<String, String, String> = when (kind) {
        SourceKind.PREMIUMIZE -> Triple(premiumize.linkOf(sources.premiumizeKey(), location), "", "")
        SourceKind.SERVER -> sources.servers.firstOrNull { it.id == sourceId }
            ?.let { Triple(location, it.username, sources.passwordOf(it.id)) } ?: Triple(location, "", "")
        SourceKind.LOCAL -> Triple(location, "", "")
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
    private fun transfer(
        url: String,
        user: String,
        pass: String,
        dest: File,
        key: String,
        sizeHint: Long,
        extraHeaders: Map<String, String> = emptyMap(),
    ) {
        val part = File(dest.path + ".part")
        var attempt = 0
        var lastEmit = 0L
        try {
            while (true) {
                if (cancelled[key] == true) throw IOException("cancelled")
                val have = if (part.isFile) part.length() else 0L
                val headers = extraHeaders + (if (have > 0) mapOf("Range" to "bytes=$have-") else emptyMap())
                val conn = DiscoverHttp.open(url, user, pass, headers)
                try {
                    val code = conn.responseCode
                    // the part file is already whole (a transfer that ended right after its last byte)
                    if (code == 416 && have > 0) {
                        if (sizeHint <= 0L || have == sizeHint) break
                        // it is longer or shorter than the file there now: another version's bytes, begun again
                        part.delete()
                        if (++attempt > RETRIES) throw IOException("HTTP 416")
                        continue
                    }
                    if (code == 401 || code == 403) throw IOException("HTTP $code: the server refused the credentials")
                    if (code !in 200..299) throw IOException("HTTP $code")
                    val append = code == 206 && have > 0
                    val start = if (append) have else 0L
                    val length = conn.contentLengthLong
                    val total = if (length > 0) start + length else sizeHint
                    // said before the first byte, not after gigabytes of them: a full phone breaks more than the download
                    val free = dest.parentFile?.usableSpace ?: Long.MAX_VALUE
                    if (total > 0 && free < total - start + SPARE) throw NoRoom(total - start, free)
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
                    if (cancelled[key] == true || e.message == "cancelled" || e is NoRoom) throw e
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

/** The phone has no room for a download: nothing was fetched. */
private class NoRoom(needs: Long, free: Long) :
    IOException("it needs ${gigabytes(needs)} and the phone has ${gigabytes(free)} free")

private fun gigabytes(bytes: Long): String = String.format(java.util.Locale.US, "%.1f GB", bytes / 1e9)

/** A file's SHA-256 against a hex digest (any case). */
internal object Sha256 {
    fun matches(file: File, expected: String): Boolean {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().toHex().equals(expected.trim(), ignoreCase = true)
    }
}
