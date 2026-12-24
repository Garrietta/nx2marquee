package com.nx.android.domain.catalog

/**
 * One game system the catalog knows: how its ROMs are recognised on the phone, where its art is looked
 * up, and which emulators play it.
 *
 * The ScreenScraper ids and the libretro-thumbnails folder names are NX Redux's (nx-redux/nx-mobile,
 * GPL-3.0: scraper/ScraperSystems.kt, scraper/LibretroThumbnails.kt).
 *
 * @property tags folder names that mean this system ("SNES", "SFC", "Super Nintendo"...), compared
 *   upper-case with everything but letters and digits removed; a folder named like NX Redux's
 *   "Super Nintendo (SFC)" is read by the tag in its parentheses
 * @property extensions extensions that mean this system wherever the file is (never one that other kinds of
 *   file use: .md is Markdown too, .vb Visual Basic, .wad Doom's, .rom a BIOS - those are [shared])
 * @property shared extensions this system uses that other systems use too (.iso, .chd, .cue, .zip...):
 *   they count only inside a folder that names the system
 * @property core RetroArch's core for the system (`<core>_libretro_android.so`), when one plays it
 * @property emulators the standalone emulators that play it ([EmulatorRecipes]), the usual first
 */
data class GameSystem(
    val id: String,
    val name: String,
    val tags: Set<String>,
    val extensions: Set<String>,
    val shared: Set<String> = emptySet(),
    val ssId: Int? = null,
    val tgdbId: Int? = null,
    val libretro: String? = null,
    val core: String? = null,
    val emulators: List<String> = emptyList(),
)

object GameSystems {

    private val ARCHIVES = setOf("zip", "7z")
    private val DISC = setOf("iso", "chd", "cue", "bin", "img", "ccd", "m3u", "cso", "pbp")

    val ALL: List<GameSystem> = listOf(
        GameSystem("nes", "NES", setOf("NES", "FC", "FAMICOM", "NINTENDOENTERTAINMENTSYSTEM", "NINTENDONES"),
            setOf("nes", "unf", "unif"), ARCHIVES, 3, 7, "Nintendo - Nintendo Entertainment System", "fceumm"),
        GameSystem("fds", "Famicom Disk System", setOf("FDS", "FAMICOMDISKSYSTEM"), setOf("fds"), ARCHIVES, 106, null,
            "Nintendo - Family Computer Disk System", "fceumm"),
        GameSystem("snes", "Super Nintendo", setOf("SNES", "SFC", "SUPERNINTENDO", "SUPERFAMICOM", "SUPERNES", "SUPERNINTENDOENTERTAINMENTSYSTEM"),
            setOf("sfc", "smc", "fig", "swc", "bs"), ARCHIVES, 4, 6, "Nintendo - Super Nintendo Entertainment System", "snes9x"),
        GameSystem("n64", "Nintendo 64", setOf("N64", "NINTENDO64"), setOf("n64", "z64", "v64"), ARCHIVES, 14, 3,
            "Nintendo - Nintendo 64", "mupen64plus_next", listOf("mupen64plusfz")),
        GameSystem("gb", "Game Boy", setOf("GB", "GAMEBOY", "SGB"), setOf("gb"), ARCHIVES, 9, 4, "Nintendo - Game Boy", "gambatte",
            listOf("pizzaboy")),
        GameSystem("gbc", "Game Boy Color", setOf("GBC", "GAMEBOYCOLOR", "GAMEBOYCOLOUR"), setOf("gbc"), ARCHIVES, 10, 41,
            "Nintendo - Game Boy Color", "gambatte", listOf("pizzaboy")),
        GameSystem("gba", "Game Boy Advance", setOf("GBA", "GAMEBOYADVANCE", "MGBA"), setOf("gba", "agb"), ARCHIVES, 12, 5,
            "Nintendo - Game Boy Advance", "mgba", listOf("myboy", "pizzaboygba")),
        GameSystem("nds", "Nintendo DS", setOf("NDS", "DS", "NINTENDODS"), setOf("nds", "dsi"), ARCHIVES, 15, 8,
            "Nintendo - Nintendo DS", "melonds", listOf("melonds", "drastic")),
        GameSystem("3ds", "Nintendo 3DS", setOf("3DS", "N3DS", "NINTENDO3DS"), setOf("3ds", "cci", "cxi", "3dsx", "cia", "zcci", "zcia"), emptySet(), 17, 4912,
            "Nintendo - Nintendo 3DS", null, listOf("azahar", "lime3ds", "citra", "mandarine")),
        GameSystem("vb", "Virtual Boy", setOf("VB", "VIRTUALBOY"), setOf("vboy"), ARCHIVES + setOf("vb"), 11, 4918, "Nintendo - Virtual Boy", "mednafen_vb"),
        GameSystem("gc", "GameCube", setOf("GC", "NGC", "GAMECUBE", "NINTENDOGAMECUBE"), setOf("gcm", "gcz", "dol"), DISC + setOf("rvz", "ciso"), 13, 2,
            "Nintendo - GameCube", "dolphin", listOf("dolphin", "dolphinmmjr")),
        GameSystem("wii", "Wii", setOf("WII", "NINTENDOWII"), setOf("wbfs"), DISC + setOf("rvz", "ciso", "wad"), 16, 9, "Nintendo - Wii", "dolphin",
            listOf("dolphin", "dolphinmmjr")),
        GameSystem("wiiu", "Wii U", setOf("WIIU", "NINTENDOWIIU"), setOf("wua", "wux", "wud", "rpx"), emptySet(), 18, 38, "Nintendo - Wii U", null,
            listOf("cemu")),
        GameSystem("switch", "Switch", setOf("SWITCH", "NSW", "NX", "NINTENDOSWITCH"), setOf("nsp", "xci", "nsz", "xcz"), emptySet(), 225, 4971,
            null, null, listOf("eden", "citron", "sudachi", "yuzu", "strato")),
        // built in the app (domain/recomp/Swap2Games.kt): no emulator plays these
        GameSystem("switch2", "Switch 2", setOf("SWITCH2", "NSW2", "NS2", "NINTENDOSWITCH2"), setOf("nup")),
        GameSystem("pokemini", "Pokémon mini", setOf("POKEMINI", "PKM", "POKEMONMINI"), setOf("min"), ARCHIVES, 211, null, "Nintendo - Pokemon Mini", "pokemini"),
        GameSystem("sms", "Master System", setOf("SMS", "MASTERSYSTEM", "SEGAMASTERSYSTEM", "MARKIII"), setOf("sms"), ARCHIVES, 2, 35,
            "Sega - Master System - Mark III", "genesis_plus_gx"),
        GameSystem("md", "Genesis / Mega Drive", setOf("MD", "GENESIS", "GEN", "MEGADRIVE", "SEGAGENESIS", "SEGAMEGADRIVE", "SMD"),
            setOf("gen", "smd"), ARCHIVES + setOf("md"), 1, 18, "Sega - Mega Drive - Genesis", "genesis_plus_gx"),
        GameSystem("gg", "Game Gear", setOf("GG", "GAMEGEAR", "SEGAGAMEGEAR"), setOf("gg"), ARCHIVES, 21, 20, "Sega - Game Gear", "genesis_plus_gx"),
        GameSystem("sg1000", "SG-1000", setOf("SG1000", "SG"), setOf("sg"), ARCHIVES, 109, null, "Sega - SG-1000", "genesis_plus_gx"),
        GameSystem("segacd", "Sega CD", setOf("SEGACD", "SCD", "MEGACD", "MDCD"), emptySet(), DISC, 20, 21, "Sega - Mega-CD - Sega CD", "genesis_plus_gx"),
        GameSystem("32x", "32X", setOf("32X", "SEGA32X"), setOf("32x"), ARCHIVES, 19, 33, "Sega - 32X", "picodrive"),
        GameSystem("saturn", "Saturn", setOf("SATURN", "SS", "SAT", "SEGASATURN"), emptySet(), DISC, 22, 17, "Sega - Saturn", "yabasanshiro",
            listOf("yabasanshiro")),
        GameSystem("dc", "Dreamcast", setOf("DC", "DREAMCAST", "SEGADREAMCAST"), setOf("gdi", "cdi"), DISC, 23, 16, "Sega - Dreamcast", "flycast",
            listOf("flycast", "redream")),
        GameSystem("psx", "PlayStation", setOf("PSX", "PS1", "PS", "PLAYSTATION", "SONYPLAYSTATION"), emptySet(), DISC, 57, 10, "Sony - PlayStation",
            "swanstation", listOf("duckstation", "epsxe")),
        GameSystem("ps2", "PlayStation 2", setOf("PS2", "PLAYSTATION2", "SONYPLAYSTATION2"), emptySet(), DISC, 58, 11, "Sony - PlayStation 2", null,
            listOf("nethersx2", "aethersx2")),
        GameSystem("psp", "PSP", setOf("PSP", "PLAYSTATIONPORTABLE", "SONYPSP"), emptySet(), DISC + setOf("elf"), 61, 13, "Sony - PlayStation Portable",
            "ppsspp", listOf("ppsspp", "ppssppgold")),
        GameSystem("vita", "PS Vita", setOf("VITA", "PSVITA", "PLAYSTATIONVITA"), setOf("vpk"), emptySet(), 62, 39, null, null, listOf("vita3k")),
        GameSystem("pce", "PC Engine / TurboGrafx-16", setOf("PCE", "PCENGINE", "TG16", "TGFX16", "TURBOGRAFX16", "TURBOGRAFX"), setOf("pce"), ARCHIVES,
            31, 34, "NEC - PC Engine - TurboGrafx 16", "mednafen_pce_fast"),
        GameSystem("pcecd", "PC Engine CD", setOf("PCECD", "PCCD", "TGCD", "TG16CD", "TURBOGRAFXCD"), emptySet(), DISC, 114, 4955,
            "NEC - PC Engine CD - TurboGrafx-CD", "mednafen_pce_fast"),
        GameSystem("ngp", "Neo Geo Pocket", setOf("NGP", "NEOGEOPOCKET"), setOf("ngp"), ARCHIVES, 25, 4922, "SNK - Neo Geo Pocket", "mednafen_ngp"),
        GameSystem("ngpc", "Neo Geo Pocket Color", setOf("NGPC", "NEOGEOPOCKETCOLOR"), setOf("ngc"), ARCHIVES, 82, 4923, "SNK - Neo Geo Pocket Color", "mednafen_ngp"),
        GameSystem("ws", "WonderSwan", setOf("WS", "WSWAN", "WONDERSWAN"), setOf("ws"), ARCHIVES, 45, 4925, "Bandai - WonderSwan", "mednafen_wswan"),
        GameSystem("wsc", "WonderSwan Color", setOf("WSC", "WSWANC", "WONDERSWANCOLOR"), setOf("wsc"), ARCHIVES, 46, 4926, "Bandai - WonderSwan Color", "mednafen_wswan"),
        GameSystem("a2600", "Atari 2600", setOf("A2600", "ATARI2600", "ATARI", "2600"), setOf("a26"), ARCHIVES, 26, 22, "Atari - 2600", "stella2014"),
        GameSystem("a7800", "Atari 7800", setOf("A7800", "ATARI7800", "7800"), setOf("a78"), ARCHIVES, 41, 27, "Atari - 7800", "prosystem"),
        GameSystem("lynx", "Atari Lynx", setOf("LYNX", "LNX", "ATARILYNX"), setOf("lnx"), ARCHIVES, 28, 4924, "Atari - Lynx", "handy"),
        GameSystem("jaguar", "Atari Jaguar", setOf("JAGUAR", "JAG", "ATARIJAGUAR"), setOf("j64", "jag"), ARCHIVES, 27, 28, "Atari - Jaguar", "virtualjaguar"),
        GameSystem("arcade", "Arcade", setOf("ARCADE", "MAME", "FBNEO", "FBN", "FBA", "MAME2003", "MAME2003PLUS", "CPS1", "CPS2", "CPS3"), emptySet(), ARCHIVES,
            75, 23, "MAME", "fbneo"),
        GameSystem("neogeo", "Neo Geo", setOf("NEOGEO", "NEO", "MVS", "AES"), emptySet(), ARCHIVES, 142, 24, "SNK - Neo Geo", "fbneo"),
        GameSystem("3do", "3DO", setOf("3DO", "PANASONIC3DO"), emptySet(), DISC, 29, 25, "The 3DO Company - 3DO", "opera"),
        GameSystem("msx", "MSX", setOf("MSX", "MSX2"), setOf("mx1", "mx2"), ARCHIVES + setOf("rom", "dsk"), 113, 4929, "Microsoft - MSX", "bluemsx"),
        GameSystem("coleco", "ColecoVision", setOf("COLECO", "COLECOVISION", "CV"), setOf("col"), ARCHIVES, 48, 31, "Coleco - ColecoVision", "gearcoleco"),
        GameSystem("intv", "Intellivision", setOf("INTV", "INTELLIVISION", "INTELLI"), setOf("int"), ARCHIVES, 115, 32, "Mattel - Intellivision", "freeintv"),
        GameSystem("dos", "DOS", setOf("DOS", "MSDOS", "PC"), setOf("dosz"), ARCHIVES + setOf("exe", "com", "bat"), 135, 1, "DOS", "dosbox_pure"),
    )

    private val byId: Map<String, GameSystem> = ALL.associateBy { it.id }

    fun byId(id: String): GameSystem? = byId[id]

    /** Upper case, letters and digits only ("Super Nintendo" -> "SUPERNINTENDO"). */
    fun tagKey(text: String): String = text.uppercase().filter { it.isLetterOrDigit() }

    private val byTag: Map<String, GameSystem> = buildMap {
        for (s in ALL) {
            for (t in s.tags) putIfAbsent(tagKey(t), s)
            putIfAbsent(tagKey(s.name), s)
            s.libretro?.let { putIfAbsent(tagKey(it), s) }
        }
    }

    /** The system a folder's name stands for: "Super Nintendo (SFC)" by its tag, "snes" or "Nintendo - Game Boy" whole. */
    fun forFolder(name: String): GameSystem? {
        val tag = Regex("""\(([^()]+)\)\s*$""").find(name)?.groupValues?.get(1)
        tag?.let { byTag[tagKey(it)] }?.let { return it }
        return byTag[tagKey(name)]
    }

    /** Extensions that mean exactly one system, wherever the file is. */
    private val byExtension: Map<String, GameSystem> = buildMap {
        val seen = HashMap<String, Int>()
        for (s in ALL) for (e in s.extensions) seen[e] = (seen[e] ?: 0) + 1
        for (s in ALL) for (e in s.extensions) if (seen[e] == 1) put(e, s)
    }

    /** Every extension any system reads (what a scan looks at). */
    val EXTENSIONS: Set<String> = ALL.flatMap { it.extensions + it.shared }.toSet()

    /**
     * A file's system: the nearest of its folders (up to [FOLDER_LEVELS] up) that names a system decides,
     * when the system reads the file's extension; otherwise an extension only one system uses; otherwise
     * none (a .iso or a .zip in a folder that names nothing is not guessed at).
     *
     * @param folders the file's folders, nearest first
     */
    fun identify(fileName: String, folders: List<String>): GameSystem? {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty()) return null
        for (folder in folders.take(FOLDER_LEVELS)) {
            val system = forFolder(folder) ?: continue
            if (ext in system.extensions || ext in system.shared) return system
        }
        return byExtension[ext]
    }

    const val FOLDER_LEVELS = 3

    /** The name a ROM shows: its file name without the extension and without (tags) and [tags]. */
    fun displayName(fileName: String): String {
        val base = fileName.substringBeforeLast('.')
        val clean = base.replace(Regex("""\s*[(\[][^)\]]*[)\]]"""), "").replace('_', ' ').trim()
        return clean.ifEmpty { base }
    }

    /**
     * The files of a folder that are not games of their own: a .bin when the folder has a .cue (the cue
     * names its tracks), and "(Track N)" files.
     */
    fun isPartOfAnother(fileName: String, siblings: Collection<String>): Boolean {
        val lower = fileName.lowercase()
        if (Regex("""\(track \d+\)""").containsMatchIn(lower)) return true
        if (lower.endsWith(".bin") && siblings.any { it.lowercase().endsWith(".cue") }) return true
        return false
    }
}
