package com.nx.android.domain.look

import java.text.Normalizer

/**
 * Finding a game's box scan by its name. The scans (libretro-thumbnails) are named like the No-Intro and Redump lists:
 * "Legend of Zelda, The - Ocarina of Time (USA)". [key] brings such a name and a title of ours to the same words.
 */
object BoxNames {
    private val TAGS = Regex("""\([^)]*\)|\[[^\]]*\]""")
    private val MARKS = Regex("""\p{M}+""")
    private val ARTICLE_LAST = Regex("""^(.*?), (the|a|an)\b(.*)$""")
    private val NOT_WORD = Regex("""[^\p{L}\p{N}]+""")

    /** Words one of the two writes and the other leaves out ("Mario & Luigi" is "Mario _ Luigi" there). */
    private val LOOSE = setOf("and", "version")

    fun key(name: String): String {
        val bare = TAGS.replace(name.replace("\u2122", "").replace("\u00AE", ""), " ")
        var n = MARKS.replace(Normalizer.normalize(bare, Normalizer.Form.NFKD), "").lowercase().trim()
        ARTICLE_LAST.find(n)?.let { m -> n = "${m.groupValues[2]} ${m.groupValues[1]}${m.groupValues[3]}" }
        val words = NOT_WORD.replace(n.replace("'", "").replace("\u2019", ""), " ").trim().split(' ').filter { it.isNotEmpty() }
        val rest = if (words.size > 1 && words[0] in setOf("the", "a", "an")) words.drop(1) else words
        return rest.filter { it !in LOOSE }.joinToString(" ")
    }

    /** The scans' folder for a system, by the app's id for it; null when there are none. */
    fun folder(id: String): String? = FOLDERS[id]

    private val FOLDERS = mapOf(
        "nes" to "Nintendo - Nintendo Entertainment System", "snes" to "Nintendo - Super Nintendo Entertainment System",
        "n64" to "Nintendo - Nintendo 64", "nds" to "Nintendo - Nintendo DS", "3ds" to "Nintendo - Nintendo 3DS",
        "gba" to "Nintendo - Game Boy Advance", "gb" to "Nintendo - Game Boy", "gbc" to "Nintendo - Game Boy Color",
        "vb" to "Nintendo - Virtual Boy", "gc" to "Nintendo - GameCube", "wii" to "Nintendo - Wii", "wiiu" to "Nintendo - Wii U",
        "pokemini" to "Nintendo - Pokemon Mini", "fds" to "Nintendo - Family Computer Disk System",
        "psx" to "Sony - PlayStation", "ps2" to "Sony - PlayStation 2", "ps3" to "Sony - PlayStation 3",
        "psp" to "Sony - PlayStation Portable", "vita" to "Sony - PlayStation Vita",
        "md" to "Sega - Mega Drive - Genesis", "sms" to "Sega - Master System - Mark III", "gg" to "Sega - Game Gear",
        "saturn" to "Sega - Saturn", "dc" to "Sega - Dreamcast", "segacd" to "Sega - Mega-CD - Sega CD", "32x" to "Sega - 32X",
        "xbox" to "Microsoft - Xbox", "xbox360" to "Microsoft - Xbox 360",
    )
    val SYSTEMS: Set<String> get() = FOLDERS.keys
}
