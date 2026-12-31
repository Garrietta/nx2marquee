package com.nx.android.data.recomp

import android.content.Context
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nx.android.core.storage.MarqueeLog
import com.nx.android.data.PrefsStore
import com.nx.android.domain.emulation.BuiltInCores
import com.nx.android.domain.recomp.FulldexFit
import com.nx.android.domain.recomp.FulldexGame
import com.nx.android.domain.recomp.FulldexGames
import com.nx.android.domain.recomp.FulldexState
import com.nx.android.domain.recomp.FulldexWides
import com.nx.android.feature.player.RetroFiles
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.mamesj.pokemonds.FulldexEmbed
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** How a DS game's two screens are shown: [id] is the program's word for it (FulldexEmbed.setScreens). */
enum class FulldexScreens(val id: String) {
    /** One wide screen, the touch screen's buttons beside the action. */
    ONE(FulldexEmbed.ONE),
    BESIDE(FulldexEmbed.BESIDE),
    STACKED(FulldexEmbed.STACKED),
}

/**
 * The DS and GBA Pokémon games on one wide screen: the Fulldex program (fulldex/README.md) behind Marquee's own pages. Nothing is
 * built: Play on a game it knows starts it there rather than in the emulator, unless the player wants that one, and the game's
 * progress goes with it both ways ([SaveBridge]).
 *
 * Main thread, like the rest of the app's state.
 */
@Singleton
class FulldexPlayer @Inject constructor(@ApplicationContext private val ctx: Context, private val prefs: PrefsStore) {

    private companion object {
        /** The games the player plays in the emulator all the same: their files. */
        const val EMULATED = "fulldex.emulated"

        /** The ROM hacks nobody has tried in Fulldex that the player plays there all the same: their files. */
        const val TRIED = "fulldex.tried"

        val NOT_ONE = FulldexGame("", "", "", "", FulldexState.WELL)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Whether this phone runs the program: nothing of it is offered where it does not. */
    val runsHere: Boolean = FulldexEmbed.runsHere()

    /** How the DS games are shown; null for one of the program's other layouts, picked in a game's menu. */
    var screens by mutableStateOf<FulldexScreens?>(FulldexScreens.ONE)
        private set

    private var emulated by mutableStateOf(files(EMULATED))
    private var tried by mutableStateOf(files(TRIED))

    private fun files(pref: String): Set<String> = prefs.array(pref).let { a -> (0 until a.length()).mapTo(HashSet()) { a.optString(it) } }

    /** What the files turned out to be, by path, size and age; [NOT_ONE] for those that are no game it plays. */
    private val seen = ConcurrentHashMap<String, FulldexGame>()

    @Volatile private var list: List<FulldexGame>? = null
    @Volatile private var wides: FulldexWides? = null

    private fun note(what: String) = MarqueeLog.note(ctx, "library.log", "fulldex: $what")

    /** Files: not on the main thread. */
    private fun games(): List<FulldexGame> = list ?: asset("games.tsv").let(FulldexGames::parse).also { list = it }

    private fun wides(): FulldexWides = wides ?: asset("gba-wide.txt").let(FulldexWides::parse).also { wides = it }

    private fun asset(name: String): String = runCatching { ctx.assets.open("fulldex/$name").bufferedReader().use { it.readText() } }.getOrDefault("")

    /** Reads how the DS games are shown (the app came back from a game, whose menu can change it). */
    fun refresh() {
        if (!runsHere) return
        scope.launch {
            val now = withContext(Dispatchers.IO) { runCatching { FulldexEmbed.screens(ctx) }.getOrDefault(FulldexEmbed.ONE) }
            screens = FulldexScreens.entries.firstOrNull { it.id == now }
        }
    }

    /** The game in this file, when it is one Fulldex plays. Reads the file's header the first time, and what its widescreen needs. */
    suspend fun look(path: String, systemId: String): FulldexGame? {
        if (!runsHere || systemId !in FulldexGames.EXTENSIONS) return null
        return withContext(Dispatchers.IO) {
            val file = File(path)
            val key = "${file.length()} ${file.lastModified()} $path"
            (seen[key] ?: (runCatching { game(file, systemId) }.getOrNull() ?: NOT_ONE).also { seen[key] = it }).takeIf { it !== NOT_ONE }
        }
    }

    private fun game(file: File, systemId: String): FulldexGame? {
        val code = header(file, systemId)?.let { FulldexGames.code(systemId, it) } ?: return null
        val game = FulldexGames.find(games(), systemId, code) ?: return null
        if (systemId != "gba") return game
        val fit = fit(file)
        note("${file.name} has the code $code of ${game.name}: " + when (fit) {
            FulldexFit.MADE -> "it plays there"
            FulldexFit.MAYBE -> "a hack its widescreen fits, untried"
            FulldexFit.NONE -> "a hack with code of its own, for the emulator"
        })
        return if (fit == FulldexFit.NONE) null else game.copy(hack = fit == FulldexFit.MAYBE)
    }

    /** How the GBA cartridge in this file and Fulldex get along. */
    private fun fit(file: File): FulldexFit {
        val sha1 = MessageDigest.getInstance("SHA-1")
        fun text() = sha1.digest().joinToString("") { "%02x".format(it) }
        if (BuiltInCores.extensionOf(file.name) != "zip") return RandomAccessFile(file, "r").use { f ->
            wides().fit(
                read = { at, size -> ByteArray((f.length() - at).coerceIn(0L, size.toLong()).toInt()).also { f.seek(at.toLong()); f.readFully(it) } },
                sha1 = {
                    val some = ByteArray(1 shl 16)
                    f.seek(0)
                    while (true) sha1.update(some, 0, f.read(some).takeIf { it > 0 } ?: break)
                    text()
                },
            )
        }
        val rom = ZipFile(file).use { zip -> image(zip, "gba")?.let { zip.getInputStream(it).use(InputStream::readBytes) } } ?: return FulldexFit.NONE
        return wides().fit(read = { at, size -> rom.copyOfRange(minOf(at, rom.size), minOf(at + size, rom.size)) }, sha1 = { sha1.update(rom); text() })
    }

    /** The first bytes of the cartridge's image, out of its zip when it is in one. */
    private fun header(file: File, systemId: String): ByteArray? {
        fun InputStream.head(): ByteArray? = readNBytesOf(FulldexGames.HEADER)
        return when (BuiltInCores.extensionOf(file.name)) {
            FulldexGames.EXTENSIONS.getValue(systemId) -> file.inputStream().use { it.head() }
            "zip" -> ZipFile(file).use { zip -> image(zip, systemId)?.let { zip.getInputStream(it).use { rom -> rom.head() } } }
            else -> null
        }
    }

    /** The cartridge's image in a zip. */
    private fun image(zip: ZipFile, systemId: String): ZipEntry? {
        val core = BuiltInCores.forSystem(systemId)?.core ?: return null
        val name = BuiltInCores.zipEntry(zip.entries().toList().map { it.name to it.size }, core) ?: return null
        return if (BuiltInCores.extensionOf(name) == FulldexGames.EXTENSIONS.getValue(systemId)) zip.getEntry(name) else null
    }

    private fun InputStream.readNBytesOf(size: Int): ByteArray? {
        val out = ByteArray(size)
        var at = 0
        while (at < size) {
            val n = read(out, at, size - at)
            if (n < 0) return null
            at += n
        }
        return out
    }

    /** Whether Play on this file starts Fulldex rather than the emulator, for a [game] it plays: a hack nobody has tried there only when the player says so. */
    fun playsWide(path: String, game: FulldexGame): Boolean = if (game.hack) path in tried else path !in emulated

    fun setPlaysWide(path: String, game: FulldexGame, wide: Boolean) {
        if (game.hack) tried = (if (wide) tried + path else tried - path).also { prefs.putArray(TRIED, JSONArray(it)) }
        else emulated = (if (wide) emulated - path else emulated + path).also { prefs.putArray(EMULATED, JSONArray(it)) }
    }

    fun showAs(to: FulldexScreens) {
        screens = to
        scope.launch { withContext(Dispatchers.IO) { runCatching { FulldexEmbed.setScreens(ctx, to.id) } } }
    }

    /** Starts the game in this file; false when Fulldex does not play it, or the player plays it in the emulator. */
    suspend fun play(path: String, systemId: String): Boolean {
        val game = look(path, systemId) ?: return false
        if (!playsWide(path, game)) return false
        return withContext(Dispatchers.IO) {
            runCatching {
                val files = RetroFiles(ctx, BuiltInCores.forSystem(systemId)!!)
                val rom = files.gameFile(File(path))   // unpacked when it is in a zip
                val stem = BuiltInCores.saveStem(path)
                if (FulldexEmbed.playing(ctx) != rom.absolutePath) {
                    val folder = FulldexEmbed.saves(ctx, stem)
                    // a GBA game's save is named by what Fulldex makes of the file: it takes one in under the file's own name
                    val name = if (systemId == "gba") "$stem.sav" else game.save
                    SaveBridge.toFulldex(folder, name, files.sramFile(stem), elsewhere(File(path), stem, game))?.let { note("$stem goes on from $it") }
                }
                ctx.startActivity(FulldexEmbed.play(ctx, rom, stem))
            }.onFailure { note("${File(path).name} not started: $it") }.isSuccess
        }
    }

    /** Where other programs keep a game's save: beside its file under the file's name, and Fulldex's own app in the ROM folder it was given. */
    private fun elsewhere(rom: File, stem: String, game: FulldexGame): List<File> {
        val top = Environment.getExternalStorageDirectory()
        val folders = generateSequence(rom.parentFile) { it.parentFile }.takeWhile { it != top && it.path.startsWith(top.path) }.take(3).toList()
        return listOf(File(rom.parentFile, "$stem.sav"), File(rom.parentFile, "$stem.srm")) +
            folders.flatMap { listOf(File(it, "FullDex/saves/${game.save}"), File(it, "saves/${game.save}")) }
    }
}
