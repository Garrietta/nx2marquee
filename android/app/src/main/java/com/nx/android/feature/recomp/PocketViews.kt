package com.nx.android.feature.recomp

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nx.android.R
import com.nx.android.core.ui.components.CapsuleButton
import com.nx.android.core.ui.components.Hint
import com.nx.android.core.ui.components.QuietButton
import com.nx.android.core.ui.components.StatusDot
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.data.recomp.PocketBuilds
import com.nx.android.data.recomp.PocketBuilt
import com.nx.android.data.recomp.PocketScreens
import com.nx.android.domain.recomp.N3dsFile
import com.nx.android.domain.recomp.N3dsKind
import com.nx.android.domain.recomp.PocketGame
import com.nx.android.domain.recomp.PocketStatus
import com.nx.android.feature.filepicker.PickerMode
import com.nx.android.feature.filepicker.PickerRequest
import java.io.File
import java.text.DateFormat
import java.util.Date

private fun word(status: PocketStatus): Int = when (status) {
    PocketStatus.GOOD -> R.string.pocket_status_good
    PocketStatus.PLAYABLE -> R.string.pocket_status_playable
    PocketStatus.SLOW -> R.string.pocket_status_slow
    PocketStatus.STARTS -> R.string.pocket_status_starts
    PocketStatus.BROKEN -> R.string.pocket_status_broken
}

private fun word(screens: PocketScreens): Int = when (screens) {
    PocketScreens.NEW -> R.string.pocket_screens_new
    PocketScreens.ONE -> R.string.pocket_screens_one
    PocketScreens.SINGLE -> R.string.pocket_screens_single
    PocketScreens.BESIDE -> R.string.pocket_screens_beside
    PocketScreens.STACKED -> R.string.pocket_screens_stacked
}

/** Whether Play on this file starts its build rather than the emulator, as far as is known by now. */
@Composable
fun playsBuilt(pocket: PocketBuilds, path: String): Boolean {
    val file by produceState<N3dsFile?>(null, path) { value = pocket.look(path) }
    val game = pocket.builtOf(path, file) ?: return false
    return pocket.playsBuilt(game)
}

/**
 * A 3DS game's native build on its page: the offer to make one, the build as it goes, and what there is to set once it is there.
 * Nothing for a file the engine does not build from (an update, add-on content, homebrew).
 *
 * @param onPick shows the file picker; null where there is none, and an encrypted dump then only says what it needs
 */
@Composable
fun PocketCard(pocket: PocketBuilds, path: String, title: String, onPick: ((PickerRequest) -> Unit)?) {
    if (!pocket.runsHere) return
    val file by produceState<N3dsFile?>(null, path) { value = pocket.look(path) }
    val game = file ?: return
    if (game.kind == N3dsKind.UPDATE || game.kind == N3dsKind.DLC) return
    val ctx = LocalContext.current
    val wrong = stringResource(R.string.pocket_keys_wrong)
    val choose = stringResource(R.string.pocket_keys_choose)
    val keys: (() -> Unit)? = onPick?.let { pick ->
        {
            pick(PickerRequest(PickerMode.FILE, setOf("txt"), null, choose) { picked: File ->
                pocket.giveKeys(picked) { taken ->
                    if (!taken) Toast.makeText(ctx, wrong, Toast.LENGTH_LONG).show()
                    else pocket.of(path, game.titleId)?.let(pocket::again)
                }
            })
        }
    }
    val build = pocket.of(path, game.titleId)
    val built = pocket.builtOf(path, game)
    EngineCard {
        when {
            build != null -> BuildStatus(pocket, build, showName = false, onKeys = keys)
            built != null -> Built(pocket, built)
            else -> Offer(pocket, path, title, game, pocket.tried(game, title), keys)
        }
    }
}

@Composable
private fun Offer(pocket: PocketBuilds, path: String, title: String, game: N3dsFile, tried: PocketGame?, onKeys: (() -> Unit)?) {
    Title(stringResource(R.string.pocket_offer))
    Hint(stringResource(R.string.pocket_offer_note))
    Tried(tried)
    if (game.encrypted && !pocket.hasKeys) {
        Hint(stringResource(R.string.pocket_keys_needed))
        if (onKeys != null) CapsuleButton(stringResource(R.string.pocket_keys_choose), onKeys, Modifier.fillMaxWidth())
    } else {
        CapsuleButton(stringResource(R.string.recomp_build), { pocket.build(path, title) }, Modifier.fillMaxWidth())
    }
}

/** What testers said of the game: how far they got, and their note. */
@Composable
private fun Tried(game: PocketGame?) {
    if (game == null) {
        Hint(stringResource(R.string.pocket_untried))
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatusDot(
            when (game.status) {
                PocketStatus.GOOD -> NxPalette.Ready
                PocketStatus.BROKEN -> NxPalette.Danger
                else -> NxPalette.Building
            },
            size = 8.dp,
        )
        Text(stringResource(word(game.status)), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
    // the testers' own words, in the language they wrote them in
    if (game.note.isNotBlank()) Hint(game.note)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Built(pocket: PocketBuilds, game: PocketBuilt) {
    val ctx = LocalContext.current
    val native = pocket.playsBuilt(game)
    var delete by remember(game.titleId) { mutableStateOf(false) }
    Title(stringResource(R.string.recomp_built))
    Hint(stringResource(if (native) R.string.pocket_plays_built else R.string.pocket_plays_emulator))
    Saves(pocket, game)
    if (game.outdated) Hint(stringResource(R.string.pocket_outdated))
    ScreensRow(pocket)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton({ pocket.setPlaysBuilt(game, !native) }) { Text(stringResource(if (native) R.string.pocket_use_emulator else R.string.pocket_use_build)) }
        TextButton({ runCatching { ctx.startActivity(pocket.enginePages()) } }) { Text(stringResource(R.string.pocket_engine_pages)) }
        TextButton({ pocket.rebuild(game) }) { Text(stringResource(R.string.recomp_rebuild)) }
        TextButton({ delete = true }) { Text(stringResource(R.string.pocket_delete), color = NxPalette.Danger) }
    }
    if (delete) AlertDialog(
        onDismissRequest = { delete = false },
        title = { Text(stringResource(R.string.pocket_delete_title, game.name)) },
        text = { Text(stringResource(R.string.pocket_delete_text)) },
        confirmButton = { TextButton({ delete = false; pocket.delete(game) }) { Text(stringResource(R.string.pocket_delete), color = NxPalette.Danger) } },
        dismissButton = { TextButton({ delete = false }) { Text(stringResource(R.string.common_cancel)) } },
    )
}

/** The game's save goes between the build and the emulator by itself; where each has one of its own, the player says which counts. */
@Composable
private fun Saves(pocket: PocketBuilds, game: PocketBuilt) {
    val other by produceState<Long?>(null, game.titleId, pocket.seen) { value = pocket.otherSave(game) }
    var ask by remember(game.titleId) { mutableStateOf(false) }
    val at = other
    if (at == null) {
        Hint(stringResource(R.string.pocket_saves_follow))
        return
    }
    val day = remember(at) { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(at)) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Hint(stringResource(R.string.pocket_other_save, day), Modifier.weight(1f))
        TextButton({ ask = true }) { Text(stringResource(R.string.pocket_take)) }
    }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text(stringResource(R.string.pocket_take_title)) },
        text = { Text(stringResource(R.string.pocket_take_text, day)) },
        confirmButton = { TextButton({ ask = false; pocket.takeSave(game) }) { Text(stringResource(R.string.pocket_take)) } },
        dismissButton = { TextButton({ ask = false }) { Text(stringResource(R.string.common_cancel)) } },
    )
}

/** How the two screens are shown, for every 3DS game that is built. */
@Composable
fun ScreensRow(pocket: PocketBuilds) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.pocket_screens), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Hint(stringResource(pocket.screens?.let(::word) ?: R.string.pocket_screens_own))
        }
        Box {
            QuietButton(stringResource(R.string.games_change), { open = true })
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                for (each in PocketScreens.entries) DropdownMenuItem(text = { Text(stringResource(word(each))) }, onClick = { open = false; pocket.showAs(each) })
            }
        }
    }
    if (pocket.screens == PocketScreens.NEW) {
        Hint(stringResource(R.string.pocket_screens_made_note))
        Hint(stringResource(R.string.pocket_screens_new_note))
    }
    Hint(stringResource(R.string.pocket_screens_note))
}
