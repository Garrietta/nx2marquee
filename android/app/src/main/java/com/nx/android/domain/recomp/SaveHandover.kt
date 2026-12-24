package com.nx.android.domain.recomp

/**
 * One game's progress taken from the program it was made in to another one. What a cartridge saves is its chip's bytes in both; some
 * programs write a few bytes of their own behind them (the clock's), which stay with the file they are in.
 */
object SaveHandover {
    /** More than this behind the chip's bytes is another kind of file. */
    private const val TAIL = 1024

    /** The size of the chip a save of [size] bytes is of: a power of two, as they all are. Null when it is no such file. */
    fun chip(size: Int): Int? = Integer.highestOneBit(size).takeIf { it >= 512 && size - it <= TAIL }

    /** Nothing was ever saved in it: an erased chip is the same byte throughout. */
    fun empty(save: ByteArray): Boolean {
        val size = chip(save.size) ?: save.size
        if (size == 0) return true
        val first = save[0]
        return (first == 0.toByte() || first == 0xFF.toByte()) && (1 until size).all { save[it] == first }
    }

    /**
     * What the save [to] becomes when the progress in [from] takes its place. Null when it stays as it is: [from] has none, it is the
     * same progress, or the two are of different chips.
     */
    fun give(from: ByteArray, to: ByteArray?): ByteArray? {
        val size = chip(from.size) ?: return null
        if (empty(from)) return null
        val given = from.copyOf(size)
        if (to == null) return given
        if (chip(to.size) != size) return given.takeIf { empty(to) }
        return (given + to.copyOfRange(size, to.size)).takeUnless { it.contentEquals(to) }
    }
}
