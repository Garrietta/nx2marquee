package com.nx.android.domain.catalog

import java.text.Normalizer
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

/**
 * One poster a service offers: the full image, a small copy for the picker, the game it was made for
 * and the service it came from.
 */
data class PosterHit(
    val url: String,
    val thumb: String,
    val name: String,
    val source: String,
    /** The full image's size, when the service says it (0 when it does not). */
    val width: Int = 0,
    val height: Int = 0,
)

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

    /** The game's wide art, which has no name on it. */
    fun heroUrl(id: Int): String = "$CDN/$id/library_hero.jpg"

    private const val CDN = "https://shared.cloudflare.steamstatic.com/store_item_assets/steam/apps"
}

/** SteamGridDB's answers as lists, for the posters (the player's key, or the build's). */
object SteamGridPosters {
    data class Game(val id: Int, val name: String)
    data class Grid(val url: String, val thumb: String)

    private const val PLAIN = "types=static&nsfw=false&humor=false&epilepsy=false"

    /** Portrait grids only, at the 2:3 poster size, without the joke, adult and flashing ones. */
    fun gridsUrl(gameId: Int): String = "https://www.steamgriddb.com/api/v2/grids/game/$gameId?dimensions=600x900&$PLAIN"

    /** The square ones: made for icons. */
    fun squaresUrl(gameId: Int): String = "https://www.steamgriddb.com/api/v2/grids/game/$gameId?dimensions=1024x1024,512x512&$PLAIN"

    /** Wide art without the game's name. */
    fun heroesUrl(gameId: Int): String = "https://www.steamgriddb.com/api/v2/heroes/game/$gameId?$PLAIN"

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

/**
 * Posters from the open web, for games no poster service knows (a streaming app, a homebrew port): an
 * image search's results, kept only when they are portrait, near the poster's shape and big enough to
 * fill a card ([good]). Bing's image results are asked first with its own filters (tall, at least
 * [MIN_W] x [MIN_H]), DuckDuckGo's as a second source. Neither is an official API: the answers are
 * read defensively, and a page that changes shape gives no results rather than wrong ones. The
 * picker shows these; the automatic fetch never takes one (a name alone is not enough to trust a web
 * picture — "Moonlight" finds the film).
 */
object WebImages {
    const val SOURCE = "Web"
    const val MIN_W = 560
    const val MIN_H = 840

    /** A search engine's image: the picture, its thumbnail, its title and its size (0 when unknown). */
    data class Image(val url: String, val thumb: String, val title: String, val width: Int, val height: Int)

    /** A browser's identity: the engines serve their plain results to one. */
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 16) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36"

    /** Portrait, between a phone screenshot and a square, and at least a card's height. */
    fun good(width: Int, height: Int): Boolean {
        if (width < MIN_W || height < MIN_H) return false
        val r = width.toFloat() / height
        return r in 0.58f..0.78f
    }

    /** An image whose size the engine did not give is kept on the engine's own size filter. */
    fun keep(image: Image): Boolean = image.width <= 0 || image.height <= 0 || good(image.width, image.height)

    private val ART_WORD = Regex("""\b(poster|cover|box ?art|key ?art|artwork)\b""", RegexOption.IGNORE_CASE)

    /** The search: the player's words, with "poster" added unless they already ask for art. */
    fun query(term: String): String = term.trim().let { if (ART_WORD.containsMatchIn(it)) it else "$it poster" }

    fun bingUrl(term: String): String =
        "https://www.bing.com/images/async?q=${pathEncode(query(term))}&first=0&count=50&mmasync=1&adlt=strict" +
            "&qft=+filterui:aspect-tall+filterui:imagesize-custom_${MIN_W}_$MIN_H"

    // ---- a ROM's box art (a ROM hack's is fan-made and found by its own name) ----

    /** A name without its accents, for a search: "Pokémon" finds the pages that write "Pokemon" too. */
    fun plain(term: String): String =
        java.text.Normalizer.normalize(term.trim(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    /** A ROM's box art: the exact name in quotes (a hack's name, not the game it was made from), and "box art". */
    fun boxQuery(term: String): String = "\"${plain(term)}\" box art"

    /** Bing asked for a ROM's box art: any shape a box has (a DS or GBA box is near square, an SNES one wide), large. */
    fun bingBoxUrl(term: String): String =
        "https://www.bing.com/images/async?q=${pathEncode(boxQuery(term))}&first=0&count=50&mmasync=1&adlt=strict" +
            "&qft=+filterui:imagesize-large"

    fun duckBoxTokenUrl(term: String): String = "https://duckduckgo.com/?q=${pathEncode(boxQuery(term))}&iax=images&ia=images"

    fun duckBoxUrl(term: String, token: String): String =
        "https://duckduckgo.com/i.js?l=us-en&o=json&p=1&f=,size:Large,,,&q=${pathEncode(boxQuery(term))}&vqd=$token"

    /** Google Images for a game's box art (the picker shows the page itself: feature/switch2/GoogleImages.kt). */
    fun googleUrl(term: String): String = "https://www.google.com/search?tbm=isch&q=${pathEncode("${plain(term)} box art")}"

    // ---- a game's icon: its art, and no box ----

    /** Words that already say what kind of picture is looked for. */
    private val KIND = Regex("""\b(icon|icons|logo|art|artwork|fanart|wallpaper|render|background|screenshot|cover|poster)\b""", RegexOption.IGNORE_CASE)

    /** The player's words as they are when they say what they want, else the name (as one, in quotes, for the engines that take it so) and [kind]. */
    private fun asked(term: String, kind: String, whole: Boolean = true): String =
        plain(term).replace(" - ", " ").let { if (KIND.containsMatchIn(it)) it else if (whole) "\"$it\" $kind" else "$it $kind" }

    /** Bing asked for a game's icon (square ones), and for its art in any shape. */
    fun bingIconUrl(term: String): String =
        "https://www.bing.com/images/async?q=${pathEncode(asked(term, "game icon"))}&first=0&count=50&mmasync=1&adlt=strict&qft=+filterui:aspect-square"

    fun bingArtUrl(term: String): String =
        "https://www.bing.com/images/async?q=${pathEncode(asked(term, "game artwork"))}&first=0&count=50&mmasync=1&adlt=strict" +
            "&qft=+filterui:imagesize-large"

    fun duckIconTokenUrl(term: String): String = "https://duckduckgo.com/?q=${pathEncode(asked(term, "game icon"))}&iax=images&ia=images"

    fun duckIconUrl(term: String, token: String): String =
        "https://duckduckgo.com/i.js?l=us-en&o=json&p=1&f=,size:Large,,layout:Square,,&q=${pathEncode(asked(term, "game icon"))}&vqd=$token"

    /** Google Images for a game's art; [square]: the square pictures only. */
    fun googleIconUrl(term: String, square: Boolean): String =
        "https://www.google.com/search?tbm=isch&q=${pathEncode(asked(term, "game art", whole = false))}" + if (square) "&tbs=iar:s" else ""

    /** The least an icon's picture is, on its short side. */
    const val ICON_MIN = 360

    /** A picture an icon can be cut from: large enough, and not a banner. */
    fun goodIcon(width: Int, height: Int): Boolean = minOf(width, height) >= ICON_MIN && width.toFloat() / height in 0.5f..2.4f

    fun keepIcon(image: Image): Boolean = image.width <= 0 || image.height <= 0 || goodIcon(image.width, image.height)

    /** As wide as it is tall, or nearly: most likely made for an icon. (The engine's own filter for them does not always hold.) */
    fun square(image: Image): Boolean = image.width > 0 && image.height > 0 && image.width.toFloat() / image.height in 0.8f..1.25f

    private val BOXED = Regex("""\b(box|boxart|cover|case|cartridge|cart|label|sealed|ebay|manual)\b""", RegexOption.IGNORE_CASE)

    /**
     * The pictures of an icon's searches that are of the game, by the words of its name in their titles: first those with all of them, and
     * where there are only a few such, those with half of them after them ("Pokemon" alone finds every game of the series, and an engine
     * that finds nothing gives what it likes). Of either, those that say they are of a box come last, for an icon has a header of its own;
     * square ones come before the others, and then it goes by [rank].
     */
    fun rankIcons(images: List<Image>, term: String): List<Image> {
        val words = WORD.findAll(KIND.replace(plain(term), " ").lowercase()).map { it.value }.filter { it.length > 1 && it !in COMMON }.toSet()
        // (one that says nothing may be it)
        fun named(im: Image): Int {
            val title = WORD.findAll(plain(im.title).lowercase()).map { it.value }.toSet()
            return if (title.isEmpty()) (words.size + 1) / 2 else words.count { it in title }
        }
        val about = rank(images.distinctBy { it.url }, term).filter { named(it) * 2 >= words.size }
        val whole = about.filter { named(it) == words.size }
        return (if (whole.size >= ENOUGH) whole else about)
            .sortedWith(compareBy({ named(it) < words.size }, { BOXED.containsMatchIn(it.title) }, { !square(it) }))
    }

    /** From so many pictures with the game's whole name on, those with a part of it are left out. */
    private const val ENOUGH = 6

    /** A box's picture: from a near-square handheld box to a wide SNES one, big enough for a card. */
    fun goodBox(width: Int, height: Int): Boolean {
        if (minOf(width, height) < 360) return false
        val r = width.toFloat() / height
        return r in 0.55f..1.5f
    }

    fun keepBox(image: Image): Boolean = image.width <= 0 || image.height <= 0 || goodBox(image.width, image.height)

    private val WORD = Regex("""[\p{L}\p{N}]+""")
    private val COMMON = setOf("the", "of", "and", "a", "an", "version", "edition", "rom", "hack", "box", "art", "cover", "poster")

    /**
     * The results whose titles name the game first: each of the name's words a title has counts, the rarer among the
     * results the more (a hack's own word, "Boundless", is what tells its fan box art from the game it was made from,
     * whose words every result has), the engines' order kept within a tie.
     */
    fun rank(images: List<Image>, term: String): List<Image> {
        val words = WORD.findAll(plain(term).lowercase()).map { it.value }.filter { it !in COMMON }.toSet()
        if (words.isEmpty() || images.isEmpty()) return images
        val titles = images.map { im -> WORD.findAll(plain(im.title).lowercase()).map { it.value }.toSet() }
        val weight = words.associateWith { w ->
            val df = titles.count { w in it }
            if (df == 0) 0.0 else kotlin.math.ln((titles.size + 1).toDouble() / df)
        }
        fun score(i: Int) = words.sumOf { w -> if (w in titles[i]) weight.getValue(w) else 0.0 }
        return images.indices.sortedWith(compareByDescending<Int> { score(it) }.thenBy { it }).map { images[it] }
    }

    /** A picture link the player copied: Google's result links carry the picture's own address in imgurl. */
    fun linkFrom(text: String): String? {
        val t = text.trim()
        if (!t.startsWith("http")) return null
        Regex("""[?&]imgurl=([^&]+)""").find(t)?.let { return java.net.URLDecoder.decode(it.groupValues[1], "UTF-8") }
        return t.takeIf { !it.contains(' ') }
    }

    private val ANCHOR = Regex("""<a\b[^>]*\bclass="iusc[^"]*"[^>]*>""")
    private val M_ATTR = Regex("""\sm="([^"]*)"""")
    private val SIZE = Regex("""img_info[^>]*>\s*<span[^>]*>\s*(\d{2,5})\s*(?:×|x|X|&#215;|&times;)\s*(\d{2,5})""")

    /**
     * Bing's results page: each result is an anchor of class "iusc" whose m attribute is JSON (murl:
     * the image, turl: its thumbnail, t: its title); the size, when shown, is in the result's img_info,
     * after the anchor and before the next one.
     */
    fun parseBing(html: String): List<Image> {
        val tags = ANCHOR.findAll(html).toList()
        return tags.mapIndexedNotNull { i, tag ->
            val m = M_ATTR.find(tag.value)?.groupValues?.get(1) ?: return@mapIndexedNotNull null
            val json = runCatching { JSONObject(unescape(m)) }.getOrNull() ?: return@mapIndexedNotNull null
            val url = json.optString("murl").takeIf { it.startsWith("http") } ?: return@mapIndexedNotNull null
            val after = html.substring(tag.range.last + 1, if (i + 1 < tags.size) tags[i + 1].range.first else html.length)
            val size = SIZE.find(after)
            Image(
                url = url,
                thumb = json.optString("turl").takeIf { it.startsWith("http") } ?: url,
                title = unescape(json.optString("t")).trim(),
                width = size?.groupValues?.get(1)?.toIntOrNull() ?: 0,
                height = size?.groupValues?.get(2)?.toIntOrNull() ?: 0,
            )
        }
    }

    fun duckTokenUrl(term: String): String = "https://duckduckgo.com/?q=${pathEncode(query(term))}&iax=images&ia=images"

    /** DuckDuckGo's page carries the token its image answers need (vqd). */
    fun parseDuckToken(html: String): String? = Regex("""vqd=["']?([0-9-]{6,})""").find(html)?.groupValues?.get(1)

    fun duckUrl(term: String, token: String): String =
        "https://duckduckgo.com/i.js?l=us-en&o=json&p=1&f=,size:Large,,layout:Tall,,&q=${pathEncode(query(term))}&vqd=$token"

    /** DuckDuckGo's image answer: results of {image, thumbnail, title, width, height}. */
    fun parseDuck(body: String): List<Image> = runCatching {
        JSONObject(body).optJSONArray("results").objects().mapNotNull { o ->
            val url = o.optString("image").takeIf { it.startsWith("http") } ?: return@mapNotNull null
            Image(
                url = url,
                thumb = o.optString("thumbnail").takeIf { it.startsWith("http") } ?: url,
                title = o.optString("title").trim(),
                width = o.optInt("width", 0),
                height = o.optInt("height", 0),
            )
        }
    }.getOrDefault(emptyList())

    /** The few HTML entities an attribute's JSON carries. */
    fun unescape(text: String): String = text
        .replace("&quot;", "\"").replace("&#34;", "\"")
        .replace("&#39;", "'").replace("&apos;", "'")
        .replace("&lt;", "<").replace("&gt;", ">")
        .replace("&amp;", "&")
}

private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
