// Ported from Marquee (Garrietta/ONE-Launcher, branch marquee-redesign, data/RemoteDirectory.kt) so the two apps match a file to
// the same port. Changes: the package, no kotlinx.serialization (nx2Arm reads JSON with org.json, RecompaJson.kt).
package com.nx.android.domain.ports

/** One entry of a remote listing, as Marquee's matcher takes it. */
data class RemoteEntry(
    val name: String,
    val url: String,
    val isFolder: Boolean,
    val sizeBytes: Long? = null,
    val kind: String? = null,
    val category: String? = null
) {
    /**
     * True for a magnet entry: the JSON said kind "magnet", or the
     * URL itself is a magnet: URI (the fallback, so a magnet entry
     * works even when "kind" is missing). A magnet entry is never a
     * game file, whatever its name ends in.
     */
    val isMagnet: Boolean
        get() = kind.equals("magnet", ignoreCase = true) ||
            isMagnetUrl(url)
}

/** True when a URL is a magnet: URI (ignoring surrounding space). */
fun isMagnetUrl(url: String): Boolean =
    url.trim().startsWith("magnet:", ignoreCase = true)
