package com.nx.android.domain.catalog

import com.nx.android.domain.emulation.BuiltInCores

/**
 * How one emulator app is handed a ROM. The catalog tries, in order: the emulator's own activity with
 * the ROM in [romExtra] (the way ES-DE and Daijishō launch it), then a plain "open this file" (VIEW with
 * the ROM's content URI, limited to the emulator's package), then opening the emulator so the player
 * picks the file there. Packages that are not installed are never offered.
 *
 * @property romExtra the extra that carries the ROM for [activity]
 * @property extraIsPath the extra takes the file's path; otherwise its content URI
 */
data class EmulatorRecipe(
    val id: String,
    val name: String,
    val packages: List<String>,
    val activity: String? = null,
    val romExtra: String? = null,
    val extraIsPath: Boolean = false,
)

object EmulatorRecipes {

    const val RETROARCH = "retroarch"

    /** RetroArch's builds: the 64-bit one first. */
    val RETROARCH_PACKAGES = listOf("com.retroarch.aarch64", "com.retroarch", "com.retroarch.ra32")

    /** RetroArch's activity that starts a core on a ROM. */
    const val RETROARCH_ACTIVITY = "com.retroarch.browser.retroactivity.RetroActivityFuture"

    val ALL: List<EmulatorRecipe> = listOf(
        EmulatorRecipe(RETROARCH, "RetroArch", RETROARCH_PACKAGES),
        EmulatorRecipe("duckstation", "DuckStation", listOf("com.github.stenzek.duckstation"),
            "com.github.stenzek.duckstation.EmulationActivity", "bootPath"),
        EmulatorRecipe("epsxe", "ePSXe", listOf("com.epsxe.ePSXe")),
        EmulatorRecipe("aethersx2", "NetherSX2 / AetherSX2", listOf("xyz.aethersx2.android"),
            "xyz.aethersx2.android.EmulationActivity", "bootPath"),
        EmulatorRecipe("nethersx2", "NetherSX2", listOf("xyz.aethersx2.custom")),
        EmulatorRecipe("ppsspp", "PPSSPP", listOf("org.ppsspp.ppsspp")),
        EmulatorRecipe("ppssppgold", "PPSSPP Gold", listOf("org.ppsspp.ppssppgold")),
        EmulatorRecipe("dolphin", "Dolphin", listOf("org.dolphinemu.dolphinemu"),
            "org.dolphinemu.dolphinemu.ui.main.MainActivity", "AutoStartFile"),
        EmulatorRecipe("dolphinmmjr", "Dolphin MMJR", listOf("org.dolphinemu.mmjr"),
            "org.dolphinemu.dolphinemu.ui.main.MainActivity", "AutoStartFile"),
        EmulatorRecipe("azahar", "Azahar", listOf("org.azahar_emu.azahar", "io.github.azahar_emu.azahar")),
        EmulatorRecipe("lime3ds", "Lime3DS", listOf("io.github.lime3ds.android")),
        EmulatorRecipe("citra", "Citra", listOf("org.citra.citra_emu", "org.citra.citra_emu.canary")),
        EmulatorRecipe("mandarine", "Mandarine", listOf("io.github.mandarine3ds.mandarine")),
        EmulatorRecipe("melonds", "melonDS", listOf("me.magnum.melonds", "me.magnum.melonds.nightly"),
            "me.magnum.melonds.ui.emulator.EmulatorActivity", "uri"),
        EmulatorRecipe("drastic", "DraStic", listOf("com.dsemu.drastic"),
            "com.dsemu.drastic.DraSticActivity", "GAMEPATH", extraIsPath = true),
        EmulatorRecipe("mupen64plusfz", "Mupen64Plus FZ", listOf("org.mupen64plusae.v3.fzurita", "org.mupen64plusae.v3.fzurita.pro")),
        EmulatorRecipe("pizzaboy", "Pizza Boy GBC", listOf("it.dbtecno.pizzaboy", "it.dbtecno.pizzaboypro")),
        EmulatorRecipe("pizzaboygba", "Pizza Boy GBA", listOf("it.dbtecno.pizzaboygba", "it.dbtecno.pizzaboygbapro")),
        EmulatorRecipe("myboy", "My Boy!", listOf("com.fastemulator.gba", "com.fastemulator.gbafree")),
        EmulatorRecipe("yabasanshiro", "Yaba Sanshiro 2", listOf("org.devmiyax.yabasanshioro2", "org.devmiyax.yabasanshioro2.pro")),
        EmulatorRecipe("flycast", "Flycast", listOf("com.flycast.emulator")),
        EmulatorRecipe("redream", "Redream", listOf("io.recompiled.redream")),
        EmulatorRecipe("vita3k", "Vita3K", listOf("org.vita3k.emulator")),
        EmulatorRecipe("cemu", "Cemu", listOf("info.cemu.cemu")),
        EmulatorRecipe("eden", "Eden", listOf("dev.eden.eden_emulator")),
        EmulatorRecipe("citron", "Citron", listOf("org.citron.citron_emu", "org.citron.emu")),
        EmulatorRecipe("sudachi", "Sudachi", listOf("org.sudachi.sudachi_emu")),
        EmulatorRecipe("yuzu", "yuzu", listOf("org.yuzu.yuzu_emu")),
        EmulatorRecipe("strato", "Strato", listOf("org.stratoemu.strato", "emu.strato")),
        // opened by its library path, not the file ([NxRedux]; the launcher's own case)
        EmulatorRecipe(NxRedux.ID, "NX Redux", NxRedux.PACKAGES, NxRedux.ACTIVITY),
        // the app's own player on a core built into the APK (BuiltInCores): no package to look for
        EmulatorRecipe(BuiltInCores.ID, "Built-in", emptyList()),
    )

    private val byId = ALL.associateBy { it.id }

    fun byId(id: String): EmulatorRecipe? = byId[id]

    /**
     * The emulators that play [system], in the order the catalog offers them: the app's built-in player when
     * one of its cores plays the system (so it is the default there), its own standalone ones, NX Redux when it
     * plays the system, then RetroArch when one of its cores plays the system.
     */
    fun forSystem(system: GameSystem): List<EmulatorRecipe> =
        listOfNotNull(byId[BuiltInCores.ID]?.takeIf { BuiltInCores.forSystem(system.id) != null }) +
            system.emulators.mapNotNull { byId[it] } +
            listOfNotNull(byId[NxRedux.ID]?.takeIf { system.id in NxRedux.SYSTEMS }) +
            listOfNotNull(byId[RETROARCH]?.takeIf { system.core != null })

    /** The core file RetroArch loads for [system] inside its own data folder. */
    fun retroarchCore(system: GameSystem, packageName: String): String? =
        system.core?.let { "/data/data/$packageName/cores/${it}_libretro_android.so" }

    /** A player's choice of an app that is not in the table: "app:<package>". */
    const val APP_PREFIX = "app:"
}
