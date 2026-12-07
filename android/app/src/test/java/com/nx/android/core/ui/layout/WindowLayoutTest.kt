package com.nx.android.core.ui.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The layout decisions for the four windows of a Galaxy Z Fold8, and a landscape phone. */
class WindowLayoutTest {

    private val coverUpright = WindowLayout(475f, 750f)
    private val coverOnSide = WindowLayout(750f, 475f)
    private val innerOnSide = WindowLayout(930f, 700f)
    private val innerUpright = WindowLayout(700f, 930f)
    private val phoneOnSide = WindowLayout(915f, 412f)

    @Test
    fun `the cover screen upright has the tabs at the bottom and one pane`() {
        assertEquals(WidthClass.COMPACT, coverUpright.widthClass)
        assertTrue(coverUpright.portrait)
        assertTrue(coverUpright.bottomTabs)
        assertFalse(coverUpright.twoPane)
        assertTrue(coverUpright.fullWidthSheets)
        assertFalse(coverUpright.agentDrawer)
        assertTrue(coverUpright.tallLibrary)
    }

    @Test
    fun `the cover screen on its side is short, with the tabs on top and two panes`() {
        assertFalse(coverOnSide.bottomTabs)
        assertTrue(coverOnSide.condensedTopBar)
        assertTrue(coverOnSide.short)
        assertTrue(coverOnSide.twoPane)
        assertFalse(coverOnSide.fullWidthSheets)
        assertFalse(coverOnSide.agentDrawer)
        assertFalse(coverOnSide.tallLibrary)
    }

    @Test
    fun `the inner screen either way has two panes and the tall library`() {
        for (inner in listOf(innerOnSide, innerUpright)) {
            assertFalse(inner.bottomTabs)
            assertTrue(inner.twoPane)
            assertFalse(inner.short)
            assertTrue(inner.tallLibrary)
            assertTrue(inner.condensedTopBar)
        }
        assertTrue(innerOnSide.agentDrawer)
        assertFalse(innerUpright.agentDrawer)
        assertEquals(WidthClass.EXPANDED, innerOnSide.widthClass)
        assertEquals(HeightClass.EXPANDED, innerUpright.heightClass)
    }

    @Test
    fun `a landscape phone keeps the layout the app was drawn for`() {
        assertFalse(phoneOnSide.bottomTabs)
        assertTrue(phoneOnSide.short)
        assertTrue(phoneOnSide.agentDrawer)
        assertFalse(WindowLayout(1280f, 800f).condensedTopBar)
    }
}
