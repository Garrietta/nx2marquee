package com.nx.android.domain.look

import com.nx.android.domain.catalog.GameSystems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemHeadTest {
    private fun readable(head: SystemHead, name: String) {
        // (words this large and heavy are read at 3 to 1)
        for (ground in listOf(head.top, head.low)) for (ink in listOf(head.ink, head.word)) {
            val c = LookColors.contrast(ink, ground)
            assertTrue("$name: ${Integer.toHexString(ink)} on ${Integer.toHexString(ground)} is $c", c >= 3.0)
        }
        assertTrue(name, head.name.isNotBlank() && head.short.isNotBlank() && head.marks.isNotEmpty())
        // the letterings have the plain letters and digits, and one more
        assertTrue(name, (head.lead + head.name + head.short).all { it.code in 0x20..0x7E || it == '\u00C9' })
    }

    @Test
    fun `every system the app knows has a header of its own`() {
        for (system in GameSystems.ALL) assertTrue(system.id, system.id in SystemHeads.ids)
        for (id in SystemHeads.ids) readable(SystemHeads.of(id), id)
        // no two of them look the same
        val drawn = SystemHeads.ids.map { SystemHeads.of(it) }
        assertEquals(drawn.size, drawn.map { Triple(it.top, it.mark, it.lead + it.name) }.toSet().size)
    }

    @Test
    fun `other names of a system find its header, and an unknown one gets one`() {
        assertEquals(SystemHeads.of("nds"), SystemHeads.of("DS"))
        assertEquals(SystemHeads.of("psx"), SystemHeads.of("ps1"))
        val made = SystemHeads.of("ouya", "Ouya Box")
        assertEquals("OUYA BOX", made.name)
        readable(made, "ouya")
        readable(SystemHeads.of("other"), "other")
        readable(SystemHeads.of("", "Nintendo Something Else Entirely"), "long")
    }
}
