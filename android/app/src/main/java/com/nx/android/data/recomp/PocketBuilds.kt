package com.nx.android.data.recomp

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nx.android.core.storage.MarqueeLog
import com.nx.android.data.PrefsStore
import com.nx.android.domain.emulation.BuiltInCores
import com.nx.android.domain.recomp.N3dsFile
import com.nx.android.domain.recomp.N3dsFiles
import com.nx.android.domain.recomp.PocketGame
import com.nx.android.domain.recomp.PocketGames
import com.nx.android.domain.recomp.RecompBuild
import com.nx.android.domain.recomp.RecompEngine
import com.nx.android.domain.recomp.RecompState
import com.nx.android.feature.player.RetroFiles
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.pocketnative.PocketEmbed
import io.github.pocketnative.PocketJob
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** How the 3DS's two screens are shown: [id] is the engine's word for it (PocketEmbed.setScreens). */
enum class PocketScreens(val id: String) {
    /** One big screen, the other small over its corner. */
    ONE(PocketEmbed.ONE),

    /** One screen alone; a button turns to the other. */
    SINGLE(PocketEmbed.TOP),
    BESIDE(PocketEmbed.BESIDE),
    STACKED(PocketEmbed.STACKED),
}

/** A 3DS game that is built: [ready] while its file is where it was. */
data class PocketBuilt(val titleId: String, val name: String, val ready: Boolean, val outdated: Boolean, val from: String)

/**
 * 3DS games built and played inside Marquee: the Pocket Native engine (pocket/README.md) behind Marquee's own pages. A game is
 * recompiled from its file on the phone once, then Play on it starts that build rather than the emulator. The engine works in a
 * process and a foreground service of its own, so a build goes on with the app closed; its queue is kept in files this class reads
 * while there is something in it.
 *
 * Main thread, like the rest of the app's state.
 */
@Singleton
class PocketBuilds @Inject constructor(@ApplicationContext private val ctx: Context, private val prefs: PrefsStore) : BuildQueue {

    private companion object {
        /** The built games the player plays in the emulator all the same: their title IDs. */
        const val EMULATED = "pocket.emulated"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Whether this phone runs the engine: nothing of it is offered where it does not. */
    val runsHere: Boolean = PocketEmbed.runsHere()

    override var builds by mutableStateOf<List<RecompBuild>>(emptyList())
        private set
    override val waitsFor: String get() = ""

    /** The built games, by title ID. */
    var built by mutableStateOf<Map<String, PocketBuilt>>(emptyMap())
        private set

    /** Goes up whenever the builds were looked at again: what a page read of a game's files may have changed. */
    var seen by mutableIntStateOf(0)
        private set

    /** What testers said of the games they tried, the engine's own list. */
    var games by mutableStateOf<List<PocketGame>>(emptyList())
        private set

    /** The console's keys are here: an encrypted dump builds too. */
    var hasKeys by mutableStateOf(false)
        private set

    /** How the screens are shown in every game without a layout of its own; null for one the player made in a game's menu. */
    var screens by mutableStateOf<PocketScreens?>(PocketScreens.ONE)
        private set

    private var emulated by mutableStateOf(prefs.array(EMULATED).let { a -> (0 until a.length()).mapTo(HashSet<String>()) { a.optString(it) } }.toSet())

    /** What each file said of itself, by its path and size. */
    private val files = ConcurrentHashMap<String, N3dsFile>()

    private var started = false
    private var following: Job? = null

    /** Reads what is built, and lets a queue that a closed app left go on. */
    fun start() {
        if (started || !runsHere) return
        started = true
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching { PocketEmbed.prepare(ctx) }.onFailure { note("not ready: ${it.message}") }
                runCatching { PocketEmbed.resume(ctx) }.onFailure { note("the queue did not go on: ${it.message}") }
            }
            val list = withContext(Dispatchers.IO) { runCatching { ctx.assets.open("pocket/games.tsv").bufferedReader().use { it.readText() } }.getOrDefault("") }
            games = withContext(Dispatchers.Default) { PocketGames.parse(list) }
            refresh()
            follow()
        }
    }

    /** Looks again at what is built (a build ended, the app came back from a game or the engine's own pages). */
    fun refresh() {
        if (!started) return
        scope.launch {
            val found = withContext(Dispatchers.IO) {
                val all = runCatching { PocketEmbed.built(ctx) }.getOrDefault(emptyList())
                    .associate { it.id to PocketBuilt(it.id, it.name, it.ready, it.version != PocketEmbed.version(), it.from) }
                Triple(all, PocketEmbed.hasKeys(ctx), PocketEmbed.screens(ctx))
            }
            built = found.first
            seen++
            hasKeys = found.second
            screens = PocketScreens.entries.firstOrNull { it.id == (found.third ?: PocketEmbed.ONE) }
        }
    }

    /** Reads the queue once a second while a build runs or waits. */
    private fun follow() {
        if (following?.isActive == true) return
        following = scope.launch {
            do {
                val now = withContext(Dispatchers.IO) { runCatching { PocketEmbed.jobs(ctx) }.getOrDefault(emptyList()) }.map(::shown)
                val before = builds
                if (now != before) builds = now
                for (b in before) {
                    val after = now.firstOrNull { it.id == b.id }
                    if (after?.state == b.state) continue
                    // out of the queue: built, or the player took it out, which [built] tells
                    note("${b.titleId.ifEmpty { b.name }} ${after?.state?.name?.lowercase() ?: "done"}" + after?.code.orEmpty().let { if (it.isEmpty()) "" else " ($it: ${after?.message})" })
                    if (after == null) refresh()
                }
                val busy = now.any { it.state != RecompState.STOPPED }
                if (busy) delay(1000)
            } while (busy)
        }
    }

    private fun shown(job: PocketJob) = RecompBuild(
        id = job.id, titleId = job.titleId, name = job.name, state = RecompBuild.state(job.state), percent = job.percent, step = job.step,
        detail = job.detail, leftMs = job.leftMs, code = job.code, message = job.message, engine = RecompEngine.N3DS, file = job.rom.path,
    )

    private fun note(what: String) = MarqueeLog.note(ctx, "library.log", "3ds: $what")

    // ---- a game's file

    /** What the game in this file is; null when it is not one the engine builds. Reads the file's headers the first time. */
    suspend fun look(path: String): N3dsFile? {
        if (!runsHere || !N3dsFiles.buildable(path)) return null
        return withContext(Dispatchers.IO) {
            val file = File(path)
            val key = "${file.length()} $path"
            files[key] ?: runCatching {
                RandomAccessFile(file, "r").use { f ->
                    N3dsFiles.read { at, size -> if (at + size > f.length()) null else ByteArray(size).also { f.seek(at); f.readFully(it) } }
                }
            }.getOrNull()?.also { files[key] = it }
        }
    }

    /** The build of the game in this file, once there is one: by the title the file says ([file]), or for one that says none by the file it was built from. */
    fun builtOf(path: String, file: N3dsFile?): PocketBuilt? =
        file?.titleId?.takeIf { it.isNotEmpty() }?.let { return built[it] } ?: built.values.firstOrNull { it.from == path }

    /** Whether Play starts a build of the game in this file, for a page that has not read the file. */
    fun isBuilt(path: String): Boolean = built.values.any { it.from == path && playsBuilt(it) }

    /** This file's place in the queue, or its stopped build. */
    fun of(path: String, titleId: String?): RecompBuild? =
        builds.firstOrNull { it.file == path || !titleId.isNullOrEmpty() && it.titleId == titleId }

    /** What testers said of a game. */
    fun tried(file: N3dsFile?, name: String): PocketGame? = PocketGames.find(games, file?.titleId.orEmpty(), name)

    // ---- building

    fun build(path: String, name: String) = act { PocketEmbed.build(ctx, File(path), name) }

    /** The same on a phone the engine calls too weak: the emulator of the app's tests. */
    fun buildAnyway(path: String) = act { PocketEmbed.build(ctx, File(path), File(path).nameWithoutExtension, true) }

    /** Builds a built game again, for a newer engine's fixes and with what playing it taught. */
    fun rebuild(game: PocketBuilt) = act { PocketEmbed.rebuild(ctx, game.titleId, game.name) }

    override fun again(build: RecompBuild) = act { PocketEmbed.again(ctx, build.id) }

    override fun cancel(build: RecompBuild) = act { PocketEmbed.cancel(ctx, build.id) }

    /** Takes a build away; its saves stay. */
    fun delete(game: PocketBuilt) = act { PocketEmbed.delete(ctx, game.titleId) }

    private fun act(what: () -> Unit) {
        start()
        scope.launch {
            withContext(Dispatchers.IO) { runCatching(what).onFailure { note("${it.javaClass.simpleName}: ${it.message}") } }
            follow()
            refresh()
        }
    }

    /** The console's aes_keys.txt from the player; [then] hears whether it was one. */
    fun giveKeys(file: File, then: (Boolean) -> Unit) {
        scope.launch {
            val taken = withContext(Dispatchers.IO) { runCatching { PocketEmbed.giveKeys(ctx, file) }.getOrDefault(false) }
            hasKeys = taken || hasKeys
            then(taken)
        }
    }

    // ---- playing

    /** Whether Play starts the build rather than the emulator. */
    fun playsBuilt(game: PocketBuilt): Boolean = game.titleId !in emulated

    fun setPlaysBuilt(game: PocketBuilt, native: Boolean) {
        emulated = if (native) emulated - game.titleId else emulated + game.titleId
        prefs.putArray(EMULATED, JSONArray(emulated))
    }

    /** Starts the build of the game in this file; false when it has none, or the player plays it in the emulator. */
    suspend fun play(path: String): Boolean {
        val file = look(path)
        val game = builtOf(path, file) ?: return false
        if (!playsBuilt(game)) return false
        // a file that was moved: the build takes it from where it is now
        val ready = game.ready || withContext(Dispatchers.IO) { PocketEmbed.relink(ctx, game.titleId, File(path)) }
        if (!ready) return false
        // the player's progress in the emulator comes along (a build that is still open has its save in its hands)
        withContext(Dispatchers.IO) {
            runCatching { if (PocketEmbed.playing(ctx) != game.titleId && N3dsSaves.toBuild(marquee, game.titleId)) note("${game.titleId} goes on from the emulator's save") }
                .onFailure { note("${game.titleId}: the emulator's save did not come along: $it") }
        }
        return runCatching { ctx.startActivity(PocketEmbed.play(ctx, game.titleId)) }.isSuccess
    }

    /** Marquee's folder on the shared storage, where the built-in player and the builds keep their saves. */
    private val marquee: File by lazy { RetroFiles(ctx, BuiltInCores.forSystem("3ds")!!).root }

    /** When the emulator's save of the game was written, where it and the build's went their own ways ([N3dsSaves]); null else. */
    suspend fun otherSave(game: PocketBuilt): Long? = withContext(Dispatchers.IO) { runCatching { N3dsSaves.other(marquee, game.titleId) }.getOrNull() }

    /** The build goes on from the emulator's save; its own is put aside. */
    fun takeSave(game: PocketBuilt) = act {
        val taken = PocketEmbed.playing(ctx) != game.titleId && N3dsSaves.take(marquee, game.titleId)
        note("${game.titleId}: the emulator's save ${if (taken) "is the build's now" else "was not taken"}")
    }

    fun showAs(to: PocketScreens) {
        screens = to
        scope.launch { withContext(Dispatchers.IO) { runCatching { PocketEmbed.setScreens(ctx, to.id) } } }
    }

    /** The engine's own pages: a game's cheats, mods, textures, buttons and saves. */
    fun enginePages(): Intent = PocketEmbed.open(ctx)
}
