package com.nx.android.domain.ports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Platform -> game-extensions dictionary and the game-file gate
 * (v1.6.1). The dictionary is seeded from the live Recompa catalog's
 * accepted formats per platform (verified 2026-11-16); the snapshot
 * test below pins the remote-folder filter against the live
 * remote.json as of the same day.
 */
class GameExtensionsTest {

    @Test
    fun dictionaryCoversEveryCatalogPlatform() {
        // Every id in the live catalog's platforms list (28, verified
        // 2026-11-16) has an entry. "other" is explicit empty — the
        // union applies at lookup time, not in the map.
        val platformIds = listOf(
            "n64", "gamecube", "wiiu", "wii", "ds", "switch", "gba",
            "gbc", "gb", "snes", "nes", "genesis", "32x", "ps1", "ps2",
            "ps3", "psp", "xbox360", "xbox", "amiga", "pc", "dos",
            "ps4", "3ds", "switch2", "mastersystem", "dreamcast", "other"
        )
        assertEquals(28, platformIds.size)
        for (id in platformIds) {
            assertTrue("missing dictionary entry for $id", id in GAME_FILE_EXTENSIONS)
        }
        assertTrue(GAME_FILE_EXTENSIONS["other"]!!.isEmpty())
        // And the seeded values are the catalog's accepted formats.
        assertEquals(setOf("n64", "v64", "z64"), GAME_FILE_EXTENSIONS["n64"])
        assertEquals(setOf("nds"), GAME_FILE_EXTENSIONS["ds"])
        assertEquals(setOf("gb", "gba", "gbc"), GAME_FILE_EXTENSIONS["gb"])
        assertEquals(setOf("hog", "pig"), GAME_FILE_EXTENSIONS["pc"])
        assertEquals(setOf("sfc"), GAME_FILE_EXTENSIONS["snes"])
        assertEquals(setOf("xbe"), GAME_FILE_EXTENSIONS["xbox"])
        assertEquals(setOf("xex"), GAME_FILE_EXTENSIONS["xbox360"])
        assertEquals(setOf("32x"), GAME_FILE_EXTENSIONS["32x"])
        assertEquals(setOf("iso"), GAME_FILE_EXTENSIONS["ps2"])
        assertEquals(setOf("wad", "rvz", "wbfs", "gcz"), GAME_FILE_EXTENSIONS["wii"])
        assertEquals(setOf("nup", "nx"), GAME_FILE_EXTENSIONS["switch2"])
        assertEquals(setOf("sms"), GAME_FILE_EXTENSIONS["mastersystem"])
        assertEquals(setOf("gdi", "cdi", "chd"), GAME_FILE_EXTENSIONS["dreamcast"])
        assertTrue(ALL_GAME_EXTENSIONS.containsAll(listOf("z64", "nds", "nup", "pkg", "cia")))
    }

    @Test
    fun extensionOfExtractsExtensions() {
        assertEquals("z64", extensionOf("file.z64"))
        assertEquals("z64", extensionOf("FILE.Z64"))
        assertEquals("7z", extensionOf("game.7z"))
        assertEquals("zip", extensionOf("https://example.com/a/b.zip/"))
        assertEquals("zip", extensionOf("https://example.com/f.zip?x=1"))
        assertEquals("org", extensionOf("Microsoft Xbox - A - Redump.org"))
        // A URL's host is not a file extension.
        assertNull(extensionOf("https://www.myabandonware.com/"))
        assertNull(extensionOf("http://www.ovagames.com/"))
        assertNull(extensionOf("https://example.com/download/x"))
        // A dot in the middle of a name is not an extension.
        assertNull(extensionOf("New Super Mario Bros. Wii (Wii) (USA)"))
        assertNull(extensionOf("eXoWin3 2.0"))
        assertNull(extensionOf("file"))
        assertNull(extensionOf("file."))
        assertNull(extensionOf(".z64"))
        assertNull(extensionOf(""))
    }

    @Test
    fun gameFileExtensionAcceptsGameFormats() {
        // Every format the brief names, on its own platform and on
        // the union (unknown platform).
        val cases = listOf(
            "z64" to "n64", "nds" to "ds", "iso" to "ps2", "nsp" to "switch",
            "nup" to "switch2", "pkg" to "ps4", "cia" to "3ds",
            "xbe" to "xbox", "xex" to "xbox360"
        )
        for ((ext, platform) in cases) {
            assertTrue("$ext on $platform", isGameFileExtension(ext, platform))
            assertTrue("$ext on union", isGameFileExtension(ext, null))
            assertTrue("$ext for $platform", isGameFile("game.$ext", platform))
        }
        // Archives are platform-agnostic.
        for (ext in listOf("zip", "7z", "rar")) {
            assertTrue(ext, isGameFileExtension(ext, "n64"))
            assertTrue(ext, isGameFileExtension(ext, "other"))
            assertTrue(ext, isGameFile("game.$ext", "ds"))
        }
        assertTrue(isArchiveExtension("zip"))
        assertTrue(isArchiveExtension("ZIP"))
        assertFalse(isArchiveExtension("mkv"))
    }

    @Test
    fun gameFileExtensionRejectsNonGameFormats() {
        for (ext in listOf("mkv", "mp4", "txt", "org", "html")) {
            assertFalse("$ext on n64", isGameFileExtension(ext, "n64"))
            assertFalse("$ext on union", isGameFileExtension(ext, null))
            assertFalse("$ext for ds", isGameFile("file.$ext", "ds"))
        }
        assertFalse(isGameFile("noextension", "n64"))
        assertFalse(isGameFile("noextension", null))
        assertFalse(isGameFile("", null))
    }

    @Test
    fun gameFileExtensionIsPlatformSpecific() {
        // .nds is a DS format, not an N64 one.
        assertTrue(isGameFile("game.nds", "ds"))
        assertFalse(isGameFile("game.nds", "n64"))
        assertTrue(isGameFile("game.iso", "ps2"))
        assertFalse(isGameFile("game.iso", "n64"))
        // "other", an unknown id, and a blank platform all use the
        // union across platforms.
        assertTrue(isGameFile("game.nds", "other"))
        assertTrue(isGameFile("game.nup", "other"))
        assertTrue(isGameFile("game.nds", "unknown-platform"))
        assertTrue(isGameFile("game.nds", ""))
        assertTrue(isGameFile("game.nds", null))
        // But the union never admits a non-game format.
        assertFalse(isGameFile("movie.mkv", "other"))
        assertFalse(isGameFile("movie.mkv", null))
        assertEquals(ALL_GAME_EXTENSIONS, extensionsForPlatform("other"))
        assertEquals(ALL_GAME_EXTENSIONS, extensionsForPlatform("unknown-platform"))
        assertEquals(ALL_GAME_EXTENSIONS, extensionsForPlatform(null))
        assertEquals(setOf("nds"), extensionsForPlatform("ds"))
    }

    @Test
    fun isGameFileReadsNameOrUrl() {
        // The Eidos case: the name has no extension, the URL ends
        // in ".zip" — either side saying "game file" is enough.
        assertTrue(
            isGameFile(
                "Pokemon Black (NDS) (USA)", "ds",
                "https://archive.org/download/pkmn_collection/NDS/Pokemon%20-%20Black%20Version%20%28USA%29.zip"
            )
        )
        // A name with a dot in it but no extension still reads the URL.
        assertTrue(
            isGameFile(
                "New Super Mario Bros. Wii (Wii) (USA)", "wii",
                "https://archive.org/download/Wii-Redump-2024-Individual-Games-Part4/New%20Super%20Mario%20Bros.%20Wii%20%28USA%29.zip"
            )
        )
        // A Redump index: no extension on either side.
        assertFalse(
            isGameFile(
                "Microsoft Xbox - A - Redump", "xbox",
                "https://example.com/download/microsoft_xbox_a"
            )
        )
        // Site links: the ".com" is the host, not a file extension —
        // even though "com" is a DOS extension.
        assertFalse(isGameFile("MyAbandonware", null, "https://www.myabandonware.com/"))
        assertFalse(isGameFile("Ovagames", null, "http://www.ovagames.com/"))
        assertFalse(isGameFile("VetusWare", null, "https://vetusware.com/"))
        // And a real DOS .com file still counts.
        assertTrue(isGameFile("game.com", "dos"))
    }

    @Test
    fun remoteBrowserFilterKeepsFoldersAndGameFilesOnly() {
        val entries = listOf(
            RemoteEntry("My Games", "https://example.com/games/", true),
            RemoteEntry("Pokemon Black (NDS) (USA)", "https://example.com/pokemon-black.zip", false),
            RemoteEntry("Ocarina of Time.z64", "https://example.com/oot.z64", false),
            RemoteEntry("The Last Airbender (2010).mkv", "https://example.com/airbender.mkv", false),
            RemoteEntry("Microsoft Xbox - A - Redump", "https://example.com/download/microsoft_xbox_a", false),
            RemoteEntry("[TOSEC-ISO] 3DO", "https://example.com/download/tosec_3do", false),
            RemoteEntry("readme.txt", "https://example.com/readme.txt", false),
            RemoteEntry("index.html", "https://example.com/index.html", false)
        )
        val shown = filterRemoteEntriesToGameFiles(entries)
        assertEquals(
            listOf("My Games", "Ocarina of Time.z64", "Pokemon Black (NDS) (USA)"),
            shown.map { it.name }.sorted()
        )
        // Folders are navigation, never filtered.
        assertTrue(isGameFileRemoteEntry(entries[0]))
        assertFalse(isGameFileRemoteEntry(entries[3]))
        assertFalse(isGameFileRemoteEntry(entries[4]))
    }

    @Test
    fun remoteBrowserFilterKeepsMagnetEntries() {
        // Magnet entries are copyable links, not files — they pass
        // the display filter even though they are not game files,
        // including one whose name ends in a game extension (.zip).
        // A non-game file is still hidden.
        val magnetUri =
            "magnet:?xt=urn:btih:9c6e87aaca8a26f4755d44079d5575b1732428f6" +
                "&dn=Acorn%20-%20Archimedes"
        val entries = listOf(
            RemoteEntry(
                "Acorn - Archimedes", magnetUri, false, kind = "magnet"
            ),
            RemoteEntry(
                "Redump/Microsoft - Xbox 360/007 - Blood Stone (Japan).zip",
                magnetUri, false, kind = "magnet"
            ),
            // Scheme fallback: a magnet: URL with no kind at all.
            RemoteEntry("No-Intro System", magnetUri, false),
            RemoteEntry("Ocarina of Time.z64", "https://example.com/oot.z64", false),
            RemoteEntry("readme.txt", "https://example.com/readme.txt", false)
        )
        val shown = filterRemoteEntriesToGameFiles(entries)
        assertEquals(
            listOf(
                "Acorn - Archimedes",
                "No-Intro System",
                "Ocarina of Time.z64",
                "Redump/Microsoft - Xbox 360/007 - Blood Stone (Japan).zip"
            ),
            shown.map { it.name }.sorted()
        )
        assertTrue(isGameFileRemoteEntry(entries[0]))
        assertTrue(isGameFileRemoteEntry(entries[1]))
        assertTrue(isGameFileRemoteEntry(entries[2]))
        assertFalse(isGameFileRemoteEntry(entries[4]))
    }

    // ---- Filename platform tags (v1.8.1) ----

    @Test
    fun platformTagFromFileNameExtractsKnownTags() {
        assertEquals(
            "wiiu",
            platformTagFromFileName("Legend of Zelda Breath of the Wild (Wii U) (USA)")
        )
        assertEquals("ds", platformTagFromFileName("Pokemon Black (NDS) (USA)"))
        assertEquals("switch", platformTagFromFileName("Game (Switch) (USA)"))
        assertEquals("gb", platformTagFromFileName("Pokemon Blue (GB) (USA)"))
        assertEquals("gamecube", platformTagFromFileName("Mario Kart Double Dash (GC) (USA)"))
        assertEquals("ps2", platformTagFromFileName("Game (PS2) (USA)"))
        assertEquals("xbox360", platformTagFromFileName("Game (X360) (USA)"))
        assertEquals("3ds", platformTagFromFileName("Game (3DS) (USA)"))
        assertEquals("switch2", platformTagFromFileName("Game (Switch 2) (USA)"))
        assertEquals("mastersystem", platformTagFromFileName("Game (Master System) (USA)"))
        assertEquals("genesis", platformTagFromFileName("Game (Mega Drive) (USA)"))
        assertEquals("psvita", platformTagFromFileName("Game (PS Vita) (USA)"))
        // A region tag before the platform tag does not hide it.
        assertEquals("wiiu", platformTagFromFileName("Game (USA) (Wii U)"))
        // Full platform names map too.
        assertEquals("ds", platformTagFromFileName("Game (Nintendo DS) (USA)"))
        assertEquals("ps1", platformTagFromFileName("Game (PlayStation) (USA)"))
    }

    @Test
    fun platformTagFromFileNameSkipsNonPlatformTags() {
        assertNull(platformTagFromFileName("The Legend of Zelda - Ocarina of Time (USA).z64"))
        // "(SAT)" is not a verified tag — the catalog has no
        // "saturn" platform id — so it is ignored, never a veto.
        assertNull(platformTagFromFileName("Game (SAT) (USA)"))
        assertNull(platformTagFromFileName("Game (Disc 1) (USA)"))
        assertNull(platformTagFromFileName("Game (En,Fr,De) (USA)"))
        assertNull(platformTagFromFileName("Game (Japan) (USA)"))
        assertNull(platformTagFromFileName("Pokémon Pokopia [0400A3A01EE4C000][v655360].nup"))
        assertNull(platformTagFromFileName("Game.zip"))
        assertNull(platformTagFromFileName(""))
    }

    @Test
    fun platformConsistencyBlocksConflictAndPassesMatch() {
        assertFalse(isPlatformConsistent("Game (Wii U) (USA)", "switch"))
        assertTrue(isPlatformConsistent("Game (Switch) (USA)", "switch"))
        assertTrue(isPlatformConsistent("Game (USA)", "switch"))
        assertTrue(isPlatformConsistent("Game.zip", "switch"))
        // Unknown platform: the check does not apply.
        assertTrue(isPlatformConsistent("Game (Wii U) (USA)", null))
        assertTrue(isPlatformConsistent("Game (Wii U) (USA)", ""))
        assertTrue(isPlatformConsistent("Game (Wii U) (USA)", "other"))
        // Unrecognized tag: does not block.
        assertTrue(isPlatformConsistent("Game (SAT) (USA)", "switch"))
        // The URL carries the tag when the name does not.
        assertFalse(
            isPlatformConsistent(
                "Game", "switch",
                fileUrl = "https://example.com/Game%20(Wii%20U).zip"
            )
        )
        assertTrue(
            isPlatformConsistent(
                "Game", "switch",
                fileUrl = "https://example.com/Game%20(Switch).zip"
            )
        )
        // A folder name in the URL is not read — only the last
        // path segment is.
        assertTrue(
            isPlatformConsistent(
                "Game", "switch",
                fileUrl = "https://example.com/wii-u-retail-nus-usa/Game.7z"
            )
        )
    }

    @Test
    fun platformTagExcludesGroupsFromTheGameTitle() {
        // "James Pond 2: Robocod (Amiga)" is an N64 port of an
        // Amiga game — the "(Amiga)" in a file named after it is
        // the title talking, not the file, so it must not veto.
        assertTrue(
            isPlatformConsistent(
                "James Pond 2: Robocod (Amiga).zip", "n64",
                "James Pond 2: Robocod (Amiga)"
            )
        )
        // But a real file tag after the title's group still vetoes:
        // "Tyrian (DOS) (Wii U)" is a Wii U file, and the "(Wii U)"
        // after the title's "(DOS)" is the tag that says so.
        assertFalse(
            isPlatformConsistent(
                "Tyrian (DOS) (Wii U).zip", "dos", "Tyrian (DOS)"
            )
        )
        assertFalse(
            isPlatformConsistent(
                "Super Mario All-Stars (SNES) (Wii U).zip", "snes",
                "Super Mario All-Stars (SNES)"
            )
        )
        // And a file whose only tag is the title's own still matches.
        assertTrue(
            isPlatformConsistent(
                "Tyrian (DOS).zip", "dos", "Tyrian (DOS)"
            )
        )
    }
}
