package com.nx.android.data.catalog

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nx.android.BuildConfig
import com.nx.android.core.di.ApplicationCoroutineScope
import com.nx.android.core.storage.AppPaths
import com.nx.android.data.discover.DiscoverSources
import com.nx.android.domain.catalog.ArtAnswer
import com.nx.android.domain.catalog.GameInfo
import com.nx.android.domain.catalog.GameSystem
import com.nx.android.domain.catalog.LibretroThumbnails
import com.nx.android.domain.catalog.ScreenScraper
import com.nx.android.domain.catalog.SteamGridDb
import com.nx.android.domain.catalog.TheGamesDb
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/** One game the art services are asked about. */
data class ArtRequest(
    val key: String,
    /** The name the services know it by: a ROM's file name, an app's "<label>.apk", a port's title. */
    val fileName: String,
    val title: String,
    val system: GameSystem?,
    val size: Long? = null,
    val android: Boolean = false,
)

/** A fetch in progress. */
data class ArtProgress(val done: Int, val total: Int, val found: Int, val current: String)

/** The player's accounts and keys for the art services (kept encrypted on the phone). */
data class ArtAccounts(
    val ssUser: String = "",
    val ssPassword: String = "",
    val ssDevId: String = "",
    val ssDevPassword: String = "",
    val tgdbKey: String = "",
    val sgdbKey: String = "",
)

/**
 * Covers and game info for the Games tab, from the services the player set up, asked in turn until a
 * game has a cover: libretro-thumbnails (no key; ROMs by system and name), ScreenScraper (a developer
 * identity - the player's, or one built into the app from the repository's secrets - plus the player's
 * account; covers and text), TheGamesDB (the player's key; covers and text, a monthly allowance, so it
 * is asked only for what is still missing) and SteamGridDB (the player's key; covers for Android
 * games, ports and anything else still missing). What is found is kept on the phone.
 */
@Singleton
class GameArt @Inject constructor(
    paths: AppPaths,
    private val sources: DiscoverSources,
    @ApplicationCoroutineScope private val scope: CoroutineScope,
) {
    private companion object {
        const val WEEK = 7L * 24 * 60 * 60 * 1000
        const val UA = "nx2marquee"
        const val MAX_IMAGE = 8L * 1024 * 1024
    }

    private val folder = File(paths.files, "catalog")
    private val artFolder = File(folder, "art")
    private val infoFile = File(folder, "info.json")

    var info by mutableStateOf<Map<String, GameInfo>>(emptyMap())
        private set

    var progress by mutableStateOf<ArtProgress?>(null)
        private set

    var accounts by mutableStateOf(ArtAccounts())
        private set

    private var job: Job? = null
    @Volatile private var cancelled = false

    init {
        scope.launch(Dispatchers.IO) {
            info = read()
            accounts = loadAccounts()
        }
    }

    private fun loadAccounts() = ArtAccounts(
        ssUser = sources.secret("ss.user"),
        ssPassword = sources.secret("ss.password"),
        ssDevId = sources.secret("ss.devid"),
        ssDevPassword = sources.secret("ss.devpassword"),
        tgdbKey = sources.secret("tgdb.key"),
        sgdbKey = sources.secret("sgdb.key"),
    )

    fun saveAccounts(a: ArtAccounts) {
        scope.launch(Dispatchers.IO) {
            sources.putSecret("ss.user", a.ssUser)
            sources.putSecret("ss.password", a.ssPassword)
            sources.putSecret("ss.devid", a.ssDevId)
            sources.putSecret("ss.devpassword", a.ssDevPassword)
            sources.putSecret("tgdb.key", a.tgdbKey)
            sources.putSecret("sgdb.key", a.sgdbKey)
            accounts = loadAccounts()
        }
    }

    /** ScreenScraper's identity: the player's developer credentials, else the ones the build carries. */
    private fun ssAuth(a: ArtAccounts): ScreenScraper.Auth {
        val devId = a.ssDevId.ifBlank { BuildConfig.SS_DEV_ID }
        val devPassword = a.ssDevPassword.ifBlank { BuildConfig.SS_DEV_PASSWORD }
        return ScreenScraper.Auth(devId, devPassword, a.ssUser, a.ssPassword)
    }

    /** ScreenScraper can be asked: a developer identity is known (the player's or the build's). */
    val screenScraperReady: Boolean get() = ssAuth(accounts).usable

    /** The build carries a ScreenScraper developer identity of its own. */
    val builtInDeveloper: Boolean get() = BuildConfig.SS_DEV_ID.isNotBlank()

    /**
     * Asks the services about [requests] in the background: the games without a cover (with [force], every
     * one, and a game every service missed less than a week ago too).
     */
    fun fetch(requests: List<ArtRequest>, force: Boolean = false) {
        if (job?.isActive == true) return
        val now = System.currentTimeMillis()
        val todo = requests.distinctBy { it.key }.filter { r ->
            val known = info[r.key]
            force || (known?.art == null && (known == null || now - known.missAt > WEEK))
        }
        if (todo.isEmpty()) return
        cancelled = false
        job = scope.launch(Dispatchers.IO) {
            var found = 0
            todo.forEachIndexed { i, r ->
                if (cancelled) return@forEachIndexed
                progress = ArtProgress(i, todo.size, found, r.title)
                val got = runCatching { ask(r) }.getOrNull()
                if (got?.art != null) found++
                info = info + (r.key to (got ?: GameInfo(missAt = System.currentTimeMillis())))
                if (i % 5 == 4) write(info)
            }
            write(info)
            progress = null
        }
    }

    fun cancel() {
        cancelled = true
    }

    /** One game, asked of each service in turn; null-free: what was found, or a miss. */
    private suspend fun ask(r: ArtRequest): GameInfo {
        val a = accounts
        var cover: File? = null
        var text = ArtAnswer()
        val used = mutableListOf<String>()

        // libretro-thumbnails: a ROM by its system and name
        r.system?.libretro?.takeIf { !r.android }?.let { system ->
            for (name in LibretroThumbnails.names(r.fileName)) {
                cover = download(LibretroThumbnails.boxUrl(system, name), r.key)
                if (cover != null) {
                    used += "libretro"
                    break
                }
            }
        }

        // ScreenScraper: covers and text
        val auth = ssAuth(a)
        val ssSystem = if (r.android) ScreenScraper.ANDROID else r.system?.ssId
        if (auth.usable && ssSystem != null) {
            getText(ScreenScraper.jeuInfosUrl(auth, ssSystem, r.fileName, r.size))?.let(ScreenScraper::parse)?.let { ss ->
                text = merge(text, ss)
                if (cover == null) ss.coverUrl?.let { url -> cover = download(url, r.key) }
                used += "ScreenScraper"
            }
            delay(1_200) // ScreenScraper's pace for a free account
        }

        // TheGamesDB: only for what is still missing (a monthly allowance)
        if (a.tgdbKey.isNotBlank() && (cover == null || text.synopsis == null) && !r.android) {
            getText(TheGamesDb.byNameUrl(a.tgdbKey, r.title, r.system?.tgdbId))?.let(TheGamesDb::parse)?.let { tg ->
                text = merge(text, tg)
                if (cover == null) tg.coverUrl?.let { url -> cover = download(url, r.key) }
                used += "TheGamesDB"
            }
        }

        // SteamGridDB: a cover for anything still without one (Android games and ports above all)
        if (a.sgdbKey.isNotBlank() && cover == null) {
            val auth2 = mapOf("Authorization" to "Bearer ${a.sgdbKey}")
            getText(SteamGridDb.searchUrl(r.title), auth2)?.let(SteamGridDb::parseSearch)?.let { id ->
                getText(SteamGridDb.gridsUrl(id), auth2)?.let(SteamGridDb::parseGrid)?.let { url -> cover = download(url, r.key) }
                if (cover != null) used += "SteamGridDB"
            }
        }

        val art = cover?.path
        val anything = art != null || text.synopsis != null || text.year != null
        return GameInfo(
            art = art,
            synopsis = text.synopsis,
            year = text.year,
            genre = text.genre,
            publisher = text.publisher,
            source = used.distinct().joinToString(", ").ifEmpty { null },
            missAt = if (anything) 0L else System.currentTimeMillis(),
        )
    }

    private fun merge(a: ArtAnswer, b: ArtAnswer) = ArtAnswer(
        coverUrl = a.coverUrl ?: b.coverUrl,
        synopsis = a.synopsis ?: b.synopsis,
        year = a.year ?: b.year,
        genre = a.genre ?: b.genre,
        publisher = a.publisher ?: b.publisher,
    )

    private fun open(url: String, headers: Map<String, String> = emptyMap()): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("User-Agent", UA)
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }

    private fun getText(url: String, headers: Map<String, String> = emptyMap()): String? {
        val conn = open(url, headers)
        return try {
            if (conn.responseCode !in 200..299) null else conn.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    /** An image into the art folder under [key]'s name; null when the address has none. */
    private fun download(url: String, key: String): File? {
        val conn = open(url)
        return try {
            val type = conn.contentType.orEmpty()
            if (conn.responseCode !in 200..299 || !type.startsWith("image/")) return null
            if (conn.contentLengthLong > MAX_IMAGE) return null
            artFolder.mkdirs()
            val ext = when {
                type.contains("png") -> "png"
                type.contains("webp") -> "webp"
                else -> "jpg"
            }
            val out = File(artFolder, "${sha1(key)}.$ext")
            val tmp = File(out.path + ".part")
            conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            if (tmp.length() == 0L || !tmp.renameTo(out)) {
                tmp.delete()
                null
            } else out
        } catch (e: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun sha1(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    /** Forgets a game's art and info (the detail's "Fetch again"). */
    fun forget(key: String) {
        info[key]?.art?.let { File(it).delete() }
        info = info - key
        scope.launch(Dispatchers.IO) { write(info) }
    }

    private fun read(): Map<String, GameInfo> = runCatching {
        if (!infoFile.isFile) return emptyMap()
        val o = JSONObject(infoFile.readText())
        o.keys().asSequence().associateWith { k ->
            val g = o.getJSONObject(k)
            fun s(n: String) = g.optString(n).takeIf { it.isNotEmpty() }
            GameInfo(s("a")?.takeIf { File(it).isFile }, s("t"), s("y"), s("g"), s("p"), s("s"), g.optLong("m"))
        }
    }.getOrDefault(emptyMap())

    private fun write(map: Map<String, GameInfo>) = runCatching {
        folder.mkdirs()
        val o = JSONObject()
        for ((k, g) in map) {
            o.put(
                k,
                JSONObject().putOpt("a", g.art).putOpt("t", g.synopsis).putOpt("y", g.year).putOpt("g", g.genre)
                    .putOpt("p", g.publisher).putOpt("s", g.source).put("m", g.missAt),
            )
        }
        val tmp = File(infoFile.path + ".tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(infoFile)
    }
}
