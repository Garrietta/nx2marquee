package com.nx.android.domain.discover

/** Why a source gave no list. */
enum class SourceError {
    /** The server or Premiumize refused the credentials. */
    AUTH,

    /** The server answered with a page that is neither a directory listing nor a JSON file list. */
    NOT_A_LISTING,

    /** The server answered with an HTTP error. */
    HTTP,

    /** The source could not be reached. */
    NETWORK,
}

/**
 * How one source did on the last refresh: how many dumps it listed, or why it listed none.
 *
 * @property files the dumps (and zips) it listed - matched to a game or not
 * @property magnets the magnet links it listed, which the app leaves alone
 */
data class SourceStatus(
    val sourceId: String,
    val kind: SourceKind,
    val name: String,
    val files: Int,
    val magnets: Int = 0,
    val error: SourceError? = null,
    val detail: String = "",
)

/**
 * The names the downloads are written under.
 *
 * A game's files go into one folder of their own - the base game, its update and its DLC side by
 * side - because that is where the porter looks for them: it reads the updates and the DLC that sit
 * next to the base game it is given (porter/phone_cli.py, `inspect`).
 */
object DiscoverFiles {

    private val FORBIDDEN = Regex("""[\\/:*?"<>|\u0000-\u001F]""")
    private val SPACES = Regex("""\s+""")
    private val SPACE_BEFORE_EXTENSION = Regex("""\s+\.(?=[A-Za-z0-9]{1,5}$)""")

    /**
     * A file the sources keep: a Switch dump or a zip (what the porter reads), or another system's game
     * file or archive (what a port reads: Marquee's extensions, [com.nx.android.domain.ports.ALL_GAME_EXTENSIONS],
     * and .7z / .rar). Either the name or the URL may carry the extension.
     */
    fun keeps(name: String, url: String = ""): Boolean =
        listOf(name, url).any { side ->
            val ext = SwitchTitles.extensionOf(side)
            ext.isNotEmpty() && (
                ext in SwitchTitles.GAME_EXTENSIONS || ext in SwitchTitles.ARCHIVE_EXTENSIONS ||
                    ext in com.nx.android.domain.ports.ALL_GAME_EXTENSIONS ||
                    com.nx.android.domain.ports.isArchiveExtension(ext)
                )
        }

    /** A file or folder name every storage the phone may have accepts (FAT and exFAT included). */
    fun safeName(raw: String, fallback: String = "file"): String {
        val cleaned = raw.substringAfterLast('/').substringAfterLast('\\')
            .replace(FORBIDDEN, " ")
            .replace(SPACES, " ")
            .replace(SPACE_BEFORE_EXTENSION, ".")
            .trim()
            .trimEnd('.')
            .trim()
        return cleaned.ifEmpty { fallback }.take(MAX_NAME)
    }

    /** The folder of a game's downloads: "Celeste [01002B30028F6000]". */
    fun gameFolderName(game: CatalogGame): String =
        safeName("${game.name.take(MAX_NAME - 20)} [${game.titleId}]", game.titleId)

    /**
     * The dumps inside a zip, by their entry names: only the formats the porter reads, and only the
     * entry's own name - a folder in the zip, or a path that climbs out of it, is not followed.
     */
    fun dumpsInZip(entryNames: List<String>): List<Pair<String, String>> =
        entryNames
            .filterNot { it.endsWith("/") }
            .filter { SwitchTitles.extensionOf(it) in SwitchTitles.GAME_EXTENSIONS }
            .map { it to safeName(it) }
            .distinctBy { it.second.lowercase() }

    /** The longest name written (most file systems take 255 bytes; a few non-ASCII letters take more). */
    private const val MAX_NAME = 180
}
