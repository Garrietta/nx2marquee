package com.nx.android.data.catalog

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nx.android.core.di.ApplicationCoroutineScope
import com.nx.android.core.storage.AppPaths
import com.nx.android.data.PrefsStore
import com.nx.android.data.discover.DiscoverSources
import com.nx.android.data.discover.DownloadResult
import com.nx.android.data.discover.GameDownloads
import com.nx.android.domain.catalog.GameSystems
import com.nx.android.domain.catalog.RomFile
import com.nx.android.domain.catalog.RommApi
import com.nx.android.domain.catalog.RommGame
import com.nx.android.domain.catalog.RommMatch
import com.nx.android.domain.discover.DiscoverFiles
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Why talking to the RomM server failed (the page words each one). */
enum class RommError { UNREACHABLE, SIGN_IN, CODE, TOKEN, TOO_MANY, SERVER }

/**
 * The player's RomM server (https://romm.app): signed in with a Client API Token made in RomM's web
 * page (pasted as it is, or traded for through a pairing code) or a username and password, its game list
 * synced onto the phone (catalog/romm.json, so the page opens on it at once), and its games downloaded
 * into the ROMs folder — ROMs/<system>/ under the phone's storage — where they join the library like any
 * ROM a scan finds, with the server's own cover as their art. A game of several files comes as a zip and
 * is unpacked into a folder of its own.
 *
 * The token and the password are kept with the app's other secrets (encrypted, [DiscoverSources]).
 */
@Singleton
class RommLibrary @Inject constructor(
    @ApplicationContext private val ctx: Context,
    paths: AppPaths,
    private val prefs: PrefsStore,
    private val secrets: DiscoverSources,
    private val roms: RomLibrary,
    private val art: GameArt,
    private val downloads: GameDownloads,
    @ApplicationCoroutineScope private val scope: CoroutineScope,
) {
    private companion object {
        const val ORIGIN = "romm.origin"
        const val USER = "romm.user"
        const val TOKEN = "romm.token"
        const val PASSWORD = "romm.password"
        const val UA = "nx2marquee"
        const val KEY_PREFIX = "romm:"
    }

    private val folder = File(paths.files, "catalog")
    private val listFile = File(folder, "romm.json")
    private val downloadedFile = File(folder, "romm-downloaded.json")
    /** The covers, kept with the list (not in the cache, which Android may empty): the list shows them away from the server. */
    private val coverFolder = File(folder, "romm-covers")
    private val coverGate = Semaphore(4)

    /** The server's address (empty: none set up). */
    var origin by mutableStateOf(prefs.str(ORIGIN))
        private set

    /** The username signed in with a password (empty with a token). */
    var user by mutableStateOf(prefs.str(USER))
        private set

    /** Signed in, one way or the other (known once the secrets are read, just after start). */
    var ready by mutableStateOf(false)
        private set

    /** The sign-in header, read from the secrets once (decrypting them each time would cost a cover each). */
    @Volatile private var auth: Map<String, String>? = null

    var games by mutableStateOf<List<RommGame>>(emptyList())
        private set

    /** When the list was last synced (0: never). */
    var syncedAt by mutableStateOf(0L)
        private set

    /** A sync on its way: how many games have come so far. */
    var syncing by mutableStateOf<Int?>(null)
        private set

    /** What went wrong the last time (null: nothing). */
    var error by mutableStateOf<RommError?>(null)
        private set

    /**
     * Whether the server answered the last time it was asked (null: not asked yet). Away from it the kept list
     * still shows, its downloads greyed out.
     */
    var reachable by mutableStateOf<Boolean?>(null)
        private set

    /** The games downloaded through the app, by RomM id: the file the library knows them by. */
    var downloaded by mutableStateOf<Map<Long, String>>(emptyMap())
        private set

    private var job: Job? = null

    init {
        scope.launch(Dispatchers.IO) {
            readList()
            downloaded = readDownloaded()
            ready = origin.isNotBlank() && headers().isNotEmpty()
            if (origin.isNotBlank()) {
                note("romm: ${games.size} games kept [romm.json ${if (listFile.isFile) "${listFile.length()} bytes" else "missing"}]")
            }
            if (ready) check()
        }
    }

    private fun note(line: String) = com.nx.android.core.storage.MarqueeLog.note(ctx, "library.log", line)

    /** Asks the server whether it is there (quickly), for [reachable]; a list older than a day is synced when it is, and with [covers] the ones not kept yet are fetched. */
    fun check(covers: Boolean = true) {
        if (!ready) return
        scope.launch(Dispatchers.IO) {
            val answer = request(RommApi.checkUrl(origin), "GET", null, headers(), timeout = 5_000)
            val there = answered(answer)
            reachable = there
            if (there && System.currentTimeMillis() - syncedAt > 24 * 60 * 60 * 1000L) sync()
            else if (there && covers) prefetchCovers(games)
        }
    }

    /** RomM itself answered: not nobody, nor a proxy in front of it saying it is down (502, 503, 504). */
    private fun answered(answer: Pair<Int, String>?): Boolean = answer != null && answer.first !in 502..504

    /** The sign-in for [url], only when it is the player's own server: a cover kept elsewhere never gets the token. */
    private fun headersFor(url: String): Map<String, String> =
        if (RommApi.onServer(origin, url)) headers() else emptyMap()

    /** The download key of a game (what [GameDownloads] knows it by). */
    fun keyOf(game: RommGame): String = KEY_PREFIX + game.id

    /** The ROM a game is on the phone as (downloaded here, or found by a scan), else null. */
    fun localOf(game: RommGame, index: Map<String, RomFile>): RomFile? {
        downloaded[game.id]?.let { path -> roms.roms.firstOrNull { it.path == path }?.let { return it } }
        return RommMatch.localOf(game, index)
    }

    /** The sign-in the server is asked with. */
    fun headers(): Map<String, String> {
        auth?.let { return it }
        val token = secrets.secret(TOKEN)
        return when {
            token.isNotBlank() -> mapOf("Authorization" to "Bearer $token")
            user.isNotBlank() -> mapOf(
                "Authorization" to "Basic " +
                    Base64.getEncoder().encodeToString("$user:${secrets.secret(PASSWORD)}".toByteArray(Charsets.UTF_8)),
            )
            else -> emptyMap()
        }.also { auth = it }
    }

    // ---- signing in ---------------------------------------------------------------------------------

    /** Trades a pairing code for a token; null when it worked, else why not. The list syncs after. */
    suspend fun pair(address: String, code: String): RommError? = withContext(Dispatchers.IO) {
        val base = RommApi.origin(address)
        val body = JSONObject().put("code", RommApi.pairCode(code)).toString()
        val answer = request(RommApi.exchangeUrl(base), "POST", body, emptyMap())
            ?: return@withContext RommError.UNREACHABLE
        when (answer.first) {
            in 200..299 -> {
                val token = RommApi.parseToken(answer.second) ?: return@withContext RommError.SERVER
                save(base, user = "", token = token, password = "")
                sync()
                null
            }
            404, 400, 422 -> RommError.CODE
            429 -> RommError.TOO_MANY
            401, 403 -> RommError.SIGN_IN
            else -> RommError.SERVER
        }
    }

    /**
     * Signs in with a Client API Token made in RomM (rmm_..., checked against the server before it is
     * kept); null when it worked. The list syncs after.
     */
    suspend fun useToken(address: String, token: String): RommError? = withContext(Dispatchers.IO) {
        val base = RommApi.origin(address)
        val raw = token.trim()
        val answer = request(RommApi.checkUrl(base), "GET", null, mapOf("Authorization" to "Bearer $raw"))
            ?: return@withContext RommError.UNREACHABLE
        when (answer.first) {
            in 200..299 -> {
                save(base, user = "", token = raw, password = "")
                sync()
                null
            }
            401, 403 -> RommError.TOKEN
            else -> RommError.SERVER
        }
    }

    /** Signs in with a username and password (checked against the server); null when it worked. */
    suspend fun signIn(address: String, name: String, password: String): RommError? = withContext(Dispatchers.IO) {
        val base = RommApi.origin(address)
        val basic = "Basic " + Base64.getEncoder().encodeToString("${name.trim()}:$password".toByteArray(Charsets.UTF_8))
        val answer = request(RommApi.checkUrl(base), "GET", null, mapOf("Authorization" to basic))
            ?: return@withContext RommError.UNREACHABLE
        when (answer.first) {
            in 200..299 -> {
                save(base, user = name.trim(), token = "", password = password)
                sync()
                null
            }
            401, 403 -> RommError.SIGN_IN
            else -> RommError.SERVER
        }
    }

    private suspend fun save(base: String, user: String, token: String, password: String) {
        // a sync of the server before is not this one's: it stops, and what it read is not kept
        job?.cancel()
        job = null
        secrets.putSecret(TOKEN, token)
        secrets.putSecret(PASSWORD, password)
        prefs.put(ORIGIN, base)
        prefs.put(USER, user)
        auth = null
        withContext(Dispatchers.Main) {
            origin = base
            this@RommLibrary.user = user
            ready = true
            error = null
        }
    }

    /** Forgets the server: its sign-in and its list (the games downloaded stay on the phone). */
    fun signOut() {
        job?.cancel()
        job = null
        syncing = null
        reachable = null
        secrets.putSecret(TOKEN, "")
        secrets.putSecret(PASSWORD, "")
        prefs.put(ORIGIN, "")
        prefs.put(USER, "")
        auth = null
        ready = false
        origin = ""
        user = ""
        games = emptyList()
        syncedAt = 0L
        error = null
        scope.launch(Dispatchers.IO) {
            listFile.delete()
            coverFolder.deleteRecursively()
        }
    }

    // ---- the list -----------------------------------------------------------------------------------

    /** Reads the server's whole game list again, page by page; the old list stays if it fails. */
    fun sync() {
        if (!ready || job?.isActive == true) return
        job = scope.launch(Dispatchers.IO) {
            syncing = 0
            val base = origin
            val auth = headers()
            val all = ArrayList<RommGame>()
            var offset = 0
            var failed: RommError? = null
            while (true) {
                val answer = request(RommApi.romsUrl(base, offset), "GET", null, auth)
                // signed out, or signed in elsewhere, while the server answered: this list is nobody's now
                currentCoroutineContext().ensureActive()
                if (answer == null || !answered(answer)) { failed = RommError.UNREACHABLE; break }
                reachable = true
                if (answer.first == 401 || answer.first == 403) { failed = RommError.SIGN_IN; break }
                if (answer.first !in 200..299) { failed = RommError.SERVER; break }
                val page = RommApi.parsePage(answer.second) ?: run { failed = RommError.SERVER; null } ?: break
                all += page.games
                syncing = all.size
                offset += RommApi.PAGE
                if (page.games.size < RommApi.PAGE || (page.total >= 0 && offset >= page.total)) break
            }
            // an empty answer over a list of games is not taken (a sign-in page or a proxy answering for the server)
            if (failed == null && all.isEmpty() && games.isNotEmpty()) failed = RommError.SERVER
            if (failed == RommError.UNREACHABLE) reachable = false
            if (failed == null) {
                val list = all.distinctBy { it.id }
                games = list
                syncedAt = System.currentTimeMillis()
                writeList(list, syncedAt)
            }
            note("romm sync: ${failed ?: "ok"}, ${games.size} games kept")
            error = failed
            syncing = null
            if (failed == null) prefetchCovers(games)
        }
    }

    /**
     * Every game's small cover fetched ahead, quietly, while the server is there: the page then draws at once, and
     * away from the server too. Stops when the server stops answering.
     */
    private suspend fun prefetchCovers(list: List<RommGame>) {
        var misses = 0
        for (game in list) {
            if (reachable == false || misses >= 6) return
            val out = File(coverFolder, "${game.id}.img")
            if (out.isFile && out.length() > 0) continue
            val url = RommApi.coverUrl(origin, game.coverSmall) ?: continue
            val ok = coverGate.withPermit {
                coverFolder.mkdirs()
                out.isFile && out.length() > 0 || fetchImage(url, out)
            }
            misses = if (ok) 0 else misses + 1
        }
    }

    // ---- covers -------------------------------------------------------------------------------------

    /** A game's small cover, fetched once and kept in the cache; its file's path, or null. */
    suspend fun cover(game: RommGame): String? = withContext(Dispatchers.IO) {
        val url = RommApi.coverUrl(origin, game.coverSmall) ?: return@withContext null
        val out = File(coverFolder, "${game.id}.img")
        if (out.isFile && out.length() > 0) return@withContext out.path
        // away from the server: only the covers already kept
        if (reachable == false) return@withContext null
        coverGate.withPermit {
            if (out.isFile && out.length() > 0) return@withPermit out.path
            coverFolder.mkdirs()
            if (fetchImage(url, out)) out.path else null
        }
    }

    private fun fetchImage(url: String, out: File): Boolean = runCatching {
        val conn = open(url, headersFor(url))
        try {
            if (conn.responseCode !in 200..299 || !conn.contentType.orEmpty().startsWith("image/")) return@runCatching false
            val tmp = File(out.path + ".part")
            conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            tmp.length() > 0 && tmp.renameTo(out)
        } finally {
            conn.disconnect()
        }
    }.getOrDefault(false)

    // ---- downloads ----------------------------------------------------------------------------------

    /**
     * Where downloads go: ROMs/ on the phone's storage when the app may write there (emulators can read
     * it), else the app's own folder.
     */
    fun romsRoot(): File {
        val canShare = if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else ctx.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        val root = if (canShare) File(Environment.getExternalStorageDirectory(), "ROMs")
        else File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "ROMs")
        root.mkdirs()
        return root
    }

    /**
     * Downloads a game into ROMs/<system>/ (a game of several files: its zip unpacked into a folder named
     * after it, the zip then gone), adds it to the library and gives it the server's cover. Nothing for
     * a game of a system the app does not run.
     */
    fun download(game: RommGame) {
        if (reachable == false) return
        val system = game.systemId ?: return
        val root = romsRoot()
        val systemFolder = File(root, system)
        val dest = if (game.multi) File(systemFolder, DiscoverFiles.safeName(game.baseName, "game") + ".zip")
        else File(systemFolder, DiscoverFiles.safeName(game.fileName, "game"))
        val key = keyOf(game)
        downloads.startTo(key, game.name, RommApi.contentUrl(origin, game), headers(), game.size, dest) { file ->
            val main = if (game.multi || (file.extension.equals("zip", true) && !accepts(system, "zip"))) {
                downloads.unpacking(key)
                unpack(file, File(systemFolder, DiscoverFiles.safeName(game.baseName, "game")), system)
                    ?: return@startTo DownloadResult.Failed("the download holds no file the emulator reads")
            } else file
            val rom = RomFile(main.path, system, main.length())
            roms.add(rom, root.path)
            synchronized(downloadedFile) {   // two downloads can end together
                downloaded = downloaded + (game.id to main.path)
                writeDownloaded(downloaded)
            }
            RommApi.coverUrl(origin, game.cover)?.let { url ->
                scope.launch { art.useCoverFrom(rom.artKey, url, headersFor(url), "RomM") }
            }
            DownloadResult.Done(main)
        }
    }

    /** Cancels a game's download. */
    fun cancel(game: RommGame) = downloads.cancel(keyOf(game))

    private fun accepts(system: String, ext: String): Boolean =
        GameSystems.byId(system)?.let { ext in it.extensions || ext in it.shared } == true

    /**
     * A zip's files into [into]; the zip goes. The game's main file is what the emulator is handed: a
     * playlist (.m3u) first, then a disc's sheet (.cue, .gdi, .ccd), then the largest file the system
     * reads. Null when it holds none.
     */
    private fun unpack(zip: File, into: File, system: String): File? {
        into.mkdirs()
        val out = ArrayList<File>()
        ZipFile(zip).use { archive ->
            val root = into.canonicalFile
            for (entry in archive.entries()) {
                if (entry.isDirectory) continue
                val target = File(into, entry.name).canonicalFile
                if (!target.path.startsWith(root.path + File.separator)) continue // a path that leaves the folder
                target.parentFile?.mkdirs()
                archive.getInputStream(entry).use { input -> target.outputStream().use { input.copyTo(it) } }
                out += target
            }
        }
        zip.delete()
        val reads = GameSystems.byId(system)?.let { it.extensions + it.shared }.orEmpty()
        return out.firstOrNull { it.extension.equals("m3u", true) }
            ?: out.firstOrNull { it.extension.lowercase() in setOf("cue", "gdi", "ccd") }
            ?: out.filter { it.extension.lowercase() in reads }.maxByOrNull { it.length() }
    }

    // ---- HTTP and files -----------------------------------------------------------------------------

    private fun open(url: String, headers: Map<String, String>, timeout: Int = 15_000): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeout
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Accept", "application/json")
            for ((k, v) in headers) setRequestProperty(k, v)
        }

    /** The answer's code and body, or null when the server could not be reached. */
    private fun request(url: String, method: String, json: String?, headers: Map<String, String>, timeout: Int = 15_000): Pair<Int, String>? =
        try {
            val conn = open(url, headers, timeout)
            try {
                conn.requestMethod = method
                if (json != null) {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                code to (stream?.bufferedReader()?.use { it.readText() }.orEmpty())
            } finally {
                conn.disconnect()
            }
        } catch (e: IOException) {
            null
        } catch (e: IllegalArgumentException) {
            null // an address that is no URL
        }

    private fun readList() = runCatching {
        if (!listFile.isFile) return@runCatching
        val o = JSONObject(listFile.readText())
        val items = o.optJSONArray("games") ?: return@runCatching
        games = (0 until items.length()).mapNotNull { items.optJSONObject(it)?.let(RommApi::parseGame) }
        syncedAt = o.optLong("at")
    }

    private fun writeList(list: List<RommGame>, at: Long) = runCatching {
        folder.mkdirs()
        val a = JSONArray()
        for (g in list) {
            a.put(
                JSONObject().put("id", g.id).put("name", g.name).put("fs_name", g.fileName).put("fs_name_no_ext", g.baseName)
                    .put("fs_size_bytes", g.size).put("platform_slug", g.platformSlug).put("platform_fs_slug", g.platformFolder)
                    .put("platform_display_name", g.platformName).putOpt("path_cover_large", g.cover)
                    .putOpt("path_cover_small", g.coverSmall).put("has_multiple_files", g.multi).putOpt("summary", g.summary),
            )
        }
        val tmp = File(listFile.path + ".tmp")
        tmp.writeText(JSONObject().put("at", at).put("games", a).toString())
        if (!tmp.renameTo(listFile)) {
            listFile.delete()
            tmp.renameTo(listFile)
        }
    }

    private fun readDownloaded(): Map<Long, String> = runCatching {
        if (!downloadedFile.isFile) return@runCatching emptyMap()
        val o = JSONObject(downloadedFile.readText())
        o.keys().asSequence().mapNotNull { k -> k.toLongOrNull()?.let { it to o.optString(k) } }
            .filter { (_, path) -> path.isNotBlank() && File(path).isFile }.toMap()
    }.getOrDefault(emptyMap())

    private fun writeDownloaded(map: Map<Long, String>) = runCatching {
        folder.mkdirs()
        val o = JSONObject()
        for ((id, path) in map) o.put(id.toString(), path)
        val tmp = File(downloadedFile.path + ".tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(downloadedFile)
    }
}
