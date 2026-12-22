package com.nx.android.domain.ports

/**
 * The art of a Ports page card: the picture (the addresses to try, in order: the first one that answers is kept
 * under the first one's name) and the title logo laid over a picture that has none.
 */
data class CardArt(val picture: List<String>, val logo: List<String>) {
    /** The name the picture is kept under (the first address); "" when the game has no art at all. */
    val pictureKey: String get() = picture.firstOrNull().orEmpty()
    val logoKey: String get() = logo.firstOrNull().orEmpty()
}

/** Where a port game's card art comes from: the catalog's SteamGridDB and IGDB art, small copies first. */
object StoreArt {

    private const val SGDB = "cdn2.steamgriddb.com/"

    /**
     * The card art of [game]: the wide key art (SteamGridDB's hero, its logo over it), else a 16:9 screenshot
     * (logo over it too), else the cover (box art: it carries its own title, so no logo).
     */
    fun forGame(game: PortGame): CardArt {
        val hero = game.ports.firstNotNullOfOrNull { p -> p.heroArtUrl.takeIf { it.isNotBlank() } }
        val logo = game.ports.firstNotNullOfOrNull { p -> p.logoArtUrl.takeIf { it.isNotBlank() } }
        val shot = game.ports.firstNotNullOfOrNull { p -> p.screenshotUrl.takeIf { it.isNotBlank() } }
        val cover = game.ports.firstNotNullOfOrNull { p -> p.coverArtUrl.takeIf { it.isNotBlank() } }
        val wide = hero ?: shot
        val picture = when {
            wide != null -> tries(wide) + listOfNotNull(shot.takeIf { it != wide }, cover).flatMap(::tries)
            cover != null -> tries(cover)
            else -> emptyList()
        }
        return CardArt(picture, if (wide != null && logo != null) tries(logo) else emptyList())
    }

    /** The box art of [game] (a cover, taller than wide), the first address first; empty when it has none. */
    fun box(game: PortGame): List<String> =
        game.ports.firstNotNullOfOrNull { p -> p.coverArtUrl.takeIf { it.isNotBlank() } }?.let(::tries).orEmpty()

    /** An address and, first, its small copy where the host has one. */
    fun tries(url: String): List<String> = listOfNotNull(thumb(url), url).distinct()

    /**
     * SteamGridDB's small copy of one of its images (a hero's, a grid's, a logo's), or null for any other address.
     * The card needs no more than about a thousand pixels across; the full images are up to 3840.
     */
    fun thumb(url: String): String? {
        val at = url.indexOf(SGDB)
        if (at < 0) return null
        val rest = url.substring(at + SGDB.length)
        val slash = rest.indexOf('/')
        if (slash <= 0) return null
        val kind = rest.substring(0, slash)
        val file = rest.substring(slash + 1)
        val stem = file.substringBeforeLast('.')
        if (stem.isEmpty() || '/' in stem) return null
        val base = url.substring(0, at + SGDB.length)
        return when (kind) {
            "hero" -> "${base}hero_thumb/$stem.jpg"
            "grid" -> "${base}thumb/$stem.jpg"
            "logo" -> "${base}logo_thumb/$stem.png"
            else -> null
        }
    }
}
