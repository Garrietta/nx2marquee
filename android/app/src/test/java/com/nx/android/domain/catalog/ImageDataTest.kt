package com.nx.android.domain.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageDataTest {

    @Test
    fun `a picture in its own address is read, escaped or not`() {
        val bytes = byteArrayOf(-1, -40, -1, -32, 0, 16, 62, 63)
        val text = java.util.Base64.getEncoder().encodeToString(bytes)
        assertEquals(bytes.toList(), ImageData.bytes("data:image/jpeg;base64,$text")!!.toList())
        val escaped = text.replace("+", "%2B").replace("/", "%2f").replace("=", "%3D")
        assertEquals(bytes.toList(), ImageData.bytes("data:image/png;base64,$escaped")!!.toList())
    }

    @Test
    fun `anything else is no picture`() {
        assertNull(ImageData.bytes("https://i.redd.it/box.png"))
        assertNull(ImageData.bytes("data:image/svg+xml,<svg/>"))
        assertNull(ImageData.bytes("data:image/jpeg;base64,"))
        assertFalse(ImageData.isData("data:text/html;base64,AAAA"))
        assertTrue(ImageData.isData("data:image/jpeg;base64,AAAA"))
    }
}
