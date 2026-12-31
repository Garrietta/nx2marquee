package com.nx.android.domain.discover

import org.json.JSONObject

/**
 * The wide art Nintendo's own store shows for a Switch game, found through Nintendo of Europe's public game search
 * (no key): its records carry the game's title ID, so the art is the game's own, not a guess by name.
 */
object EshopArt {

    private const val SEARCH = "https://searching.nintendo-europe.com/en/select"

    /** How many games one question asks about (the title IDs go in the address). */
    const val BATCH = 40

    /** The question for [titleIds]: only the records of a game itself (a game's DLC carry its title ID too). */
    fun searchUrl(titleIds: List<String>): String {
        val ids = titleIds.joinToString("%20OR%20") { it.lowercase() }
        return "$SEARCH?q=*:*&fq=type:GAME&fq=application_id_s:($ids)&rows=${titleIds.size * 3}&start=0&wt=json" +
            "&fl=title,image_url_h2x1_s,application_id_s"
    }

    /** The art's address by title ID (upper case, as the catalog writes them); null when the text is no answer. */
    fun parse(body: String): Map<String, String>? = runCatching {
        val docs = JSONObject(body).getJSONObject("response").getJSONArray("docs")
        val out = LinkedHashMap<String, String>()
        for (i in 0 until docs.length()) {
            val o = docs.optJSONObject(i) ?: continue
            val id = o.optString("application_id_s").uppercase()
            val url = o.optString("image_url_h2x1_s").let { if (it.startsWith("//")) "https:$it" else it }
            if (id.length == 16 && url.startsWith("https://")) out.putIfAbsent(id, url)
        }
        out
    }.getOrNull()

    /** The question for one game's square picture: the one its icon on the console is. */
    fun squareUrl(titleId: String): String =
        "$SEARCH?q=*:*&fq=type:GAME&fq=application_id_s:(${titleId.lowercase()})&rows=3&start=0&wt=json&fl=title,image_url_sq_s,application_id_s"

    /** That picture's address; null when the answer has none for [titleId]. */
    fun parseSquare(body: String, titleId: String): String? = runCatching {
        val docs = JSONObject(body).getJSONObject("response").getJSONArray("docs")
        (0 until docs.length()).mapNotNull { docs.optJSONObject(it) }
            .filter { it.optString("application_id_s").equals(titleId, ignoreCase = true) }
            .firstNotNullOfOrNull { o ->
                o.optString("image_url_sq_s").let { if (it.startsWith("//")) "https:$it" else it }.takeIf { it.startsWith("https://") }
            }
    }.getOrNull()

    /** The addresses to try for a picture, the larger copy first (the search gives the 500 pixel one). */
    fun sizes(url: String): List<String> = listOf(url.replace("_image500w.", "_image1280w."), url).distinct()
}
