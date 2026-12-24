package com.nx.android.data.recomp

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nx.android.core.storage.MarqueeLog
import com.nx.android.data.PrefsStore
import com.nx.android.domain.recomp.RecompBuild
import com.nx.android.domain.recomp.RecompEngine
import com.nx.android.domain.recomp.RecompState
import com.nx.android.domain.recomp.Swap2Game
import com.nx.android.domain.recomp.Swap2Games
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.swap2nat.android.Swap2Embed
import java.io.File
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

/** What is known of a Switch 2 game's file. [game]: null when the engine has no profile for it; [ready]: Play starts it at once. */
data class Swap2File(val titleId: String, val game: Swap2Game?, val ready: Boolean)

/**
 * Switch 2 games built and played inside Marquee: the Swap2-Native engine (swap2/README.md) behind Marquee's own pages. Build opens
 * the engine's own question first, which says how long this phone will need and how much space; from then on a service of its own does
 * the work, with Marquee open or closed, and this class follows it by the files it keeps.
 *
 * Main thread, like the rest of the app's state.
 */
@Singleton
class Swap2Builds @Inject constructor(@ApplicationContext private val ctx: Context, private val prefs: PrefsStore) : BuildQueue {

    private companion object {
        /** The stopped builds whose card the player took away, each as it stood: one that moves again is shown again. */
        const val HIDDEN = "swap2.hidden"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Whether this phone runs the engine at all: nothing of it is offered where it does not. */
    val runsHere: Boolean = Swap2Embed.runsHere()

    override var builds by mutableStateOf<List<RecompBuild>>(emptyList())
        private set
    override var waitsFor by mutableStateOf("")
        private set

    /** The games the engine has a profile for. */
    var games by mutableStateOf<List<Swap2Game>>(emptyList())
        private set

    /** Goes up when a game may have become ready, or not be any more: what [look] said is asked again. */
    var seen by mutableIntStateOf(0)
        private set

    /** The files whose game is built, as far as the engine's own records say. */
    var built by mutableStateOf<Set<String>>(emptySet())
        private set

    private var hidden = prefs.array(HIDDEN).let { a -> (0 until a.length()).map { a.optString(it) } }
    private var tasks: Map<Int, Swap2Embed.Task> = emptyMap()

    /** The title ID in each file, by its path and size; "" for a file that is no game. */
    private val ids = ConcurrentHashMap<String, String>()

    private var started = false
    private var following: Job? = null

    /** Reads the list of games and the builds there are; the first call only. */
    fun start() {
        if (started || !runsHere) return
        started = true
        scope.launch {
            val list = withContext(Dispatchers.IO) { runCatching { ctx.assets.open("swap2/games.tsv").bufferedReader().use { it.readText() } }.getOrDefault("") }
            games = withContext(Dispatchers.Default) { Swap2Games.parse(list) }
        }
        follow()
    }

    /** Looks again (the app came back from the engine's pages, or from a game). */
    fun refresh() {
        if (!started) return
        seen++
        follow()
    }

    /** Reads the builds, and every other second as long as one goes on. */
    private fun follow() {
        if (following?.isActive == true) return
        following = scope.launch {
            do {
                val all = withContext(Dispatchers.IO) { runCatching { Swap2Embed.tasks(ctx) }.onFailure { note("no list of builds: $it") }.getOrDefault(emptyList()) }
                all.filter { it.state == Swap2Embed.Task.DONE }.mapTo(HashSet()) { it.game.path }.let { if (it != built) built = it }
                take(all.filter { it.state != Swap2Embed.Task.DONE })
                val busy = builds.any { it.state != RecompState.STOPPED }
                if (busy) delay(2000)
            } while (busy)
        }
    }

    private fun take(open: List<Swap2Embed.Task>) {
        tasks = open.associateBy { it.file.path.hashCode() }
        val now = open.filter { it.state != Swap2Embed.Task.STOPPED || mark(it) !in hidden }.map(::shown)
        waitsFor = open.firstOrNull { it.state == Swap2Embed.Task.WAITING }?.said.orEmpty()
        val before = builds
        if (now != before) builds = now
        for (b in now) if (before.firstOrNull { it.id == b.id }?.state != b.state) note("${b.titleId} ${b.state.name.lowercase()}" + if (b.state == RecompState.STOPPED) " (${b.message})" else "")
        val gone = before.filter { b -> now.none { it.id == b.id } }
        for (b in gone) note("${b.titleId} done")
        if (gone.isNotEmpty()) seen++
    }

    private fun shown(task: Swap2Embed.Task) = RecompBuild(
        id = task.file.path.hashCode(), titleId = task.titleId, name = task.name,
        state = when (task.state) {
            Swap2Embed.Task.RUNNING -> RecompState.RUNNING
            Swap2Embed.Task.WAITING -> RecompState.WAITING
            else -> RecompState.STOPPED
        },
        // the engine counts its steps from one: the same five a build of the other engines goes through
        percent = task.percent, step = task.step - 1, leftMs = task.leftMs,
        // a paused one goes on where it was, a failed one tries its step again
        code = if (task.state != Swap2Embed.Task.STOPPED) "" else if (task.paused) "stalled" else "failed",
        message = task.said, engine = RecompEngine.SWITCH2, file = task.game.path,
    )

    private fun mark(task: Swap2Embed.Task) = "${task.updated} ${task.file.path}"

    private fun note(what: String) = MarqueeLog.note(ctx, "library.log", "switch 2: $what")

    // ---- a game's file

    /** What is known of the game in this file; null when the engine does not read such a file. Reads it the first time. */
    suspend fun look(path: String): Swap2File? {
        if (!runsHere || !Swap2Games.reads(path)) return null
        start()
        return withContext(Dispatchers.IO) {
            val file = File(path)
            val id = ids.getOrPut("${file.length()} $path") { Swap2Embed.titleId(file) }
            if (id.isEmpty()) null else Swap2File(id, Swap2Games.find(games, id), Swap2Embed.ready(ctx, file, id))
        }
    }

    /** This file's build, while there is one that is not done. */
    fun of(path: String): RecompBuild? = builds.firstOrNull { it.file == path }

    // ---- building and playing

    /**
     * Starts the game in this file; one that is not built opens on the engine's page, which asks before it builds it. False when the
     * engine does not read the file.
     */
    fun play(path: String): Boolean =
        runsHere && Swap2Games.reads(path) && runCatching { ctx.startActivity(Swap2Embed.play(ctx, File(path))) }.onFailure { note("${File(path).name} not started: $it") }.isSuccess

    override fun again(build: RecompBuild) = act(build) { Swap2Embed.resume(ctx, it.file) }

    override fun cancel(build: RecompBuild) = act(build) {
        if (build.state != RecompState.STOPPED) Swap2Embed.pause(ctx) else hide(it)
    }

    private fun hide(task: Swap2Embed.Task) {
        hidden = (hidden + mark(task)).takeLast(40)
        prefs.putArray(HIDDEN, JSONArray(hidden))
    }

    private fun act(build: RecompBuild, what: (Swap2Embed.Task) -> Unit) {
        val task = tasks[build.id] ?: return
        runCatching { what(task) }.onFailure { note("${it.javaClass.simpleName}: ${it.message}") }
        scope.launch {
            // the service writes down what it was told a moment later
            following?.cancel()
            delay(600)
            follow()
        }
    }

    /** The engine's own pages: a game's settings, mods and saves, the GPU driver, and what this phone lacks. */
    fun enginePages(): Intent = Swap2Embed.open(ctx)
}
