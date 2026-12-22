package com.nx.android.domain.ports

/** The makers the Ports page's systems are grouped under in Settings. */
enum class SystemFamily { NINTENDO, PLAYSTATION, XBOX, OTHER }

/**
 * Which systems the Ports page shows (Settings > Ports): the player's own choice per system, else the default —
 * every Nintendo system, the PlayStation consoles (1 to 5, not the handhelds) and every Xbox, nothing else. A system
 * the catalog adds later follows the default of its family.
 */
object PortSystems {

    private val NINTENDO_IDS = setOf(
        "switch", "switch2", "n64", "nes", "famicom", "fds", "snes", "sfc", "gb", "gbc", "gba", "nds", "ds", "3ds", "n3ds",
        "gc", "gamecube", "ngc", "wii", "wiiu", "vb", "virtualboy", "pokemini",
    )

    fun family(id: String, name: String = ""): SystemFamily {
        val i = id.lowercase().trim()
        val n = name.lowercase()
        return when {
            i in NINTENDO_IDS || listOf("nintendo", "game boy", "gamecube", "wii", "switch", "famicom", "virtual boy")
                .any { it in n } -> SystemFamily.NINTENDO
            i.startsWith("ps") || i == "vita" || i == "psvita" || "playstation" in n || "vita" in n -> SystemFamily.PLAYSTATION
            "xbox" in i || "xbox" in n -> SystemFamily.XBOX
            else -> SystemFamily.OTHER
        }
    }

    /** A PlayStation handheld (PSP, Vita): not among the consoles shown by default. */
    fun portable(id: String, name: String = ""): Boolean {
        val i = id.lowercase()
        val n = name.lowercase()
        return i == "psp" || "vita" in i || "portable" in n || "vita" in n || Regex("""\bpsp\b""").containsMatchIn(n)
    }

    fun shownByDefault(id: String, name: String = ""): Boolean = when (family(id, name)) {
        SystemFamily.NINTENDO, SystemFamily.XBOX -> true
        SystemFamily.PLAYSTATION -> !portable(id, name)
        SystemFamily.OTHER -> false
    }

    /** Whether the Ports page shows [id]: the player's choice ([choices]) where they made one, else the default. */
    fun shown(id: String, name: String, choices: Map<String, Boolean>): Boolean = choices[id] ?: shownByDefault(id, name)

    private val SHORT = mapOf(
        "switch" to "SWITCH", "switch2" to "SWITCH 2", "n64" to "N64", "nes" to "NES", "snes" to "SNES", "fds" to "FDS",
        "gb" to "GAME BOY", "gbc" to "GBC", "gba" to "GBA", "nds" to "DS", "ds" to "DS", "3ds" to "3DS", "n3ds" to "3DS",
        "gc" to "GAMECUBE", "gamecube" to "GAMECUBE", "ngc" to "GAMECUBE", "wii" to "WII", "wiiu" to "WII U", "vb" to "VIRTUAL BOY",
        "psx" to "PS1", "ps1" to "PS1", "ps" to "PS1", "ps2" to "PS2", "ps3" to "PS3", "ps4" to "PS4", "ps5" to "PS5",
        "psp" to "PSP", "vita" to "VITA", "psvita" to "VITA", "pc" to "PC", "dos" to "DOS",
    )

    /** The short name a card's band shows ("N64", "XBOX", "PS2"): the known ones, else the name in capitals. */
    fun shortName(id: String, name: String): String {
        SHORT[id.lowercase()]?.let { return it }
        val n = name.trim()
        return when {
            n.isEmpty() -> id.uppercase()
            n.length <= 14 -> n.uppercase()
            else -> id.uppercase()
        }
    }

    /** What a game is listed under: its name without the marks and the article before it ("'Splosion Man" under S). */
    fun sortName(name: String): String {
        val n = name.lowercase().trimStart { !it.isLetterOrDigit() }
        return n.removePrefix("the ").ifEmpty { name.lowercase() }
    }

    /**
     * The systems in the order Settings lists them: Nintendo, PlayStation, Xbox, then the rest; within a maker by
     * name.
     */
    fun <T> ordered(items: List<T>, id: (T) -> String, name: (T) -> String): List<T> =
        items.sortedWith(compareBy<T> { family(id(it), name(it)).ordinal }.thenBy { name(it).lowercase() })
}
