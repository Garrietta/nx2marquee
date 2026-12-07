package com.nx.android.domain.catalog

import org.json.JSONArray
import org.json.JSONObject

/** One service's answer for a game: a cover to download and the text facts it had. */
data class ArtAnswer(
    val coverUrl: String? = null,
    val synopsis: String? = null,
    val year: String? = null,
    val genre: String? = null,
    val publisher: String? = null,
)

/**
 * ScreenScraper's API (https://www.screenscraper.fr/api2): `jeuInfos` by file name, size and system.
 * Its API wants a developer identity (devid / devpassword) on every call; the player's own account
 * (ssid / sspassword) raises the request allowance.
 */
object ScreenScraper {
    private const val API = "https://api.screenscraper.fr/api2"
    const val SOFTNAME = "nx2marquee"

    /** The Android "system" (an app looked up by "<label>.apk"). */
    const val ANDROID = 63

    data class Auth(val devId: String, val devPassword: String, val user: String = "", val password: String = "") {
        val usable: Boolean get() = devId.isNotBlank() && devPassword.isNotBlank()
    }

    fun jeuInfosUrl(auth: Auth, systemId: Int, romName: String, size: Long?): String = buildString {
        append("$API/jeuInfos.php?devid=").append(pathEncode(auth.devId))
        append("&devpassword=").append(pathEncode(auth.devPassword))
        append("&softname=").append(SOFTNAME).append("&output=json&romtype=rom")
        if (auth.user.isNotBlank()) append("&ssid=").append(pathEncode(auth.user)).append("&sspassword=").append(pathEncode(auth.password))
        append("&systemeid=").append(systemId)
        append("&romnom=").append(pathEncode(romName))
        if (size != null && size > 0) append("&romtaille=").append(size)
    }

    /** The cover types in the order they are taken, then the regions. */
    private val TYPES = listOf("box-2D", "mixrbv2", "mixrbv1", "ss", "sstitle")
    private val REGIONS = listOf("us", "wor", "eu", "ss", "jp")

    /** A `jeuInfos` answer; null when it holds no game. */
    fun parse(body: String): ArtAnswer? {
        val jeu = runCatching { JSONObject(body).optJSONObject("response")?.optJSONObject("jeu") }.getOrNull() ?: return null
        val medias = jeu.optJSONArray("medias").objects().mapNotNull { m ->
            val type = m.optString("type").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val url = m.optString("url").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            Triple(type, m.optString("region"), url)
        }
        val cover = TYPES.firstNotNullOfOrNull { type ->
            medias.filter { it.first == type }.minByOrNull { REGIONS.indexOf(it.second).let { i -> if (i < 0) 99 else i } }?.third
        }
        return ArtAnswer(
            coverUrl = cover,
            synopsis = localized(jeu.optJSONArray("synopsis")),
            year = jeu.optJSONArray("dates").objects().mapNotNull { it.optString("text").take(4).takeIf { y -> y.length == 4 } }.minOrNull(),
            genre = jeu.optJSONArray("genres").objects().firstNotNullOfOrNull { localized(it.optJSONArray("noms")) },
            publisher = jeu.optJSONObject("editeur")?.optString("text")?.takeIf { it.isNotBlank() },
        )
    }

    /** The English text of a list of {langue, text}, else the first. */
    private fun localized(list: JSONArray?): String? {
        val items = list.objects()
        val pick = items.firstOrNull { it.optString("langue") == "en" } ?: items.firstOrNull()
        return pick?.optString("text")?.trim()?.takeIf { it.isNotEmpty() }
    }
}

/** TheGamesDB (https://api.thegamesdb.net): the player's own API key; a game by name on a platform. */
object TheGamesDb {
    private const val API = "https://api.thegamesdb.net/v1.1"

    fun byNameUrl(key: String, name: String, platformId: Int?): String = buildString {
        append("$API/Games/ByGameName?apikey=").append(pathEncode(key))
        append("&name=").append(pathEncode(name))
        append("&fields=overview,publishers,genres&include=boxart")
        if (platformId != null) append("&filter%5Bplatform%5D=").append(platformId)
    }

    /** The first game of a `ByGameName` answer, with its front box art; null when there is none. */
    fun parse(body: String): ArtAnswer? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val game = root.optJSONObject("data")?.optJSONArray("games").objects().firstOrNull() ?: return null
        val id = game.optInt("id", -1)
        val boxart = root.optJSONObject("include")?.optJSONObject("boxart")
        val base = boxart?.optJSONObject("base_url")?.let { it.optString("original").ifEmpty { it.optString("large") } }.orEmpty()
        val front = boxart?.optJSONObject("data")?.optJSONArray(id.toString()).objects()
            .firstOrNull { it.optString("type") == "boxart" && it.optString("side") == "front" }
            ?: boxart?.optJSONObject("data")?.optJSONArray(id.toString()).objects().firstOrNull { it.optString("type") == "boxart" }
        return ArtAnswer(
            coverUrl = front?.optString("filename")?.takeIf { it.isNotEmpty() && base.isNotEmpty() }?.let { base + it },
            synopsis = game.optString("overview").trim().takeIf { it.isNotEmpty() && it != "null" },
            year = game.optString("release_date").take(4).takeIf { it.length == 4 && it.all(Char::isDigit) },
        )
    }
}

/** SteamGridDB (https://www.steamgriddb.com/api/v2): the player's own API key (a Bearer token); covers by name. */
object SteamGridDb {
    private const val API = "https://www.steamgriddb.com/api/v2"

    fun searchUrl(term: String): String = "$API/search/autocomplete/${pathEncode(term)}"

    /** A portrait cover (the box-art shape the catalog shows). */
    fun gridsUrl(gameId: Int): String = "$API/grids/game/$gameId?dimensions=600x900,342x482,660x930"

    fun parseSearch(body: String): Int? = runCatching {
        JSONObject(body).optJSONArray("data").objects().firstOrNull()?.optInt("id", -1)?.takeIf { it > 0 }
    }.getOrNull()

    fun parseGrid(body: String): String? = runCatching {
        JSONObject(body).optJSONArray("data").objects().firstOrNull()?.optString("url")?.takeIf { it.isNotEmpty() }
    }.getOrNull()
}

private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
