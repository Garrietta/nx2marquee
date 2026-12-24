package com.nx.android.domain.recomp

import com.nx.android.domain.discover.ContentKind
import com.nx.android.domain.discover.LinkedFile
import com.nx.android.domain.discover.SourceKind
import com.nx.android.domain.discover.SwitchTitles

/** A game the Switch engine (Peanuts Native, peanuts/README.md) can recompile; [early]: its table calls it a bring-up. */
data class RecompTitle(val titleId: String, val name: String, val early: Boolean = false)

/** In the order the pages list them. */
enum class RecompState { RUNNING, WAITING, STOPPED, READY }

/** The engines in the app that build a game on the phone, each with its own queue. */
enum class RecompEngine {
    /** Peanuts Native (peanuts/README.md). */
    SWITCH,

    /** Pocket Native (pocket/README.md). */
    N3DS,

    /** Swap2-Native (swap2/README.md). */
    SWITCH2,
}

/** What the player can do about a build that stopped. */
enum class RecompFix {
    /** Start it again: it goes on where it stopped. */
    AGAIN,

    /** The engine asked first (another version of the game, files it did not find): start it again with the player's yes. */
    ANYWAY,

    /** The dump is locked: it opens with the console's own keys. */
    KEYS,

    /** Only another file helps. */
    OTHER_FILE,
}

/**
 * One game in an engine's build queue.
 *
 * @property percent of the whole build, while it runs
 * @property step the step it is in (0 import, 1 code, 2 finding shaders, 3 making shaders, 4 packing, 5 companion), -1 when not known
 * @property leftMs the time the engine reckons is left, -1 when it does not know yet
 * @property code why it stopped, in the engine's own word (dev.peanuts.build.BuildListener, io.github.pocketnative.PocketJob); [message] its sentence
 * @property file the game's file, where the queue is told of a game by its file
 */
data class RecompBuild(
    val id: Int,
    val titleId: String,
    val name: String,
    val state: RecompState,
    val percent: Int = 0,
    val step: Int = -1,
    val detail: String = "",
    val leftMs: Long = -1,
    val code: String = "",
    val message: String = "",
    val engine: RecompEngine = RecompEngine.SWITCH,
    val file: String = "",
) {
    val fix: RecompFix
        get() = when (code) {
            "wrong_version", "addon_missing" -> RecompFix.ANYWAY
            "keys" -> RecompFix.KEYS
            "file_missing", "invalid_dump", "file_damaged", "version_unplayable" -> RecompFix.OTHER_FILE
            "file", "update", "gone", "phone" -> RecompFix.OTHER_FILE
            else -> RecompFix.AGAIN
        }

    /** Whole minutes left, at least one; null when the engine does not know. */
    val minutesLeft: Int? get() = if (leftMs < 0) null else ((leftMs + 59_999) / 60_000).toInt().coerceAtLeast(1)

    companion object {
        /** The queue's word for a state. */
        fun state(word: String): RecompState = when (word) {
            "running" -> RecompState.RUNNING
            "stopped" -> RecompState.STOPPED
            "ready" -> RecompState.READY
            else -> RecompState.WAITING
        }
    }
}

/** What the engine is given to build a game: file paths on this phone. */
data class RecompRequest(val titleId: String, val name: String, val base: String, val update: String? = null, val dlc: List<String> = emptyList())

object RecompFiles {
    /**
     * The files that go into a build out of a game's [links]: the base ([base], or the first one on this phone), the newest update
     * beside it and every DLC, each on this phone and not in an archive. Null without a base.
     */
    fun request(titleId: String, name: String, links: List<LinkedFile>, base: LinkedFile? = null): RecompRequest? {
        val here = links.filter { it.file.kind == SourceKind.LOCAL && !it.archive }
        val from = base ?: here.firstOrNull { it.content == ContentKind.BASE } ?: return null
        val update = here.filter { it.content == ContentKind.UPDATE }
            .maxWithOrNull(compareBy({ SwitchTitles.versionIn(it.file.name) ?: 0L }, { it.file.name.lowercase() }))
        return RecompRequest(
            titleId, name, from.file.location, update?.file?.location,
            here.filter { it.content == ContentKind.DLC }.map { it.file.location }.distinct(),
        )
    }
}
