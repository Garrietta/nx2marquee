package com.nx.android.data.ports

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nx.android.core.storage.AppPaths
import com.nx.android.data.discover.DiscoverHttp
import com.nx.android.domain.discover.EshopArt
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Where the Switch games' store art is ([EshopArt]), kept on the phone: asked for once, a few dozen games at a time,
 * and again after a month for the games the store had nothing for.
 */
@Singleton
class EshopCatalog @Inject constructor(paths: AppPaths) {

    private companion object {
        const val MONTH = 30L * 24 * 60 * 60 * 1000
    }

    private val file = File(paths.files, "catalog/eshop-art.json")

    /** The art's address by title ID. */
    var urls by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    /** The kept addresses are read, and every game was asked about that had to be: a game not in [urls] has none. */
    var ready by mutableStateOf(false)
        private set

    /** Reads the kept addresses and asks for those of [titleIds] never asked about (or not found, a month ago). */
    suspend fun load(titleIds: List<String>) {
        val asked = HashMap<String, Long>()
        val known = withContext(Dispatchers.IO) { read(asked) }
        urls = known
        val now = System.currentTimeMillis()
        val todo = titleIds.map { it.uppercase() }.distinct().filter { it !in known && now - (asked[it] ?: 0L) > MONTH }
        var all = known
        for (batch in todo.chunked(EshopArt.BATCH)) {
            val found = withContext(Dispatchers.IO) { ask(batch) } ?: break   // no answer: the rest another time
            all = all + found
            batch.forEach { asked[it] = now }
            urls = all
            withContext(Dispatchers.IO) { write(all, asked) }
        }
        ready = true
    }

    private fun ask(batch: List<String>): Map<String, String>? = runCatching {
        val conn = DiscoverHttp.open(EshopArt.searchUrl(batch))
        try {
            if (conn.responseCode !in 200..299) null
            else EshopArt.parse(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun read(asked: MutableMap<String, Long>): Map<String, String> = runCatching {
        if (!file.isFile) return@runCatching emptyMap()
        val o = JSONObject(file.readText())
        o.optJSONObject("asked")?.let { a -> for (k in a.keys()) asked[k] = a.optLong(k) }
        val u = o.optJSONObject("urls") ?: return@runCatching emptyMap()
        u.keys().asSequence().associateWith { u.optString(it) }.filterValues { it.isNotEmpty() }
    }.getOrDefault(emptyMap())

    private fun write(urls: Map<String, String>, asked: Map<String, Long>) {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.path + ".tmp")
            tmp.writeText(JSONObject().put("urls", JSONObject(urls)).put("asked", JSONObject(asked)).toString())
            if (!tmp.renameTo(file)) tmp.delete()
        }
    }
}
