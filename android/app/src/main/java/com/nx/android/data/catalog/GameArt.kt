package com.nx.android.data.catalog

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.ConnectivityManager
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nx.android.BuildConfig
import com.nx.android.core.common.sha1Hex
import com.nx.android.core.di.ApplicationCoroutineScope
import com.nx.android.core.image.Pictures
import com.nx.android.core.storage.AppPaths
import com.nx.android.core.store.Cells
import com.nx.android.core.store.Settling
import com.nx.android.core.store.WholeFile
import com.nx.android.data.discover.DiscoverSources
import com.nx.android.domain.catalog.ArtAnswer
import com.nx.android.domain.catalog.GameInfo
import com.nx.android.domain.catalog.GameSystem
import com.nx.android.domain.catalog.IconPicture
import com.nx.android.domain.catalog.LibretroThumbnails
import com.nx.android.domain.catalog.PosterHit
import com.nx.android.domain.catalog.PosterNames
import com.nx.android.domain.catalog.PosterShape
import com.nx.android.domain.catalog.ScreenScraper
import com.nx.android.domain.catalog.SteamGridDb
import com.nx.android.domain.catalog.SteamGridPosters
import com.nx.android.domain.catalog.SteamStore
import com.nx.android.domain.catalog.TheGamesDb
import com.nx.android.domain.catalog.WebImages
import com.nx.android.domain.discover.EshopArt
import com.nx.android.domain.look.IconArt
import com.nx.android.domain.look.IconFrame
import com.nx.android.domain.look.SystemHeads
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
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
    /** A ROM (a console game by its file): the Steam store is not asked about it. */
    val rom: Boolean = false,
) {
    /** A Switch game's title ID, where its key or its file's name says it. */
    val titleId: String? get() = TITLE_ID.find(if (key.startsWith("switch:")) key else if (system?.id == "switch") fileName else "")?.value?.uppercase()

    private companion object {
        val TITLE_ID = Regex("(?<![0-9A-Fa-f])0100[0-9A-Fa-f]{12}(?![0-9A-Fa-f])")
    }
}

/** A poster search's answer for the picker; [thumbs] are the hits' small images, on the phone. */
data class PosterSearch(val hits: List<PosterHit>, val thumbs: Map<PosterHit, String>, val steamGridReady: Boolean, val reached: Boolean)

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
 * Covers and game info for the Games tab. A poster comes first — the 2:3 portrait art the home's cards
 * are shaped for, from the Steam store (no key; its library poster) and SteamGridDB (600 x 900 grids;
 * the player's key or the build's), taken only for a game of the same name and kept cropped and sized
 * to the card ([PosterShape]); the picker searches the same services by any name the player types.
 * Then the services the player set up, asked in turn until a game has a cover: libretro-thumbnails (no key; ROMs by system and name), ScreenScraper (a developer
 * identity - the player's, or one built into the app from the repository's secrets - plus the player's
 * account; covers and text), TheGamesDB (the player's key; covers and text, a monthly allowance, so it
 * is asked only for what is still missing) and SteamGridDB (the player's key; covers for Android
 * games, ports and anything else still missing). What is found is kept on the phone.
 */
@Singleton
class GameArt @Inject constructor(
    @ApplicationContext private val ctx: Context,
    paths: AppPaths,
    private val sources: DiscoverSources,
    @ApplicationCoroutineScope private val scope: CoroutineScope,
) {
    companion object {
        /** After a poster file's name: the same picture, uncut. */
        const val WHOLE = GameInfo.WHOLE

        /** Before an icon's file name: no older version takes one for a game's cover. */
        private const val ICON = "icon-"

        /** The long side an icon's picture is kept at: the largest place it fills is the unfolded screen's stage. */
        private const val ICON_PX = 1600

        private const val WEEK = 7L * 24 * 60 * 60 * 1000
        private const val UA = "nx2marquee"
        private const val MAX_IMAGE = 12L * 1024 * 1024
        /** A web picture's crop must be about a card's height at least (the cover screen's is ~1000 px). */
        private const val WEB_MIN_HEIGHT = 800
    }

    private val folder = File(paths.files, "catalog")
    private val artFolder = File(folder, "art")
    private val thumbFolder = File(folder, "poster-thumbs")
    private val iconThumbFolder = File(folder, "icon-thumbs")
    private val pickFolder = File(folder, "icon-pick")
    private val infoFile = File(folder, "info.json")
    /** The last info file that was written whole: read when the info file itself cannot be. */
    private val backupFile = File(folder, "info.json.bak")
    private val infoStore = WholeFile(infoFile, backupFile)

    /**
     * The info file has been read. Until then nothing is fetched or written: a list written before the
     * file was read would replace every game's art with the few found since the app started.
     */
    private val loaded = CompletableDeferred<Unit>()

    /** What is known, a state for each game: art that arrives redraws the one card it is for. */
    private val known = Cells<String, GameInfo?>(null)

    /** The list written whole, once a run of changes has settled (a first fetch finds hundreds of covers, one after the other). */
    private val saving = Settling(scope, settleMs = 1_500) { writeInfo() }

    /** What is known about a game, by its art key; read on the main thread, as state. */
    fun infoOf(key: String): GameInfo? = known[key]

    /** The info file has been read: until then a game without art may just not be known yet. */
    var ready by mutableStateOf(false)
        private set

    var progress by mutableStateOf<ArtProgress?>(null)
        private set

    var accounts by mutableStateOf(ArtAccounts())
        private set

    private var job: Job? = null
    @Volatile private var cancelled = false

    init {
        scope.launch(Dispatchers.IO) {
            val read = read()
            withContext(Dispatchers.Main.immediate) {
                known.putAll(read)
                ready = true
            }
            note(
                "art: ${read.size} games known, ${read.values.count { it.art != null }} with art " +
                    "[info.json ${if (infoFile.isFile) "${infoFile.length()} bytes" else "missing"}, " +
                    "backup ${if (backupFile.isFile) "${backupFile.length()} bytes" else "missing"}, " +
                    "art folder ${artFolder.listFiles()?.size ?: 0} files]",
            )
            accounts = loadAccounts()
            loaded.complete(Unit)
        }
    }

    private fun note(line: String) = com.nx.android.core.storage.MarqueeLog.note(ctx, "library.log", line)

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

    /** SteamGridDB's key: the player's, else the one the build carries (empty when neither). */
    private fun steamGridKey(a: ArtAccounts = accounts): String = a.sgdbKey.ifBlank { BuildConfig.SGDB_KEY }

    /** The build carries a SteamGridDB key of its own. */
    val builtInSteamGrid: Boolean get() = BuildConfig.SGDB_KEY.isNotBlank()

    /** One game's entry changes (the fetch and the picker both write, from different threads). */
    private fun put(key: String, value: GameInfo?) {
        known[key] = value
    }

    /** The phone is on a metered network (mobile data): the automatic fetch waits for Wi-Fi. */
    fun metered(): Boolean = runCatching {
        (ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).isActiveNetworkMetered
    }.getOrDefault(true)

    /**
     * Asks the services about [requests] in the background: the games without a cover, but not one every service
     * missed less than a week ago.
     */
    fun fetch(requests: List<ArtRequest>) {
        if (job?.isActive == true) return
        cancelled = false
        job = scope.launch(Dispatchers.IO) {
            loaded.await()
            recover(requests)
            val now = System.currentTimeMillis()
            val todo = requests.distinctBy { it.key }.filter { r ->
                val known = known.peek(r.key)
                known?.art == null && (known == null || now - known.missAt > WEEK)
            }
            if (todo.isEmpty()) return@launch
            // the bar shows for games never asked about; a week-old miss asked again goes quietly
            val shown = todo.any { known.peek(it.key) == null }
            note("art fetch: ${todo.size} games (${todo.count { known.peek(it.key) == null }} never asked)")
            var found = 0
            var offline = false
            todo.forEachIndexed { i, r ->
                if (cancelled || offline) return@forEachIndexed
                if (shown) progress = ArtProgress(i, todo.size, found, r.title)
                val got = runCatching { ask(r) }.getOrNull()
                if (got?.art != null) found++
                // nothing found because the network went is not a miss: the game is asked about again next time
                if (got?.art == null && !online()) {
                    offline = true
                    return@forEachIndexed
                }
                keep(r.key, got)
                // kept as it goes: an app closed half way through keeps what was found (and what was not)
                saving.soon()
            }
            progress = null
        }
    }

    /** What the services said about a game: new art takes the place of the old, a miss never does (nor its text). */
    private fun keep(key: String, got: GameInfo?) {
        val old = known.peek(key)
        when {
            got?.art != null -> put(key, got.copy(whole = uncut(got.art), icon = old?.icon, iconMissAt = old?.iconMissAt ?: 0L))
            old?.art != null -> Unit
            // the text alone is kept too, and the game waits its week like any other miss
            else -> put(
                key,
                (got ?: old ?: GameInfo()).copy(
                    missAt = if (old?.missAt == Long.MAX_VALUE) Long.MAX_VALUE else System.currentTimeMillis(),
                    icon = old?.icon, iconMissAt = old?.iconMissAt ?: 0L,
                ),
            )
        }
    }

    /** A picture was kept as it was found beside the one cut from it. */
    private fun uncut(path: String?): Boolean = path != null && File(path + WHOLE).isFile

    /** The phone's network reaches the internet (not only a router, or a sign-in page). */
    private fun online(): Boolean = runCatching {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.getNetworkCapabilities(cm.activeNetwork)
            ?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }.getOrDefault(true)

    /**
     * One game asked about now, whatever else is being fetched ("Fetch art again", a rename): the art it has stays
     * until there is another to put in its place.
     */
    fun fetchNow(r: ArtRequest) {
        scope.launch(Dispatchers.IO) {
            loaded.await()
            val alone = job?.isActive != true
            if (alone) progress = ArtProgress(0, 1, 0, r.title)
            val got = runCatching { ask(r) }.getOrNull()
            if (got?.art != null || online()) keep(r.key, got)
            saving.now()
            if (alone) progress = null
        }
    }

    private var quietJob: Job? = null
    @Volatile private var quietTodo: List<ArtRequest> = emptyList()

    /**
     * Asks about [requests] in the background with no progress bar (the Ports page's Switch games), one game at a
     * time and only while the home's own fetch is not running, on Wi-Fi only. A newer list replaces the one being
     * worked through (the page sends the games in the order they are on screen); a game asked about here once is
     * not asked again in this run of the app.
     */
    fun fetchQuietly(requests: List<ArtRequest>) {
        quietTodo = requests
        if (quietJob?.isActive == true) return
        quietJob = scope.launch(Dispatchers.IO) {
            loaded.await()
            recover(requests)
            while (true) {
                while (job?.isActive == true) delay(2_000)
                if (metered()) return@launch
                val now = System.currentTimeMillis()
                val r = quietTodo.firstOrNull { r ->
                    r.key !in quietAsked && known.peek(r.key).let { known -> known?.art == null && (known == null || now - known.missAt > WEEK) }
                } ?: return@launch
                val got = runCatching { ask(r) }.getOrNull()
                if (got?.art == null && !online()) return@launch
                quietAsked += r.key
                keep(r.key, got)
                saving.soon()
            }
        }
    }

    private val quietAsked = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun cancel() {
        cancelled = true
    }

    /** Puts back the art still on the phone for [requests]' games (no network; any network type). */
    fun restore(requests: List<ArtRequest>) {
        scope.launch(Dispatchers.IO) {
            loaded.await()
            recover(requests)
        }
    }

    /**
     * Art files still in the art folder for games the list has no art for (an info file that was lost
     * or could not be read): each game gets back its newest file, found by the name every file of a
     * game starts with. Returns how many came back.
     */
    @Synchronized
    private fun recover(requests: List<ArtRequest>): Int {
        val files = artFolder.listFiles()
            ?.filter { it.isFile && it.length() > 0 && !it.name.endsWith(".part") && !it.name.endsWith(".download") && !it.name.endsWith(WHOLE) }
            .orEmpty()
        if (files.isEmpty()) return 0
        fun byGame(of: List<File>, name: (File) -> String) = of.groupBy(name).mapValues { (_, same) -> same.maxBy { it.lastModified() } }
        val (icons, covers) = files.partition { it.name.startsWith(ICON) }
        val newest = byGame(covers) { it.name.take(40) }
        val newestIcon = byGame(icons) { it.name.removePrefix(ICON).take(40) }
        var back = 0
        for (r in requests) {
            val name = sha1(r.key)
            if (known.peek(r.key)?.icon == null) newestIcon[name]?.let { file ->
                put(r.key, (known.peek(r.key) ?: GameInfo()).copy(icon = IconPicture(file.path, Pictures.shape(file.path) ?: 0f, picked = true)))
                back++
            }
            val known = known.peek(r.key)
            if (known?.art != null || known?.missAt == Long.MAX_VALUE) continue // has art, or the player said no poster
            val file = newest[name] ?: continue
            put(r.key, (known ?: GameInfo()).copy(art = file.path, whole = uncut(file.path), missAt = 0L))
            back++
        }
        if (back > 0) {
            saving.now()
            note("art: $back games' art put back from the art folder")
        }
        return back
    }

    /** One game, asked of each service in turn; null-free: what was found, or a miss. */
    private suspend fun ask(r: ArtRequest): GameInfo {
        val a = accounts
        var cover: File? = null
        var text = ArtAnswer()
        val used = mutableListOf<String>()

        // a poster first: the shape the cards are made for
        autoPoster(r)?.let { (file, source) ->
            cover = file
            used += source
        }
        if (!r.rom) delay(250) // the Steam store's pace (a few hundred searches every five minutes)

        // libretro-thumbnails: a ROM by its system and name
        if (cover == null) r.system?.libretro?.takeIf { !r.android }?.let { system ->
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

    // ---- posters ------------------------------------------------------------------------------------

    /**
     * The automatic poster: the Steam store's library poster for a game of the same name (not for a
     * ROM), else SteamGridDB's best-rated 600 x 900 grid for one, fitted to the card. Null when no
     * service has a game of that name.
     */
    private fun autoPoster(r: ArtRequest): Pair<File, String>? {
        val term = r.title.trim()
        if (term.isEmpty()) return null
        if (!r.rom) {
            for (app in steamApps(term).filter { PosterNames.matches(term, it.name) }.take(2)) {
                for (url in SteamStore.posterUrls(app.id)) savePoster(url, r.key)?.let { return it to "Steam" }
            }
        }
        val key = steamGridKey()
        if (key.isBlank()) return null
        val game = steamGridGames(term, key).firstOrNull { PosterNames.matches(term, it.name) } ?: return null
        for (grid in steamGridGrids(game.id, key).take(3)) savePoster(grid.url, r.key)?.let { return it to "SteamGridDB" }
        return null
    }

    private fun steamApps(term: String): List<SteamStore.App> =
        getText(SteamStore.searchUrl(term))?.let(SteamStore::parseSearch).orEmpty()

    private fun steamGridGames(term: String, key: String): List<SteamGridPosters.Game> =
        getText(SteamGridDb.searchUrl(term), mapOf("Authorization" to "Bearer $key"))?.let(SteamGridPosters::parseGames).orEmpty()

    private fun steamGridGrids(gameId: Int, key: String): List<SteamGridPosters.Grid> = steamGrids(SteamGridPosters.gridsUrl(gameId), key)

    private fun steamGrids(url: String, key: String): List<SteamGridPosters.Grid> =
        getText(url, mapOf("Authorization" to "Bearer $key"))?.let(SteamGridPosters::parseGrids).orEmpty()

    /**
     * The posters the services have for [term], for the picker: Steam's games by that name and
     * SteamGridDB's grids for its best matches (SteamGridDB first for a [rom]), then the web's portrait
     * images of a poster's size ([WebImages]). Every hit's small image is fetched before the answer
     * comes back, and a hit without one is left out, so the grid shows only posters that are there.
     */
    suspend fun searchPosters(term: String, rom: Boolean): PosterSearch = withContext(Dispatchers.IO) {
        val name = term.trim()
        val key = steamGridKey()
        if (name.isEmpty()) return@withContext PosterSearch(emptyList(), emptyMap(), key.isNotBlank(), reached = true)
        var reached = false
        val steam = if (rom) emptyList() else {
            val body = getText(SteamStore.searchUrl(name))
            if (body != null) reached = true
            body?.let(SteamStore::parseSearch).orEmpty().take(8).map { app ->
                PosterHit(SteamStore.posterUrls(app.id).first(), SteamStore.thumbUrl(app.id), app.name, "Steam")
            }
        }
        val grid = if (key.isBlank()) emptyList() else {
            val auth = mapOf("Authorization" to "Bearer $key")
            val body = getText(SteamGridDb.searchUrl(name), auth)
            if (body != null) reached = true
            val games = body?.let(SteamGridPosters::parseGames).orEmpty().take(3)
            coroutineScope {
                games.map { game ->
                    async {
                        steamGridGrids(game.id, key).take(8).map { g -> PosterHit(g.url, g.thumb, game.name, "SteamGridDB") }
                    }
                }.awaitAll().flatten()
            }
        }
        val web = webImages(name, rom).map { im ->
            PosterHit(im.url, im.thumb, im.title.ifBlank { name }, WebImages.SOURCE, im.width, im.height)
        }
        if (web.isNotEmpty()) reached = true
        // one picture found twice would be the same key twice in the picker's grid, which closes the app
        val hits = ((if (rom) grid + steam else steam + grid) + web).distinctBy { it.source + it.url }
        val thumbs = thumbsOf(hits, thumbFolder)
        PosterSearch(hits.filter { it in thumbs }, thumbs, key.isNotBlank(), reached)
    }

    /** The small images of a search's [hits], on the phone in [folder]; a hit without one is left out. The last search's go. */
    private suspend fun thumbsOf(hits: List<PosterHit>, folder: File, then: (File) -> Unit = {}): Map<PosterHit, String> {
        folder.listFiles()?.forEach { it.delete() }
        folder.mkdirs()
        val gate = Semaphore(6)
        return coroutineScope {
            hits.map { hit ->
                async {
                    gate.withPermit {
                        val out = File(folder, sha1(hit.thumb) + ".img")
                        if (fetchTo(hit.thumb, out)) {
                            then(out)
                            hit to out.path
                        } else null
                    }
                }
            }.awaitAll().filterNotNull().toMap()
        }
    }

    /**
     * The web's posters for [term]: Bing's results (asked for tall images of a poster's size), then
     * DuckDuckGo's when Bing gave few; each kept only when its size is a good poster's.
     */
    private fun webImages(term: String, rom: Boolean = false): List<WebImages.Image> {
        val browser = mapOf("User-Agent" to WebImages.USER_AGENT, "Accept-Language" to "en-US,en;q=0.8")
        val duck = browser + ("Referer" to "https://duckduckgo.com/")
        val found = ArrayList<WebImages.Image>()
        fun add(list: List<WebImages.Image>) = list.forEach { im -> if (found.none { it.url == im.url }) found += im }
        if (rom) {
            // a ROM's box art first, by its exact name (a ROM hack's fan box art is found by the hack's own name)
            add(getText(WebImages.bingBoxUrl(term), browser)?.let(WebImages::parseBing).orEmpty().filter(WebImages::keepBox))
            getText(WebImages.duckBoxTokenUrl(term), duck)?.let(WebImages::parseDuckToken)?.let { token ->
                add(getText(WebImages.duckBoxUrl(term, token), duck + ("Accept" to "application/json"))
                    ?.let(WebImages::parseDuck).orEmpty().filter(WebImages::keepBox))
            }
        }
        add(getText(WebImages.bingUrl(term), browser)?.let(WebImages::parseBing).orEmpty().filter(WebImages::keep))
        if (found.size < 6) {
            getText(WebImages.duckTokenUrl(term), duck)?.let(WebImages::parseDuckToken)?.let { token ->
                add(getText(WebImages.duckUrl(term, token), duck + ("Accept" to "application/json"))
                    ?.let(WebImages::parseDuck).orEmpty().filter(WebImages::keep))
            }
        }
        // the results that name the game first
        return WebImages.rank(found, term).take(if (rom) 24 else 18)
    }

    /**
     * The player's pick: the poster is fetched, fitted to the card and kept as the game's cover. A
     * poster service's small copy stands in when its full one cannot be fetched; a web picture must be
     * fetched whole and at least about a card's height, or it is refused (a thumbnail would be blurred).
     */
    suspend fun usePoster(key: String, hit: PosterHit): Boolean = withContext(Dispatchers.IO) {
        loaded.await()
        val web = hit.source == WebImages.SOURCE
        val file = savePoster(hit.url, key, minHeight = if (web) WEB_MIN_HEIGHT else 0)
            // the host keeps its picture to its own pages: the small copy the search has of it
            ?: (if (web || hit.thumb.isEmpty()) null else savePoster(hit.thumb, key))
            ?: return@withContext false
        put(key, (known.peek(key) ?: GameInfo()).copy(art = file.path, whole = uncut(file.path), source = hit.source, missAt = 0L, picked = true))
        saving.now()
        true
    }

    /**
     * A cover from a server of the player's (RomM's own cover for a game it downloaded), fetched with
     * that server's [headers] and fitted to the card — only for a game that has no art yet.
     */
    suspend fun useCoverFrom(key: String, url: String, headers: Map<String, String>, source: String): Boolean =
        withContext(Dispatchers.IO) {
            loaded.await()
            if (known.peek(key)?.art != null) return@withContext false
            val raw = File(artFolder, "${sha1(key)}.download")
            artFolder.mkdirs()
            try {
                if (!fetchTo(url, raw, headers)) return@withContext false
                val file = keepPoster(raw, key, 0) ?: return@withContext false
                put(key, (known.peek(key) ?: GameInfo()).copy(art = file.path, whole = uncut(file.path), source = source, missAt = 0L, picked = false))
                saving.now()
                true
            } finally {
                raw.delete()
            }
        }

    /** A picture from the phone (the photo picker's [uri]), fitted to the card and kept as the game's cover. */
    suspend fun usePosterFrom(key: String, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        loaded.await()
        artFolder.mkdirs()
        val raw = File(artFolder, "${sha1(key)}.download")
        try {
            val copied = runCatching {
                ctx.contentResolver.openInputStream(uri)?.use { input -> raw.outputStream().use { input.copyTo(it) } } != null
            }.getOrDefault(false)
            val file = if (copied) keepPoster(raw, key, 0) else null
            if (file == null) return@withContext false
            put(key, (known.peek(key) ?: GameInfo()).copy(art = file.path, whole = uncut(file.path), source = "Photos", missAt = 0L, picked = true))
            saving.now()
            true
        } finally {
            raw.delete()
        }
    }

    /**
     * No poster for this game: the card goes back to the cover the app makes. The automatic fetch then
     * leaves the game alone ("Fetch art again" in its details asks again).
     */
    fun clearPoster(key: String) {
        val old = known.peek(key)
        old?.art?.let(::drop)
        put(key, (old ?: GameInfo()).copy(art = null, whole = false, source = null, missAt = Long.MAX_VALUE, picked = false))
        scope.launch(Dispatchers.IO) { saving.now() }
    }

    // ---- icons: the picture of the looks that show no boxes (Spotlight, Switch 2) ---------------------------

    /**
     * The pictures there are for a game's icon, for the picker: SteamGridDB's squares and its art without names, the Steam store's, a
     * Switch game's own square from Nintendo's store ([titleId]), then the web's: square ones first, art of any shape after them, and a
     * [rom]'s fan-made box art last (a ROM hack often has nothing else). [low]: the colour of the game's system, for what is clear in them.
     */
    suspend fun searchIcons(term: String, rom: Boolean, titleId: String?, low: Int): PosterSearch = withContext(Dispatchers.IO) {
        val name = term.trim()
        val key = steamGridKey()
        if (name.isEmpty()) return@withContext PosterSearch(emptyList(), emptyMap(), key.isNotBlank(), reached = true)
        coroutineScope {
            val store = async { titleId?.let(::squares).orEmpty().take(1).map { PosterHit(it, it.replace("_image1280w.", "_image500w."), name, "Nintendo") } }
            val grid = async {
                val games = if (key.isBlank()) emptyList() else steamGridGames(name, key).take(3)
                games.map { game ->
                    async {
                        steamGrids(SteamGridPosters.squaresUrl(game.id), key).take(10).map { PosterHit(it.url, it.thumb, game.name, "SteamGridDB") } +
                            steamGrids(SteamGridPosters.heroesUrl(game.id), key).take(3).map { PosterHit(it.url, it.thumb, game.name, "SteamGridDB") }
                    }
                }.awaitAll().flatten()
            }
            val steam = async {
                val apps = if (rom) emptyList() else steamApps(name).take(4)
                apps.take(1).map { PosterHit(SteamStore.heroUrl(it.id), SteamStore.heroUrl(it.id), it.name, "Steam") } +
                    apps.map { PosterHit(SteamStore.posterUrls(it.id).first(), SteamStore.thumbUrl(it.id), it.name, "Steam") }
            }
            val web = async { webIcons(name, rom).map { PosterHit(it.url, it.thumb, it.title.ifBlank { name }, WebImages.SOURCE, it.width, it.height) } }
            val hits = (store.await() + grid.await() + steam.await() + web.await()).distinctBy { it.source + it.url }
            val thumbs = thumbsOf(hits, iconThumbFolder) { grounded(it, low) }
            PosterSearch(hits.filter { it in thumbs }, thumbs, key.isNotBlank(), reached = hits.isNotEmpty() || online())
        }
    }

    /**
     * The web's pictures for an icon of the game called [term], of all the searches together ([WebImages.rankIcons]). Both engines are asked,
     * and at once: neither finds every game, and either may give next to nothing to a phone it takes for a robot.
     */
    private suspend fun webIcons(term: String, rom: Boolean): List<WebImages.Image> = coroutineScope {
        val browser = mapOf("User-Agent" to WebImages.USER_AGENT, "Accept-Language" to "en-US,en;q=0.8")
        fun bing(url: String) = async { getText(url, browser)?.let(WebImages::parseBing).orEmpty() }
        val icons = bing(WebImages.bingIconUrl(term))
        val art = bing(WebImages.bingArtUrl(term))
        val boxes = if (rom) bing(WebImages.bingBoxUrl(term)) else null
        val duck = async {
            val asked = browser + ("Referer" to "https://duckduckgo.com/")
            getText(WebImages.duckIconTokenUrl(term), asked)?.let(WebImages::parseDuckToken)
                ?.let { token -> getText(WebImages.duckIconUrl(term, token), asked + ("Accept" to "application/json")) }
                ?.let(WebImages::parseDuck).orEmpty()
        }
        val from = listOf("DuckDuckGo" to duck.await(), "Bing" to icons.await(), "its art" to art.await(), "its boxes" to boxes?.await().orEmpty())
        val best = WebImages.rankIcons(from.flatMap { it.second }.filter(WebImages::keepIcon), term)
        note(
            "pictures for the icon of \"$term\": " + from.joinToString { "${it.second.size} from ${it.first}" } + "; ${best.size} of the game, " +
                "${best.count(WebImages::square)} of them square: " + best.take(8).joinToString(" | ") { it.title.take(48) },
        )
        best.take(36)
    }

    /** The addresses of a Switch game's own square picture in Nintendo's store, the larger first; empty when it has none. */
    private fun squares(titleId: String): List<String> =
        getText(EshopArt.squareUrl(titleId))?.let { EshopArt.parseSquare(it, titleId) }?.let(EshopArt::sizes).orEmpty()

    /**
     * A picture the player may make an icon of, on the phone and as it is, to be framed; null when it cannot be had. [small]: the
     * search's small copy will do when its page keeps the picture to itself (a picture the player pointed at).
     */
    suspend fun pull(hit: PosterHit, small: Boolean, low: Int): File? = pulled(low) { out ->
        fetchTo(hit.url, out) && usable(out) || small && hit.thumb.isNotEmpty() && fetchTo(hit.thumb, out) && usable(out)
    }

    /** The same from the phone's photos, or from what was copied. */
    suspend fun pullFrom(uri: Uri, low: Int): File? = pulled(low) { out ->
        runCatching { ctx.contentResolver.openInputStream(uri)?.use { input -> out.outputStream().use { input.copyTo(it) } } != null }.getOrDefault(false) && usable(out)
    }

    private suspend fun pulled(low: Int, fetch: (File) -> Boolean): File? = withContext(Dispatchers.IO) {
        // the one before it was used, or was not wanted
        pickFolder.listFiles()?.forEach { it.delete() }
        pickFolder.mkdirs()
        // a new name each time: the pictures on screen are known by their file's
        val out = File(pickFolder, "${System.currentTimeMillis()}.img")
        if (fetch(out)) out.also { grounded(it, low) } else null.also { out.delete() }
    }

    /**
     * A picture with clear places gets its ground in the file itself ([IconArt.ground]; [low]: the system's colour): what is seen while it
     * is picked and framed is what the icon has.
     */
    private fun grounded(file: File, low: Int) {
        runCatching {
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, size)
            if (size.outMimeType == "image/jpeg") return   // none is clear anywhere
            var sample = 1
            while (maxOf(size.outWidth, size.outHeight) / (sample * 2) >= ICON_PX) sample *= 2
            val image = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return
            if (!image.hasAlpha()) return
            val by = minOf(1f, 128f / maxOf(image.width, image.height))
            val small = Bitmap.createScaledBitmap(image, (image.width * by + 0.5f).toInt().coerceAtLeast(1), (image.height * by + 0.5f).toInt().coerceAtLeast(1), true)
            val pixels = IntArray(small.width * small.height)
            small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
            val ground = IconArt.ground(pixels, small.width, small.height, low) ?: return
            val flat = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
            Canvas(flat).apply { drawColor(ground); drawBitmap(image, 0f, 0f, null) }
            image.recycle()
            val part = File(file.path + ".part")
            val ok = part.outputStream().use { flat.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            flat.recycle()
            if (!ok || !part.renameTo(file)) part.delete()
        }
    }

    private fun usable(file: File): Boolean = (Pictures.shape(file.path) ?: 0f) in 0.2f..5f

    /**
     * The player's icon for a game: the [picture] kept as its own, with [frame], the part of it that shows. The box art stays as it is. A
     * picture that is the game's icon already is only framed anew.
     */
    suspend fun useIcon(key: String, picture: File, frame: IconFrame, source: String?): Boolean = withContext(Dispatchers.IO) {
        loaded.await()
        val old = known.peek(key) ?: GameInfo()
        val now = old.icon
        val icon = if (now != null && now.path == picture.path) now.copy(frame = frame, picked = true)
        else keepIcon(picture, key)?.let { IconPicture(it.path, Pictures.shape(it.path) ?: 1f, frame, source, picked = true) }
        if (icon == null) return@withContext false
        put(key, (known.peek(key) ?: old).copy(icon = icon, iconMissAt = 0L))
        if (now != null && now.path != icon.path) drop(now.path)
        saving.now()
        true
    }

    /** Back to the icon the game has by itself. */
    fun clearIcon(key: String) {
        val old = known.peek(key) ?: return
        put(key, old.copy(icon = null, iconMissAt = 0L))
        scope.launch(Dispatchers.IO) {
            old.icon?.path?.let(::drop)
            saving.now()
        }
    }

    /** Whether there is a picture made for the icon is asked again, whatever was found (or not) before. */
    fun askIconAgain(key: String) {
        val old = known.peek(key) ?: return
        if (old.iconMissAt > 0L) put(key, old.copy(iconMissAt = 0L))
    }

    private var iconJob: Job? = null

    /**
     * Square art for the icons of [requests]' games, in the background, one game at a time: Nintendo's own for a Switch game,
     * SteamGridDB's for one of the same name (with a key). Until there is any, and where there is none, an icon is made from the cover; a
     * game the player picked a cover for keeps that one's.
     */
    fun fetchIcons(requests: List<ArtRequest>) {
        if (iconJob?.isActive == true) return
        iconJob = scope.launch(Dispatchers.IO) {
            loaded.await()
            recover(requests)
            val key = steamGridKey()
            for (r in requests.distinctBy { it.key }) {
                while (job?.isActive == true) delay(2_000)
                if (metered()) return@launch
                val now = System.currentTimeMillis()
                val info = known.peek(r.key)
                if (info?.icon != null || info?.picked == true || info != null && now - info.iconMissAt < WEEK) continue
                val titleId = r.titleId
                // nothing to ask: not a miss, a key may come later
                if (titleId == null && key.isBlank()) continue
                val found = runCatching { autoIcon(r, titleId, key) }.getOrNull()
                if (found == null && !online()) return@launch
                val at = known.peek(r.key) ?: GameInfo()
                if (at.icon != null) continue   // the player was quicker
                put(r.key, if (found != null) at.copy(icon = found, iconMissAt = 0L) else at.copy(iconMissAt = now))
                saving.soon()
            }
        }
    }

    private fun autoIcon(r: ArtRequest, titleId: String?, key: String): IconPicture? {
        fun kept(url: String, source: String): IconPicture? {
            val raw = File(artFolder, "$ICON${sha1(r.key)}.download")
            artFolder.mkdirs()
            try {
                if (!fetchTo(url, raw)) return null
                r.system?.let { grounded(raw, SystemHeads.of(it.id, it.name).low) }
                val file = keepIcon(raw, r.key) ?: return null
                return IconPicture(file.path, Pictures.shape(file.path) ?: 1f, source = source)
            } finally {
                raw.delete()
            }
        }
        for (url in titleId?.let(::squares).orEmpty()) kept(url, "Nintendo")?.let { return it }
        val term = r.title.trim()
        if (key.isBlank() || term.isEmpty()) return null
        val game = steamGridGames(term, key).firstOrNull { PosterNames.matches(term, it.name) } ?: return null
        for (grid in steamGrids(SteamGridPosters.squaresUrl(game.id), key).take(3)) kept(grid.url, "SteamGridDB")?.let { return it }
        return null
    }

    /** [src] as the game's icon picture: uncut, no larger than the largest place it fills, on white where it is clear. */
    private fun keepIcon(src: File, key: String): File? = runCatching {
        artFolder.mkdirs()
        val out = File(artFolder, "$ICON${sha1(key)}-${System.currentTimeMillis()}.jpg")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(src.path, bounds)
        val long = maxOf(bounds.outWidth, bounds.outHeight)
        if (long <= 0) return@runCatching null
        var sample = 1
        while (long / (sample * 2) >= ICON_PX) sample *= 2
        val image = BitmapFactory.decodeFile(src.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return@runCatching null
        val by = minOf(1f, ICON_PX.toFloat() / maxOf(image.width, image.height))
        val flat = Bitmap.createBitmap((image.width * by + 0.5f).toInt().coerceAtLeast(1), (image.height * by + 0.5f).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        Canvas(flat).apply {
            drawColor(android.graphics.Color.WHITE)
            drawBitmap(image, null, Rect(0, 0, flat.width, flat.height), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        image.recycle()
        val part = File(out.path + ".part")
        val ok = part.outputStream().use { flat.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        flat.recycle()
        if (ok && part.length() > 0 && part.renameTo(out)) out else null.also { part.delete() }
    }.getOrNull()

    /**
     * A poster from [url], cropped at its centre to the card's art window and kept at most
     * [PosterShape.HEIGHT] tall, as a new file (so every screen's cache sees a new picture); the
     * game's earlier file goes. Null when the address has no image.
     */
    private fun savePoster(url: String, key: String, minHeight: Int = 0): File? {
        val raw = File(artFolder, "${sha1(key)}.download")
        artFolder.mkdirs()
        try {
            if (!fetchTo(url, raw)) return null
            return keepPoster(raw, key, minHeight)
        } finally {
            raw.delete()
        }
    }

    /** A downloaded picture, fitted into the game's new poster file; the game's earlier file goes. */
    private fun keepPoster(raw: File, key: String, minHeight: Int): File? {
        val out = File(artFolder, "${sha1(key)}-${System.currentTimeMillis()}.jpg")
        if (!fitPoster(raw, out, minHeight)) return null
        known.peek(key)?.art?.takeIf { it != out.path }?.let(::drop)
        // the picture as it was, beside it: a game's box is not the card's shape, nor is its icon
        runCatching { keepWhole(raw, File(out.path + WHOLE)) }
        return out
    }

    private fun drop(path: String) {
        val file = File(path).takeIf { it.parentFile == artFolder } ?: return
        file.delete()
        File(path + WHOLE).delete()
    }

    /** [src] uncut, no larger than a card needs. */
    private fun keepWhole(src: File, out: File) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(src.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= PosterShape.HEIGHT) sample *= 2
        val image = BitmapFactory.decodeFile(src.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return
        val flat = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
        Canvas(flat).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(image, 0f, 0f, null) }
        val part = File(out.path + ".part")
        val ok = part.outputStream().use { flat.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        flat.recycle()
        if (!ok || !part.renameTo(out)) part.delete()
    }

    /**
     * [src] cropped to the card's ratio and scaled into [out] (a JPEG on white: a PNG may be clear);
     * false when it is no picture, or its crop is under [minHeight] pixels tall.
     */
    private fun fitPoster(src: File, out: File, minHeight: Int = 0): Boolean = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(src.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching false
        val (_, cropH0) = PosterShape.crop(bounds.outWidth, bounds.outHeight)
        if (cropH0 < minHeight) return@runCatching false
        var sample = 1
        while (cropH0 / (sample * 2) >= PosterShape.HEIGHT) sample *= 2
        val image = BitmapFactory.decodeFile(src.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return@runCatching false
        val (cropW, cropH) = PosterShape.crop(image.width, image.height)
        val (keepW, keepH) = PosterShape.kept(cropW, cropH)
        val x = (image.width - cropW) / 2
        val y = (image.height - cropH) / 2
        val poster = Bitmap.createBitmap(keepW, keepH, Bitmap.Config.ARGB_8888)
        Canvas(poster).apply {
            drawColor(android.graphics.Color.WHITE)
            drawBitmap(image, Rect(x, y, x + cropW, y + cropH), Rect(0, 0, keepW, keepH), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        image.recycle()
        val tmp = File(out.path + ".part")
        val ok = tmp.outputStream().use { poster.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        poster.recycle()
        ok && tmp.length() > 0 && tmp.renameTo(out)
    }.getOrDefault(false)

    /**
     * An image from [url] into [out], as it is; false when the address has none. Asked as a browser
     * (a web picture's host may refuse anything else; the poster services' stores do not mind).
     */
    private fun fetchTo(url: String, out: File, headers: Map<String, String> = emptyMap()): Boolean {
        if (com.nx.android.domain.catalog.ImageData.isData(url)) {
            val bytes = com.nx.android.domain.catalog.ImageData.bytes(url) ?: return false
            return runCatching { out.writeBytes(bytes) }.isSuccess
        }
        // a picture is asked for as a page's picture is: some hosts answer a request for "anything" with a web page
        val conn = open(url, mapOf("User-Agent" to WebImages.USER_AGENT, "Accept" to "image/webp,image/*,*/*;q=0.8") + headers)
        return try {
            if (conn.responseCode !in 200..299 || !conn.contentType.orEmpty().startsWith("image/")) return false
            if (conn.contentLengthLong > MAX_IMAGE) return false
            val tmp = File(out.path + ".part")
            conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            tmp.length() > 0 && tmp.renameTo(out)
        } catch (e: Exception) {
            false
        } finally {
            conn.disconnect()
        }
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

    private fun sha1(text: String): String = sha1Hex(text)

    /**
     * The info file, else its last whole copy ([WholeFile]). An entry that cannot be read is skipped, not the whole list.
     */
    private fun read(): Map<String, GameInfo> = infoStore.read(::parse).orEmpty()

    private fun parse(text: String): Map<String, GameInfo> {
        val o = JSONObject(text)
        val map = HashMap<String, GameInfo>()
        for (k in o.keys()) {
            val g: JSONObject = o.optJSONObject(k) ?: continue
            val s = { n: String -> g.optString(n).takeIf { it.isNotEmpty() } }
            val art = s("a")?.takeIf { File(it).isFile }
            val icon = g.optJSONObject("i")?.let { i ->
                i.optString("a").takeIf { it.isNotEmpty() && File(it).isFile }?.let { path ->
                    IconPicture(path, i.optDouble("r", 0.0).toFloat(), IconFrame.parse(i.optString("f")), i.optString("s").ifEmpty { null }, i.optBoolean("u"))
                }
            }
            map[k] = GameInfo(art, s("t"), s("y"), s("g"), s("p"), s("s"), g.optLong("m"),
                // (lists from before the mark was kept: these sources are only ever a pick)
                picked = g.optBoolean("u") || s("s") in setOf(WebImages.SOURCE, "Photos", "Link"),
                icon = icon, iconMissAt = g.optLong("im"), whole = uncut(art))
        }
        return map
    }

    private fun writeInfo() {
        // never before the file was read: that would throw away every game's art
        if (!loaded.isCompleted) return
        infoStore.write {
            val o = JSONObject()
            for ((k, g) in known.all()) {
                if (g != null) o.put(
                    k,
                    JSONObject().putOpt("a", g.art).putOpt("t", g.synopsis).putOpt("y", g.year).putOpt("g", g.genre)
                        .putOpt("p", g.publisher).putOpt("s", g.source).put("m", g.missAt)
                        .put("u", g.picked).putOpt("i", g.icon?.let { i ->
                            JSONObject().put("a", i.path).put("r", i.shape.toDouble()).putOpt("f", i.frame?.toString()).putOpt("s", i.source).put("u", i.picked)
                        }).putOpt("im", g.iconMissAt.takeIf { it > 0L }),
                )
            }
            o.toString()
        }
    }
}
