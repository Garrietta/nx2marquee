package com.nx.android.data.catalog

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.storage.StorageManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nx.android.core.di.ApplicationCoroutineScope
import com.nx.android.core.storage.AppPaths
import com.nx.android.data.PrefsStore
import com.nx.android.domain.catalog.RomFile
import com.nx.android.domain.catalog.RomRefresh
import com.nx.android.domain.catalog.RomScan
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** A scan in progress: how many folders it has entered and how many games it has found. */
data class ScanProgress(val folders: Int, val found: Int, val whole: Boolean)

/**
 * The ROMs on the phone, for the Games tab: a scan of the whole phone (Scan phone: every storage
 * volume, the media folders and Android's own skipped) and the player's ROM folders.
 *
 * The list is kept on disk in two places — the app's own files (with a backup of the one before) and a copy in the
 * Marquee folder on the phone's storage — and the app opens on it at once, after an update or a restart too. Every
 * time the app comes to the front a quiet refresh reads the ROM folders and every folder a kept game is in, so new
 * games join and deleted ones leave without a scan; once a day the whole phone is scanned again in the background.
 * Nothing leaves the list on a guess ([RomRefresh]). Each load, refresh, scan and write is noted in
 * Marquee/Logs/library.log.
 */
@Singleton
class RomLibrary @Inject constructor(
    @ApplicationContext private val ctx: Context,
    paths: AppPaths,
    private val prefs: PrefsStore,
    @ApplicationCoroutineScope private val scope: CoroutineScope,
) {
    private companion object {
        const val FOLDERS = "catalog.rom.folders"
        const val SCANNED_AT = "catalog.rom.scannedAt"
        const val DAY = 24 * 60 * 60 * 1000L
        const val WHOLE_EVERY = 15 * 60 * 1000L
    }

    private val index = File(File(paths.files, "catalog"), "roms.json")
    private val backup = File(index.path + ".bak")

    /** The copy on the phone's storage (Marquee/Library), which outlives the app's own files. */
    private val mirror: File by lazy {
        val shared = File(Environment.getExternalStorageDirectory(), "Marquee/Library")
        val dir = if ((shared.isDirectory || shared.mkdirs()) && shared.canWrite()) shared
        else File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "Marquee/Library").apply { mkdirs() }
        File(dir, "roms.json")
    }

    /** The kept list is in [roms]: nothing reads the folders against it before then. */
    private val loaded = CompletableDeferred<Unit>()

    /** When the folders were last read in the background (0: not yet in this process). */
    @Volatile private var refreshedAt = 0L

    /** When the folders were last read whole, whatever their dates said (0: not yet in this process). */
    @Volatile private var readWholeAt = 0L

    /**
     * Every folder read under each ROM folder, with its date: a folder's date changes when a file comes into it or leaves it.
     * While all of a ROM folder's dates stand, its games are the ones on the list, and nothing in it is read.
     */
    private val dates = java.util.concurrent.ConcurrentHashMap<String, Map<String, Long>>()

    /** The kept list has been read: until then an empty [roms] may only be unknown yet. */
    var ready by mutableStateOf(false)
        private set

    var roms by mutableStateOf<List<RomFile>>(emptyList())
        private set

    var folders by mutableStateOf<List<String>>(emptyList())
        private set

    var scanning by mutableStateOf<ScanProgress?>(null)
        private set

    /** When the whole phone was last scanned (0: never). */
    var scannedAt by mutableStateOf(0L)
        private set

    private var job: Job? = null
    @Volatile private var cancelled = false

    /**
     * One change of the list at a time, read and written whole: a download that lands while a scan ends must not be
     * lost under the scan's own list, nor a removed folder come back with it.
     */
    private val edits = Mutex()

    /** Changes the list by [change] (null: nothing to change) and keeps it. */
    private suspend fun edit(why: String, change: (List<RomFile>) -> List<RomFile>?) {
        loaded.await()
        edits.withLock {
            currentCoroutineContext().ensureActive()   // a reading called off changes nothing
            val next = change(roms) ?: return
            show(next)
            write(next, why)
        }
    }

    /** What a reading of folders makes of the list; [standing] are folders that were not read because nothing in them changed. */
    private suspend fun join(read: Map<String, List<RomFile>>, why: String, standing: Collection<String> = emptyList()): String {
        // whether each storage can be read is asked once, not again for every game on it
        val volumes = roots().map { it.path.trimEnd('/') + "/" }.associateWith { File(it).listFiles() != null }
        val still = standing.map(RomRefresh::under)
        var line = ""
        edit(why) { cached ->
            val next = RomRefresh.merge(cached, read) { path -> RomRefresh.there(path, still, volumes) { File(it).isFile } }
            line = "${cached.size} -> ${next.size} games"
            next.takeIf { RomRefresh.worthWriting(cached, it, readAnything = read.isNotEmpty()) }
        }
        return line
    }

    init {
        folders = prefs.array(FOLDERS).let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() } }
        scannedAt = prefs.str(SCANNED_AT).toLongOrNull() ?: 0L
        scope.launch(Dispatchers.IO) {
            // the kept list at once, as it was: nothing is read against it before it is in
            val (list, from) = load()
            withContext(Dispatchers.Main.immediate) {
                roms = list
                ready = true
            }
            note("start: ${list.size} games from $from (folders ${folders.size}, phone scanned ${stamp(scannedAt)})")
            loaded.complete(Unit)
            // read from a spare copy (after a reinstall, the one in the Marquee folder): the app's own is made again
            if (list.isNotEmpty() && !index.isFile) edit("from the copy") { it }
            // then a quiet look at the folders, once the app has settled (unless the app's coming to the front has
            // asked for one already)
            delay(1_500)
            if (refreshedAt == 0L) refresh(force = true)
        }
    }

    /** The list on screen: set on the main thread, where the screens read it. */
    private suspend fun show(list: List<RomFile>) = withContext(Dispatchers.Main.immediate) { roms = list }

    /** Whether the phone's storage can be read now (it may not be, for a moment, after an update or a restart). */
    private fun storageReady(): Boolean =
        Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED &&
            Environment.getExternalStorageDirectory().listFiles() != null

    /** Reads a folder and keeps its folders' dates for [unchanged]. */
    private fun walk(root: File, top: Boolean, onFolder: () -> Unit = {}): List<RomFile> {
        val seen = HashMap<String, Long>()
        val games = RomScan.walk(root, top, { cancelled }) { dir ->
            // the date first, then the files: one that comes in between changes the date again
            seen[dir.path] = dir.lastModified()
            onFolder()
        }
        // (a whole storage's folders are too many to ask again, and its games' own folders are asked)
        if (!cancelled && !top) dates[root.path] = seen
        return games
    }

    /** Whether nothing came into or left [root]'s folders since they were last read. */
    private fun unchanged(root: File): Boolean =
        dates[root.path]?.all { (path, date) -> date != 0L && File(path).lastModified() == date } == true

    /**
     * Reads the ROM folders and every folder a kept game is in again, without the scan's progress, and updates the
     * list (and the kept copies) by what it read. [force]: the app came to the front (always); otherwise at most once
     * a minute. A folder whose dates stand is left alone (every quarter of an hour all are read whatever their dates say: a
     * card's file system may not keep them). Nothing while a scan runs. A whole-phone scan more than a day old runs again,
     * quietly, after it.
     */
    fun refresh(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - refreshedAt < 60_000) return
        if (job?.isActive == true) return
        refreshedAt = now
        cancelled = false
        job = scope.launch(Dispatchers.IO) {
            loaded.await()
            if (!storageReady()) {
                refreshedAt = 0L   // tried again at the next resume
                note("refresh: the storage is not ready; the list stands (${roms.size} games)")
                return@launch
            }
            val volumes = roots().map { it.path.trimEnd('/') + "/" }
            val targets = (folders + RomRefresh.folders(roms, volumes)).distinct()
            val whole = now - readWholeAt > WHOLE_EVERY
            val standing = if (whole) emptyList() else targets.filter { unchanged(File(it)) }
            // a folder that is gone is not standing: its games are looked for, and leave the list
            val rest = targets - standing.toSet()
            if (rest.isNotEmpty()) {
                val read = HashMap<String, List<RomFile>>()
                for (dir in rest.map(::File)) if (dir.isDirectory && dir.listFiles() != null) read[dir.path] = walk(dir, false)
                val change = join(read, "refresh", standing)
                if (whole && !cancelled) readWholeAt = now
                note("refresh: read ${read.size}/${targets.size} folders in ${System.currentTimeMillis() - now} ms, $change")
            }
            if (scannedAt > 0 && System.currentTimeMillis() - scannedAt > DAY) scan(whole = true, quiet = true)
        }
    }

    /** The phone's storage: its own and every card or drive mounted. */
    private fun roots(): List<File> {
        val main = Environment.getExternalStorageDirectory()
        val volumes = if (Build.VERSION.SDK_INT >= 30) {
            ctx.getSystemService(StorageManager::class.java)?.storageVolumes?.mapNotNull { it.directory }.orEmpty()
        } else emptyList()
        return (listOf(main) + volumes).filter { it.isDirectory }.distinctBy { it.canonicalPath }
    }

    /** Scans the whole phone and the ROM folders; what it finds joins the list. */
    fun scanPhone() = run(whole = true)

    /** Reads the ROM folders again. */
    fun rescanFolders() = run(whole = false)

    fun cancel() {
        cancelled = true
    }

    fun addFolder(path: String) {
        if (path in folders) return
        folders = folders + path
        prefs.putArray(FOLDERS, JSONArray(folders))
        rescanFolders()
    }

    fun removeFolder(path: String) {
        folders = folders - path
        prefs.putArray(FOLDERS, JSONArray(folders))
        val under = RomRefresh.under(path)
        // a reading on its way still has the folder's games: it stops first
        val reading = job
        cancelled = true
        scope.launch(Dispatchers.IO) {
            reading?.cancelAndJoin()
            scanning = null
            dates.remove(path)
            edit("folder removed") { list -> list.filterNot { it.path.startsWith(under) } }
        }
    }

    /**
     * A ROM that came onto the phone outside a scan (a RomM download): it joins the list at once, and
     * [folder] — the folder it was saved under — becomes one of the ROM folders, so a later scan of the
     * folders keeps it.
     */
    fun add(rom: RomFile, folder: String) {
        if (folder !in folders) {
            folders = folders + folder
            prefs.putArray(FOLDERS, JSONArray(folders))
        }
        scope.launch(Dispatchers.IO) {
            edit("added ${rom.name}") { list -> (list.filterNot { it.path == rom.path } + rom).sortedBy { it.title.lowercase() } }
        }
    }

    /** The player's own scan: a quiet reading in the background makes way for it (another of theirs does not). */
    private fun run(whole: Boolean) {
        if (scanning != null) return
        val quiet = job
        cancelled = true
        scanning = ScanProgress(0, 0, whole)
        job = scope.launch(Dispatchers.IO) {
            try {
                quiet?.cancelAndJoin()
                scan(whole, quiet = false)
            } finally {
                scanning = null
            }
        }
    }

    /** A scan: the whole phone ([whole]) or the ROM folders. [quiet]: no progress on screen (the daily one). */
    private suspend fun scan(whole: Boolean, quiet: Boolean) {
        loaded.await()
        cancelled = false
        var entered = 0
        var found = 0
        if (!quiet) scanning = ScanProgress(0, 0, whole)
        val folderFiles = folders.map(::File).filter { it.isDirectory }
        val read = HashMap<String, List<RomFile>>()
        val targets = (if (whole) roots().map { it to true } else emptyList()) + folderFiles.map { it to false }
        for ((root, top) in targets) {
            if (cancelled) break
            val games = walk(root, top) {
                entered++
                if (!quiet && entered % 25 == 0) scanning = ScanProgress(entered, found, whole)
            }
            found += games.size
            read[root.path] = games
        }
        if (!cancelled && storageReady()) {
            val change = join(read, if (whole) "phone scan" else "folder scan")
            refreshedAt = System.currentTimeMillis()
            if (whole) {
                scannedAt = System.currentTimeMillis()
                prefs.put(SCANNED_AT, scannedAt.toString())
            }
            note("${if (quiet) "daily " else ""}${if (whole) "phone" else "folder"} scan: $entered folders, $found games found, $change")
        } else {
            note("scan stopped (${if (cancelled) "cancelled" else "storage not ready"}): the list stands (${roms.size} games)")
        }
        if (!quiet) scanning = null
    }

    /** The kept list and where it came from: the app's index, its backup, then the copy in the Marquee folder. */
    private fun load(): Pair<List<RomFile>, String> {
        val tries = listOf("index" to index, "backup" to backup, "Marquee copy" to mirror)
        val seen = ArrayList<String>()
        for ((name, file) in tries) {
            val list = parse(file)
            seen += "$name ${if (file.isFile) "${file.length()} bytes" else "missing"}${list?.let { ", ${it.size} games" } ?: ""}"
            if (!list.isNullOrEmpty()) return list to "$name [${seen.joinToString("; ")}]"
        }
        return emptyList<RomFile>() to "nothing kept [${seen.joinToString("; ")}]"
    }

    private fun parse(file: File): List<RomFile>? = try {
        if (!file.isFile) null else {
            val a = JSONObject(file.readText()).optJSONArray("roms")
            if (a == null) null else (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull { o ->
                o.optString("p").takeIf { it.isNotEmpty() }?.let { p -> RomFile(p, o.optString("s"), o.optLong("z")) }
            }
        }
    } catch (e: Exception) {
        note("could not read ${file.path}: $e")
        null
    }

    /**
     * Writes the list to the app's index through a temporary file (the list it replaces, when it held games, becomes
     * the backup) and to the copy in the Marquee folder.
     */
    @Synchronized
    private fun writeNow(list: List<RomFile>, why: String) {
        val a = JSONArray()
        for (r in list) a.put(JSONObject().put("p", r.path).put("s", r.systemId).put("z", r.size))
        val text = JSONObject().put("roms", a).put("at", System.currentTimeMillis()).toString()
        val inApp = runCatching {
            index.parentFile?.mkdirs()
            val tmp = File(index.path + ".tmp")
            tmp.writeText(text)
            if ((parse(index)?.isNotEmpty() == true)) index.copyTo(backup, overwrite = true)
            if (!tmp.renameTo(index)) {
                index.delete()
                check(tmp.renameTo(index)) { "could not move ${tmp.path} into place" }
            }
            check(parse(index)?.size == list.size) { "the index does not read back" }
        }
        val copy = runCatching {
            mirror.parentFile?.mkdirs()
            val tmp = File(mirror.path + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(mirror)) {
                mirror.delete()
                check(tmp.renameTo(mirror)) { "could not move ${tmp.path} into place" }
            }
        }
        note(
            "write ($why): ${list.size} games; index ${inApp.exceptionOrNull()?.toString() ?: "ok"}, " +
                "Marquee copy ${copy.exceptionOrNull()?.toString() ?: "ok"}",
        )
    }

    private suspend fun write(list: List<RomFile>, why: String) = withContext(Dispatchers.IO) { writeNow(list, why) }

    private fun stamp(t: Long): String = if (t <= 0) "never" else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(t))

    /** A line in Marquee/Logs/library.log. */
    private fun note(line: String) = com.nx.android.core.storage.MarqueeLog.note(ctx, "library.log", line)
}
