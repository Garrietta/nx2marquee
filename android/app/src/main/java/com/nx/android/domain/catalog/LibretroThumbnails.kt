package com.nx.android.domain.catalog

import java.net.URLEncoder

/** Path-safe percent encoding (a space is %20, not +). */
internal fun pathEncode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

/**
 * libretro-thumbnails (https://thumbnails.libretro.com): box art by system and No-Intro name, no key.
 * The characters the server cannot hold in a file name (ampersand, asterisk, slash, colon, backtick,
 * angle brackets, question mark, backslash, bar, double quote) are underscores there (NX Redux's rule).
 */
object LibretroThumbnails {
    const val BASE = "https://thumbnails.libretro.com"

    fun safeName(name: String): String = buildString { for (c in name) append(if (c in "&*/:`<>?\\|\"") '_' else c) }

    /** The names to try for a file: its own (a No-Intro set matches as it is), then the title with each common region. */
    fun names(fileName: String): List<String> {
        val base = fileName.substringBeforeLast('.')
        val title = GameSystems.displayName(fileName)
        return (listOf(base) + listOf("USA", "World", "Europe", "Japan").map { "$title ($it)" } + title).distinct()
    }

    fun boxUrl(system: String, name: String): String =
        "$BASE/${pathEncode(system)}/Named_Boxarts/${pathEncode(safeName(name))}.png"
}
