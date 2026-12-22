package com.nx.android.domain.catalog

import java.util.Base64

/** Pictures written in their own address ("data:image/jpeg;base64,..."), as a results page carries its small copies. */
object ImageData {
    fun isData(address: String): Boolean = address.startsWith("data:image/")

    /** The picture's bytes; null when [address] is an ordinary one, or not readable. */
    fun bytes(address: String): ByteArray? {
        if (!isData(address)) return null
        val comma = address.indexOf(',')
        if (comma < 0 || !address.substring(0, comma).endsWith(";base64")) return null
        // a page may have escaped the characters an address cannot hold
        val text = address.substring(comma + 1).replace("%2B", "+", ignoreCase = true).replace("%2F", "/", ignoreCase = true)
            .replace("%3D", "=", ignoreCase = true)
        return runCatching { Base64.getMimeDecoder().decode(text) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }
}
