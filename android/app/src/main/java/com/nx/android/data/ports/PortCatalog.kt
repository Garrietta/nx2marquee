package com.nx.android.data.ports

import android.content.Context
import com.nx.android.core.storage.AppPaths
import com.nx.android.data.discover.DiscoverHttp
import com.nx.android.domain.ports.EnginePorts
import com.nx.android.domain.ports.Port
import com.nx.android.domain.ports.PortFork
import com.nx.android.domain.ports.PortGame
import com.nx.android.domain.ports.RecompaJson
import com.nx.android.domain.ports.groupPortsByGame
import com.nx.android.domain.ports.mapCatalogPort
import com.nx.android.domain.ports.mergeCatalogs
import com.nx.android.domain.ports.withDistinctiveHints
import com.nx.android.domain.recomp.PocketGames
import com.nx.android.domain.recomp.Swap2Games
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.swap2nat.android.Swap2Embed
import io.github.pocketnative.PocketEmbed
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * The games other Android ports play, as [PortCatalog] read them.
 *
 * @property generatedAt the index's own date ("" when only the curated ports are known)
 */
data class PortCatalogState(val games: List<PortGame> = emptyList(), val generatedAt: String = "")

/**
 * Every native Android port Marquee knows: the Recompa catalog (https://recompa.app/index.json, a
 * GPL-3.0 index of ports maintained by the Recompa project; it lists ports and never hosts game files)
 * merged with Marquee's curated ports (assets `discover/ports_curated.json`), the curated ones
 * canonical - the same list Marquee's library shows ([mergeCatalogs], [groupPortsByGame]).
 *
 * The index is a few megabytes, so it is kept on disk with its ETag: the page opens on the kept copy and
 * a refresh asks the site whether it changed (at most every [STALE_MS], or when the player refreshes).
 * Without the network and without a kept copy, the curated ports are the catalog.
 */
@Singleton
class PortCatalog @Inject constructor(
    @ApplicationContext private val ctx: Context,
    paths: AppPaths,
) {

    private companion object {
        const val INDEX_URL = "https://recompa.app/index.json"
        const val CURATED_ASSET = "discover/ports_curated.json"
        const val STALE_MS = 12 * 60 * 60 * 1000L
    }

    private val folder = File(paths.files, "discover")
    private val indexFile = File(folder, "recompa-index.json")
    private val etagFile = File(folder, "recompa-index.etag")
    private val fulldexFile = File(folder, "fulldex-release.json")
    private val mutex = Mutex()

    private fun asset(name: String): String = runCatching { ctx.assets.open(name).bufferedReader().use { it.readText() } }.getOrDefault("")

    private val curated: List<Port> by lazy { RecompaJson.parseCurated(asset(CURATED_ASSET)) }

    /** The games the engines in the app build, on a phone that runs them. */
    private val here: List<Port> by lazy {
        EnginePorts.here(
            if (Swap2Embed.runsHere()) Swap2Games.parse(asset("swap2/games.tsv")) else emptyList(),
            if (PocketEmbed.runsHere()) PocketGames.parse(asset("pocket/games.tsv")) else emptyList(),
        )
    }

    /** The kept index (or the curated ports alone). */
    suspend fun cached(): PortCatalogState = withContext(Dispatchers.Default) {
        val from = System.currentTimeMillis()
        val text = withContext(Dispatchers.IO) { runCatching { if (indexFile.isFile) indexFile.readText() else null }.getOrNull() }
        build(text).also {
            com.nx.android.core.storage.MarqueeLog.note(
                ctx, "library.log",
                "ports: ${it.games.size} games from ${if (text != null) "the kept index" else "the curated list"} in ${System.currentTimeMillis() - from} ms",
            )
        }
    }

    /**
     * Asks the site for a newer index; the new state when there is one, null when the kept one is
     * current, was checked recently ([force] skips that), or the site could not be reached.
     */
    suspend fun refresh(force: Boolean): PortCatalogState? = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (!force && indexFile.isFile && System.currentTimeMillis() - indexFile.lastModified() < STALE_MS) {
                return@withContext null
            }
            val newer = runCatching { fetchFulldex() }.getOrDefault(false)
            val text = runCatching { fetch() }.getOrNull()
                ?: (if (newer) runCatching { indexFile.readText() }.getOrNull() else null)
                ?: return@withContext null
            withContext(Dispatchers.Default) { build(text) }
        }
    }

    /** The index's text when it changed (and is one the app reads), or null. */
    private fun fetch(): String? {
        val etag = if (indexFile.isFile && etagFile.isFile) etagFile.readText().trim() else ""
        val conn = DiscoverHttp.open(INDEX_URL, headers = if (etag.isNotEmpty()) mapOf("If-None-Match" to etag) else emptyMap())
        try {
            val code = conn.responseCode
            if (code == 304) {
                indexFile.setLastModified(System.currentTimeMillis())
                return null
            }
            if (code !in 200..299) return null
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            // a text the app cannot read is not kept: the old index stays
            if (RecompaJson.parseIndex(text) == null) return null
            folder.mkdirs()
            val tmp = File(indexFile.path + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(indexFile)) {
                tmp.delete()
                return null
            }
            conn.getHeaderField("ETag")?.let { etagFile.writeText(it) } ?: etagFile.delete()
            return text
        } finally {
            conn.disconnect()
        }
    }

    private fun build(indexText: String?): PortCatalogState {
        val index = indexText?.let(RecompaJson::parseIndex)
            ?: return PortCatalogState(groupPortsByGame(EnginePorts.merge(withDistinctiveHints(curated), fulldex(), here)))
        val names = index.platforms.associate { it.id to it.name }
        val ports = index.ports.map { mapCatalogPort(it, names[it.original_platform].orEmpty()) }
        val merged = mergeCatalogs(curated, ports).merged
        return PortCatalogState(groupPortsByGame(EnginePorts.merge(merged, fulldex(), here)), index.generated_at)
    }

    /** FullDex's newest release with an Android app, as GitHub last said; null: the one the app was built with. */
    private fun fulldex(): PortFork? = runCatching {
        val o = JSONObject(fulldexFile.readText())
        EnginePorts.FULLDEX_RELEASE.copy(
            latestTag = o.getString("tag"), latestAssetUrl = o.getString("url"), latestAssetSize = o.getLong("size"), latestAssetSha256 = o.optString("sha256"),
        )
    }.getOrNull()

    /** Asks GitHub for FullDex's releases (some have no Android app: the newest that has); true when it is another than the kept one. */
    private fun fetchFulldex(): Boolean {
        val conn = DiscoverHttp.open("https://api.github.com/repos/${EnginePorts.FULLDEX_REPO}/releases?per_page=10")
        try {
            if (conn.responseCode !in 200..299) return false
            val releases = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
            for (i in 0 until releases.length()) {
                val release = releases.getJSONObject(i)
                if (release.optBoolean("draft") || release.optBoolean("prerelease")) continue
                val assets = release.getJSONArray("assets")
                val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                    .firstOrNull { it.optString("name") == EnginePorts.FULLDEX_RELEASE.latestAssetName } ?: continue
                val kept = JSONObject().put("tag", release.getString("tag_name")).put("url", apk.getString("browser_download_url"))
                    .put("size", apk.getLong("size")).put("sha256", apk.optString("digest").removePrefix("sha256:"))
                val before = fulldex()?.latestTag ?: EnginePorts.FULLDEX_RELEASE.latestTag
                folder.mkdirs()
                fulldexFile.writeText(kept.toString())
                return kept.getString("tag") != before
            }
            return false
        } finally {
            conn.disconnect()
        }
    }
}
