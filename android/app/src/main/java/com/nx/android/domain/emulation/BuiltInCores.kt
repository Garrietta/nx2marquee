package com.nx.android.domain.emulation

/**
 * The built-in emulation: which libretro core plays each system, with the options it starts with.
 *
 * The cores are NX Redux's (emulation/cores, built by the Android app workflow's `cores` job); their files are
 * `lib<core>_libretro_android.so` in the app's native library folder. The option values follow NX Redux's own
 * (its CoreRegistry), except where NX Redux's app sets a value at run time from its own settings: there the
 * value here is a fixed choice that suits a current phone.
 *
 * The workflow's matrix and [CORES] name the same cores.
 */
data class BuiltInCore(
    /** The core's id (the libretro name NX Redux keys it by). */
    val id: String,
    /** Its file in the app's native library folder. */
    val library: String,
    /** The name the player sees. */
    val name: String,
    /** The files the core opens; anything else is looked for inside a .zip. */
    val extensions: Set<String>,
    /** The core options the game starts with. */
    val options: Map<String, String> = emptyMap(),
    /**
     * The player resumes where the last session ended (a save state written on exit, loaded at the next
     * start). Off for the cores whose states are large and slow to write (Dolphin, Azahar): those games keep
     * their own saves.
     */
    val resume: Boolean = true,
    /** Files the core reads from its system folder when present (BIOS, firmware); none is required. */
    val bios: List<String> = emptyList(),
    /** The core reads the game from a real path only (no zip extraction into memory). */
    val bigContent: Boolean = false,
)

/** The touch pad drawn for a system. */
enum class PadKind { NES, SNES, GB, GBA, DS, N64, VB, POKEMINI, N3DS, GC, WII }

/** One system the built-in player runs. */
data class BuiltInSystem(
    val systemId: String,
    val core: BuiltInCore,
    val pad: PadKind,
    /** libretro device type set on port 0 after the game loads (Dolphin's GameCube pad or sideways Wii Remote). */
    val port0Device: Int? = null,
    /** The picture is taller than wide (two screens one above the other): portrait suits it. */
    val tall: Boolean = false,
    /** The picture's shape (width over height) the skin's screen is cut to; the core's own frame is fitted inside. */
    val aspect: Float = 4f / 3f,
    /** A two-screen console (DS, 3DS): the skin shows its screens apart, the touch screen small under the top one. */
    val dual: DualScreens? = null,
)

/**
 * A two-screen console's screens in the core's one frame (the top screen over the touch screen): each screen's shape
 * and where it is in the frame (0..1 of the frame each way, y down). The skin draws them apart ([PadLayouts]).
 */
data class DualScreens(val topAspect: Float, val bottomAspect: Float, val topSrc: Box, val bottomSrc: Box) {
    companion object {

        /**
         * The top screen, [tw] x [th] pixels, over the touch screen of [bw] x [bh], both centred in the frame. Each is cut half a pixel in
         * from its edge: the picture is smoothed, and one screen's first row would show as a faint line along the other.
         */
        fun stacked(tw: Int, th: Int, bw: Int, bh: Int): DualScreens {
            val w = maxOf(tw, bw).toFloat()
            val h = (th + bh).toFloat()
            fun cut(width: Int, from: Int, height: Int) =
                Box(((w - width) / 2f + 0.5f) / w, (from + 0.5f) / h, ((w + width) / 2f - 0.5f) / w, (from + height - 0.5f) / h)
            return DualScreens(tw.toFloat() / th, bw.toFloat() / bh, cut(tw, 0, th), cut(bw, th, bh))
        }
    }
}

object BuiltInCores {

    /** The emulator choice's id ([com.nx.android.domain.catalog.EmulatorRecipes]). */
    const val ID = "builtin"

    /** libretro's RETRO_DEVICE_JOYPAD. */
    const val JOYPAD = 1

    /** Dolphin's sideways Wii Remote (RETRO_DEVICE_WIIMOTE_SW: (2 << 8) | JOYPAD). */
    const val WIIMOTE_SIDEWAYS = (2 shl 8) or JOYPAD

    val FCEUMM = BuiltInCore(
        "fceumm", "libfceumm_libretro_android.so", "FCEUmm", setOf("nes", "fds", "unf", "unif"),
        bios = listOf("disksys.rom"),
    )
    val SNES9X = BuiltInCore("snes9x", "libsnes9x_libretro_android.so", "Snes9x", setOf("sfc", "smc", "fig", "swc", "bs", "st"))
    val GAMBATTE = BuiltInCore(
        "gambatte", "libgambatte_libretro_android.so", "Gambatte", setOf("gb", "gbc", "dmg"),
        // Game Boy games in the colours a Game Boy Color gives them
        options = mapOf("gambatte_gb_colorization" to "auto"),
    )
    val MGBA = BuiltInCore("mgba", "libmgba_libretro_android.so", "mGBA", setOf("gba", "agb"), bios = listOf("gba_bios.bin"))
    val MELONDSDS = BuiltInCore(
        "melondsds", "libmelondsds_libretro_android.so", "melonDS DS", setOf("nds", "ids", "dsi"),
        options = mapOf(
            // the software renderer: the core's GL one drew white screens in this runner on the phone (a GLES 3.2
            // hardware context; NX Redux sizes and lays it out through video views, which this player does not use)
            "melonds_render_mode" to "software",
            // one frame with the two screens one above the other; the touch screen is the lower one
            "melonds_frontend_layout" to "disabled",
            "melonds_number_of_screen_layouts" to "1",
            "melonds_screen_layout1" to "top-bottom",
            "melonds_screen_gap" to "0",
            "melonds_touch_mode" to "touch",
            "melonds_show_cursor" to "disabled",
            "melonds_show_current_layout" to "disabled",
            "melonds_mic_input" to "silence",
            "melonds_show_mic_state" to "disabled",
        ),
        bios = listOf("bios7.bin", "bios9.bin", "firmware.bin", "dsi_bios7.bin", "dsi_bios9.bin"),
    )
    val MUPEN64PLUS_NEXT = BuiltInCore(
        "mupen64plus_next", "libmupen64plus_next_gles3_libretro_android.so", "Mupen64Plus-Next", setOf("n64", "z64", "v64"),
        options = mapOf(
            "mupen64plus-rdp-plugin" to "gliden64",
            "mupen64plus-rsp-plugin" to "hle",
            // three times the console's 320x240
            "mupen64plus-43screensize" to "960x720",
            "mupen64plus-EnableNativeResFactor" to "0",
        ),
    )
    val MEDNAFEN_VB = BuiltInCore(
        "mednafen_vb", "libmednafen_vb_libretro_android.so", "Beetle VB", setOf("vb", "vboy"),
        options = mapOf("vb_3dmode" to "anaglyph"),
    )
    val POKEMINI = BuiltInCore(
        "pokemini", "libpokemini_libretro_android.so", "PokeMini", setOf("min"),
        options = mapOf("pokemini_60hz_mode" to "enabled", "pokemini_lowpass_filter" to "enabled"),
        bios = listOf("bios.min"),
    )
    val AZAHAR = BuiltInCore(
        "azahar", "libazahar_libretro_android.so", "Azahar",
        setOf("3ds", "3dsx", "z3dsx", "elf", "axf", "cci", "zcci", "cxi", "zcxi", "app"),
        options = mapOf(
            "citra_graphics_api" to "OpenGL",
            "citra_resolution_factor" to "2",
            "citra_use_disk_shader_cache" to "enabled",
            // the top screen above the touch screen, in one frame
            "citra_frontend_layout" to "off",
            "citra_layout_option" to "default",
            // the Default layout's screens at their own sizes and in their own order, so the skin's cuts hold
            "citra_stacked_small_proportion" to "1",
            "citra_swap_screen" to "Top",
            "citra_use_libretro_save_path" to "LibRetro Default",
            "citra_enable_touch_touchscreen" to "enabled",
            "citra_enable_mouse_touchscreen" to "disabled",
            "citra_render_3d" to "off",
        ),
        resume = false,
        bigContent = true,
    )
    private val DOLPHIN_OPTIONS = mapOf(
        "dolphin_renderer" to "Hardware",
        "dolphin_main_cpu_thread" to "enabled",
        "dolphin_sync_gpu" to "disabled",
        "dolphin_osd_enabled" to "disabled",
        "dolphin_shader_compilation_mode" to "3",
        "dolphin_cheats_enabled" to "enabled",
        "dolphin_log_popups_enabled" to "disabled",
        // twice the console's resolution
        "dolphin_efb_scale" to "2",
    )
    val DOLPHIN = BuiltInCore(
        "dolphin", "libdolphin_libretro_android.so", "Dolphin",
        setOf("elf", "dol", "gcm", "iso", "tgc", "wbfs", "ciso", "gcz", "wad", "wia", "rvz", "m3u"),
        options = DOLPHIN_OPTIONS,
        resume = false,
        bigContent = true,
    )

    /** Every core the app carries, in the workflow's order. */
    val CORES: List<BuiltInCore> = listOf(FCEUMM, SNES9X, GAMBATTE, MGBA, MELONDSDS, MUPEN64PLUS_NEXT, MEDNAFEN_VB, POKEMINI, AZAHAR, DOLPHIN)

    private val SYSTEMS: Map<String, BuiltInSystem> = listOf(
        BuiltInSystem("nes", FCEUMM, PadKind.NES),
        BuiltInSystem("fds", FCEUMM, PadKind.NES),
        BuiltInSystem("snes", SNES9X, PadKind.SNES),
        BuiltInSystem("gb", GAMBATTE, PadKind.GB, aspect = 10f / 9f),
        BuiltInSystem("gbc", GAMBATTE, PadKind.GB, aspect = 10f / 9f),
        BuiltInSystem("gba", MGBA, PadKind.GBA, aspect = 3f / 2f),
        BuiltInSystem(
            "nds", MELONDSDS, PadKind.DS, tall = true, aspect = 256f / 384f,
            // melonDS DS's top-bottom frame, no gap: two 256 x 192 screens
            dual = DualScreens.stacked(256, 192, 256, 192),
        ),
        BuiltInSystem("n64", MUPEN64PLUS_NEXT, PadKind.N64),
        BuiltInSystem("vb", MEDNAFEN_VB, PadKind.VB, aspect = 384f / 224f),
        BuiltInSystem("pokemini", POKEMINI, PadKind.POKEMINI, aspect = 96f / 64f),
        BuiltInSystem(
            "3ds", AZAHAR, PadKind.N3DS, tall = true, aspect = 400f / 480f,
            // Azahar's Default layout at proportion 1, unswapped: the 400 x 240 top screen over the 320 x 240 touch
            // screen, centred (NX Redux cuts the same rects)
            dual = DualScreens.stacked(400, 240, 320, 240),
        ),
        BuiltInSystem("gc", DOLPHIN.copy(), PadKind.GC, port0Device = JOYPAD),
        BuiltInSystem("wii", DOLPHIN.copy(
            options = DOLPHIN_OPTIONS + mapOf("dolphin_ir_mode" to "2"),
        ), PadKind.WII, port0Device = WIIMOTE_SIDEWAYS, aspect = 16f / 9f),
    ).associateBy { it.systemId }

    /** The system ids the built-in player runs. */
    val SYSTEM_IDS: Set<String> get() = SYSTEMS.keys

    fun forSystem(systemId: String): BuiltInSystem? = SYSTEMS[systemId]

    /**
     * The game inside a zip: the entry with an extension [core] opens (the largest when there are several, as a
     * disc set's data track is); null when none is.
     */
    fun zipEntry(entries: List<Pair<String, Long>>, core: BuiltInCore): String? =
        entries.filter { (name, _) -> !name.endsWith("/") && extensionOf(name) in core.extensions }
            .maxByOrNull { it.second }?.first

    fun extensionOf(name: String): String = name.substringAfterLast('/').substringAfterLast('.', "").lowercase()

    /** The name a game's battery save and save state are kept under: its file's name without the extension. */
    fun saveStem(fileName: String): String {
        val name = fileName.substringAfterLast('/')
        val dot = name.lastIndexOf('.')
        return (if (dot >= 0) name.substring(0, dot) else name).ifBlank { "game" }
    }
}
