package com.nx.android.data.discover

import android.content.Context
import android.os.Build
import android.os.Environment
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nx.android.agent.runtime.AgentCipher
import com.nx.android.data.PrefsStore
import com.nx.android.domain.discover.ServerListings
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.KeyStore
import java.util.UUID
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.inject.Inject
import javax.inject.Singleton
import org.json.JSONArray
import org.json.JSONObject

/**
 * One of the player's own servers: a directory listing or a JSON file list at [url], with an
 * optional user for HTTP Basic auth (its password is kept apart, encrypted).
 */
data class ServerSource(
    val id: String,
    val name: String,
    val url: String,
    val username: String = "",
)

/**
 * Where the Discover page looks for game files: the player's own servers, the player's own
 * Premiumize cloud, and folders on this phone - plus the folder the downloads go to.
 *
 * Everything is the player's: nothing is prefilled, nothing leaves the phone except in the requests to
 * the player's own server and to premiumize.me. The secrets (a server's password, the Premiumize API
 * key) are encrypted with a key that lives in the phone's keystore and cannot be read out of it - the
 * same keeping the assistant's model keys get (agent/runtime/AgentSecrets.kt), under a key of its own.
 *
 * The lists are observable state: the sources page and the Discover page read them as Compose state.
 */
@Singleton
class DiscoverSources @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val prefs: PrefsStore,
) {

    private companion object {
        const val ALIAS = "nx2a-discover-keys"
        const val PROVIDER = "AndroidKeyStore"
        const val SECRET_PREFIX = "secret."
        const val DOWNLOAD_FOLDER = "nx2arm"
    }

    /** The player's servers, in the order they were added. */
    var servers by mutableStateOf(readServers())
        private set

    /** The folders on this phone the page looks in (the downloads folder is always one of them). */
    var folders by mutableStateOf(readFolders())
        private set

    /** A Premiumize API key is saved. */
    var premiumizeLinked by mutableStateOf(prefs.str(PrefsStore.DISCOVER_PREMIUMIZE).isNotEmpty())
        private set

    /**
     * Adds a server. The URL is made usable first ([ServerListings.normalizeUrl]); null when it is
     * not one (the sources page says so and keeps what was typed).
     */
    fun addServer(name: String, url: String, username: String, password: String): ServerSource? {
        val normalized = ServerListings.normalizeUrl(url) ?: return null
        val source = ServerSource(
            id = UUID.randomUUID().toString().take(8),
            name = name.trim().ifEmpty { hostOf(normalized) },
            url = normalized,
            username = username.trim(),
        )
        if (source.username.isNotEmpty() && password.isNotEmpty()) {
            prefs.put(PrefsStore.DISCOVER_SECRET_PREFIX + source.id, encrypt(password))
        }
        servers = servers + source
        writeServers()
        return source
    }

    /** Removes a server and its password. */
    fun removeServer(id: String) {
        servers = servers.filterNot { it.id == id }
        prefs.prefs.edit().remove(PrefsStore.DISCOVER_SECRET_PREFIX + id).apply()
        writeServers()
    }

    /** A server's password ("" when it has none, or when the phone's key cannot open it any more). */
    fun passwordOf(id: String): String =
        prefs.str(PrefsStore.DISCOVER_SECRET_PREFIX + id).takeIf { it.isNotEmpty() }?.let(::decrypt).orEmpty()

    /** The Premiumize API key ("" when none is saved). */
    fun premiumizeKey(): String =
        prefs.str(PrefsStore.DISCOVER_PREMIUMIZE).takeIf { it.isNotEmpty() }?.let(::decrypt).orEmpty()

    fun setPremiumizeKey(key: String) {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) return clearPremiumize()
        prefs.put(PrefsStore.DISCOVER_PREMIUMIZE, encrypt(trimmed))
        premiumizeLinked = true
    }

    fun clearPremiumize() {
        prefs.prefs.edit().remove(PrefsStore.DISCOVER_PREMIUMIZE).apply()
        premiumizeLinked = false
    }

    /** Adds a folder on this phone (a folder already in the list is not added twice). */
    fun addFolder(folder: File) {
        val path = folder.absolutePath
        if (path in folders) return
        folders = folders + path
        writeFolders()
    }

    /** Removes a folder; the downloads folder stays (the page looks there whatever the list says). */
    fun removeFolder(path: String) {
        folders = folders.filterNot { it == path }
        writeFolders()
    }

    /**
     * Where the downloads go: Download/nx2arm in the phone's own storage when the app has the
     * all-files access (the player can see the files there, and they outlive the app), the app's own
     * external folder otherwise.
     */
    fun downloadRoot(): File {
        val shared = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), DOWNLOAD_FOLDER)
        val canShare = if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else ctx.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        val root = if (canShare) shared else File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "games")
        root.mkdirs()
        return root
    }

    /** Every folder to look in: the downloads folder first, then the player's own. */
    fun scanFolders(): List<File> =
        (listOf(downloadRoot()) + folders.map(::File)).distinctBy { it.absolutePath }

    private fun hostOf(url: String): String = runCatching { java.net.URI(url).host }.getOrNull().orEmpty().ifEmpty { url }

    private fun readServers(): List<ServerSource> {
        val array = prefs.array(PrefsStore.DISCOVER_SERVERS)
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id")
            val url = o.optString("url")
            if (id.isEmpty() || url.isEmpty()) null
            else ServerSource(id, o.optString("name").ifEmpty { url }, url, o.optString("user"))
        }
    }

    private fun writeServers() {
        val array = JSONArray()
        for (s in servers) {
            array.put(JSONObject().put("id", s.id).put("name", s.name).put("url", s.url).put("user", s.username))
        }
        prefs.putArray(PrefsStore.DISCOVER_SERVERS, array)
    }

    private fun readFolders(): List<String> {
        val array = prefs.array(PrefsStore.DISCOVER_FOLDERS)
        return (0 until array.length()).mapNotNull { array.optString(it).takeIf { p -> p.isNotEmpty() } }
    }

    private fun writeFolders() {
        prefs.putArray(PrefsStore.DISCOVER_FOLDERS, JSONArray(folders))
    }

    /**
     * One of the app's other secrets (an API key, a service password: the Games catalog's art services),
     * kept encrypted with the same key as the sources' passwords. "" when none is set.
     */
    fun secret(name: String): String = prefs.str(SECRET_PREFIX + name).takeIf { it.isNotEmpty() }?.let(::decrypt).orEmpty()

    /** Sets (or, blank, clears) one of the app's other secrets. */
    fun putSecret(name: String, value: String) {
        prefs.put(SECRET_PREFIX + name, value.trim().takeIf { it.isNotEmpty() }?.let(::encrypt))
    }

    /** The keystore's key: made once, used for every secret of this page. */
    private fun key(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    private fun encrypt(text: String): String = AgentCipher.encrypt(key(), text)

    private fun decrypt(blob: String): String = runCatching { AgentCipher.decrypt(key(), blob) }.getOrDefault("")
}
