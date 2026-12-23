package com.nx.android.domain.look

import com.nx.android.domain.ports.PortSystems
import com.nx.android.domain.ports.SystemFamily

/** What a system's games came in: a plastic case, or a cardboard box. */
enum class ShelfForm { CASE, CARTON }

/**
 * How a system's games stand on the shelf: their box ([form], and [box] its real size), its [color], the [ink] printed
 * on it (both ARGB), and the short [code] at a spine's foot.
 */
data class ShelfMedia(val form: ShelfForm, val color: Int, val ink: Int, val code: String, val box: BoxSize = BoxSizes.DVD, val wrap: BoxWrap? = null) {
    /** How the printed sheet goes round the box: the system's own way, or plain in its colours. */
    val sheet: BoxWrap get() = wrap ?: BoxWraps.of("", form, color, ink)
}

/** The boxes, by system (the app's own simple shapes and colours). */
object ShelfMedias {
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val NAVY = 0xFF1C3045.toInt()

    private fun case(color: Long, code: String, ink: Int = WHITE) = ShelfMedia(ShelfForm.CASE, color.toInt(), ink, code)
    private fun carton(color: Long, code: String, ink: Int = WHITE) = ShelfMedia(ShelfForm.CARTON, color.toInt(), ink, code)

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
        "ps4" to case(0xFF0055A8, "PS4"),
        "ps5" to case(0xFFE9EDF1, "PS5", NAVY),
        "psp" to case(0xFF5A6270, "PSP"),
        "vita" to case(0xFF0064C8, "VITA"),
        "xbox" to case(0xFF107C10, "XBOX"),
        "xbox360" to case(0xFF107C10, "360"),
        "xboxone" to case(0xFF107C10, "ONE"),
        "xboxseries" to case(0xFF107C10, "XS"),
        "nes" to carton(0xFF2A2C33, "NES"),
        "fds" to carton(0xFFE0B429, "FDS", NAVY),
        "snes" to carton(0xFF2A2C33, "SNES"),
        "n64" to carton(0xFF9E1B22, "N64"),
        "gb" to carton(0xFFB9BEC6, "GB", NAVY),
        "gbc" to carton(0xFF237A75, "GBC"),
        "gba" to carton(0xFF6A4FA0, "GBA"),
        "vb" to carton(0xFF9E1B22, "VB"),
        "pokemini" to carton(0xFF237A75, "MINI"),
        "md" to case(0xFF1D1F26, "MD"),
        "sms" to case(0xFFE9EDF1, "SMS", NAVY),
        "gg" to carton(0xFF1D1F26, "GG"),
        "32x" to carton(0xFF1D1F26, "32X"),
        "saturn" to case(0xFF5A6270, "SAT"),
        "segacd" to case(0xFF1D1F26, "SCD"),
        "dc" to case(0xFFE9EDF1, "DC", NAVY),
        "pce" to case(0xFF9A5A0C, "TG16"),
        "pcecd" to case(0xFF9A5A0C, "TGCD"),
        "a2600" to carton(0xFF9E1B22, "2600"),
        "a7800" to carton(0xFF4C5A68, "7800"),
        "lynx" to carton(0xFF1D1F26, "LYNX"),
        "jaguar" to carton(0xFF9E1B22, "JAG"),
        "3do" to carton(0xFF1D1F26, "3DO"),
        "ngp" to carton(0xFF3569A8, "NGP"),
        "ngpc" to carton(0xFF3569A8, "NGPC"),
        "ws" to carton(0xFF4C5A68, "WS"),
        "wsc" to carton(0xFF4C5A68, "WSC"),
        "android" to case(0xFF2C6E49, "APP"),
    ).mapValues { (id, m) -> m.copy(box = BoxSizes.of(id) ?: BoxSizes.DVD, wrap = BoxWraps.of(id, m.form, m.color, m.ink)) }

    /** The other names the catalogs give the same systems. */
    private val ALIAS = mapOf(
        "ds" to "nds", "n3ds" to "3ds", "gamecube" to "gc", "ngc" to "gc", "ps1" to "psx", "ps" to "psx", "psvita" to "vita",
        "famicom" to "nes", "sfc" to "snes", "genesis" to "md", "megadrive" to "md", "gamegear" to "gg", "dreamcast" to "dc",
        "virtualboy" to "vb", "mastersystem" to "sms", "tg16" to "pce", "x360" to "xbox360", "xb360" to "xbox360", "xbox-360" to "xbox360",
        "xone" to "xboxone", "xbox-one" to "xboxone", "xboxsx" to "xboxseries", "xbox-series" to "xboxseries",
    )

    /** The app's own id for a system a catalog may call something else. */
    fun idOf(systemId: String): String = systemId.lowercase().trim().let { ALIAS[it] ?: it }

    fun of(systemId: String, name: String = ""): ShelfMedia {
        val id = systemId.lowercase().trim()
        KNOWN[idOf(id)]?.let { return it }
        val code = PortSystems.shortName(id, name).replace(" ", "").take(5)
        return when (PortSystems.family(id, name)) {
            SystemFamily.NINTENDO -> case(0xFFD4000F, code)
            SystemFamily.PLAYSTATION -> case(0xFF0064C8, code).copy(box = BoxSizes.of("ps4") ?: BoxSizes.DVD)
            SystemFamily.XBOX -> case(0xFF107C10, code)
            SystemFamily.OTHER -> case(0xFF4C5A68, code)
        }
    }

    /** The colours of a Game Boy Color or Advance box while no cover is known: the same game always gets the same one. */
    private val CARTONS = intArrayOf(
        0xFF6A4FA0.toInt(), 0xFF237A75.toInt(), 0xFFC23B3B.toInt(), 0xFF3569A8.toInt(), 0xFF9A5A0C.toInt(), 0xFF3D7D4C.toInt(),
    )

    /** [media] in the colour this game's box has until its cover gives it one ([LookColors.paint]). */
    fun tinted(media: ShelfMedia, title: String): ShelfMedia =
        if (media.code == "GBC" || media.code == "GBA") media.copy(color = CARTONS[(title.hashCode() and 0x7FFFFFFF) % CARTONS.size]) else media
}

/** How the player's games are put on the shelves. */
enum class ShelfSort(val key: String) {
    CONSOLE("console"), RECENT("recent"), NAME("name");

    companion object {
        fun fromString(key: String?): ShelfSort = entries.firstOrNull { it.key == key } ?: CONSOLE
    }
}

/** How one game stands: its spine out, or its front out. */
enum class ShelfPose { SPINE, FRONT }

/** A game on the plan: [index] is its place in the home's list, [box] the real size of its box. */
data class ShelfGame(val index: Int, val box: BoxSize)

/** A run of games that belong together (a console, a letter), before they are put on shelves. */
data class ShelfGroup(val label: String, val games: List<ShelfGame>, val spinesOnly: Boolean = false)

/** A group's games on one shelf, [width] dp wide together; [count] is the whole group's, 0 on the shelves it runs on to. */
data class ShelfRun(val label: String, val count: Int, val pose: ShelfPose, val boxes: List<ShelfGame>, val width: Float) {
    val games: List<Int> get() = boxes.map { it.index }
}

/** One shelf: the runs that stand on it, left to right. */
data class ShelfRow(val runs: List<ShelfRun>) {
    val games: List<Int> get() = runs.flatMap { it.games }

    /** The tallest box on it, in millimetres. */
    val tallest: Float get() = runs.maxOf { r -> r.boxes.maxOf { it.box.height } }
}

/** What the plan counts with: every box at one [scale] (dp a millimetre), and the room between them in dp. */
data class ShelfSizes(val scale: Float = 1.15f, val spineGap: Float = 2f, val frontGap: Float = 14f, val groupGap: Float = 22f) {
    fun item(pose: ShelfPose, box: BoxSize): Float = scale * if (pose == ShelfPose.SPINE) box.depth else box.across
    fun gap(pose: ShelfPose): Float = if (pose == ShelfPose.SPINE) spineGap else frontGap
    fun run(pose: ShelfPose, games: List<ShelfGame>): Float =
        if (games.isEmpty()) 0f else games.sumOf { item(pose, it.box).toDouble() }.toFloat() + (games.size - 1) * gap(pose)
}

/**
 * Puts the groups on shelves as wide as the screen, in order. A small group shows its fronts, a large one its spines,
 * so a hundred games take a few shelves and three take one. Small groups share a shelf; a group too long for one runs
 * on to the next.
 */
object ShelfPlan {

    /** Fronts out while they take two shelves at most. */
    fun poseOf(group: ShelfGroup, width: Float, sizes: ShelfSizes = ShelfSizes()): ShelfPose =
        if (group.spinesOnly || group.games.isEmpty() || shelves(ShelfPose.FRONT, group.games, width, sizes).size > 2) ShelfPose.SPINE else ShelfPose.FRONT

    /** [games] in shelves of [width], each as full as it gets. */
    private fun shelves(pose: ShelfPose, games: List<ShelfGame>, width: Float, sizes: ShelfSizes): List<List<ShelfGame>> {
        val out = ArrayList<List<ShelfGame>>()
        var now = ArrayList<ShelfGame>()
        var used = 0f
        for (g in games) {
            val w = sizes.item(pose, g.box)
            if (now.isNotEmpty() && used + sizes.gap(pose) + w > width) {
                out += now
                now = ArrayList()
                used = 0f
            }
            used += w + if (now.isEmpty()) 0f else sizes.gap(pose)
            now += g
        }
        if (now.isNotEmpty()) out += now
        return out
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
            val label = minOf(labelWidth(g), width)
            val own = maxOf(sizes.run(pose, g.games), label)
            if (own <= width || g.games.size == 1) {
                if (row.isNotEmpty() && used + sizes.groupGap + own > width) close()
                used += own + if (row.isEmpty()) 0f else sizes.groupGap
                row += ShelfRun(g.label, g.games.size, pose, g.games, own)
            } else {
                // longer than a shelf: it starts on a shelf of its own and runs on
                close()
                shelves(pose, g.games, width, sizes).forEachIndexed { i, part ->
                    if (i > 0) close()
                    val w = sizes.run(pose, part).let { if (i == 0) maxOf(it, label) else it }
                    row += ShelfRun(g.label, if (i == 0) g.games.size else 0, pose, part, w)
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
            var at = x
            for (g in run.boxes) {
                val w = sizes.item(run.pose, g.box)
                out += g.index to at + w / 2f
                at += w + sizes.gap(run.pose)
            }
            x += run.width + sizes.groupGap
        }
        return out
    }
}
