package com.nx.android.data.recomp

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nx.android.core.storage.MarqueeLog
import com.nx.android.data.PrefsStore
import com.nx.android.data.firmware.FirmwareRepository
import com.nx.android.domain.recomp.RecompBuild
import com.nx.android.domain.recomp.RecompFix
import com.nx.android.domain.recomp.RecompRequest
import com.nx.android.domain.recomp.RecompState
import com.nx.android.domain.recomp.RecompTitle
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.nxnative.android.PeanutsEmbed
import dev.peanuts.ui.EmbedConsole
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Something a build needs from the player first. */
enum class RecompNeed {
    /** The console's prod.keys (required). */
    KEYS,

    /** The game's build kit is downloaded: the player says yes once (required). */
    DOWNLOADS,

    /** The console's firmware: this game stops at its start without its fonts (it can still be built). */
    FIRMWARE,
}

/** A build that waits for [needs]; [asked] is everything that was missing since the start (what is done keeps its row); [error] is what went wrong with the last file picked. */
data class RecompAsk(val name: String, val titleId: String, val needs: Set<RecompNeed>, val asked: Set<RecompNeed>, val busy: Boolean = false, val error: String = "") {
    val canBuild: Boolean get() = !busy && RecompNeed.KEYS !in needs && RecompNeed.DOWNLOADS !in needs
}

/**
 * Switch recompilation inside Marquee: the Peanuts Native engine's builder (peanuts/README.md) behind Marquee's own pages. What
 * it builds, starting a build with the game's files, the queue as it moves, stopping, trying again, and Play. The engine does the
 * work in its own foreground service, so a build goes on with the app closed.
 *
 * The keys and the firmware set in Marquee are given to the engine by themselves; what is still missing is asked for once
 * ([asking]). Main thread, like the rest of the app's state.
 */
@Singleton
class RecompBuilds @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val prefs: PrefsStore,
    private val marqueeFirmware: FirmwareRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** The queue, first to last. */
    var builds by mutableStateOf<List<RecompBuild>>(emptyList())
        private set

    /** Why nothing goes on right now, in the engine's words ("" when nothing holds the queue). */
    var waitsFor by mutableStateOf("")
        private set

    /** The title IDs that are built: Play starts them. */
    var built by mutableStateOf<Set<String>>(emptySet())
        private set

    /** The build that waits for the player's keys or yes. */
    var asking by mutableStateOf<RecompAsk?>(null)
        private set
    private var whenReady: (() -> Unit)? = null

    /** A build the engine did not take, and why ([refusedSeq] counts them). */
    var refused by mutableStateOf("")
        private set
    var refusedSeq by mutableIntStateOf(0)
        private set

    val running: RecompBuild? by derivedStateOf { builds.firstOrNull { it.state == RecompState.RUNNING } }
    val waiting: List<RecompBuild> by derivedStateOf { builds.filter { it.state == RecompState.WAITING } }
    val stopped: List<RecompBuild> by derivedStateOf { builds.filter { it.state == RecompState.STOPPED } }

    private var started = false

    /** Follows the engine's queue from now on, and lets one that a closed app left go on. */
    fun start() {
        if (started) return
        started = true
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { PeanutsEmbed.builds(ctx) } }   // the queue's file, read once
            PeanutsEmbed.observe { read() }
            read()
            refreshBuilt()
            runCatching { PeanutsEmbed.resume(ctx) }
        }
    }

    private fun read() {
        val before = builds
        builds = runCatching { PeanutsEmbed.builds(ctx) }.getOrDefault(emptyList()).map {
            RecompBuild(it.id, it.titleId, it.name, RecompBuild.state(it.state), it.percent, it.step, it.detail, it.leftMs, it.code, it.message)
        }
        waitsFor = PeanutsEmbed.waitsFor()
        for (b in builds) {
            val was = before.firstOrNull { it.id == b.id }?.state
            if (was == b.state) continue
            MarqueeLog.note(ctx, "library.log", "recomp: ${b.titleId} ${b.state.name.lowercase()}" + if (b.code.isEmpty()) "" else " (${b.code})")
            if (b.state == RecompState.READY) refreshBuilt()
        }
    }

    /** Made-up builds of each kind, for the emulator's screenshots (LibraryTestReceiver, which only the shell reaches). */
    fun showSamples() {
        builds = listOf(
            RecompBuild(-1, "0100633007D48000", "Hollow Knight", RecompState.RUNNING, percent = 42, step = 3, detail = "1,204 of 2,880", leftMs = 12 * 60_000L),
            RecompBuild(-2, "0100000000000001", "Harbor Lights", RecompState.WAITING),
            RecompBuild(-3, "0100000000000002", "Paper Lanterns", RecompState.STOPPED, code = "wrong_version", message = "This version is not one the engine knows. It may still build."),
        )
    }

    /** Looks again which games are built (a build ended, the app came back from the engine's own pages). */
    fun refreshBuilt() {
        scope.launch {
            built = withContext(Dispatchers.IO) {
                runCatching { PeanutsEmbed.games(ctx).filter { it.ready }.mapTo(HashSet()) { it.titleId.uppercase() } }.getOrDefault(HashSet())
            }
        }
    }

    /** The games the engine builds. Reads its table: off the main thread. */
    fun titles(): List<RecompTitle> = runCatching {
        PeanutsEmbed.buildable().map { RecompTitle(it[0].uppercase(), it[1], early = it[2] == "bring-up") }
    }.getOrDefault(emptyList())

    fun isBuilt(titleId: String): Boolean = titleId.uppercase() in built

    /** The game's place in the queue, or its stopped build; null when there is none (or it is built and done). */
    fun of(titleId: String): RecompBuild? = builds.firstOrNull { it.titleId.equals(titleId, ignoreCase = true) && it.state != RecompState.READY }

    // ---- starting ----

    /** Builds a game, or queues it behind the one that builds; asks for what is missing first. */
    fun build(request: RecompRequest) = whenSet(request.titleId, request.name) {
        PeanutsEmbed.build(
            ctx, request.titleId, request.name, File(request.base), request.update?.let(::File), request.dlc.map(::File), false, ::refuse,
        )
    }

    /** A stopped build again: with the player's yes when the engine had asked. */
    fun again(build: RecompBuild) = whenSet(build.titleId, build.name) {
        PeanutsEmbed.again(ctx, build.id, build.fix == RecompFix.ANYWAY, ::refuse)
    }

    fun cancel(build: RecompBuild) {
        if (build.state == RecompState.RUNNING) PeanutsEmbed.cancel(ctx) else PeanutsEmbed.remove(ctx, build.id)
    }

    private fun refuse(why: String) {
        refused = why
        refusedSeq++
    }

    private fun whenSet(titleId: String, name: String, go: () -> Unit) {
        scope.launch {
            val needs = withContext(Dispatchers.IO) { needs(titleId) }
            if (needs.isEmpty()) {
                go()
            } else {
                whenReady = go
                asking = RecompAsk(name, titleId, needs, needs)
            }
        }
    }

    /** What is missing, once the engine has been given what Marquee has already. */
    private fun needs(titleId: String): Set<RecompNeed> = buildSet {
        runCatching {
            if (!EmbedConsole.hasKeys(ctx)) prefs.keys.takeIf { it.isNotBlank() }?.let { EmbedConsole.keys(ctx, File(it)) }
            if (!EmbedConsole.hasKeys(ctx)) add(RecompNeed.KEYS)
            if (!EmbedConsole.hasFirmware(ctx) && RecompNeed.KEYS !in this) {
                marqueeFirmware.folder?.let { EmbedConsole.firmware(ctx, File(it)) }
            }
            if (!EmbedConsole.hasFirmware(ctx) && EmbedConsole.needsFirmware(titleId)) add(RecompNeed.FIRMWARE)
            if (!PeanutsEmbed.downloadsAllowed(ctx)) add(RecompNeed.DOWNLOADS)
        }.onFailure { MarqueeLog.note(ctx, "library.log", "recomp: setup check failed: ${it.javaClass.simpleName}") }
    }

    // ---- the answers to [asking] ----

    fun giveKeys(file: File) = give {
        val why = EmbedConsole.keys(ctx, file)
        if (why == null) withContext(Dispatchers.Main) { if (prefs.keys.isBlank()) prefs.writeKeys(file.path) }
        why
    }

    fun giveFirmware(source: File) = give { EmbedConsole.firmware(ctx, source) }

    fun allowDownloads() = give {
        PeanutsEmbed.allowDownloads(ctx)
        null
    }

    private fun give(take: suspend () -> String?) {
        val ask = asking ?: return
        asking = ask.copy(busy = true, error = "")
        scope.launch {
            val (error, needs) = withContext(Dispatchers.IO) {
                val e = runCatching { take() }.getOrElse { it.message ?: it.javaClass.simpleName }
                e.orEmpty() to needs(ask.titleId)
            }
            if (asking != null) asking = ask.copy(needs = needs, asked = ask.asked + needs, busy = false, error = error)
        }
    }

    fun buildAsked() {
        val go = whenReady
        dropAsk()
        go?.invoke()
    }

    fun dropAsk() {
        asking = null
        whenReady = null
    }

    // ---- files and Play ----

    /** The base game a picked file holds: its title ID and its name; null when it is not one the engine reads. */
    suspend fun identify(file: File): Pair<String, String>? = withContext(Dispatchers.IO) {
        runCatching {
            if (!EmbedConsole.hasKeys(ctx)) prefs.keys.takeIf { it.isNotBlank() }?.let { EmbedConsole.keys(ctx, File(it)) }
            EmbedConsole.baseOf(ctx, file)?.let { it[0] to it[1] }
        }.getOrNull()
    }

    /** Starts a built game; false when Android did not. */
    fun play(titleId: String): Boolean = runCatching { ctx.startActivity(PeanutsEmbed.play(ctx, titleId)) }.isSuccess

    /** The engine's own pages: its per-game settings, mods, cheats and drivers. */
    fun enginePages(): Intent = PeanutsEmbed.open(ctx)
}
