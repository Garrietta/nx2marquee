package com.nx.android.data.discover

import android.util.JsonReader
import android.util.JsonToken
import com.nx.android.domain.discover.DiscoverFiles
import com.nx.android.domain.discover.JsonRow
import com.nx.android.domain.discover.ServerEntry
import com.nx.android.domain.discover.ServerListings
import com.nx.android.domain.discover.SourceError
import com.nx.android.domain.discover.SourceFile
import com.nx.android.domain.discover.SourceKind
import com.nx.android.domain.discover.SourceStatus
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import org.json.JSONObject

/** What one source listed: its files (dumps and zips only), and how it went. */
data class SourceListing(val files: List<SourceFile>, val status: SourceStatus)

/** The plain HTTP the sources speak: the platform's own HttpURLConnection, as the rest of the app does. */
internal object DiscoverHttp {

    const val USER_AGENT = "nx2android"

    /** A connection with the app's timeouts, and Basic auth when a user is given. */
    fun open(url: String, username: String = "", password: String = "", headers: Map<String, String> = emptyMap()): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 60000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            if (username.isNotEmpty()) {
                val token = Base64.getEncoder().encodeToString("$username:$password".toByteArray(Charsets.UTF_8))
                setRequestProperty("Authorization", "Basic $token")
            }
            for ((k, v) in headers) setRequestProperty(k, v)
        }
}

/**
 * Reads one of the player's servers: a JSON file list, or a directory listing and the folders under
 * it (a few levels down, a bounded number of pages - a server is a game shelf, not a crawl).
 */
@Singleton
class ServerClient @Inject constructor() {

    private companion object {
        const val MAX_DEPTH = 3
        const val MAX_PAGES = 60
        const val MAX_ROWS = 200_000
        const val SNIFF_LIMIT = 64 * 1024
        const val MAX_HTML = 8 * 1024 * 1024
    }

    private class Failure(val error: SourceError, val detail: String = "") : Exception(detail)

    /** The server's game files (Switch dumps, other systems' files, archives). Blocking: call it off the main thread. */
    fun list(source: ServerSource, password: String): SourceListing {
        val files = ArrayList<SourceFile>()
        var magnets = 0
        fun take(entries: List<ServerEntry>) {
            for (e in entries) {
                if (e.isFolder) continue
                if (e.magnet) {
                    magnets++
                    // kept as a link to copy (the game's page offers it), when its name is a game file's
                    if (DiscoverFiles.keeps(e.name)) {
                        files += SourceFile(e.name, SourceKind.SERVER, source.id, source.name, e.url, e.sizeBytes, magnet = true)
                    }
                    continue
                }
                if (!DiscoverFiles.keeps(e.name, e.url)) continue
                files += SourceFile(e.name, SourceKind.SERVER, source.id, source.name, e.url, e.sizeBytes)
            }
        }
        val status = { error: SourceError?, detail: String ->
            SourceStatus(source.id, SourceKind.SERVER, source.name, files.count { !it.magnet }, magnets, error, detail)
        }
        val root = try {
            page(source.url, source.username, password)
        } catch (f: Failure) {
            return SourceListing(emptyList(), status(f.error, f.detail))
        }
        take(root)
        // A directory listing: the folders under it, breadth first
        val queue = ArrayDeque(root.filter { it.isFolder }.map { it.url to 1 })
        val seen = HashSet<String>().apply { add(source.url) }
        var pages = 1
        while (queue.isNotEmpty() && pages < MAX_PAGES) {
            val (url, depth) = queue.removeFirst()
            if (!seen.add(url)) continue
            pages++
            val entries = try {
                page(url, source.username, password)
            } catch (f: Failure) {
                continue   // a folder that does not open is skipped; the rest of the shelf still counts
            }
            take(entries)
            if (depth < MAX_DEPTH) entries.filter { it.isFolder }.forEach { queue.addLast(it.url to depth + 1) }
        }
        return SourceListing(files, status(null, ""))
    }

    /** One page of the server, read as a JSON file list or a directory listing. */
    private fun page(url: String, username: String, password: String): List<ServerEntry> {
        val conn = try {
            DiscoverHttp.open(url, username, password)
        } catch (e: Exception) {
            throw Failure(SourceError.NETWORK, e.message.orEmpty())
        }
        try {
            val code = try {
                conn.responseCode
            } catch (e: IOException) {
                throw Failure(SourceError.NETWORK, e.message.orEmpty())
            }
            if (code == 401 || code == 403) throw Failure(SourceError.AUTH, "HTTP $code")
            if (code !in 200..299) throw Failure(SourceError.HTTP, "HTTP $code")
            return conn.inputStream.use { raw -> read(url, BufferedInputStream(raw, SNIFF_LIMIT)) }
        } catch (f: Failure) {
            throw f
        } catch (e: IOException) {
            throw Failure(SourceError.NETWORK, e.message.orEmpty())
        } finally {
            conn.disconnect()
        }
    }

    /** The body's first byte decides: '[' is a JSON file list, anything else must be a directory listing. */
    private fun read(url: String, input: BufferedInputStream): List<ServerEntry> {
        input.mark(SNIFF_LIMIT)
        var first = -1
        var n = 0
        while (n < SNIFF_LIMIT) {
            val b = input.read()
            if (b < 0) break
            n++
            // whitespace and a UTF-8 byte order mark come before the document itself
            if (b == 0x20 || b == 0x09 || b == 0x0A || b == 0x0D || b == 0xEF || b == 0xBB || b == 0xBF) continue
            first = b
            break
        }
        input.reset()
        return when (first) {
            '['.code -> {
                val rows = jsonRows(input) ?: throw Failure(SourceError.NOT_A_LISTING)
                ServerListings.fromJsonRows(url, rows) ?: throw Failure(SourceError.NOT_A_LISTING)
            }
            -1, '{'.code -> throw Failure(SourceError.NOT_A_LISTING)
            else -> {
                val html = readCapped(input)
                if (!ServerListings.looksLikeDirectoryListing(html)) throw Failure(SourceError.NOT_A_LISTING)
                ServerListings.parseDirectoryListing(url, html)
            }
        }
    }

    /**
     * The rows of a JSON file list, read as a stream: a list of tens of thousands of entries is never
     * held as one string. A field of the wrong type is a missing field; null when the document is not
     * an array of objects at all.
     */
    private fun jsonRows(input: InputStream): List<JsonRow>? {
        // a UTF-8 byte order mark is not part of the document (the reader would refuse it)
        val text = java.io.PushbackReader(InputStreamReader(input, Charsets.UTF_8), 1)
        val first = text.read()
        if (first >= 0 && first != 0xFEFF) text.unread(first)
        val reader = JsonReader(text)
        reader.isLenient = true
        val rows = ArrayList<JsonRow>()
        return try {
            reader.beginArray()
            while (reader.hasNext() && rows.size < MAX_ROWS) {
                if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                    reader.skipValue()
                    rows += JsonRow(null, null, null, null)
                    continue
                }
                var name: String? = null
                var link: String? = null
                var kind: String? = null
                var size: Long? = null
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "name" -> name = stringOf(reader)
                        "url" -> link = stringOf(reader)
                        "kind" -> kind = stringOf(reader)
                        "size" -> size = numberOf(reader)
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
                rows += JsonRow(name, link, kind, size)
            }
            rows
        } catch (e: Exception) {
            null
        }
    }

    private fun stringOf(reader: JsonReader): String? =
        if (reader.peek() == JsonToken.STRING) reader.nextString() else { reader.skipValue(); null }

    private fun numberOf(reader: JsonReader): Long? =
        if (reader.peek() == JsonToken.NUMBER) reader.nextString().toDoubleOrNull()?.toLong()
        else { reader.skipValue(); null }

    private fun readCapped(input: InputStream): String {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (out.size() < MAX_HTML) {
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
        }
        return out.toString("UTF-8")
    }
}

/**
 * The player's own Premiumize cloud - and only that: the flat list of the files already in it, and
 * one file's download link. Nothing here creates a transfer, resolves a hoster link or searches a
 * cache: the page shows what the player already keeps there.
 */
@Singleton
class PremiumizeClient @Inject constructor() {

    private companion object {
        const val API = "https://www.premiumize.me/api"
        const val NAME = "Premiumize"
    }

    class Failure(val error: SourceError, val detail: String = "") : Exception(detail)

    /** Every dump (and zip) in the cloud. Blocking: call it off the main thread. */
    fun list(apiKey: String): SourceListing {
        val body = try {
            get("/item/listall", apiKey)
        } catch (f: Failure) {
            return SourceListing(emptyList(), SourceStatus(SourceFile.PREMIUMIZE_ID, SourceKind.PREMIUMIZE, NAME, 0, 0, f.error, f.detail))
        }
        val array = body.optJSONArray("files")
        val files = ArrayList<SourceFile>()
        if (array != null) {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val id = o.optString("id")
                val name = o.optString("name")
                if (id.isEmpty() || name.isEmpty()) continue
                if (!DiscoverFiles.keeps(name)) continue
                val size = o.optLong("size", -1L).takeIf { it >= 0 }
                files += SourceFile(name, SourceKind.PREMIUMIZE, SourceFile.PREMIUMIZE_ID, NAME, id, size)
            }
        }
        return SourceListing(files, SourceStatus(SourceFile.PREMIUMIZE_ID, SourceKind.PREMIUMIZE, NAME, files.size))
    }

    /** A file's download link (it is short-lived: asked for right before the download). */
    fun linkOf(apiKey: String, itemId: String): String {
        val body = get("/item/details?id=" + URLEncoder.encode(itemId, "UTF-8"), apiKey)
        return body.optString("link").takeIf { it.startsWith("http") }
            ?: throw Failure(SourceError.HTTP, "no link")
    }

    /**
     * One API call. The key goes as a Bearer token first; an account that refuses that form gets the
     * `apikey` parameter instead (the API takes both). The answer's own status decides success.
     */
    private fun get(path: String, apiKey: String): JSONObject {
        val bearer = call(API + path, mapOf("Authorization" to "Bearer $apiKey"))
        val (code, text) = if (bearer.first == 401 || bearer.first == 403 || isAuthError(bearer.second)) {
            val sep = if ('?' in path) '&' else '?'
            call(API + path + sep + "apikey=" + URLEncoder.encode(apiKey, "UTF-8"), emptyMap())
        } else bearer
        if (code == 401 || code == 403) throw Failure(SourceError.AUTH, "HTTP $code")
        if (code !in 200..299) throw Failure(SourceError.HTTP, "HTTP $code")
        val json = try {
            JSONObject(text)
        } catch (e: Exception) {
            throw Failure(SourceError.HTTP, "unreadable answer")
        }
        if (json.optString("status") != "success") {
            val message = json.optString("message")
            throw Failure(if (isAuthError(text)) SourceError.AUTH else SourceError.HTTP, message)
        }
        return json
    }

    private fun isAuthError(text: String): Boolean {
        val lower = text.lowercase()
        return "\"status\":\"error\"" in lower.replace(" ", "") &&
            ("auth" in lower || "api key" in lower || "apikey" in lower || "logged" in lower || "login" in lower || "customer" in lower)
    }

    /** The status code and the body (an error's body too: the API explains itself there). */
    private fun call(url: String, headers: Map<String, String>): Pair<Int, String> {
        val conn = try {
            DiscoverHttp.open(url, headers = headers)
        } catch (e: Exception) {
            throw Failure(SourceError.NETWORK, e.message.orEmpty())
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            code to (stream?.bufferedReader()?.use { it.readText() }.orEmpty())
        } catch (e: IOException) {
            throw Failure(SourceError.NETWORK, e.message.orEmpty())
        } finally {
            conn.disconnect()
        }
    }
}

/** The dumps (and zips) in folders on this phone. */
@Singleton
class LocalScanner @Inject constructor() {

    private companion object {
        const val MAX_DEPTH = 4
        const val MAX_FILES = 5000
    }

    /** Every game file in [folders] (a few levels down; hidden folders and the app's own staging are skipped). */
    fun scan(folders: List<File>): SourceListing {
        val files = ArrayList<SourceFile>()
        for (folder in folders) {
            if (!folder.isDirectory) continue
            folder.walkTopDown()
                .maxDepth(MAX_DEPTH)
                .onEnter { it == folder || !it.name.startsWith(".") }
                .filter { it.isFile && !it.name.endsWith(".part") }
                .filter { DiscoverFiles.keeps(it.name) }
                .take(MAX_FILES - files.size)
                .forEach { f ->
                    files += SourceFile(f.name, SourceKind.LOCAL, folder.absolutePath, "", f.absolutePath, f.length())
                }
            if (files.size >= MAX_FILES) break
        }
        val unique = files.distinctBy { it.location }
        return SourceListing(unique, SourceStatus("local", SourceKind.LOCAL, "", unique.size))
    }
}
