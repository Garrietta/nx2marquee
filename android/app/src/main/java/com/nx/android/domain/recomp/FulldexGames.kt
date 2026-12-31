package com.nx.android.domain.recomp

/** How a game runs in Fulldex, as its own list has it. */
enum class FulldexState { WELL, BETA, EXPERIMENTAL }

/**
 * A DS or GBA game Fulldex shows on one wide screen (fulldex/gen/assets/fulldex/games.tsv).
 *
 * @property code the cartridge's game code; its first three letters for a GBA game, whatever its language
 * @property save the file it keeps the game's progress in; a GBA hack's or another language's it names itself
 * @property hack a ROM hack of the game nobody has tried in it ([FulldexFit.MAYBE])
 */
data class FulldexGame(
    val systemId: String, val code: String, val name: String, val save: String, val state: FulldexState, val hack: Boolean = false,
)

object FulldexGames {
    /** The files it opens, by system. */
    val EXTENSIONS = mapOf("nds" to "nds", "gba" to "gba")

    /** How much of a game's file says which game it is. */
    const val HEADER = 0xB0

    fun parse(text: String): List<FulldexGame> = text.lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }.mapNotNull { line ->
        val cells = line.split('\t')
        if (cells.size < 4) return@mapNotNull null
        val state = when (cells.getOrNull(4).orEmpty()) {
            "" -> FulldexState.WELL
            "beta" -> FulldexState.BETA
            else -> FulldexState.EXPERIMENTAL
        }
        FulldexGame(cells[0], cells[1], cells[2], cells[3], state)
    }.toList()

    /** The game code in the first [HEADER] bytes of a cartridge's image; null when there is none. */
    fun code(systemId: String, header: ByteArray): String? {
        val at = when (systemId) {
            "nds" -> 0x0C
            "gba" -> 0xAC
            else -> return null
        }
        if (header.size < at + 4) return null
        return String(header, at, 4, Charsets.ISO_8859_1).takeIf { code -> code.all { it in 'A'..'Z' || it in '0'..'9' } }
    }

    /** The game of that code; a ROM hack keeps the code of the game it was made from ([FulldexWides] says whether a GBA one plays). */
    fun find(games: List<FulldexGame>, systemId: String, code: String): FulldexGame? =
        games.firstOrNull { it.systemId == systemId && if (systemId == "gba") code.startsWith(it.code) else code == it.code }
}
