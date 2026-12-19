package com.nx.android.domain.catalog

import java.text.Normalizer
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

/**
 * One poster a service offers: the full image, a small copy for the picker, the game it was made for
 * and the service it came from.
 */
data class PosterHit(val url: String, val thumb: String, val name: String, val source: String)

/**
 * The shape the home's cards show a poster in. A card is the 104 x 170 game case with its red banner
 * along the top (4.5% of its height), so the art window under the banner is 104 : 162.35 — about
 * 0.64 wide to 1 tall. The services' posters are 2:3 (0.667), so a poster loses about 2% of its width
 * on each side and nothing else.
 */
object PosterShape {
    /** The art window's width over its height. */
    const val RATIO = 104f / (170f * (1f - 0.045f))

    /** The height a poster is kept at: the tallest card (the cover screen's, focused) is about 1000 px. */
    const val HEIGHT = 1024

    /** The width a poster is kept at. */
    val WIDTH: Int = (HEIGHT * RATIO).roundToInt()

    /** The centred crop of a [width] x [height] image at the card's ratio: (width, height). */
    fun crop(width: Int, height: Int): Pair<Int, Int> =
        if (width.toFloat() / height > RATIO) (height * RATIO).roundToInt().coerceIn(1, width) to height
        else width to (width / RATIO).roundToInt().coerceIn(1, height)

    /** The size the crop is kept at: [HEIGHT] tall at most, never enlarged. */
    fun kept(cropW: Int, cropH: Int): Pair<Int, Int> =
        if (cropH <= HEIGHT) cropW to cropH else (HEIGHT * cropW.toFloat() / cropH).roundToInt() to HEIGHT
}

/**
 * Whether a service's game is the player's game, by name. The automatic fetch takes a poster only
 * for a game whose name is the same once case, accents, punctuation, trademarks, a leading "The", a
 * region in brackets and an edition word ("Definitive Edition", "Remastered", "HD") are set aside —
 * a near miss ("Minecraft" against "Minecraft Dungeons") is left for the player's own search.
 */
object PosterNames {
    private val BRACKETS = Regex("""\([^)]*\)|\[[^\]]*\]""")
    private val TRADEMARKS = Regex("""[\u2122\u00AE\u00A9\u2120]""")
    private val MARKS = Regex("""\p{M}+""")
    private val NOT_WORD = Regex("""[^\p{L}\p{N}]+""")
    private val SPACES = Regex("""\s+""")
    private val EDITION = Regex(
        """\b(?:(?:definitive|deluxe|complete|ultimate|enhanced|special|anniversary|collector s|gold|""" +
            """game of the year|goty|standard|digital|premium|classic)\s+)?(?:edition|version)\b|""" +
            """\bremaster(?:ed)?\b|\bdirector s cut\b|\bgoty\b|\bhd\b""",
    )

    fun normalize(name: String): String {
        // the marks go before the decomposition, which would spell a trademark sign out as "TM"
        val bare = TRADEMARKS.replace(BRACKETS.replace(name, " "), "")
        val plain = MARKS.replace(Normalizer.normalize(bare, Normalizer.Form.NFKD), "")
        val words = NOT_WORD.replace(plain.lowercase().replace("&", " and "), " ").trim()
        return SPACES.replace(words.removePrefix("the "), " ")
    }

    /** The name without its edition words. */
    fun core(name: String): String = SPACES.replace(EDITION.replace(normalize(name), " "), " ").trim()

    fun matches(title: String, candidate: String): Boolean {
        val a = normalize(title)
        val b = normalize(candidate)
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        val ca = core(title)
        return ca.isNotEmpty() && ca == core(candidate)
    }
}

/**
 * The Steam store (no key): its search by name, and the store's own library poster for a game — the
 * 600 x 900 capsule the Steam library shows, at twice that size where the game has it.
 */
object SteamStore {
    data class App(val id: Int, val name: String)

    fun searchUrl(term: String): String =
        "https://store.steampowered.com/api/storesearch/?term=${pathEncode(term)}&l=english&cc=US"

    /** The search's games, best match first. */
    fun parseSearch(body: String): List<App> = runCatching {
        JSONObject(body).optJSONArray("items").objects().mapNotNull { o ->
            val type = o.optString("type", "app")
            val id = o.optInt("id", -1)
            val name = o.optString("name")
            if (type != "app" || id <= 0 || name.isBlank()) null else App(id, name)
        }
    }.getOrDefault(emptyList())

    /** The game's library poster, the large one first. */
    fun posterUrls(id: Int): List<String> = listOf(
        "$CDN/$id/library_600x900_2x.jpg",
        "$CDN/$id/library_600x900.jpg",
    )

    /** The small poster, for the picker. */
    fun thumbUrl(id: Int): String = "$CDN/$id/library_600x900.jpg"

    private const val CDN = "https://shared.cloudflare.steamstatic.com/store_item_assets/steam/apps"
}

/** SteamGridDB's answers as lists, for the posters (the player's key, or the build's). */
object SteamGridPosters {
    data class Game(val id: Int, val name: String)
    data class Grid(val url: String, val thumb: String)

    /** Portrait grids only, at the 2:3 poster size, without the joke, adult and flashing ones. */
    fun gridsUrl(gameId: Int): String =
        "https://www.steamgriddb.com/api/v2/grids/game/$gameId?dimensions=600x900&types=static&nsfw=false&humor=false&epilepsy=false"

    fun parseGames(body: String): List<Game> = runCatching {
        JSONObject(body).optJSONArray("data").objects().mapNotNull { o ->
            val id = o.optInt("id", -1)
            val name = o.optString("name")
            if (id <= 0 || name.isBlank()) null else Game(id, name)
        }
    }.getOrDefault(emptyList())

    fun parseGrids(body: String): List<Grid> = runCatching {
        JSONObject(body).optJSONArray("data").objects().mapNotNull { o ->
            val url = o.optString("url").takeIf { it.startsWith("http") } ?: return@mapNotNull null
            Grid(url, o.optString("thumb").takeIf { it.startsWith("http") } ?: url)
        }
    }.getOrDefault(emptyList())
}

private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
