package com.nx.android.domain.catalog

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameSystemsTest {

    private fun id(name: String, vararg folders: String) = GameSystems.identify(name, folders.toList())?.id

    @Test
    fun `an extension only one system uses decides on its own`() {
        assertEquals("snes", id("Super Metroid (USA).sfc", "Download"))
        assertEquals("gba", id("Pokemon Emerald.gba"))
        assertEquals("n64", id("Super Mario 64.z64"))
        assertEquals("switch", id("Zelda.nsp", "Download"))
        assertEquals("3ds", id("Pokemon X.3ds"))
    }

    @Test
    fun `a shared extension needs a folder that names its system`() {
        assertNull(id("Crash Bandicoot.chd", "Download"))
        assertEquals("psx", id("Crash Bandicoot.chd", "PSX", "Roms"))
        assertEquals("ps2", id("God of War.iso", "PlayStation 2"))
        assertEquals("psp", id("Patapon.iso", "psp"))
        assertEquals("snes", id("Mario.zip", "Super Nintendo (SFC)", "Roms"))
        assertEquals("arcade", id("sf2.zip", "mame"))
        assertNull(id("photos.zip", "Download"))
    }

    @Test
    fun `files other programs use are not games outside a system folder`() {
        assertNull(id("README.md", "project"))
        assertNull(id("Module1.vb", "src"))
        assertNull(id("doom2.wad", "Doom"))
        assertNull(id("bios.rom", "Download"))
        assertEquals("md", id("Sonic.md", "Genesis"))
    }

    @Test
    fun `the nearest folder that names a system wins`() {
        assertEquals("segacd", id("Sonic CD.cue", "Sega CD", "PSX"))
        assertEquals("dc", id("Soul Calibur.gdi", "games", "Dreamcast"))
    }

    @Test
    fun `display names drop the tags`() {
        assertEquals("Super Metroid", GameSystems.displayName("Super Metroid (Japan, USA) (En,Ja) [!].sfc"))
        assertEquals("Final Fantasy VII", GameSystems.displayName("Final Fantasy VII (Disc 1).chd"))
        assertEquals("game", GameSystems.displayName("game.nes"))
    }

    @Test
    fun `a scan finds the games, skips media folders, hidden ones and a cue's tracks`() {
        val root = Files.createTempDirectory("scan").toFile()
        fun file(path: String) = File(root, path).apply { parentFile.mkdirs(); writeText("x") }
        file("Roms/SNES/Super Metroid (USA).sfc")
        file("Roms/PSX/Crash/Crash Bandicoot (USA).cue")
        file("Roms/PSX/Crash/Crash Bandicoot (USA) (Track 1).bin")
        file("Roms/PSX/Crash/Crash Bandicoot (USA) (Track 2).bin")
        file("Download/Pokemon Emerald.gba")
        file("Download/notes.md")
        file("DCIM/Camera/game.gba")
        file(".hidden/zelda.sfc")
        val found = RomScan.walk(root, topLevel = true)
        val names = found.map { it.name to it.systemId }.toSet()
        assertEquals(
            setOf(
                "Super Metroid (USA).sfc" to "snes",
                "Crash Bandicoot (USA).cue" to "psx",
                "Pokemon Emerald.gba" to "gba",
            ),
            names,
        )
        assertTrue(found.all { it.size == 1L })
        root.deleteRecursively()
    }

    @Test
    fun `every emulator a system names is in the recipe table`() {
        for (s in GameSystems.ALL) for (e in s.emulators) {
            assertTrue("${s.id} names $e", EmulatorRecipes.byId(e) != null)
        }
        val snes = GameSystems.byId("snes")!!
        // NX Redux plays the SNES; then RetroArch with its core
        assertEquals(listOf("builtin", "nxredux", "retroarch"), EmulatorRecipes.forSystem(snes).map { it.id })
        assertEquals("/data/data/com.retroarch.aarch64/cores/snes9x_libretro_android.so", EmulatorRecipes.retroarchCore(snes, "com.retroarch.aarch64"))
    }

    @Test
    fun `libretro names are tried as the file has them, then with a region`() {
        val names = LibretroThumbnails.names("Super Metroid (Japan, USA) (En,Ja).sfc")
        assertEquals("Super Metroid (Japan, USA) (En,Ja)", names.first())
        assertTrue(names.contains("Super Metroid (USA)"))
        assertEquals(
            "https://raw.githubusercontent.com/libretro-thumbnails/Nintendo_-_Super_Nintendo_Entertainment_System/master/Named_Boxarts/Kirby_s%20Dream%20Land.png",
            LibretroThumbnails.boxUrl("Nintendo - Super Nintendo Entertainment System", "Kirby*s Dream Land"),
        )
    }
}
