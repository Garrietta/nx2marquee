package com.nx.android.domain.catalog

import java.net.URLEncoder

/** Path-safe percent encoding (a space is %20, not +). */
internal fun pathEncode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

/**
 * libretro-thumbnails: box art by system and No-Intro name, no key. Asked for on GitHub, where each system's collection is a
 * repository of its own (github.com/libretro-thumbnails): the project's own server, thumbnails.libretro.com, had stopped
 * giving them out (404 for every picture, December 2026).
 * The characters the server cannot hold in a file name (ampersand, asterisk, slash, colon, backtick,
 * angle brackets, question mark, backslash, bar, double quote) are underscores there (NX Redux's rule).
 */
object LibretroThumbnails {
    const val BASE = "https://raw.githubusercontent.com/libretro-thumbnails"

    fun safeName(name: String): String = buildString { for (c in name) append(if (c in "&*/:`<>?\\|\"") '_' else c) }

    /** The names to try for a file: its own (a No-Intro set matches as it is), then the title with each common region. */
    fun names(fileName: String): List<String> {
        val base = fileName.substringBeforeLast('.')
        val title = GameSystems.displayName(fileName)
        return (listOf(base) + listOf("USA", "World", "Europe", "Japan").map { "$title ($it)" } + title).distinct()
    }

    fun boxUrl(system: String, name: String): String =
        "$BASE/${pathEncode(system.replace(' ', '_'))}/master/Named_Boxarts/${pathEncode(safeName(name))}.png"
}
