package com.nx.android.domain.recomp

/** What the file is: the game itself, its update or its add-on content, or something of the console's own. */
enum class N3dsKind { GAME, UPDATE, DLC, OTHER }

/**
 * What a 3DS game's file says of itself, read from its headers alone.
 *
 * @property titleId 16 hex digits in capitals; "" for a compressed file, whose title only unpacking it tells
 * @property encrypted its code is still locked with the console's keys
 */
data class N3dsFile(val titleId: String, val kind: N3dsKind, val encrypted: Boolean)

/** Reads the headers of the files a 3DS game comes in: a card's image (.3ds, .cci), an installable (.cia), and Azahar's compressed ones (.zcci, .zcia). */
object N3dsFiles {
    /** The files the 3DS engine builds from. */
    val EXTENSIONS = setOf("3ds", "cci", "cia", "zcci", "zcia")

    private const val UNIT = 0x200L
    private const val CIA_HEADER = 0x2020L

    fun buildable(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in EXTENSIONS

    /** @param read gives so many bytes from an offset on, or null when the file ends before */
    fun read(read: (Long, Int) -> ByteArray?): N3dsFile? {
        val head = read(0, 0x200) ?: return null
        return when {
            head.text(0x100, 4) == "NCSD" -> {
                val first = head.le32(0x120) * UNIT
                N3dsFile(id(head.le64(0x108)), kind(head.le64(0x108)), locked(read, first))
            }
            head.text(0, 4) == "Z3DS" -> N3dsFile("", N3dsKind.GAME, encrypted = false)
            head.le32(0) == CIA_HEADER -> cia(head, read)
            else -> null
        }
    }

    private fun cia(head: ByteArray, read: (Long, Int) -> ByteArray?): N3dsFile? {
        fun up(size: Long) = (size + 63) and 63L.inv()
        val ticket = up(CIA_HEADER) + up(head.le32(8))
        val tmd = ticket + up(head.le32(12))
        // the signature's kind says how long it is; the title's own header follows it
        val signature = when ((read(tmd, 4) ?: return null).be32(0)) {
            0x10003L, 0x10000L -> 0x240L
            0x10004L, 0x10001L -> 0x140L
            0x10005L, 0x10002L -> 0x80L
            else -> return null
        }
        val title = read(tmd + signature + 0x4C, 8)?.be64(0) ?: return null
        val content = tmd + up(head.le32(16))
        val plain = read(content + 0x100, 4)?.text(0, 4) == "NCCH"
        return N3dsFile(id(title), kind(title), !plain || locked(read, content))
    }

    /**
     * Whether the partition at [at] is locked: its flag says it is not, or - left by older tools that unlocked a game and did not
     * set the flag - its program's name reads as one.
     */
    private fun locked(read: (Long, Int) -> ByteArray?, at: Long): Boolean {
        val flags = read(at + 0x188, 8) ?: return true
        if (flags[7].toInt() and 4 != 0) return false
        val name = read(at + UNIT, 8) ?: return true
        val end = name.indexOfFirst { it.toInt() == 0 }.let { if (it < 0) name.size else it }
        return end == 0 || name.take(end).any { it !in 0x20..0x7E } || name.drop(end).any { it.toInt() != 0 }
    }

    private fun id(title: Long) = "%016X".format(title)

    private fun kind(title: Long) = when (title ushr 32) {
        0x00040000L -> N3dsKind.GAME
        0x0004000EL -> N3dsKind.UPDATE
        0x0004008CL -> N3dsKind.DLC
        else -> N3dsKind.OTHER
    }

    private fun ByteArray.text(at: Int, size: Int) = String(this, at, size, Charsets.ISO_8859_1)
    private fun ByteArray.byte(at: Int) = this[at].toLong() and 0xFF
    private fun ByteArray.le32(at: Int) = (3 downTo 0).fold(0L) { v, i -> v shl 8 or byte(at + i) }
    private fun ByteArray.le64(at: Int) = (7 downTo 0).fold(0L) { v, i -> v shl 8 or byte(at + i) }
    private fun ByteArray.be32(at: Int) = (0..3).fold(0L) { v, i -> v shl 8 or byte(at + i) }
    private fun ByteArray.be64(at: Int) = (0..7).fold(0L) { v, i -> v shl 8 or byte(at + i) }
}
