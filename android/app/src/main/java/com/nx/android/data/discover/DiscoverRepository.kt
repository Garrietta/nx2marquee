package com.nx.android.data.discover

import android.content.Context
import com.nx.android.core.storage.AppPaths
import com.nx.android.domain.discover.CatalogGame
import com.nx.android.domain.discover.DiscoverCatalog
import com.nx.android.domain.discover.DiscoverMatcher
import com.nx.android.domain.discover.LinkedFile
import com.nx.android.domain.discover.SourceError
import com.nx.android.domain.discover.SourceFile
import com.nx.android.domain.discover.SourceKind
import com.nx.android.domain.discover.SourceStatus
import com.nx.android.domain.ports.PortFileLink
import com.nx.android.domain.ports.PortGame
import com.nx.android.domain.ports.PortGames
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * What the Discover page shows: every game's files, and how each source did.
 *
 * @property at when the sources were last read (0 = never: the page has only the catalog)
 */
data class DiscoverSnapshot(
    val links: Map<String, List<LinkedFile>> = emptyMap(),
    val statuses: List<SourceStatus> = emptyList(),
    val at: Long = 0L,
    /** The files other Android ports read, by the port game's key ([PortGame.key]). */
    val portLinks: Map<String, List<PortFileLink>> = emptyMap(),
    /** The magnet links tied to the porter's games (title ID) - links to copy, not files. */
    val magnets: Map<String, List<LinkedFile>> = emptyMap(),
    /** The magnet links tied to the ports' games. */
    val portMagnets: Map<String, List<PortFileLink>> = emptyMap(),
)

/**
 * The Discover page's data: the games the porter knows (the checklist the build carries) and the
 * files the player's sources list, tied together by [DiscoverMatcher] - and the same files tied to the
 * games other Android ports play ([PortGames], Marquee's matching).
 *
 * The sources are read together, each on its own: one server that is down does not hold the others
 * back, and its status says why. The files that tied to a game are kept on disk, so the page opens
 * with the last answer at once and refreshes behind it. After a download only this phone's folders
 * are read again - the servers' lists are still the ones from the refresh.
 */
@Singleton
class DiscoverRepository @Inject constructor(
    @ApplicationContext private val ctx: Context,
    paths: AppPaths,
    private val sources: DiscoverSources,
    private val server: ServerClient,
    private val premiumize: PremiumizeClient,
    private val local: LocalScanner,
    private val recomp: com.nx.android.data.recomp.RecompBuilds,
) {

    private companion object {
        /** The checklist in the assets (android/app/build.gradle.kts copies docs/PORT_CHECKLIST.md there). */
        const val CATALOG_ASSET = "docs/port_checklist.md"
    }

    private val cacheFile = File(File(paths.files, "discover"), "links.json")

    /** The games the porter and the Switch engine know (read once: both lists are the build's own). */
    val catalog: List<CatalogGame> by lazy {
        val text = runCatching { ctx.assets.open(CATALOG_ASSET).bufferedReader().use { it.readText() } }.getOrDefault("")
        DiscoverCatalog.withRecomp(DiscoverCatalog.parse(text), recomp.titles())
    }

    private val matcher by lazy { DiscoverMatcher(catalog) }

    /**
     * The games other Android ports play ([com.nx.android.data.ports.PortCatalog]): set by the page when
     * the catalog is read or refreshed; the files are tied to them as well as to the porter's games.
     */
    @Volatile var portGames: List<PortGame> = emptyList()

    /** Every file of the last answer (what [relinkPorts] ties again when the port catalog changes). */
    @Volatile private var lastFiles: List<SourceFile> = emptyList()
    @Volatile private var last: DiscoverSnapshot = DiscoverSnapshot()

    /** The files the remote sources listed on the last refresh (what a local-only rescan keeps). */
    @Volatile private var remote: List<SourceFile> = emptyList()
    @Volatile private var remoteStatuses: List<SourceStatus> = emptyList()

    /** The last answer kept on disk; null before the first refresh. */
    suspend fun cached(): DiscoverSnapshot? = withContext(Dispatchers.IO) {
        val text = runCatching { if (cacheFile.isFile) cacheFile.readText() else null }.getOrNull() ?: return@withContext null
        runCatching {
            val o = JSONObject(text)
            val files = readFiles(o.optJSONArray("files"))
            val statuses = readStatuses(o.optJSONArray("statuses"))
            if (remote.isEmpty()) {
                remote = files.filter { it.kind != SourceKind.LOCAL }
                remoteStatuses = statuses.filter { it.kind != SourceKind.LOCAL }
            }
            lastFiles = files
            link(files, statuses, o.optLong("at")).also { last = it }
        }.getOrNull()
    }

    /** Reads every source again: this phone's folders, the Premiumize cloud, every server. */
    suspend fun refresh(): DiscoverSnapshot = withContext(Dispatchers.IO) {
        val listings = coroutineScope {
            val jobs = ArrayList<kotlinx.coroutines.Deferred<SourceListing>>()
            jobs += async { local.scan(sources.scanFolders()) }
            val key = sources.premiumizeKey()
            if (key.isNotEmpty()) jobs += async { premiumize.list(key) }
            for (s in sources.servers) {
                jobs += async {
                    runCatching { server.list(s, sources.passwordOf(s.id)) }.getOrElse { e ->
                        SourceListing(emptyList(), SourceStatus(s.id, SourceKind.SERVER, s.name, 0, 0, SourceError.NETWORK, e.message.orEmpty()))
                    }
                }
            }
            jobs.awaitAll()
        }
        remote = listings.filter { it.status.kind != SourceKind.LOCAL }.flatMap { it.files }
        remoteStatuses = listings.map { it.status }.filter { it.kind != SourceKind.LOCAL }
        val localListing = listings.first { it.status.kind == SourceKind.LOCAL }
        publish(localListing)
    }

    /** Reads this phone's folders again (a download landed); the servers' lists stay as they were. */
    suspend fun refreshLocal(): DiscoverSnapshot = withContext(Dispatchers.IO) {
        publish(local.scan(sources.scanFolders()))
    }

    /** The port catalog changed: the last answer's files are tied to the new [portGames]. */
    suspend fun relinkPorts(): DiscoverSnapshot = withContext(Dispatchers.Default) {
        val (files, magnets) = lastFiles.partition { !it.magnet }
        last.copy(portLinks = PortGames.linkAll(files, portGames), portMagnets = PortGames.linkAll(magnets, portGames))
            .also { last = it }
    }

    private fun publish(localListing: SourceListing): DiscoverSnapshot {
        val all = localListing.files + remote
        val statuses = listOf(localListing.status) + remoteStatuses
        val snapshot = link(all, statuses, System.currentTimeMillis())
        lastFiles = all
        last = snapshot
        save(snapshot)
        return snapshot
    }

    /** The files and the magnet links tied to both kinds of game. */
    private fun link(all: List<SourceFile>, statuses: List<SourceStatus>, at: Long): DiscoverSnapshot {
        val (files, magnets) = all.partition { !it.magnet }
        return DiscoverSnapshot(
            links = matcher.linkAll(files),
            statuses = statuses,
            at = at,
            portLinks = PortGames.linkAll(files, portGames),
            magnets = matcher.linkAll(magnets),
            portMagnets = PortGames.linkAll(magnets, portGames),
        )
    }

    private fun save(snapshot: DiscoverSnapshot) {
        runCatching {
            val files = JSONArray()
            // the files that tied to a game: the porter's or a port's (the rest are not worth keeping)
            (
                snapshot.links.values.flatten().map { it.file } + snapshot.portLinks.values.flatten().map { it.file } +
                    snapshot.magnets.values.flatten().map { it.file } + snapshot.portMagnets.values.flatten().map { it.file }
                ).distinctBy { it.key }.forEach { f ->
                files.put(
                    JSONObject().put("n", f.name).put("k", f.kind.name).put("s", f.sourceId)
                        .put("sn", f.sourceName).put("l", f.location).put("z", f.sizeBytes ?: -1L)
                        .put("mg", f.magnet),
                )
            }
            val statuses = JSONArray()
            for (s in snapshot.statuses) {
                statuses.put(
                    JSONObject().put("id", s.sourceId).put("k", s.kind.name).put("n", s.name)
                        .put("f", s.files).put("m", s.magnets).put("e", s.error?.name ?: "").put("d", s.detail),
                )
            }
            cacheFile.parentFile?.mkdirs()
            val tmp = File(cacheFile.path + ".tmp")
            tmp.writeText(JSONObject().put("at", snapshot.at).put("files", files).put("statuses", statuses).toString())
            if (!tmp.renameTo(cacheFile)) tmp.delete()
        }
    }

    private fun readFiles(array: JSONArray?): List<SourceFile> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val kind = runCatching { SourceKind.valueOf(o.optString("k")) }.getOrNull() ?: return@mapNotNull null
            SourceFile(
                name = o.optString("n"),
                kind = kind,
                sourceId = o.optString("s"),
                sourceName = o.optString("sn"),
                location = o.optString("l"),
                sizeBytes = o.optLong("z", -1L).takeIf { it >= 0 },
                magnet = o.optBoolean("mg", false),
            ).takeIf { it.name.isNotEmpty() && it.location.isNotEmpty() }
        }
    }

    private fun readStatuses(array: JSONArray?): List<SourceStatus> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val kind = runCatching { SourceKind.valueOf(o.optString("k")) }.getOrNull() ?: return@mapNotNull null
            SourceStatus(
                sourceId = o.optString("id"),
                kind = kind,
                name = o.optString("n"),
                files = o.optInt("f"),
                magnets = o.optInt("m"),
                error = o.optString("e").takeIf { it.isNotEmpty() }?.let { runCatching { SourceError.valueOf(it) }.getOrNull() },
                detail = o.optString("d"),
            )
        }
    }
}
