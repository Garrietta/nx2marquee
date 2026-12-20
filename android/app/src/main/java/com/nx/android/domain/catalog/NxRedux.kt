package com.nx.android.domain.catalog

/**
 * NX Redux (https://nxredux.com, com.nxredux.mobile): an emulator and frontend that plays most of the
 * Nintendo systems but the Switch, and Sony's, Sega's, Atari's and more. It opens a game from another
 * app the way its own home-screen shortcuts do: its LaunchActivity, with VIEW and the game's path in
 * [EXTRA_GAME]. That path is NX Redux's own library path, not a file's:
 *
 * - a game in NX Redux's home folder (the NXRedux folder with Roms/, Bios/, Saves/...) is
 *   `/Roms/<System (TAG)>/<file>`;
 * - a game in a folder added to NX Redux is `/Extra/<id>/<path in that folder>`, the id being the
 *   folder's name (letters, digits, '_' and '-' kept, others '_') and the FNV-1a hash of how NX Redux
 *   keeps the folder — `file://` and its path, for a folder picked with All files access on.
 *
 * A game NX Redux does not have in its library at that path is refused there ("game is gone"), so the
 * ROM must be in NX Redux's home or in a folder added to it. Read from NX Redux's own source
 * (LaunchActivity.kt, AndroidPhoneShortcuts.kt, GamePath.kt, Sources.kt).
 */
object NxRedux {
    const val ID = "nxredux"
    val PACKAGES = listOf("com.nxredux.mobile", "com.nxredux.mobile.dev")
    const val ACTIVITY = "com.nxredux.mobile.LaunchActivity"
    const val EXTRA_GAME = "com.nxredux.mobile.SHORTCUT_GAME"
    const val EXTRA_NAME = "com.nxredux.mobile.SHORTCUT_NAME"

    /** The app's systems NX Redux plays on Android (its site's list; not the Switch). */
    val SYSTEMS = setOf(
        "nes", "fds", "snes", "n64", "gb", "gbc", "gba", "nds", "3ds", "vb", "gc", "wii", "wiiu", "pokemini",
        "psx", "ps2", "psp", "sg1000", "sms", "gg", "md", "segacd", "32x", "saturn", "dc",
        "a2600", "a7800", "lynx", "arcade", "ngp", "ngpc", "pce", "ws", "wsc", "coleco",
    )

    /** Where NX Redux keeps its lists under its home (the data root, with All files access on). */
    const val LISTS = ".userdata/shared/.minui"

    /** The lists whose lines are games' library paths. */
    val LIST_FILES = listOf("recent.txt", "shortcuts.txt", "hidden.txt")

    /** The game paths in one of NX Redux's lists (recent.txt, shortcuts.txt, a collection): a path a line, an alias after a tab. */
    fun parseList(text: String): List<String> =
        text.lines().map { it.substringBefore('\t').trim() }.filter { it.startsWith("/Roms/") || it.startsWith("/Extra/") }

    /**
     * The folder added to NX Redux that holds [romPath], and its id, learnt from NX Redux's own lists
     * ([nxPaths]): the nearest folder above the ROM in which a game NX Redux lists as `/Extra/<id>/<inside>`
     * is the file `<folder>/<inside>` ([exists]). Null when no listed game is found that way.
     */
    fun learnRoot(romPath: String, nxPaths: List<String>, exists: (String) -> Boolean): Pair<String, String>? {
        val entries = nxPaths.mapNotNull { p ->
            if (!p.startsWith("/Extra/")) return@mapNotNull null
            val rest = p.removePrefix("/Extra/")
            val id = rest.substringBefore('/', "")
            val inside = rest.substringAfter('/', "")
            if (id.isEmpty() || inside.isEmpty() || inside.endsWith("/")) null else id to inside
        }.distinct()
        if (entries.isEmpty()) return null
        var dir = romPath.substringBeforeLast('/', "")
        while (dir.count { it == '/' } >= 2) {
            for ((id, inside) in entries) if (exists("$dir/$inside")) return dir to id
            dir = dir.substringBeforeLast('/', "")
        }
        return null
    }

    /**
     * NX Redux's path for the ROM at [romPath]: under its home (a folder [isHome] says is NX Redux's, with
     * the ROM in its Roms/<system folder>/); else under the added folder [learnt] from NX Redux's lists;
     * else under [extraRoot], an added folder whose id is worked out ([extraId]). Null when none holds it.
     */
    fun gamePath(
        romPath: String,
        isHome: (String) -> Boolean,
        extraRoot: String?,
        learnt: Pair<String, String>? = null,
    ): String? {
        val roms = romPath.lastIndexOf("/Roms/")
        if (roms > 0 && isHome(romPath.substring(0, roms))) {
            val inRoms = romPath.substring(roms + "/Roms/".length)
            // Roms/<System (TAG)>/<file>: a file straight in Roms/ is no game there
            if (inRoms.contains('/') && !inRoms.endsWith("/")) return romPath.substring(roms)
        }
        learnt?.let { (root, id) ->
            if (romPath.startsWith("$root/")) return "/Extra/$id/${romPath.substring(root.length + 1)}"
        }
        val root = extraRoot?.trimEnd('/')?.takeIf { it.isNotEmpty() } ?: return null
        if (!romPath.startsWith("$root/")) return null
        val inside = romPath.substring(root.length + 1)
        if (inside.isEmpty() || inside.endsWith("/")) return null
        return "/Extra/${extraId(root)}/$inside"
    }

    /** The id NX Redux gives a folder added with All files access on. */
    fun extraId(folder: String): String {
        val path = folder.trimEnd('/').ifEmpty { "/" }
        val name = path.substringAfterLast('/').ifEmpty { path }
        return idFor(name, "file://$path")
    }

    /** NX Redux's Sources.idFor: the name made safe (at most 32 characters) and the reference's hash. */
    fun idFor(displayName: String, ref: String): String {
        val kept = buildString {
            for (c in displayName) append(if (c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '_' || c == '-') c else '_')
        }
        val name = kept.replace(Regex("_+"), "_").trim('_', '-').take(32).ifEmpty { "folder" }
        return "$name-${fnv1a32(ref)}"
    }

    /** FNV-1a, 32 bits, of the text's UTF-8 bytes, as 8 hex digits. */
    fun fnv1a32(text: String): String {
        var h = 0x811c9dc5.toInt()
        for (b in text.encodeToByteArray()) {
            h = h xor (b.toInt() and 0xff)
            h *= 0x01000193
        }
        return h.toUInt().toString(16).padStart(8, '0')
    }

    /**
     * The folder a ROM's path most likely sits in as NX Redux sees it: the top folder of its storage
     * (/storage/emulated/0/ROMs for /storage/emulated/0/ROMs/gba/game.gba, /storage/ABCD-1234/Games on a
     * card). Null for a path on no storage volume.
     */
    fun topFolder(romPath: String): String? {
        val volume = Regex("""^(/storage/emulated/\d+|/storage/[^/]+|/sdcard|/mnt/media_rw/[^/]+)/""").find(romPath)?.groupValues?.get(1)
            ?: return null
        val rest = romPath.substring(volume.length + 1)
        val top = rest.substringBefore('/')
        return if (top.isEmpty() || top == rest) null else "$volume/$top"
    }
}
