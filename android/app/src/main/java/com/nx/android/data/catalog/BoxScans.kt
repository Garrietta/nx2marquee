package com.nx.android.data.catalog

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import com.nx.android.core.di.ApplicationCoroutineScope
import com.nx.android.data.ports.PortArt
import com.nx.android.domain.catalog.LibretroThumbnails
import com.nx.android.domain.look.BoxNames
import com.nx.android.domain.look.ShelfMedias
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Scans of the real box fronts (libretro-thumbnails), for the Shelf look: only they have a box's own shape. The names of
 * the scans there are come with the app (assets/boxes, one list a system), so a game is asked for once, by its right
 * name. The pictures are kept with the Ports page's ([PortArt]).
 */
@Singleton
class BoxScans @Inject constructor(
    @ApplicationContext private val ctx: Context,
    @ApplicationCoroutineScope private val scope: CoroutineScope,
    private val art: PortArt,
) {
    /** A system's scans by their game's words ([BoxNames.key]); a system's list is read when its first game is shown. */
    private val lists = mutableStateMapOf<String, Map<String, String>>()
    private val asked = HashSet<String>()

    /** The address of a game's scan, or null (none, or its system's list is still being read). Main thread. */
    fun url(systemId: String, vararg names: String): String? {
        val id = ShelfMedias.idOf(systemId)
        val folder = BoxNames.folder(id) ?: return null
        val list = lists[id] ?: run {
            if (asked.add(id)) scope.launch(Dispatchers.IO) {
                val read = runCatching {
                    ctx.assets.open("boxes/$id.txt").bufferedReader().useLines { lines -> lines.filter { it.isNotEmpty() }.associateBy(BoxNames::key) }
                }.getOrDefault(emptyMap())
                withContext(Dispatchers.Main.immediate) { lists[id] = read }
            }
            return null
        }
        val name = names.firstNotNullOfOrNull { n -> list[BoxNames.key(n)] } ?: return null
        return LibretroThumbnails.boxUrl(folder, name)
    }

    /** The scan at [url] on the phone; null while it is not here ([want] asks for it). */
    fun path(url: String): String? = art.path(listOf(url))

    fun want(url: String) = art.want(listOf(url))
}
