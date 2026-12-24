package com.nx.android.domain.catalog

import org.json.JSONArray
import org.json.JSONObject

/**
 * One game on the player's RomM server (https://romm.app), as its ROM list gives it.
 *
 * @property fileName the file on the server (RomM's fs_name), the name it is saved under on the phone
 * @property baseName that name without its extension (fs_name_no_ext)
 * @property platformFolder the platform's folder on the server (platform_fs_slug, such as "snes")
 * @property cover the large cover: a path on the server (/assets/romm/resources/...) or a full URL
 * @property multi a game of several files (a disc set, a folder): the server sends them as one zip
 */
data class RommGame(
    val id: Long,
    val name: String,
    val fileName: String,
    val baseName: String,
    val size: Long,
    val platformSlug: String,
    val platformFolder: String,
    val platformName: String,
    val cover: String?,
    val coverSmall: String?,
    val multi: Boolean,
    val summary: String?,
) {
    /** The app's system for the game (null: one the app does not run). */
    val systemId: String? get() = RommSystems.systemOf(this)
}

/** RomM's API (the paths every RomM since 4.x serves; /openapi.json on the server is the source of truth). */
object RommApi {
    /** Games per page of the ROM list (the server allows up to 1,000). */
    const val PAGE = 500

    /**
     * The server's address as the browser opens it, without "/api" or a slash at the end. An address
     * typed without its scheme gets http:// when it is a local one (an IP address, localhost, a port)
     * and https:// otherwise.
     */
    fun origin(input: String): String {
        var s = input.trim().trimEnd('/')
        if (s.isEmpty()) return ""
        val api = s.indexOf("/api", s.indexOf("//").let { if (it < 0) 0 else it + 2 })
        if (api > 0) s = s.substring(0, api)
        s = s.trimEnd('/')
        if (!s.startsWith("http://", ignoreCase = true) && !s.startsWith("https://", ignoreCase = true)) {
            val host = s.substringBefore('/').substringBefore(':')
            val local = host == "localhost" || host.endsWith(".local") || host.endsWith(".lan") ||
                host.all { it.isDigit() || it == '.' } || s.substringBefore('/').contains(':')
            s = (if (local) "http://" else "https://") + s
        }
        return s
    }

    private const val LEAN = "with_char_index=false&with_rom_id_index=false&with_provider_metadata=false"

    /** One page of every game on the server, by name. */
    fun romsUrl(origin: String, offset: Int, limit: Int = PAGE): String =
        "$origin/api/roms?limit=$limit&offset=$offset&order_by=name&order_dir=asc&$LEAN"

    /** The smallest request that needs the sign-in (one game), to check it works. */
    fun checkUrl(origin: String): String = "$origin/api/roms?limit=1&with_total=false&$LEAN"

    /** The game's file (a zip of its files for a game of several). */
    fun contentUrl(origin: String, game: RommGame): String =
        "$origin/api/roms/${game.id}/content/${pathEncode(game.fileName)}"

    /** Where a pairing code (made in RomM's web page, Client API Tokens) is traded for a token. */
    fun exchangeUrl(origin: String): String = "$origin/api/client-tokens/exchange"

    /** A cover's address: the server's own path joined to the server, a full URL as it is. */
    fun coverUrl(origin: String, path: String?): String? = when {
        path.isNullOrBlank() -> null
        path.startsWith("http://") || path.startsWith("https://") -> path
        path.startsWith("//") -> "https:$path"
        path.startsWith("/") -> origin + path
        else -> "$origin/$path"
    }

    /** Whether [url] is on the server at [origin] (the same scheme, host and port): only there does the sign-in go. */
    fun onServer(origin: String, url: String): Boolean {
        val base = origin.trimEnd('/')
        return base.isNotEmpty() && (url.equals(base, ignoreCase = true) || url.startsWith("$base/", ignoreCase = true))
    }

    /** One page of the list: its games and how many there are in all (-1 when the server does not say). */
    data class Page(val games: List<RommGame>, val total: Int)

    /** A page ({"items": [...], "total": n}), or the plain list older servers send; null when it is neither. */
    fun parsePage(body: String): Page? = runCatching {
        val text = body.trimStart()
        if (text.startsWith("[")) {
            val games = JSONArray(text).objects().mapNotNull(::parseGame)
            Page(games, games.size)
        } else {
            val o = JSONObject(text)
            val items = o.optJSONArray("items") ?: return@runCatching null
            Page(items.objects().mapNotNull(::parseGame), o.optInt("total", -1))
        }
    }.getOrNull()

    fun parseGame(o: JSONObject): RommGame? {
        val id = o.optLong("id", -1)
        val fileName = o.str("fs_name") ?: return null
        if (id <= 0) return null
        val baseName = o.str("fs_name_no_ext") ?: fileName.substringBeforeLast('.')
        return RommGame(
            id = id,
            name = o.str("name") ?: GameSystems.displayName(fileName),
            fileName = fileName,
            baseName = baseName,
            size = o.optLong("fs_size_bytes", 0L),
            platformSlug = o.str("platform_slug").orEmpty(),
            platformFolder = o.str("platform_fs_slug").orEmpty(),
            platformName = o.str("platform_display_name") ?: o.str("platform_custom_name") ?: o.str("platform_name").orEmpty(),
            cover = o.str("path_cover_large") ?: o.str("url_cover"),
            coverSmall = o.str("path_cover_small") ?: o.str("path_cover_large") ?: o.str("url_cover"),
            multi = o.optBoolean("has_multiple_files", o.optBoolean("multi", false)),
            summary = o.str("summary"),
        )
    }

    /** The token a pairing code was traded for (RomM's raw_token, "rmm_..."). */
    fun parseToken(body: String): String? = runCatching {
        JSONObject(body).optString("raw_token").takeIf { it.isNotBlank() }
    }.getOrNull()

    /** What was typed is a Client API Token (rmm_ and its hex), not a pairing code. */
    fun isToken(typed: String): Boolean = typed.trim().startsWith("rmm_") && typed.trim().length > 8

    /** A pairing code as typed: its digits only ("1234-5678" and "1234 5678" are the same code). */
    fun pairCode(typed: String): String = typed.filter { it.isLetterOrDigit() }

    private fun JSONObject.str(name: String): String? =
        if (isNull(name)) null else optString(name).takeIf { it.isNotBlank() && it != "null" }
}

/** RomM's platforms as the app's systems. */
object RommSystems {
    /** RomM's platform slugs (IGDB's) that do not read as one of the app's systems by name. */
    private val SLUGS = mapOf(
        "famicom" to "nes", "nes" to "nes", "fds" to "fds", "famicom-disk-system" to "fds",
        "sfam" to "snes", "snes" to "snes", "super-famicom" to "snes",
        "n64" to "n64", "gb" to "gb", "gbc" to "gbc", "gba" to "gba", "nds" to "nds", "nintendo-dsi" to "nds",
        "3ds" to "3ds", "new-nintendo-3ds" to "3ds", "virtualboy" to "vb", "ngc" to "gc", "wii" to "wii",
        "wiiu" to "wiiu", "switch" to "switch", "switch-2" to "switch2", "pokemon-mini" to "pokemini",
        "sms" to "sms", "genesis-slash-megadrive" to "md", "gamegear" to "gg", "sg1000" to "sg1000",
        "segacd" to "segacd", "sega32" to "32x", "saturn" to "saturn", "dc" to "dc",
        "psx" to "psx", "ps2" to "ps2", "psp" to "psp", "psvita" to "vita",
        "tg16" to "pce", "turbografx-16-slash-pc-engine" to "pce", "turbografx-16-slash-pc-engine-cd" to "pcecd",
        "turbografx-cd" to "pcecd", "neo-geo-pocket" to "ngp", "neo-geo-pocket-color" to "ngpc",
        "wonderswan" to "ws", "wonderswan-color" to "wsc", "atari2600" to "a2600", "atari7800" to "a7800",
        "lynx" to "lynx", "jaguar" to "jaguar", "arcade" to "arcade", "neogeoaes" to "neogeo",
        "neogeomvs" to "neogeo", "neo-geo-cd" to "neogeo", "3do" to "3do", "msx" to "msx", "msx2" to "msx",
        "colecovision" to "coleco", "intellivision" to "intv", "dos" to "dos",
    )

    /** The slug's system, else what the platform's folder or name reads as, else the file's extension. */
    fun systemOf(game: RommGame): String? =
        SLUGS[game.platformSlug.lowercase()]
            ?: SLUGS[game.platformFolder.lowercase()]
            ?: listOf(game.platformFolder, game.platformSlug, game.platformName)
                .firstNotNullOfOrNull { it.takeIf(String::isNotBlank)?.let(GameSystems::forFolder) }?.id
            ?: GameSystems.identify(game.fileName, emptyList())?.id
}

/**
 * Which RomM games are on the phone already: a ROM of the same system whose file has the game's name
 * (with or without its extension: a game of several files becomes a folder with its own main file).
 */
object RommMatch {
    fun index(roms: List<RomFile>): Map<String, RomFile> = buildMap {
        for (r in roms) {
            val name = r.name.lowercase()
            putIfAbsent("${r.systemId}/$name", r)
            putIfAbsent("${r.systemId}/${name.substringBeforeLast('.')}", r)
        }
    }

    fun localOf(game: RommGame, index: Map<String, RomFile>): RomFile? {
        val system = game.systemId ?: return null
        return index["$system/${game.fileName.lowercase()}"] ?: index["$system/${game.baseName.lowercase()}"]
    }
}

private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
