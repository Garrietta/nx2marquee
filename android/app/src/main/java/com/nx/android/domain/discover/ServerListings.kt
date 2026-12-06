package com.nx.android.domain.discover

import java.net.URI
import java.net.URLDecoder

/** One entry of a server's listing: a folder to go into, or a file. */
data class ServerEntry(
    val name: String,
    val url: String,
    val isFolder: Boolean,
    val sizeBytes: Long? = null,
    /** The entry is a magnet link: a link to a torrent, not a file the app can fetch. */
    val magnet: Boolean = false,
)

/**
 * One raw entry of a JSON file list, as the stream reader found it - every field may be missing or
 * of the wrong type, and [ServerListings.fromJsonRows] decides what is usable.
 */
data class JsonRow(
    val name: String?,
    val url: String?,
    val kind: String?,
    val size: Long?,
)

/**
 * The player's own server, read the way Marquee reads it: exactly two shapes, both plain listings.
 *
 * - A standard HTTP directory listing (Apache's mod_autoindex, nginx's autoindex, Python's
 *   http.server): links to subfolders and files.
 * - A plain JSON file list: an array of objects with `name` and `url` (an optional numeric `size`,
 *   an optional `kind`).
 *
 * Nothing else is read as a listing: a web page that is not a directory listing is refused before a
 * link is taken from it, so a site's menus never turn into "files". A magnet entry is kept apart
 * (the app cannot fetch a torrent - the porter needs the dump on the phone) and never matches a game.
 */
object ServerListings {

    /** What the page says when a server answers with something that is neither shape. */
    const val NOT_A_LISTING = "not_a_listing"

    /**
     * A URL the player typed, made usable: trimmed, http assumed when no scheme is given (a home
     * server usually serves plain http), and only http/https with a host accepted. Null otherwise.
     */
    fun normalizeUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val schemeEnd = trimmed.indexOf("://")
        if (schemeEnd < 0) {
            // "host:port/..." has a colon too, and it is not a scheme ("ftp:..." is)
            val colon = trimmed.indexOf(':')
            if (colon > 0) {
                val after = trimmed.substring(colon + 1).substringBefore('/')
                val isPort = after.isNotEmpty() && after.all(Char::isDigit)
                if (!isPort) return null
            }
        }
        val candidate = if (schemeEnd >= 0) trimmed else "http://$trimmed"
        return try {
            val uri = URI(candidate)
            val scheme = uri.scheme?.lowercase() ?: return null
            if (scheme != "http" && scheme != "https") return null
            if (uri.host.isNullOrBlank()) return null
            uri.toString()
        } catch (e: Exception) {
            null
        }
    }

    /** A magnet: URI, or an entry the list itself calls one. */
    fun isMagnet(url: String, kind: String? = null): Boolean =
        kind.equals("magnet", ignoreCase = true) || url.trim().startsWith("magnet:", ignoreCase = true)

    /**
     * The usable entries of a JSON file list: a name and a URL are needed (blank ones are skipped),
     * a relative URL resolves against the list's own URL, a size has to be a non-negative number.
     * Null when no entry is usable at all - an array of something else (a catalog feed's items) is
     * not a file list, and the page says so rather than showing nothing.
     */
    fun fromJsonRows(feedUrl: String, rows: List<JsonRow>): List<ServerEntry>? {
        if (rows.isEmpty()) return emptyList()
        val entries = rows.mapNotNull { row ->
            val name = row.name?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val url = row.url?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val magnet = isMagnet(url, row.kind)
            val resolved = if (magnet) url else resolve(feedUrl, url) ?: return@mapNotNull null
            ServerEntry(name, resolved, isFolder = false, sizeBytes = row.size?.takeIf { it >= 0 }, magnet = magnet)
        }
        return entries.ifEmpty { null }
    }

    private fun resolve(base: String, ref: String): String? = try {
        URI(base).resolve(ref.replace(" ", "%20")).toString()
    } catch (e: Exception) {
        null
    }

    private val LISTING_HEADING = Regex("""<(?:title|h1)[^>]*>[^<]*(?:index of|directory listing)""", RegexOption.IGNORE_CASE)
    private val APACHE_SORT = Regex("""\?C=[NMSD];O=[AD]""", RegexOption.IGNORE_CASE)
    private val NGINX_PRE = Regex("""<pre[^>]*>.*?<a\s+[^>]*href\s*=""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val LINK = Regex("""<a\s+[^>]*?href\s*=\s*"([^"]+)"[^>]*>(.*?)</a>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val STRIP_TAGS = Regex("""<[^>]*>""")
    private val NUMERIC_ENTITY = Regex("""&#(\d+);""")

    /**
     * The page is a directory listing: an "Index of" / "Directory listing" heading, Apache's sort
     * links, or nginx's block of links. A web app's page has none of these.
     */
    fun looksLikeDirectoryListing(html: String): Boolean =
        LISTING_HEADING.containsMatchIn(html) || APACHE_SORT.containsMatchIn(html) || NGINX_PRE.containsMatchIn(html)

    /**
     * The folders and files of a directory listing: the sort links, the parent folder, links to
     * other hosts and links without a name are skipped. Folders first, then files, each by name.
     * Callers check [looksLikeDirectoryListing] first.
     */
    fun parseDirectoryListing(baseUrl: String, html: String): List<ServerEntry> {
        val base = try {
            URI(if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/")
        } catch (e: Exception) {
            return emptyList()
        }
        val seen = HashSet<String>()
        val entries = ArrayList<ServerEntry>()
        for (m in LINK.findAll(html)) {
            val href = m.groupValues[1].trim()
            if (href.isEmpty() || href.startsWith("?") || href.startsWith("#")) continue
            if (href.startsWith("javascript:", ignoreCase = true) || href == "../" || href == "..") continue
            val resolved = try {
                base.resolve(href.replace(" ", "%20"))
            } catch (e: Exception) {
                continue
            }
            val scheme = resolved.scheme?.lowercase() ?: continue
            if (scheme != "http" && scheme != "https") continue
            if (!resolved.host.equals(base.host, ignoreCase = true)) continue
            val url = resolved.toString()
            if (url == base.toString() || !seen.add(url)) continue
            // A link up the tree (the parent folder in another spelling) is not an entry of this folder
            if (!resolved.path.orEmpty().startsWith(base.path.orEmpty())) continue
            val isFolder = href.endsWith("/") || resolved.path.orEmpty().endsWith("/")
            var name = unescape(m.groupValues[2].replace(STRIP_TAGS, "")).trim()
            if (name.isEmpty() || name.endsWith("..>")) {
                val segment = resolved.path.orEmpty().trimEnd('/').substringAfterLast('/')
                name = try {
                    // a "+" in a path is a plus, not a space (that rule is the query string's)
                    URLDecoder.decode(segment.replace("+", "%2B"), "UTF-8")
                } catch (e: Exception) {
                    segment
                }
            }
            name = name.trimEnd('/')
            if (name.isEmpty() || name.equals("Parent Directory", ignoreCase = true)) continue
            entries += ServerEntry(name, url, isFolder)
        }
        return entries.sortedWith(compareByDescending<ServerEntry> { it.isFolder }.thenBy { it.name.lowercase() })
    }

    private fun unescape(text: String): String {
        val named = text
            .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
            .replace("&#39;", "'").replace("&apos;", "'").replace("&amp;", "&")
        return NUMERIC_ENTITY.replace(named) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && code in 1..0xFFFF) code.toChar().toString() else m.value
        }
    }
}
