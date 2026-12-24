package com.nx.android.domain.recomp

/** How far the Switch 2 engine's makers got with a game. */
enum class Swap2State(val word: String) { PLAYS("plays"), EARLY("early"), UNTRIED("untried") }

/**
 * A game the Switch 2 engine can prepare (swap2/gen/assets/swap2/games.tsv).
 *
 * @property dump the version of the game its dump must be of, as the engine's makers write it; "" when they name none
 * @property note what they saw of the game, [frames] the frame rate they measured, both in their own words
 */
data class Swap2Game(
    val titleId: String,
    val name: String,
    val state: Swap2State,
    val dump: String = "",
    val note: String = "",
    val frames: String = "",
)

object Swap2Games {
    /** The library's system for these games. */
    const val SYSTEM = "switch2"

    /** Whether the engine reads a file of this name: a whole game in one file, decrypted. */
    fun reads(name: String): Boolean = name.endsWith(".nup", ignoreCase = true)

    fun parse(text: String): List<Swap2Game> = text.lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }.mapNotNull { line ->
        val cells = line.split('\t')
        val state = Swap2State.entries.firstOrNull { it.word == cells.getOrNull(2) } ?: return@mapNotNull null
        Swap2Game(cells[0], cells[1], state, cells.getOrNull(3).orEmpty(), cells.getOrNull(4).orEmpty(), cells.getOrNull(5).orEmpty())
    }.toList()

    fun find(games: List<Swap2Game>, titleId: String): Swap2Game? = games.firstOrNull { it.titleId.equals(titleId, ignoreCase = true) }
}
