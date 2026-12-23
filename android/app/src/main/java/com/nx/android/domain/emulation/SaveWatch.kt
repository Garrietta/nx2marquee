package com.nx.android.domain.emulation

/**
 * When a running game's battery save goes to the phone.
 *
 * It used to be written only as the player left the game, so a core that crashed, or an empty battery, took every save made
 * since then with it. Now it is looked at while the game goes on ([look]) and written once it has stopped changing: a game takes many
 * frames to write its save, and half of one is worth less than the one before it.
 *
 * Each reading takes a number first ([begin]): the last look before the player leaves is always newer than one still on its way.
 */
class SaveWatch(start: ByteArray?) {
    private var written = start?.contentHashCode()
    private var seen = written
    private var numbers = 0
    private var newest = 0

    /** A number for a reading that is about to be taken. */
    @Synchronized fun begin(): Int = ++numbers

    /** Whether [save], read under [number], is to be written now. [last]: the player leaves, there will be no other look. */
    @Synchronized fun look(number: Int, save: ByteArray, last: Boolean): Boolean {
        if (save.isEmpty() || number < newest) return false
        newest = number
        val now = save.contentHashCode()
        val still = now == seen
        seen = now
        if (now == written || !(still || last)) return false
        written = now
        return true
    }

    /** The write failed: the next look tries again. */
    @Synchronized fun failed() { written = null }
}
