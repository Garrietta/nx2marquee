package com.nx.android.core.ui.nav

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** The hat and the stick as arrows: a step at once, and on by itself while it is held. */
@OptIn(ExperimentalCoroutinesApi::class)
class NavSteerTest {
    private val steps = mutableListOf<NavKey>()

    private fun steering(test: suspend TestScope.(NavSteer) -> Unit) = runTest {
        val steer = NavSteer(backgroundScope) { steps += it }
        test(steer)
        steer.release()
    }

    @Test
    fun `a push is one step`() = steering { steer ->
        steer.at(1f, 0f, 0f, 0f)
        steer.at(0f, 0f, 0f, 0f)
        advanceTimeBy(5_000); runCurrent()
        assertEquals(listOf(NavKey.Right), steps)
    }

    @Test
    fun `held, it goes on until it is let go`() = steering { steer ->
        steer.at(0f, 1f, 0f, 0f)
        advanceTimeBy(NavSteer.FIRST - 1); runCurrent()
        assertEquals(1, steps.size)
        advanceTimeBy(1); runCurrent()
        assertEquals(2, steps.size)
        advanceTimeBy(NavSteer.NEXT * 3); runCurrent()
        assertEquals(List(5) { NavKey.Down }, steps)
        steer.at(0f, 0f, 0f, 0f)
        advanceTimeBy(5_000); runCurrent()
        assertEquals(5, steps.size)
    }

    @Test
    fun `the stick can change direction without the center`() = steering { steer ->
        steer.at(0f, 0f, 0.9f, 0f)
        steer.at(0f, 0f, 0f, 0.9f)
        steer.at(0f, 0f, 0f, -0.9f)
        assertEquals(listOf(NavKey.Right, NavKey.Down, NavKey.Up), steps)
    }

    @Test
    fun `a trembling stick is one step`() = steering { steer ->
        for (x in listOf(0.61f, 0.58f, 0.62f, 0.5f, 0.6f, 0.45f)) steer.at(0f, 0f, x, 0f)
        assertEquals(listOf(NavKey.Right), steps)
        steer.at(0f, 0f, 0.3f, 0f)
        steer.at(0f, 0f, 0.7f, 0f)
        assertEquals(listOf(NavKey.Right, NavKey.Right), steps)
    }

    @Test
    fun `the hat counts before the stick`() = steering { steer ->
        steer.at(-1f, 0f, 0.9f, 0f)
        assertEquals(listOf(NavKey.Left), steps)
    }

    @Test
    fun `a window that comes up over the page lets go`() = steering { steer ->
        steer.at(0f, -1f, 0f, 0f)
        steer.release()
        advanceTimeBy(5_000); runCurrent()
        assertEquals(listOf(NavKey.Up), steps)
    }
}
