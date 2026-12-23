package com.nx.android.feature.handheld

import android.text.format.DateUtils
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.nx.android.R
import com.nx.android.core.ui.components.sizeText
import com.nx.android.data.discover.DownloadProgress
import com.nx.android.domain.catalog.GameInfo
import com.nx.android.domain.discover.SourceKind
import com.nx.android.domain.line.Busy
import com.nx.android.domain.line.LineGame
import com.nx.android.domain.line.LineItem
import com.nx.android.domain.line.Verb
import com.nx.android.domain.recomp.RecompBuild
import com.nx.android.domain.recomp.RecompState

/** What a push does, in one word. */
@Composable
internal fun verbWord(verb: Verb): String = stringResource(
    when (verb) {
        Verb.PLAY -> R.string.hand_verb_play
        Verb.GET -> R.string.hand_verb_get
        Verb.BUILD -> R.string.hand_verb_build
        Verb.INSTALL -> R.string.hand_verb_install
        Verb.STOP -> R.string.hand_verb_stop
        Verb.AGAIN -> R.string.hand_verb_again
        Verb.OPEN -> R.string.hand_verb_open
        Verb.LOOK -> R.string.hand_verb_look
    },
)

internal fun verbIcon(verb: Verb): ImageVector = when (verb) {
    Verb.PLAY, Verb.AGAIN -> Icons.Filled.PlayArrow
    Verb.GET -> Icons.Filled.Download
    Verb.BUILD -> Icons.Filled.Handyman
    Verb.INSTALL -> Icons.Filled.InstallMobile
    Verb.STOP -> Icons.Filled.Stop
    Verb.OPEN -> Icons.Filled.Visibility
    Verb.LOOK -> Icons.Filled.Extension
}

/** How a game that is coming gets on, for the line of facts: what moves it, read as state. */
internal class Coming(val download: (String) -> DownloadProgress?, val build: (String) -> RecompBuild?, val porter: () -> Float)

/**
 * The one line under a game's name: the thing worth knowing before the push first (when it was last played, how large the
 * download is, how far the build has come), then its console and its year.
 */
@Composable
internal fun factsOf(game: LineGame, info: GameInfo?, playedAt: Long?, coming: Coming): List<String> {
    val first = when {
        game.busy.startsWith(Busy.DOWNLOAD) -> downloadWord(coming.download(game.busy.removePrefix(Busy.DOWNLOAD)))
        game.busy.startsWith(Busy.BUILD) -> buildWord(coming.build(game.busy.removePrefix(Busy.BUILD)))
        game.busy == Busy.PORTER -> stringResource(R.string.hand_building_percent, (coming.porter() * 100).toInt())
        else -> when (game.verb) {
            Verb.PLAY -> playedWord(playedAt)
            Verb.BUILD -> stringResource(R.string.hand_builds_here)
            Verb.INSTALL -> (game.item as? LineItem.Ported)?.port?.let { stringResource(R.string.hand_app_of, it.title) }.orEmpty()
            Verb.GET -> listOfNotNull(sizeOf(game)?.let(::sizeText), fromWord(game)).joinToString(", ")
            else -> stringResource(R.string.hand_need_copy)
        }
    }
    return listOf(first, game.system, info?.year.orEmpty()).filter { it.isNotEmpty() }
}

@Composable
internal fun playedWord(at: Long?): String {
    if (at == null) return stringResource(R.string.hand_not_played)
    val now = System.currentTimeMillis()
    if (now - at < DateUtils.MINUTE_IN_MILLIS) return stringResource(R.string.look_played_now)
    return stringResource(R.string.home_played, DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS).toString())
}

@Composable
private fun downloadWord(p: DownloadProgress?): String = when {
    p == null -> stringResource(R.string.hand_starting)
    p.unpacking -> stringResource(R.string.hand_unpacking)
    p.total > 0 -> stringResource(R.string.hand_percent_of, (p.done * 100 / p.total).toInt().coerceIn(0, 100), sizeText(p.total))
    else -> sizeText(p.done)
}

@Composable
private fun buildWord(b: RecompBuild?): String = when (b?.state) {
    RecompState.RUNNING -> listOfNotNull(
        stringResource(R.string.hand_building_percent, b.percent), b.minutesLeft?.let { stringResource(R.string.recomp_minutes_left, it) },
    ).joinToString(", ")
    RecompState.WAITING -> stringResource(R.string.hand_queue)
    RecompState.STOPPED -> stringResource(R.string.hand_stopped)
    else -> stringResource(R.string.hand_starting)
}

/** The size of what a push would download, when its source says. */
internal fun sizeOf(game: LineGame): Long? = when (val item = game.item) {
    is LineItem.Server -> item.game.size.takeIf { it > 0 }
    is LineItem.Switch -> item.link?.file?.sizeBytes
    is LineItem.Ported -> item.link?.file?.sizeBytes ?: item.fork?.latestAssetSize?.takeIf { it > 0 }
    is LineItem.Mine -> null
}

/** Where it would come from. */
@Composable
internal fun fromWord(game: LineGame): String? {
    val file = when (val item = game.item) {
        // (the shelf it stands on says "on your server")
        is LineItem.Server -> null
        is LineItem.Switch -> item.link?.file
        is LineItem.Ported -> item.link?.file
        is LineItem.Mine -> null
    } ?: return null
    // a file on this phone is an archive: it is unpacked, not fetched
    return if (file.kind == SourceKind.LOCAL) stringResource(R.string.hand_unpack) else stringResource(R.string.hand_from, file.sourceName)
}
