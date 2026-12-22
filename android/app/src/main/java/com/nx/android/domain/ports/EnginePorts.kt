package com.nx.android.domain.ports

/**
 * Two recompilers that build a game on the phone from the player's own dump, each in an app of its own: Banana Native (Switch 2)
 * and Pokémon FullDex (the 3DS Pokémon games). Neither can be compiled into Marquee the way the Switch engine is: Banana Native
 * shares that engine's Java package and library names, and FullDex's 3DS part is not in its public source. So Marquee lists their
 * games with everything else, gets the app, finds the player's file, and starts that very game in it.
 */
object EnginePorts {

    const val BANANA = "banana"
    const val FULLDEX = "fulldex"

    const val BANANA_SITE = "https://git.eden-emu.dev/Wick3dPhant0m/BananaNative/releases"
    const val FULLDEX_REPO = "mamesj/fulldex"

    /** FullDex's newest release with an Android app when this was written; [ports] takes a newer one once it was asked for. */
    val FULLDEX_RELEASE = PortFork(
        repo = FULLDEX_REPO,
        displayName = "Pokémon FullDex",
        packageName = "io.github.mamesj.pokemonds",
        latestTag = "v1.9.3",
        latestAssetName = "pokemon-ds-wide-android.apk",
        latestAssetUrl = "https://github.com/$FULLDEX_REPO/releases/download/v1.9.3/pokemon-ds-wide-android.apk",
        latestAssetSize = 117_899_392,
    )

    /**
     * @property id the game's title ID (Banana Native's title_id) or FullDex's game code
     * @property file what its file's name looks like, beside the title ID
     */
    private class Row(val id: String, val name: String, val file: String, val supported: Boolean = false, val titleId: String = id)

    // Banana Native's own list (its README and the r0.4.0-preview notes); [supported]: its word for a game that was played
    private val SWITCH2 = listOf(
        Row("040074A01BF12000", "Donkey Kong Bananza", "donkey.?kong.?bananza", supported = true),
        Row("04007EF01F8AE000", "Fire Emblem: Fortune's Weave", "fortune.?s.?weave", supported = true),
        Row("04003F40232DE000", "Hyrule Warriors: Age of Imprisonment", "age.of.imprisonment", supported = true),
        Row("0400C3F00006E000", "Mario Kart World", "mario.?kart.?world", supported = true),
        Row("0400A3A01EE4C000", "Pokémon Pokopia", "pokopia", supported = true),
        Row("0400E88025B1A000", "Star Fox", "^star.?fox(?!.?(64|adventures|zero|assault|command|2))", supported = true),
        Row("0400453019AA8001", "Xenoblade Chronicles X: Definitive Edition – Nintendo Switch 2 Edition", "xenoblade.chronicles.x\\b.*$S2", supported = true),
        Row("040041E0212AE000", "Fast Fusion", "fast.?fusion"),
        Row("040077201BE50000", "Kirby Air Riders", "kirby.?air.?riders"),
        Row("04004D300C5AE001", "Kirby and the Forgotten Land – Nintendo Switch 2 Edition", "forgotten.land.*$S2"),
        Row("0400486024DEC000", "The Legend of Zelda: Ocarina of Time", "ocarina.of.time"),
        Row("", "The Legend of Zelda: Tears of the Kingdom – Nintendo Switch 2 Edition", "tears.of.the.kingdom.*$S2"),
        Row("0400D4201C6EA000", "Mario Tennis Fever", "mario.?tennis.?fever"),
        Row("040057C02159A000", "Nintendo Switch 2 Welcome Tour", "welcome.?tour"),
        Row("04008E001F098000", "Nintendo Switch Sports Resort", "switch.?sports.?resort"),
        Row("040032B023CA4000", "Orbitals", "\\borbitals\\b"),
        Row("0400C76024710000", "PRAGMATA", "pragmata"),
        Row("0400569027BF4000", "Resident Evil 4", "resident.?evil.?4"),
        Row("0400921025B32000", "Sonic Frontiers Definitive Edition", "sonic.?frontiers.*definitive"),
        Row("0400380020056000", "Splatoon Raiders", "splatoon.?raiders"),
        Row("040015100B514001", "Super Mario Bros. Wonder – Nintendo Switch 2 Edition", "wonder.*$S2"),
        Row("", "Super Mario Odyssey – Nintendo Switch 2 Edition", "mario.?odyssey.*$S2"),
        Row("0400245021D2C000", "Yoshi and the Mysterious Book", "mysterious.?book"),
    )

    // FullDex's 3DS games and its codes for them (frontend/n3ds.h)
    private val N3DS = listOf(
        Row("EKJA", "Pokémon X", "$POKE.?x\\b", titleId = "0004000000055D00"),
        Row("EK2A", "Pokémon Y", "$POKE.?y\\b", titleId = "0004000000055E00"),
        Row("ECRA", "Pokémon Omega Ruby", "omega.?ruby", titleId = "000400000011C400"),
        Row("ECLA", "Pokémon Alpha Sapphire", "alpha.?sapphire", titleId = "000400000011C500"),
        Row("A2AA", "Pokémon Ultra Sun", "ultra.?sun\\b", titleId = "00040000001B5000"),
        Row("A2BA", "Pokémon Ultra Moon", "ultra.?moon\\b", titleId = "00040000001B5100"),
    )

    /** Every game of the two apps as a port each. [fulldex]: its newest release, when one was asked for. */
    fun ports(fulldex: PortFork? = null): List<Port> = SWITCH2.map(::banana) + N3DS.map { fulldexPort(it, fulldex ?: FULLDEX_RELEASE) }

    private fun banana(row: Row) = Port(
        id = "banana:" + row.id.ifEmpty { row.name },
        title = "Banana Native",
        game = row.name,
        system = "Nintendo Switch 2",
        type = "recomp",
        repo = "",
        releasesUrl = BANANA_SITE,
        packageNames = listOf("dev.bananative.android"),
        fileExtensions = listOf(".nup", ".nx"),
        fileNameRegex = pattern(row),
        requiredDump = "Your own dump as a .nup or .nx file. Banana Native decrypts nothing, so an .nsp or .xci does not work.",
        minAndroid = 33,
        platformId = "switch2",
        platformName = "Nintendo Switch 2",
        description = (if (row.supported) "Banana Native lists this game as supported. " else "Banana Native lists this game as experimental. ") +
            "It is recompiled on the phone from your own dump the first time, then plays natively.",
        engine = BANANA,
        engineGame = row.id,
    )

    private fun fulldexPort(row: Row, release: PortFork) = Port(
        id = "fulldex:" + row.id,
        title = "Pokémon FullDex",
        game = row.name,
        system = "Nintendo 3DS",
        type = "recomp",
        repo = FULLDEX_REPO,
        releasesUrl = "https://github.com/$FULLDEX_REPO/releases",
        packageNames = listOf("io.github.mamesj.pokemonds"),
        fileExtensions = listOf(".3ds", ".cci"),
        fileNameRegex = pattern(row),
        requiredDump = "Your own decrypted .3ds dump. FullDex does not take a .cia.",
        minAndroid = 24,
        platformId = "3ds",
        platformName = "Nintendo 3DS",
        description = "FullDex plays this game in beta. Its code is recompiled on the phone from your own dump once, then it plays natively.",
        forks = listOf(release),
        engine = FULLDEX,
        engineGame = row.id,
    )

    private fun pattern(row: Row) = listOf(row.titleId, row.file).filter { it.isNotEmpty() }.joinToString("|") { "(?:$it)" }

    /**
     * The catalog's [ports] with the two apps' games: where the catalog has a Switch 2 or 3DS port of the same game its art goes to
     * ours and the row is not listed twice.
     */
    fun merge(ports: List<Port>, fulldex: PortFork? = null): List<Port> {
        val own = ports(fulldex)
        val same = HashMap<Port, Port>()
        for (port in ports) {
            if (port.platformId != "switch2" && port.platformId != "3ds") continue
            own.firstOrNull { it.platformId == port.platformId && bare(it.game) == bare(port.game.ifBlank { port.title }) }?.let { same[it] = port }
        }
        val taken = same.values.toSet()
        return ports.filter { it !in taken } + own.map { p ->
            val art = same[p] ?: return@map p
            p.copy(coverArtUrl = art.coverArtUrl, heroArtUrl = art.heroArtUrl, logoArtUrl = art.logoArtUrl, screenshotUrl = art.screenshotUrl)
        }
    }

    /** A title's words without the maker's marks: "Pokémon Pokopia" and "Pokopia" are one game. */
    private fun bare(title: String): String = normalizeForTokens(title).split(NON_ALNUM_REGEX)
        .filter { it.isNotEmpty() && it !in setOf("the", "pokemon", "nintendo", "switch", "2", "edition") }.joinToString(" ")
        .ifEmpty { normalizeForTokens(title) }
}

private const val S2 = "(?:switch.?2|\\bs2\\b|\\bns2\\b|\\bnsw2\\b)"
private const val POKE = "pok[e\u00e9]mon"
