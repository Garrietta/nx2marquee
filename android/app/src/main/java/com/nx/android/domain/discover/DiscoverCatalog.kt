package com.nx.android.domain.discover

import com.nx.android.domain.recomp.RecompTitle

/**
 * One game the porter knows: a row of `docs/PORT_CHECKLIST.md`.
 *
 * The checklist is generated from the profiles (`docs/gen_tables.py`) and the build copies it into
 * the app's assets, so this is the list of the commit the app was built from - the same list the
 * builds page's "supported games" cover shows.
 *
 * @property titleId the base game's title ID, upper case (16 hex digits)
 * @property ported the row is checked: the game has its own `android.tsv`
 * @property status the profile's Android status (playable / wip / boots / experimental); empty for a
 *   game that has a profile only (the port would be an experimental one)
 * @property facts the rest of the row as the checklist writes it (version, frame rate, notes, credit)
 * @property recomp the Switch engine Marquee carries (Peanuts Native) builds it: its builds go there
 * @property porter nx2arm's own porter has an Android port of it (the other way to build it)
 */
data class CatalogGame(
    val titleId: String,
    val name: String,
    val ported: Boolean,
    val status: String,
    val facts: List<String>,
    val recomp: Boolean = false,
    val porter: Boolean = ported,
) {
    /** How far the porter's profile goes, in the four steps the page shows. */
    val readiness: Readiness
        get() = when {
            !ported -> Readiness.PROFILE_ONLY
            status == "playable" -> Readiness.PLAYABLE
            status == "experimental" -> Readiness.EXPERIMENTAL
            else -> Readiness.IN_PROGRESS
        }
}

/** The four kinds of row the page tells apart (one status color each). */
enum class Readiness { PLAYABLE, IN_PROGRESS, EXPERIMENTAL, PROFILE_ONLY }

/** Reads the checklist's rows. */
object DiscoverCatalog {

    /** The Android statuses a profile can carry (`android.tsv`'s `status`). */
    val STATUSES = setOf("playable", "wip", "boots", "experimental")

    /**
     * A row: `- [x] Name · `0100...` · fact · fact`. The name runs up to the title ID (a name may
     * hold a middle dot of its own); the facts are what follows it.
     */
    private val ROW = Regex("""^\s*- \[([ xX])] (.+?) · `([0-9A-Fa-f]{16})`(?: · (.*))?\s*$""")

    /**
     * The games of the checklist, in its order (alphabetical by name).
     *
     * Anything that is not a row (the header, the notes, a broken line) is skipped; a title ID that
     * comes twice keeps its first row. An empty or missing list gives no games - the page says so.
     */
    fun parse(markdown: String): List<CatalogGame> {
        val seen = HashSet<String>()
        val games = ArrayList<CatalogGame>()
        for (line in markdown.lineSequence()) {
            val m = ROW.matchEntire(line) ?: continue
            val titleId = m.groupValues[3].uppercase()
            if (!seen.add(titleId)) continue
            val ported = m.groupValues[1].isNotBlank()
            val facts = m.groupValues[4].split(" · ").map { it.trim() }.filter { it.isNotEmpty() }
            val status = facts.firstOrNull()?.lowercase()?.takeIf { ported && it in STATUSES }.orEmpty()
            games += CatalogGame(
                titleId = titleId,
                name = m.groupValues[2].trim(),
                ported = ported,
                status = status,
                facts = if (status.isEmpty()) facts else facts.drop(1),
            )
        }
        return games
    }

    /**
     * The checklist's games with the Switch engine's ([titles]) merged in: a game both know is one row (built by the engine), one only
     * the engine knows is a row of its own, and one the porter had no port of is a ported game now.
     */
    fun withRecomp(games: List<CatalogGame>, titles: List<RecompTitle>): List<CatalogGame> {
        if (titles.isEmpty()) return games
        val byId = titles.associateBy { it.titleId.uppercase() }
        val known = games.mapTo(HashSet()) { it.titleId }
        val merged = games.map { game ->
            val title = byId[game.titleId] ?: return@map game
            if (game.ported) game.copy(recomp = true)
            else game.copy(ported = true, status = statusOf(title), recomp = true, porter = false)
        }
        return merged + byId.values.filter { it.titleId.uppercase() !in known }.map {
            CatalogGame(it.titleId.uppercase(), it.name, ported = true, status = statusOf(it), facts = emptyList(), recomp = true, porter = false)
        }
    }

    // the engine's table marks only what is still being brought up; the rest it lists as games it builds
    private fun statusOf(title: RecompTitle) = if (title.early) "wip" else "playable"
}
