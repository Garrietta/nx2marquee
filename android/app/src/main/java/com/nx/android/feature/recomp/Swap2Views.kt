package com.nx.android.feature.recomp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nx.android.R
import com.nx.android.core.ui.components.CapsuleButton
import com.nx.android.core.ui.components.Hint
import com.nx.android.core.ui.components.StatusDot
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.data.recomp.Swap2Builds
import com.nx.android.data.recomp.Swap2File
import com.nx.android.domain.recomp.Swap2Game
import com.nx.android.domain.recomp.Swap2State

/** A Switch 2 game's native build on its page: the offer to make one, the build as it goes, and what there is once it is there. */
@Composable
fun Swap2Card(swap2: Swap2Builds, path: String) {
    if (!swap2.runsHere) {
        EngineCard {
            Title(stringResource(R.string.swap2card_not_here))
            Hint(stringResource(R.string.swap2card_not_here_note))
        }
        return
    }
    // (first: whether the file was read at all yet)
    val look by produceState<Pair<Boolean, Swap2File?>>(false to null, path, swap2.seen, swap2.games) { value = true to swap2.look(path) }
    val build = swap2.of(path)
    val (read, file) = look
    if (build == null && !read) return
    EngineCard {
        when {
            build != null -> BuildStatus(swap2, build, showName = false)
            file == null -> {
                Title(stringResource(R.string.swap2card_unreadable))
                Hint(stringResource(R.string.swap2card_unreadable_note))
            }
            file.ready -> {
                Title(stringResource(R.string.recomp_built))
                Hint(stringResource(R.string.pocket_plays_built))
                file.game?.let { Reached(it) }
            }
            file.game == null -> {
                Title(stringResource(R.string.swap2card_unknown))
                Hint(stringResource(R.string.swap2card_unknown_note))
            }
            else -> {
                Title(stringResource(R.string.pocket_offer))
                Hint(stringResource(R.string.swap2card_offer_note))
                Reached(file.game)
                CapsuleButton(stringResource(R.string.recomp_build), { swap2.play(path) }, Modifier.fillMaxWidth())
            }
        }
        EnginePages(swap2)
    }
}

@Composable
private fun EnginePages(swap2: Swap2Builds) {
    val ctx = LocalContext.current
    TextButton({ runCatching { ctx.startActivity(swap2.enginePages()) } }) { Text(stringResource(R.string.swap2card_pages)) }
}

/** How far the engine's makers got with the game, and the version of it they had. */
@Composable
internal fun Reached(game: Swap2Game) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatusDot(if (game.state == Swap2State.PLAYS) NxPalette.Ready else if (game.state == Swap2State.EARLY) NxPalette.Building else NxPalette.Unbuilt, size = 8.dp)
        Text(
            stringResource(
                when (game.state) {
                    Swap2State.PLAYS -> R.string.swap2card_plays
                    Swap2State.EARLY -> R.string.swap2card_early
                    Swap2State.UNTRIED -> R.string.swap2card_untried
                },
            ),
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
        )
    }
    // the makers' own words, in the language they wrote them in
    listOf(game.note, game.frames).filter { it.isNotBlank() }.forEach { Hint(it) }
    if (game.dump.isNotBlank()) Hint(stringResource(R.string.swap2card_dump, game.dump))
}
