package com.nx.android.app.nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackStackTest {
    // "settings/look" and "settings/games" are one place
    private val rules = BackStack("home") { a, b -> a.substringBefore('/') == b.substringBefore('/') }

    @Test
    fun `a place opens over the others and back leads down to the home`() {
        val stack = rules.open(rules.open(listOf("home"), "bench"), "builds")
        assertEquals(listOf("home", "bench", "builds"), stack)
        assertEquals(listOf("home", "bench"), rules.back(stack))
        assertEquals(listOf("home"), rules.back(listOf("home", "bench")))
        assertNull(rules.back(listOf("home")))
    }

    @Test
    fun `going to a place that is under the page goes back to it`() {
        val stack = listOf("home", "bench", "settings/look", "community")
        assertEquals(listOf("home", "bench", "settings/games"), rules.open(stack, "settings/games"))
        assertEquals(listOf("home", "bench"), rules.open(stack, "bench"))
        assertEquals(listOf("home"), rules.open(stack, "home"))
    }

    @Test
    fun `a root place stands alone over the home`() {
        assertEquals(listOf("home", "ports"), rules.root("ports"))
        assertEquals(listOf("home"), rules.root("home"))
    }

    @Test
    fun `a kept stack comes back whole, whatever was kept`() {
        assertEquals(listOf("home", "bench", "builds"), rules.restored(listOf("home", "bench", "builds")))
        assertEquals(listOf("home", "builds"), rules.restored(listOf("builds")))
        assertEquals(listOf("home", "bench"), rules.restored(listOf("bench", "home", "builds", "bench")))
        assertEquals(listOf("home"), rules.restored(emptyList()))
    }
}
