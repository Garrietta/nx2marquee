package com.nx.android.domain.recomp

import com.nx.android.domain.ports.normalizeForTokens

/** How far testers got with a game on the 3DS engine, in its own list's words. */
enum class PocketStatus(val word: String) {
    GOOD("Plays well"), PLAYABLE("Playable"), SLOW("Slow"), STARTS("Starts"), BROKEN("Broken")
}

/** A game of the 3DS engine's compatibility list (pocket/gen/assets/pocket/games.tsv). [note] is the testers' own. */
data class PocketGame(val name: String, val status: PocketStatus, val titleIds: List<String> = emptyList(), val note: String = "")

object PocketGames {
    fun parse(text: String): List<PocketGame> = text.lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }.mapNotNull { line ->
        val cells = line.split('\t')
        val status = PocketStatus.entries.firstOrNull { it.word == cells.getOrNull(1) } ?: return@mapNotNull null
        PocketGame(cells[0], status, cells.getOrNull(2).orEmpty().split(',').filter { it.isNotBlank() }, cells.getOrNull(3).orEmpty())
    }.toList()

    /** The list's entry for a game by its title ID, or by its name when the list has no ID for it; null when nobody has tried it. */
    fun find(games: List<PocketGame>, titleId: String, name: String): PocketGame? {
        if (titleId.isNotEmpty()) games.firstOrNull { titleId in it.titleIds }?.let { return it }
        val words = words(name)
        return if (words.isEmpty()) null else games.firstOrNull { words(it.name) == words }
    }

    /** A title's words without the ones a file's name drops or turns round: "Legend of Zelda, The - Majora's Mask 3D" is the list's "The Legend of Zelda: Majora's Mask 3D". */
    private fun words(title: String): Set<String> =
        normalizeForTokens(title.replace("'", "").replace("\u2019", "")).split(SPLIT).filterTo(HashSet()) { it.isNotEmpty() && it !in SMALL }

    private val SPLIT = Regex("[^a-z0-9]+")
    private val SMALL = setOf("the", "a", "an", "and")
}
