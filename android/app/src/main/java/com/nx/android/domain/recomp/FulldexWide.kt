package com.nx.android.domain.recomp

import java.util.zip.CRC32

/**
 * What Fulldex's widescreen for one GBA game needs of a cartridge (fulldex/gen/assets/fulldex/gba-wide.txt).
 *
 * @property name the game it was made for, or the ROM hack
 * @property hack it was made for a ROM hack
 */
class FulldexWide(val name: String, val hack: Boolean, val parts: List<Part>) {
    /** The [size] bytes at [at]: as the game has them, by their [crc], or nobody's. */
    class Part(val kind: Kind, val at: Int, val size: Int, val crc: Int)

    enum class Kind {
        /** Code the widescreen is put over. */
        SAME,

        /** Code it calls where it is. */
        CALL,

        /** The room it is written into. */
        FREE,
    }
}

/** How a GBA cartridge and Fulldex get along. */
enum class FulldexFit {
    /** A game as it was sold, or a hack Fulldex has a widescreen of its own for. */
    MADE,

    /** A hack of a game that left alone what the game's widescreen needs: it may play, and nobody has tried. */
    MAYBE,

    /** Code of its own where the widescreen goes. */
    NONE,
}

/**
 * Which GBA cartridges Fulldex plays. A ROM hack says it is the game it was made from, whatever became of that game's code, and
 * Fulldex puts the game's widescreen on many a hack it does not fit. One such hack was a white screen and nothing else. So the
 * cartridge itself is asked, in the places the widescreen needs.
 *
 * @property known the SHA-1 of every game Fulldex knows by its whole file
 */
class FulldexWides(val known: Set<String>, val wides: List<FulldexWide>) {
    /**
     * How this cartridge gets along. [read] gives its bytes from a place on: as many as asked for, fewer at its end; [sha1] is of all
     * of it, and asked for only when it matters.
     */
    fun fit(read: (at: Int, size: Int) -> ByteArray, sha1: () -> String): FulldexFit {
        val wide = of(read) ?: return FulldexFit.NONE
        return if (wide.hack || sha1() in known) FulldexFit.MADE else FulldexFit.MAYBE
    }

    /** The widescreen that fits a cartridge, or null. */
    fun of(read: (at: Int, size: Int) -> ByteArray): FulldexWide? =
        wides.firstOrNull { wide -> wide.parts.isNotEmpty() && wide.parts.all { has(it, read) } } ?: wides.firstOrNull { nearly(it, read) }

    private fun has(part: FulldexWide.Part, read: (Int, Int) -> ByteArray): Boolean {
        val bytes = read(part.at, part.size)
        // (past a smaller cartridge's end is room as well)
        if (part.kind == FulldexWide.Kind.FREE) return bytes.all { it == 0xFF.toByte() }
        return bytes.size == part.size && CRC32().apply { update(bytes) }.value.toInt() == part.crc
    }

    /**
     * Monomyth takes much from the copy of Emerald it is put on, so that one made from another copy differs in a few places and plays
     * all the same: three quarters are enough, as they are for Fulldex. Of any other game that would be a hack with code of its own
     * where the widescreen goes.
     */
    private fun nearly(wide: FulldexWide, read: (Int, Int) -> ByteArray): Boolean {
        if (!wide.name.startsWith("monomyth")) return false
        val (code, rest) = wide.parts.partition { it.kind == FulldexWide.Kind.SAME }
        return code.size >= 4 && rest.all { has(it, read) } && code.count { has(it, read) } * 4 >= code.size * 3
    }

    companion object {
        val NONE = FulldexWides(emptySet(), emptyList())

        /** [NONE] when a line cannot be read: a hack must not pass for a game because half of what it lacks is not looked at. */
        fun parse(text: String): FulldexWides {
            val known = HashSet<String>()
            val wides = ArrayList<FulldexWide>()
            var parts = ArrayList<FulldexWide.Part>()
            for (line in text.lineSequence()) {
                if (line.isBlank() || line.startsWith("#")) continue
                val cells = line.trim().split(' ')
                if (cells[0] == "known") {
                    known += cells.getOrNull(1) ?: return NONE
                    continue
                }
                if (line.startsWith("[")) {
                    parts = ArrayList()
                    wides += FulldexWide(cells[0].removeSurrounding("[", "]"), hack = "hack" in cells, parts)
                    continue
                }
                val kind = FulldexWide.Kind.entries.firstOrNull { it.name.equals(cells[0], ignoreCase = true) } ?: return NONE
                val numbers = cells.drop(1).map { it.toLongOrNull(16)?.toInt() ?: return NONE }
                if (numbers.size < if (kind == FulldexWide.Kind.FREE) 2 else 3) return NONE
                parts += FulldexWide.Part(kind, numbers[0], numbers[1], numbers.getOrElse(2) { 0 })
            }
            return FulldexWides(known, wides)
        }
    }
}
