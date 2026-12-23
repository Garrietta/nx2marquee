package com.nx.android.domain.line

import com.nx.android.domain.catalog.GameItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LineTest {
    private fun game(key: String, shelf: String, stop: Stop, verb: Verb = Verb.PLAY) = LineGame(key, key, shelf, shelf, shelf, stop, verb, LineItem.Mine(GameItem.Built(key, key)))

    private val games = listOf(
        game("a", "snes", Stop.READY), game("b", "gba", Stop.READY), game("c", "gba", Stop.READY),
        game("d", Shelves.COMING, Stop.COMING, Verb.STOP), game("e", Shelves.BUILD, Stop.STEP, Verb.BUILD), game("f", Shelves.SOURCES, Stop.STEP, Verb.GET),
        game("g", "n64", Stop.ALL, Verb.LOOK),
    )

    @Test
    fun `the stops stand nearest first and an empty one is left out`() {
        val line = Line.of(games.filter { it.stop != Stop.COMING })
        assertEquals(listOf(Stop.READY, Stop.STEP, Stop.ALL), line.stops.map { it.stop })
        // the fullest console first; the steps in the order they were given
        assertEquals(listOf("gba", "snes"), line.stops[0].shelves.map { it.id })
        assertEquals(listOf(Shelves.BUILD, Shelves.SOURCES), line.stops[1].shelves.map { it.id })
    }

    @Test
    fun `the games played lately stand on Now too, the last one first`() {
        val line = Line.of(games, lately = listOf("c", "a", "gone", "d"))
        assertEquals(Stop.NOW, line.stops[0].stop)
        assertEquals(listOf("c", "a"), line.stops[0].shelves.single().games.map { it.key })
        assertEquals(3, line.stops[1].count)
    }

    @Test
    fun `along ends with the shelf and down with the line`() {
        val line = Line.of(games)
        val b = Spot(Stop.READY, "gba", "b")
        assertEquals("c", line.along(b, 1)?.key)
        assertNull(line.along(b, -1))
        assertNull(line.along(b, 2))
        assertEquals(Spot(Stop.READY, "snes", "a"), line.down(b, 1) { _, _ -> 5 })
        assertNull(line.down(b, -1) { _, _ -> 0 })
        assertNull(line.down(Spot(Stop.ALL, "n64", "g"), 1) { _, _ -> 0 })
    }

    @Test
    fun `a held game stays where the push was given`() {
        val moved = games.map { if (it.key == "e") it.copy(stop = Stop.COMING, shelf = Shelves.COMING, verb = Verb.STOP) else it }
        val held = Line.of(moved, hold = Hold("e", Stop.STEP, Shelves.BUILD))
        assertEquals(Verb.STOP, held.game(Spot(Stop.STEP, Shelves.BUILD, "e"))?.verb)
        assertEquals(1, held.stops.first { it.stop == Stop.COMING }.count)
        assertEquals(2, Line.of(moved).stops.first { it.stop == Stop.COMING }.count)
    }

    @Test
    fun `the stick keeps its place when the line changes under it`() {
        val old = Line.of(games)
        val spot = Spot(Stop.READY, "gba", "b")
        // still there
        assertEquals(spot, Line.of(games.drop(1)).after(old, spot))
        // gone from the shelf: the game that took its place
        assertEquals("c", Line.of(games.filter { it.key != "b" }).after(old, spot)?.key)
        // the shelf went too: the game where it is now, else the stop's first, else the top
        assertEquals(Spot(Stop.COMING, Shelves.COMING, "b"), Line.of(listOf(game("a", "snes", Stop.READY), game("b", Shelves.COMING, Stop.COMING))).after(old, spot))
        assertEquals("a", Line.of(listOf(games[0])).after(old, spot)?.key)
        assertEquals("g", Line.of(listOf(games[6])).after(old, spot)?.key)
        assertNull(Line.EMPTY.after(old, spot))
        assertEquals("b", old.after(Line.EMPTY, null)?.key)
    }

    @Test
    fun `the stick goes with a game that has just become playable`() {
        val old = Line.of(games)
        val spot = Spot(Stop.STEP, Shelves.SOURCES, "f")
        val now = Line.of(games.filter { it.key != "f" } + game("rom:f", "gba", Stop.READY))
        assertEquals(Spot(Stop.READY, "gba", "rom:f"), now.after(old, spot, listOf("rom:f")))
        // under its own key too
        assertEquals("f", Line.of(games.filter { it.key != "f" } + game("f", "gba", Stop.READY)).after(old, spot)?.key)
    }

    @Test
    fun `a game is found on the stop asked for first`() {
        val line = Line.of(games, lately = listOf("c"))
        assertEquals(Stop.NOW, line.find("c")?.stop)
        assertEquals(Stop.READY, line.find("c", Stop.READY)?.stop)
        assertNull(line.find("nothing"))
        assertEquals(Spot(Stop.STEP, Shelves.BUILD, "e"), line.first(Stop.STEP))
    }
}
