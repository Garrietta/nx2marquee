package com.nx.android.feature.recomp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nx.android.R
import com.nx.android.core.ui.components.Hint
import com.nx.android.core.ui.components.QuietButton
import com.nx.android.data.recomp.FulldexPlayer
import com.nx.android.data.recomp.FulldexScreens
import com.nx.android.domain.recomp.FulldexGame
import com.nx.android.domain.recomp.FulldexState

private fun word(screens: FulldexScreens): Int = when (screens) {
    FulldexScreens.ONE -> R.string.fulldex_screens_one
    FulldexScreens.BESIDE -> R.string.pocket_screens_beside
    FulldexScreens.STACKED -> R.string.pocket_screens_stacked
}

/** The game in this file when Fulldex plays it; null until its header is read, and for every other game. */
@Composable
private fun fulldexGame(fulldex: FulldexPlayer, path: String, systemId: String): FulldexGame? {
    val game by produceState<FulldexGame?>(null, path) { value = fulldex.look(path, systemId) }
    return game
}

/** Whether Play on this file starts Fulldex rather than the emulator, as far as is known by now. */
@Composable
fun playsWide(fulldex: FulldexPlayer, path: String, systemId: String): Boolean =
    fulldexGame(fulldex, path, systemId)?.let { fulldex.playsWide(path, it) } == true

/** On the page of a DS or GBA game that Fulldex plays: what it does with it, how the screens are shown, and the way back to the emulator. */
@Composable
fun FulldexCard(fulldex: FulldexPlayer, path: String, systemId: String) {
    val game = fulldexGame(fulldex, path, systemId) ?: return
    val wide = fulldex.playsWide(path, game)
    val ds = systemId == "nds"
    EngineCard {
        Title(stringResource(if (ds) R.string.fulldex_title else if (game.hack) R.string.fulldex_title_hack else R.string.fulldex_title_gba))
        Hint(
            stringResource(
                when {
                    game.hack -> if (wide) R.string.fulldex_plays_hack else R.string.fulldex_plays_emulator_hack
                    !wide -> R.string.fulldex_plays_emulator
                    ds -> R.string.fulldex_plays
                    else -> R.string.fulldex_plays_gba
                },
            ),
        )
        when (game.state) {
            FulldexState.WELL -> Unit
            FulldexState.BETA -> Hint(stringResource(R.string.fulldex_beta))
            FulldexState.EXPERIMENTAL -> Hint(stringResource(R.string.fulldex_experimental))
        }
        if (ds && wide) FulldexScreensRow(fulldex)
        if (wide) Hint(stringResource(R.string.fulldex_menu_note))
        TextButton({ fulldex.setPlaysWide(path, game, !wide) }) {
            Text(stringResource(if (wide) R.string.pocket_use_emulator else if (game.hack) R.string.fulldex_try else R.string.fulldex_use))
        }
    }
}

/** How the two screens are shown, for every DS game Fulldex plays. */
@Composable
private fun FulldexScreensRow(fulldex: FulldexPlayer) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.pocket_screens), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Hint(stringResource(fulldex.screens?.let(::word) ?: R.string.pocket_screens_own))
        }
        Box {
            QuietButton(stringResource(R.string.games_change), { open = true })
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                for (each in FulldexScreens.entries) DropdownMenuItem(text = { Text(stringResource(word(each))) }, onClick = { open = false; fulldex.showAs(each) })
            }
        }
    }
}
