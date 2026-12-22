package com.nx.android.domain.discover

import java.text.Normalizer

/** What a Switch dump holds, as its title ID tells. */
enum class ContentKind { BASE, UPDATE, DLC }

/**
 * The Switch's title IDs and the words of a game's title, as file names carry them.
 *
 * A dump's file name usually carries the title ID in brackets ("Celeste [01002B30028F6000][v0].nsp"):
 * that is the strong match. The base game's ID is aligned to 0x2000; its update is the same ID with
 * 0x800 set, and its DLC count up from the ID plus 0x1000 - so clearing the low 13 bits of any of
 * them gives the base game's ID, the key the catalog uses.
 *
 * A file name without an ID is matched by its title's words: the same cleaning on both sides
 * (extension, bracketed and parenthesized tags, accents, case), then the shared words have to
 * explain the file's title (the rule is the one Marquee's matcher settled on, with the numbers kept:
 * "Bayonetta 2" must not be "Bayonetta 3").
 */
object SwitchTitles {

    /** The dump formats the porter reads (domain/GameTypes.kt's GAME_FILE_EXTENSIONS). */
    val GAME_EXTENSIONS = setOf("nsp", "nsz", "xci", "xcz")

    /** The one archive the app opens itself: a .zip that holds a dump is unpacked after the download. */
    val ARCHIVE_EXTENSIONS = setOf("zip")

    private val TITLE_ID = Regex("""(?i)(?<![0-9a-f])(01[0-9a-f]{14})(?![0-9a-f])""")
    private val VERSION = Regex("""(?i)\[v(\d+)]""")
    private val TAGS = Regex("""\([^)]*\)|\[[^]]*]|\{[^}]*\}""")
    private val ACCENTS = Regex("""\p{Mn}+""")
    private val NON_ALNUM = Regex("""[^a-z0-9]+""")
    private val ROMAN = Regex("""^(?:i{1,3}|iv|v|vi{1,3}|ix|x|xi{1,3})$""")

    /** Words that say nothing about which game it is. */
    private val STOPWORDS = setOf("the", "and", "for", "with", "of", "a", "an", "to", "in", "on")

    /** Words dumps carry beside the title: formats, regions, the kind of content. */
    private val NOISE = setOf(
        "nsw", "switch", "nintendo", "eshop", "nsp", "nsz", "xci", "xcz", "zip",
        "update", "upd", "dlc", "base", "patch",
        "usa", "eur", "eu", "jpn", "jp", "jap", "asia", "kor", "chn", "world", "multi", "en", "eng",
    )

    /** The extension of a name (lower case, no dot), or "" when it has none that looks like one. */
    fun extensionOf(name: String): String {
        val tail = name.substringAfterLast('/').substringBefore('?')
        val dot = tail.lastIndexOf('.')
        if (dot < 0) return ""
        val ext = tail.substring(dot + 1).lowercase()
        return if (ext.length in 1..5 && ext.all { it.isLetterOrDigit() }) ext else ""
    }

    /** The title IDs a name carries, upper case, in the order they appear. */
    fun titleIdsIn(name: String): List<String> =
        TITLE_ID.findAll(name).map { it.groupValues[1].uppercase() }.distinct().toList()

    /** The base game's title ID for any ID of the game (its update's, a DLC's). */
    fun baseOf(titleId: String): String {
        val id = titleId.toULongOrNull(16) ?: return titleId.uppercase()
        return "%016X".format((id and 0x1FFFuL.inv()).toLong())
    }

    /** What a title ID is: the base game, its update, or a DLC. */
    fun kindOf(titleId: String): ContentKind {
        val id = titleId.toULongOrNull(16) ?: return ContentKind.BASE
        val low = id and 0x1FFFuL
        return when {
            low == 0uL -> ContentKind.BASE
            low == 0x800uL -> ContentKind.UPDATE
            else -> ContentKind.DLC
        }
    }

    /**
     * What a name without a title ID says it is: an update or a DLC when the name says so, the base
     * game otherwise.
     */
    fun kindByName(name: String): ContentKind {
        val words = fold(name).split(NON_ALNUM).toSet()
        return when {
            "dlc" in words || "addon" in words -> ContentKind.DLC
            "update" in words || "upd" in words || "patch" in words -> ContentKind.UPDATE
            else -> ContentKind.BASE
        }
    }

    /** The version tag ("[v65536]"), or null. */
    fun versionIn(name: String): Long? = VERSION.find(name)?.groupValues?.get(1)?.toLongOrNull()

    /**
     * The significant words of a title or a file name: the path and the extension go, the tags in
     * brackets and parentheses go, accents fold, then the words that say which game it is stay -
     * numbers and roman numerals included ("2", "iii"), the stopwords and the dump noise out.
     */
    fun titleWords(title: String): Set<String> {
        var t = title.substringAfterLast('/').substringAfterLast('\\')
        val ext = extensionOf(t)
        if (ext.isNotEmpty() && (ext in GAME_EXTENSIONS || ext in ARCHIVE_EXTENSIONS)) {
            t = t.substring(0, t.length - ext.length - 1)
        }
        t = t.replace(TAGS, " ")
        return fold(t).split(NON_ALNUM)
            .filter { it.isNotEmpty() }
            .filter { it.length >= 3 || it.any(Char::isDigit) || ROMAN.matches(it) }
            .filter { it !in STOPWORDS && it !in NOISE }
            .filterNot { it.length == 16 && it.startsWith("01") && it.all { c -> c.isDigit() || c in 'a'..'f' } }
            .toSet()
    }

    private val TAG_TEXT = Regex("""\(([^)]*)\)|\[([^]]*)]""")

    /**
     * The words inside a name's parenthesized and bracketed tags ("(USA)", "(Asian release)"),
     * folded; "release" and "version" say nothing and are left out.
     */
    fun tagWords(name: String): Set<String> =
        TAG_TEXT.findAll(name)
            .flatMap { m -> fold(m.groupValues[1] + " " + m.groupValues[2]).split(NON_ALNUM).asSequence() }
            .filter { it.length >= 2 && it != "release" && it != "version" && it != "edition" }
            .map { if (it == "asian") "asia" else if (it == "japanese") "japan" else it }
            .toSet()

    /** Whether [name] holds what the player typed, whatever its case and accents: "pokemon x" finds "Pokémon X". */
    fun found(name: String, typed: String): Boolean {
        val q = typed.trim()
        if (q.isEmpty() || name.contains(q, ignoreCase = true)) return true
        val folded = fold(q)
        return folded.isNotEmpty() && fold(name).contains(folded)
    }

    /** Accents folded and lower case: "Pokémon" and "pokemon" are one word. */
    fun fold(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(ACCENTS, "").lowercase()

    /**
     * How close a file's title is to a game's: the share of the smaller title its words explain
     * (the overlap coefficient). 1.0 when one title's words are all in the other.
     */
    fun similarity(file: Set<String>, game: Set<String>): Double {
        if (file.isEmpty() || game.isEmpty()) return 0.0
        return file.intersect(game).size.toDouble() / minOf(file.size, game.size)
    }

    /**
     * The guard on a name match: one shared word is not enough ("Hero" is in many titles). Two
     * shared words do, or all of the game's words being in the file's.
     */
    fun passesGuard(file: Set<String>, game: Set<String>): Boolean {
        if (game.isEmpty()) return false
        if (file.intersect(game).size >= 2) return true
        return file.containsAll(game)
    }

    /** The share of both titles together that is shared: ranks the candidates of one file. */
    fun jaccard(file: Set<String>, game: Set<String>): Double {
        val union = (file + game).size
        return if (union == 0) 0.0 else file.intersect(game).size.toDouble() / union
    }
}
