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
)

/**
 * The Discover page's data: the games the porter knows (the checklist the build carries) and the
 * files the player's sources list, tied together by [DiscoverMatcher].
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
) {

    private companion object {
        /** The checklist in the assets (android/app/build.gradle.kts copies docs/PORT_CHECKLIST.md there). */
        const val CATALOG_ASSET = "docs/port_checklist.md"
    }

    private val cacheFile = File(File(paths.files, "discover"), "links.json")

    /** The games the porter knows (read once: the list is the build's own). */
    val catalog: List<CatalogGame> by lazy {
        val text = runCatching { ctx.assets.open(CATALOG_ASSET).bufferedReader().use { it.readText() } }.getOrDefault("")
        DiscoverCatalog.parse(text)
    }

    private val matcher by lazy { DiscoverMatcher(catalog) }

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
            DiscoverSnapshot(matcher.linkAll(files), statuses, o.optLong("at"))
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

    private fun publish(localListing: SourceListing): DiscoverSnapshot {
        val all = localListing.files + remote
        val links = matcher.linkAll(all)
        val statuses = listOf(localListing.status) + remoteStatuses
        val snapshot = DiscoverSnapshot(links, statuses, System.currentTimeMillis())
        save(snapshot)
        return snapshot
    }

    private fun save(snapshot: DiscoverSnapshot) {
        runCatching {
            val files = JSONArray()
            snapshot.links.values.flatten().map { it.file }.distinctBy { it.key }.forEach { f ->
                files.put(
                    JSONObject().put("n", f.name).put("k", f.kind.name).put("s", f.sourceId)
                        .put("sn", f.sourceName).put("l", f.location).put("z", f.sizeBytes ?: -1L),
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
