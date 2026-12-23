package com.nx.android.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nx.android.domain.look.AppLook
import com.nx.android.domain.look.ShelfSort
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import org.json.JSONArray
import org.json.JSONObject

/**
 * The tool's saved settings: every key in one place, and the path the whole UI reads (the keys file) as
 * observable state — a write goes to disk at once, a read is a Compose read. The key names and their meanings
 * are the old app's, unchanged: an update keeps its settings.
 */
@Singleton
class PrefsStore @Inject constructor(@ApplicationContext ctx: Context) {

    companion object {
        // the prefs file's name (the app's own settings, one file)
        const val NAME = "nx2a"
        // the old app's key, unchanged
        const val KEYS = "keys"
        // the imported firmware package (a zip): its file name; the unpacked copy is in the app's own folder
        const val FIRMWARE = "firmware"
        // the old app's global port options: a game without its own config keeps them as the defaults
        const val LEGACY_TOUCH = "touch"
        const val LEGACY_FPS60 = "fps60"
        const val LEGACY_EXPERIMENTAL = "experimental"
        // the app's own language: "" follows the phone, "zh" and "en" are the player's own choice
        const val LANG = "lang"
        // the Switch home's theme: "white" (Basic White) or "black" (Basic Black)
        const val THEME = "theme"
        const val TILES = "home.tiles"
        const val LOOK = "look"
        /** The look since the Handheld one came: a word of its own, so that [LOOK] still says what an older build shows. */
        const val LOOK_NEXT = "look.next"
        const val LEFT_HANDED = "hand.left"
        const val SHELF_SORT = "shelf.sort"
        const val FOCUS = "home.focus"
        /** The Ports page's systems: a JSON object, a system's id → shown or not (the player's own choices only). */
        const val PORT_SYSTEMS = "ports.systems"
        // the library's memory
        const val LIB_CONFIGS = "lib.configs"
        const val LIB_PORTS = "lib.ports"
        // title ID → the data pack's path the last time it was seen (for the storage page's "out of reach")
        const val LIB_PACKS = "lib.packs"
        // title ID → the source file the game was last built from (for the rebuild button)
        const val LIB_SOURCES = "lib.sources"
        // the imported packs: the folder's path → the game it holds (the path is its identity)
        const val LIB_IMPORTED = "lib.imported"
        const val LIB_MEMORIES_MIGRATED = "lib.memories.migrated"
        // title ID → how many times the game was exported as an APK (the versionCode offset: a later export
        // installs over an earlier one)
        const val LIB_EXPORTS = "lib.exports"
        // the guided setup
        const val OB_STEP = "ob.step"
        const val OB_LATER = "ob.later"
        const val OB_COMPLETED = "ob.completed"
        // the open-source notice: the player has seen it (once is enough)
        const val OSS_NOTICE_SHOWN = "oss.notice.shown"

        /** 社区页下载:上次成功使用的线路 id(下次弹框默认选中它) */
        const val COMMUNITY_ROUTE = "community.route"
        // the port: the interruption marker and the history
        const val PORT_RUNNING = "port.running"
        const val PLAYER_LAST_START = "player.lastStart"
        // the running game's identity: the ledger reads it back on a cold start (PLAYER_LAST_START is
        // the crash detection's own marker and is not touched by the ledger)
        const val PLAYER_TITLE_ID = "player.titleId"
        const val PLAYER_NAME = "player.name"
        const val PORT_STARTED_AT = "port.startedAt"
        const val PORT_HISTORY = "port.history"
        const val PORT_COMPLETED = "port.completed"
        // the performance HUD: the two lines and what the performance one shows
        const val HUD_STATS = "hud.stats"
        const val HUD_DEVICE = "hud.device"
        const val HUD_FIELDS = "hud.fields"
        const val HUD_TEMP_F = "hud.temp.f"
        // the file provider: the app's own folders are handed to the file managers (on by default)
        const val FILE_PROVIDER = "file.provider"
        // the assistant's in-game entry: the slim handle on the game screen's left edge (on by default)
        const val AGENT_BADGE = "agent.badge"
        // the Discover page's sources (data/discover/DiscoverSources.kt): the player's own servers (a JSON
        // list of id, name, URL, user), the folders on the phone it looks in, and the secrets - each
        // server's password and the Premiumize API key, encrypted with a key of the phone's keystore
        const val DISCOVER_SERVERS = "discover.servers"
        const val DISCOVER_FOLDERS = "discover.folders"
        const val DISCOVER_PREMIUMIZE = "discover.premiumize"
        const val DISCOVER_SECRET_PREFIX = "discover.secret."
    }

    val prefs: SharedPreferences = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    /** prod.keys 的路径：库的发起前提、设置页、引导都读它；picker 与引导写它（一份，就是这一个） */
    var keys by mutableStateOf(prefs.getString(KEYS, "") ?: "")
        private set

    /** The Switch home's theme: "white" or "black" (Settings > About); the whole app follows it. */
    var themeMode by mutableStateOf(prefs.getString(THEME, "auto") ?: "auto")
        private set

    fun writeThemeMode(mode: String) {
        themeMode = mode
        prefs.edit().putString(THEME, mode).apply()
    }

    /** The home's game tiles (Settings > About): "box", the upright game case, or "icon", a squircle icon. */
    var tileStyle by mutableStateOf(prefs.getString(TILES, "box") ?: "box")
        private set

    fun writeTileStyle(style: String) {
        tileStyle = style
        prefs.edit().putString(TILES, style).apply()
    }

    /** The home's focus ring (Settings > About): "switch2", the Switch 2's colour sweep, or "red", the red halo. */
    var focusStyle by mutableStateOf(prefs.getString(FOCUS, "switch2") ?: "switch2")
        private set

    fun writeFocusStyle(style: String) {
        focusStyle = style
        prefs.edit().putString(FOCUS, style).apply()
    }

    /**
     * The systems the player turned on or off for the Ports page (Settings > Ports), by the catalog's id. A system
     * not here follows its default ([com.nx.android.domain.ports.PortSystems.shownByDefault]).
     */
    var portSystems by mutableStateOf(readPortSystems())
        private set

    private fun readPortSystems(): Map<String, Boolean> = runCatching {
        val o = JSONObject(prefs.getString(PORT_SYSTEMS, "{}") ?: "{}")
        o.keys().asSequence().associateWith { o.getBoolean(it) }
    }.getOrDefault(emptyMap())

    /** Sets the player's choices for the Ports page's systems (an empty map: every system back to its default). */
    fun writePortSystems(choices: Map<String, Boolean>) {
        portSystems = choices
        prefs.edit().putString(PORT_SYSTEMS, JSONObject(choices).toString()).apply()
    }


    /** The app's look (Settings > Look, domain/look/AppLook.kt): Handheld until the player picks another. */
    var look by mutableStateOf(prefs.getString(LOOK_NEXT, null)?.let(AppLook::fromString) ?: AppLook.HANDHELD)
        private set

    fun writeLook(next: AppLook) {
        look = next
        prefs.edit().apply {
            putString(LOOK_NEXT, next.key)
            // (a build from before the Handheld look does not know its word)
            if (next != AppLook.HANDHELD) putString(LOOK, next.key)
        }.apply()
    }

    /** The Handheld look's controls are laid out for the left hand. */
    var leftHanded by mutableStateOf(prefs.getBoolean(LEFT_HANDED, false))
        private set

    fun writeLeftHanded(left: Boolean) {
        leftHanded = left
        prefs.edit().putBoolean(LEFT_HANDED, left).apply()
    }

    /** How the Shelf look puts the games on its shelves: by console, by last play, by name. */
    var shelfSort by mutableStateOf(ShelfSort.fromString(prefs.getString(SHELF_SORT, null)))
        private set

    fun writeShelfSort(next: ShelfSort) {
        shelfSort = next
        prefs.edit().putString(SHELF_SORT, next.key).apply()
    }

    fun writeKeys(path: String) {
        keys = path.trim()
        prefs.edit().putString(KEYS, keys).apply()
    }

    // ---- 通用读写（引导与库的记忆；键名见常量） ----

    fun str(key: String, def: String = ""): String = prefs.getString(key, def) ?: def

    fun bool(key: String, def: Boolean = false): Boolean = prefs.getBoolean(key, def)

    fun put(key: String, value: String?) = prefs.edit().putString(key, value).apply()

    fun put(key: String, value: Boolean) = prefs.edit().putBoolean(key, value).apply()

    // ---- JSON（历史、按游戏配置、产物映射） ----

    fun json(key: String): JSONObject = try {
        JSONObject(prefs.getString(key, "{}") ?: "{}")
    } catch (e: Exception) {
        JSONObject()
    }

    fun putJson(key: String, o: JSONObject) = prefs.edit().putString(key, o.toString()).apply()

    fun array(key: String): JSONArray = try {
        JSONArray(prefs.getString(key, "[]") ?: "[]")
    } catch (e: Exception) {
        JSONArray()
    }

    fun putArray(key: String, a: JSONArray) = prefs.edit().putString(key, a.toString()).apply()
}
