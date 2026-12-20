package com.nx.android.data.catalog

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nx.android.core.di.ApplicationCoroutineScope
import com.nx.android.core.storage.AppPaths
import com.nx.android.data.PrefsStore
import com.nx.android.domain.catalog.RomFile
import com.nx.android.domain.catalog.RomScan
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** A scan in progress: how many folders it has entered and how many games it has found. */
data class ScanProgress(val folders: Int, val found: Int, val whole: Boolean)

/**
 * The ROMs on the phone, for the Games tab: a scan of the whole phone (Scan phone: every storage
 * volume, the media folders and Android's own skipped) and the player's ROM folders (read again on
 * every refresh). The list is kept on disk, so the tab opens on it at once.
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
    }

    private val index = File(File(paths.files, "catalog"), "roms.json")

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

    init {
        folders = prefs.array(FOLDERS).let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() } }
        scannedAt = prefs.str(SCANNED_AT).toLongOrNull() ?: 0L
        scope.launch(Dispatchers.IO) {
            val kept = read()
            roms = kept
            // a file deleted since: gone from the list
            val present = kept.filter { File(it.path).isFile }
            if (present.size != kept.size) {
                roms = present
                write(present)
            }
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

    /** Scans the whole phone and the ROM folders; the result replaces the list. */
    fun scanPhone() = run(whole = true)

    /** Reads the ROM folders again; what the last phone scan found elsewhere stays. */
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
        val under = path.trimEnd('/') + "/"
        val left = roms.filterNot { it.path.startsWith(under) }
        roms = left
        scope.launch(Dispatchers.IO) { write(left) }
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
        val list = (roms.filterNot { it.path == rom.path } + rom).sortedBy { it.title.lowercase() }
        roms = list
        scope.launch(Dispatchers.IO) { write(list) }
    }

    private fun run(whole: Boolean) {
        if (job?.isActive == true) return
        cancelled = false
        job = scope.launch(Dispatchers.IO) {
            var entered = 0
            var found = 0
            scanning = ScanProgress(0, 0, whole)
            val folderFiles = folders.map(::File).filter { it.isDirectory }
            val result = ArrayList<RomFile>()
            val targets = (if (whole) roots().map { it to true } else emptyList()) + folderFiles.map { it to false }
            for ((root, top) in targets) {
                if (cancelled) break
                result += RomScan.walk(root, top, { cancelled }) {
                    entered++
                    if (entered % 25 == 0) scanning = ScanProgress(entered, found + result.size, whole)
                }
                found = result.size
            }
            if (!cancelled) {
                val merged = if (whole) result else {
                    val roots = folderFiles.map { it.path.trimEnd('/') + "/" }
                    roms.filter { rom -> roots.none { rom.path.startsWith(it) } && File(rom.path).isFile } + result
                }
                val list = merged.distinctBy { it.path }.sortedBy { it.title.lowercase() }
                roms = list
                write(list)
                if (whole) {
                    scannedAt = System.currentTimeMillis()
                    prefs.put(SCANNED_AT, scannedAt.toString())
                }
            }
            scanning = null
        }
    }

    private fun read(): List<RomFile> = runCatching {
        if (!index.isFile) return emptyList()
        val a = JSONObject(index.readText()).optJSONArray("roms") ?: return emptyList()
        (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull { o ->
            val p = o.optString("p").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            RomFile(p, o.optString("s"), o.optLong("z"))
        }
    }.getOrDefault(emptyList())

    private suspend fun write(list: List<RomFile>) = withContext(Dispatchers.IO) {
        runCatching {
            index.parentFile?.mkdirs()
            val a = JSONArray()
            for (r in list) a.put(JSONObject().put("p", r.path).put("s", r.systemId).put("z", r.size))
            val tmp = File(index.path + ".tmp")
            tmp.writeText(JSONObject().put("roms", a).toString())
            tmp.renameTo(index)
        }
    }
}
