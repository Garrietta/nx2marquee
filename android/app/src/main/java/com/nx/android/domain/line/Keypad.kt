package com.nx.android.domain.line

import java.text.Normalizer

/**
 * Finding a game on twelve keys. A key is three or four letters, as on a phone; what was pressed is matched to where a word of the
 * title begins, or to the title's initials, so three presses are enough for almost any library. The keys that would find nothing
 * are known ([next]), so the pad can put them out.
 */
class Keypad<T>(items: List<T>, title: (T) -> String, private val rank: (T) -> Int = { 0 }) {

    private class Entry<T>(val item: T, val title: String, val words: List<String>, val initials: String)

    private val entries: List<Entry<T>> = items.map { item ->
        val words = codes(title(item))
        Entry(item, title(item).lowercase(), words, words.joinToString("") { it.take(1) })
    }

    /** The games [typed] finds, the best first: the title's start, then a later word's, then the initials; then by [rank], then by name. */
    fun find(typed: String): List<T> = entries.mapNotNull { e -> score(e, typed)?.let { it to e } }
        .sortedWith(compareBy({ it.first }, { rank(it.second.item) }, { it.second.title })).map { it.second.item }

    /** The keys that still find something after [typed]. */
    fun next(typed: String): Set<Char> {
        val out = HashSet<Char>()
        for (e in entries) {
            for (i in e.words.indices) after(e.words, i, typed)?.let(out::add)
            if (e.initials.length > typed.length && e.initials.startsWith(typed)) out += e.initials[typed.length]
            if (out.size == 10) break
        }
        return out
    }

    private fun score(e: Entry<T>, typed: String): Int? {
        if (typed.isEmpty()) return 0
        for (i in e.words.indices) if (starts(e.words, i, typed)) return if (i == 0) 0 else 1
        return if (e.initials.startsWith(typed)) 2 else null
    }

    companion object {
        private val KEYS = listOf("abc", "def", "ghi", "jkl", "mno", "pqrs", "tuv", "wxyz")

        /** The letters on [key] ('2'..'9'), "" for the others. */
        fun letters(key: Char): String = KEYS.getOrNull(key - '2').orEmpty()

        /** The key a letter or a digit is on (0 and 1 share the one without letters); null for anything else. */
        fun keyOf(c: Char): Char? = when (val low = c.lowercaseChar()) {
            '0', '1' -> '1'
            in '2'..'9' -> low
            in 'a'..'z' -> '2' + KEYS.indexOfFirst { low in it }
            else -> null
        }

        private val MARKS = Regex("\\p{Mn}+")
        private val BREAKS = Regex("[\\s\\-_:/.,!?&+()\\[\\]]+")

        /** A title's words, each as the keys that spell it: accents and signs do not count. */
        fun codes(title: String): List<String> = MARKS.replace(Normalizer.normalize(title, Normalizer.Form.NFD), "").split(BREAKS)
            .map { w -> w.mapNotNull(::keyOf).joinToString("") }.filter { it.isNotEmpty() }

        /** Whether the words from the one at [from], run together, start with [typed]. */
        private fun starts(words: List<String>, from: Int, typed: String): Boolean {
            var at = 0
            for (i in from until words.size) {
                val w = words[i]
                val n = minOf(w.length, typed.length - at)
                if (!typed.regionMatches(at, w, 0, n)) return false
                at += n
                if (at == typed.length) return true
            }
            return false
        }

        /** The key that comes after [typed] in the words from the one at [from], when they start with it. */
        private fun after(words: List<String>, from: Int, typed: String): Char? {
            if (typed.isNotEmpty() && !starts(words, from, typed)) return null
            var left = typed.length
            for (i in from until words.size) {
                if (left < words[i].length) return words[i][left]
                left -= words[i].length
            }
            return null
        }
    }
}
