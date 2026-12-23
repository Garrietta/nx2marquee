package com.nx.android.data.catalog

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.nx.android.core.di.ApplicationCoroutineScope
import com.nx.android.data.PrefsStore
import com.nx.android.domain.catalog.AndroidGame
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** An app on the phone, as the picker lists it; [game] is what the app says it is (Play's game category). */
data class PhoneApp(val packageName: String, val label: String, val game: Boolean)

/**
 * The Android games in the catalog: the apps the player picked (the picker suggests the ones that say
 * they are games first). Each opens as its own app.
 */
@Singleton
class AndroidGames @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val prefs: PrefsStore,
    @ApplicationCoroutineScope private val scope: CoroutineScope,
) {
    private companion object {
        const val CHOSEN = "catalog.android"
    }

    /** The picked apps that are still installed, by name. */
    var games by mutableStateOf<List<AndroidGame>>(emptyList())
        private set

    /** The apps' icons at the sizes asked for: 16 MB of them, let go with the app's other pictures when it leaves the screen. */
    private val icons = object : LruCache<String, ImageBitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    init {
        com.nx.android.core.common.Offstage.whenHidden { icons.evictAll() }
        refresh()
    }

    fun chosenPackages(): Set<String> =
        prefs.array(CHOSEN).let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }.toSet() }

    /** Resolves the picked apps' names again (an app uninstalled drops out of the list, not out of the choice). */
    fun refresh() {
        scope.launch(Dispatchers.IO) {
            val pm = ctx.packageManager
            games = chosenPackages().mapNotNull { pkg ->
                runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()?.let { AndroidGame(pkg, pm.getApplicationLabel(it).toString()) }
            }.sortedBy { it.label.lowercase() }
        }
    }

    fun setChosen(packages: Set<String>) {
        prefs.putArray(CHOSEN, JSONArray(packages.sorted()))
        refresh()
    }

    fun remove(pkg: String) = setChosen(chosenPackages() - pkg)

    /** Every app with a launcher icon but this one: the ones that say they are games first, then by name. */
    suspend fun phoneApps(): List<PhoneApp> = withContext(Dispatchers.IO) {
        val pm = ctx.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != ctx.packageName }
            .map { info -> PhoneApp(info.packageName, pm.getApplicationLabel(info).toString(), isGame(info)) }
            .sortedWith(compareByDescending<PhoneApp> { it.game }.thenBy { it.label.lowercase() })
    }

    @Suppress("DEPRECATION")
    private fun isGame(info: ApplicationInfo): Boolean =
        (Build.VERSION.SDK_INT >= 26 && info.category == ApplicationInfo.CATEGORY_GAME) ||
            (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0

    fun launch(pkg: String): Boolean {
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: return false
        return runCatching { ctx.startActivity(intent) }.isSuccess
    }

    /**
     * An app's icon at [sizePx] square (kept for the session, per size): the picker's rows ask for a
     * small one, the home rail's cards for one big enough to stay crisp on a large card.
     */
    suspend fun icon(pkg: String, sizePx: Int = 144): ImageBitmap? {
        val key = "$pkg@$sizePx"
        icons.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(sizePx, sizePx).asImageBitmap() }.getOrNull()
                ?.also { icons.put(key, it) }
        }
    }
}
