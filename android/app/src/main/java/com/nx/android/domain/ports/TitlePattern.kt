package com.nx.android.domain.ports

/**
 * What the name of a file looks like that holds a game of a given title, as a pattern for [Port.fileNameRegex]: names of dumps put the
 * article last, drop colons and apostrophes, and carry the region, the languages and an ID in brackets or in front.
 */
internal object TitlePattern {
    private val WORD = Regex("[\\p{L}\\p{N}]+(?:['\u2019]\\p{L}+)?")
    private val SMALL = setOf("the", "a", "an", "and", "for", "nintendo", "s")
    private val NUMBER = Regex("^\\d{1,2}(?!\\d)")

    /** A title's words, without the ones a file's name leaves out. */
    fun words(title: String): Set<String> = WORD.findAll(title.lowercase()).map { it.value }.filterTo(LinkedHashSet()) { it !in SMALL }

    /**
     * Every word of [title], in any order. Before the brackets there is neither a word that makes it another game of the same list
     * ([others], [words] of each: "Pokémon Ultra Sun" is not "Pokémon Sun") nor a number the title does not have ("Yo-kai Watch 3" is not
     * "Yo-kai Watch"); and it is the game itself, not an update of it.
     */
    fun of(title: String, others: List<Set<String>> = emptyList()): String {
        val own = words(title)
        val foreign = others.filter { it.size > own.size && it.containsAll(own) }.flatten().toSet() - own
        val numbers = own.mapNotNull { NUMBER.find(it)?.value }.distinct()
        return buildString {
            append("^(?!.*\\b(?:update|dlc|patch|demo)\\b)")
            if (foreign.isNotEmpty()) append("(?![^(\\[]*\\b(?:").append(foreign.joinToString("|", transform = ::word)).append(")\\b)")
            append("(?![^(\\[]*\\b")
            if (numbers.isNotEmpty()) append("(?!(?:").append(numbers.joinToString("|")).append(")\\b)")
            append("\\d{1,2}\\b)")
            for (each in own) append("(?=.*\\b").append(word(each)).append("\\b)")
        }
    }

    /** One word as files have it: with or without its apostrophe and its accent. */
    private fun word(word: String): String = buildString {
        for (c in word) when (c) {
            '\'', '\u2019' -> append(".?")
            '\u00e9' -> append("(?:e\u0301?|\u00e9)")
            else -> append(c)
        }
    }
}
