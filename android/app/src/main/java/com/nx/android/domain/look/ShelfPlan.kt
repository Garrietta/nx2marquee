package com.nx.android.domain.look

import com.nx.android.domain.ports.PortSystems
import com.nx.android.domain.ports.SystemFamily

/** What a system's games came in: a case with a spine, or a bare cartridge. */
enum class ShelfForm { CASE, CART }

/**
 * How a system's games stand on the shelf: their [form], the case's (or the cartridge's) [color], the [ink] printed
 * on it (both ARGB), and the short [code] at a spine's foot.
 */
data class ShelfMedia(val form: ShelfForm, val color: Int, val ink: Int, val code: String)

/** The cases and cartridges, by system (the app's own simple shapes and colours). */
object ShelfMedias {
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val NAVY = 0xFF1C3045.toInt()

    private fun case(color: Long, code: String, ink: Int = WHITE) = ShelfMedia(ShelfForm.CASE, color.toInt(), ink, code)
    private fun cart(color: Long, code: String, ink: Int = WHITE) = ShelfMedia(ShelfForm.CART, color.toInt(), ink, code)

    private val KNOWN: Map<String, ShelfMedia> = mapOf(
        "switch" to case(0xFFD4000F, "SW"),
        "switch2" to case(0xFFD4000F, "SW2"),
        "nds" to case(0xFFE9EDF1, "DS", NAVY),
        "3ds" to case(0xFFE9EDF1, "3DS", NAVY),
        "gc" to case(0xFF4A3F86, "GC"),
        "wii" to case(0xFFE9EDF1, "WII", NAVY),
        "wiiu" to case(0xFF00759A, "WIIU"),
        "psx" to case(0xFF1D1F26, "PS1"),
        "ps2" to case(0xFF1B2A6B, "PS2"),
        "ps3" to case(0xFF2A2C33, "PS3"),
        "psp" to case(0xFF5A6270, "PSP"),
        "vita" to case(0xFF0064C8, "VITA"),
        "nes" to cart(0xFFB4B9C0, "NES", NAVY),
        "fds" to cart(0xFFE0B429, "FDS", NAVY),
        "snes" to cart(0xFFC9CDD6, "SNES", NAVY),
        "n64" to cart(0xFF5B6470, "N64"),
        "gb" to cart(0xFFB9BEC6, "GB", NAVY),
        "gbc" to cart(0xFF237A75, "GBC"),
        "gba" to cart(0xFF6A4FA0, "GBA"),
        "vb" to cart(0xFF2A2C33, "VB"),
        "pokemini" to cart(0xFF237A75, "MINI"),
        "md" to cart(0xFF1D1F26, "MD"),
        "sms" to cart(0xFF1D1F26, "SMS"),
        "gg" to cart(0xFF1D1F26, "GG"),
        "32x" to cart(0xFF1D1F26, "32X"),
        "saturn" to case(0xFF5A6270, "SAT"),
        "dc" to case(0xFFE9EDF1, "DC", NAVY),
        "android" to case(0xFF2C6E49, "APP"),
    )

    /** The other names the catalogs give the same systems. */
    private val ALIAS = mapOf(
        "ds" to "nds", "n3ds" to "3ds", "gamecube" to "gc", "ngc" to "gc", "ps1" to "psx", "ps" to "psx", "psvita" to "vita",
        "famicom" to "nes", "sfc" to "snes", "genesis" to "md", "megadrive" to "md", "gamegear" to "gg", "dreamcast" to "dc",
    )

    fun of(systemId: String, name: String = ""): ShelfMedia {
        val id = systemId.lowercase().trim()
        KNOWN[ALIAS[id] ?: id]?.let { return it }
        val code = PortSystems.shortName(id, name).replace(" ", "").take(5)
        return when (PortSystems.family(id, name)) {
            SystemFamily.NINTENDO -> case(0xFFD4000F, code)
            SystemFamily.PLAYSTATION -> case(0xFF0064C8, code)
            SystemFamily.XBOX -> case(0xFF107C10, code)
            SystemFamily.OTHER -> case(0xFF4C5A68, code)
        }
    }

    /** The cartridge colours a coloured system's games come in: the same game always gets the same one. */
    private val CARTS = intArrayOf(
        0xFF6A4FA0.toInt(), 0xFF237A75.toInt(), 0xFFC23B3B.toInt(), 0xFF3569A8.toInt(), 0xFF9A5A0C.toInt(), 0xFF3D7D4C.toInt(),
    )

    /** [media] in the colour this game's cartridge has (Game Boy Color and Advance games came in many). */
    fun tinted(media: ShelfMedia, title: String): ShelfMedia =
        if (media.code == "GBC" || media.code == "GBA") media.copy(color = CARTS[(title.hashCode() and 0x7FFFFFFF) % CARTS.size]) else media
}

/** How the player's games are put on the shelves. */
enum class ShelfSort(val key: String) {
    CONSOLE("console"), RECENT("recent"), NAME("name");

    companion object {
        fun fromString(key: String?): ShelfSort = entries.firstOrNull { it.key == key } ?: CONSOLE
    }
}

/** How one game stands: its spine out, its front out, or a cartridge. */
enum class ShelfPose { SPINE, FRONT, CART }

/** A game on the plan: [index] is its place in the home's list. */
data class ShelfGame(val index: Int, val form: ShelfForm)

/** A run of games that belong together (a console, a letter), before they are put on shelves. */
data class ShelfGroup(val label: String, val games: List<ShelfGame>, val spinesOnly: Boolean = false)

/** A group's games on one shelf; [count] is the whole group's, 0 on the shelves it runs on to. */
data class ShelfRun(val label: String, val count: Int, val pose: ShelfPose, val games: List<Int>, val width: Float)

/** One shelf: the runs that stand on it, left to right. */
data class ShelfRow(val runs: List<ShelfRun>) {
    val games: List<Int> get() = runs.flatMap { it.games }
    val tall: Boolean get() = runs.any { it.pose != ShelfPose.CART }
}

/** The sizes the plan counts with, in dp. */
data class ShelfSizes(
    val spine: Float = 32f, val spineGap: Float = 3f,
    val front: Float = 104f, val frontGap: Float = 16f,
    val cart: Float = 92f, val cartGap: Float = 14f,
    val groupGap: Float = 22f,
) {
    fun item(pose: ShelfPose): Float = when (pose) { ShelfPose.SPINE -> spine; ShelfPose.FRONT -> front; ShelfPose.CART -> cart }
    fun gap(pose: ShelfPose): Float = when (pose) { ShelfPose.SPINE -> spineGap; ShelfPose.FRONT -> frontGap; ShelfPose.CART -> cartGap }
    fun run(pose: ShelfPose, n: Int): Float = if (n <= 0) 0f else n * item(pose) + (n - 1) * gap(pose)
    fun fit(pose: ShelfPose, width: Float): Int = ((width + gap(pose)) / (item(pose) + gap(pose))).toInt().coerceAtLeast(1)
}

/**
 * Puts the groups on shelves as wide as the screen, in order. A small group shows its fronts (or its cartridges), a
 * large one its spines, so a hundred games take a few shelves and three take one. Small groups share a shelf; a
 * group too long for one runs on to the next.
 */
object ShelfPlan {

    fun poseOf(group: ShelfGroup, width: Float, sizes: ShelfSizes = ShelfSizes()): ShelfPose {
        if (group.spinesOnly || group.games.isEmpty()) return ShelfPose.SPINE
        val n = group.games.size
        val carts = group.games.count { it.form == ShelfForm.CART } * 2 > n
        return when {
            carts && n <= sizes.fit(ShelfPose.CART, width) * 2 -> ShelfPose.CART
            !carts && n <= sizes.fit(ShelfPose.FRONT, width) -> ShelfPose.FRONT
            else -> ShelfPose.SPINE
        }
    }

    /** @param labelWidth how wide a run's label is, at least: a run of one spine still has room for its name */
    fun rows(
        groups: List<ShelfGroup>,
        width: Float,
        sizes: ShelfSizes = ShelfSizes(),
        labelWidth: (ShelfGroup) -> Float = { 0f },
    ): List<ShelfRow> {
        val rows = ArrayList<ShelfRow>()
        var row = ArrayList<ShelfRun>()
        var used = 0f
        fun close() {
            if (row.isNotEmpty()) rows += ShelfRow(row)
            row = ArrayList()
            used = 0f
        }
        for (g in groups) {
            if (g.games.isEmpty()) continue
            val pose = poseOf(g, width, sizes)
            val own = maxOf(sizes.run(pose, g.games.size), minOf(labelWidth(g), width))
            val gap = if (row.isEmpty()) 0f else sizes.groupGap
            if (own <= width) {
                if (used + gap + own > width) close()
                val lead = if (row.isEmpty()) 0f else sizes.groupGap
                row += ShelfRun(g.label, g.games.size, pose, g.games.map { it.index }, own)
                used += lead + own
            } else {
                // longer than a shelf: it starts on a shelf of its own and runs on
                close()
                val per = sizes.fit(pose, width)
                g.games.chunked(per).forEachIndexed { i, part ->
                    if (i > 0) close()
                    val w = sizes.run(pose, part.size)
                    row += ShelfRun(g.label, if (i == 0) g.games.size else 0, pose, part.map { it.index }, w)
                    used = w
                }
            }
        }
        close()
        return rows
    }

    /**
     * The game a step up ([down] false) or down from [index] lands on: the one closest to the same place across the
     * shelf. Null off the first shelf or the last.
     */
    fun step(rows: List<ShelfRow>, index: Int, down: Boolean, sizes: ShelfSizes = ShelfSizes()): Int? {
        val at = rows.indexOfFirst { index in it.games }
        if (at < 0) return rows.firstOrNull()?.games?.firstOrNull()
        val from = centres(rows[at], sizes).firstOrNull { it.first == index }?.second ?: 0f
        val next = rows.getOrNull(if (down) at + 1 else at - 1) ?: return null
        return centres(next, sizes).minByOrNull { kotlin.math.abs(it.second - from) }?.first
    }

    /** The game beside [index] in the shelves' own order; null past the ends. */
    fun beside(rows: List<ShelfRow>, index: Int, forward: Boolean): Int? {
        val order = rows.flatMap { it.games }
        val at = order.indexOf(index)
        return if (at < 0) order.firstOrNull() else order.getOrNull(if (forward) at + 1 else at - 1)
    }

    private fun centres(row: ShelfRow, sizes: ShelfSizes): List<Pair<Int, Float>> {
        val out = ArrayList<Pair<Int, Float>>()
        var x = 0f
        for (run in row.runs) {
            run.games.forEachIndexed { i, g -> out += g to x + i * (sizes.item(run.pose) + sizes.gap(run.pose)) + sizes.item(run.pose) / 2f }
            x += run.width + sizes.groupGap
        }
        return out
    }
}
