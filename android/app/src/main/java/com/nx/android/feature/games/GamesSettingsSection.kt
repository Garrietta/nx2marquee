package com.nx.android.feature.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.components.CapsuleButton
import com.nx.android.core.ui.components.Hint
import com.nx.android.core.ui.components.QuietButton
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.data.catalog.ArtAccounts
import com.nx.android.domain.catalog.GameSystems
import com.nx.android.domain.catalog.NxRedux
import com.nx.android.feature.filepicker.PickerMode
import com.nx.android.feature.filepicker.PickerRequest
import java.io.File
import java.text.DateFormat
import java.util.Date

/**
 * Settings -> Games: where the Games tab finds its games (the phone scan and the ROM folders, the
 * Android games), which emulator plays each system, and the art services' accounts and keys.
 */
@Composable
fun GamesSettingsSection(viewModel: GamesViewModel, onRequest: (PickerRequest) -> Unit) {
    var pickerOpen by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Title(stringResource(R.string.games_set_roms))
        Hint(stringResource(R.string.games_set_roms_hint))
        val roms = viewModel.roms
        val scanned = roms.scannedAt.takeIf { it > 0 }?.let { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it)) }
        Hint(
            if (scanned != null) stringResource(R.string.games_set_scanned, roms.roms.size, scanned)
            else stringResource(R.string.games_set_never_scanned),
            size = 12.5.sp,
        )
        roms.scanning?.let {
            Hint(stringResource(R.string.games_scanning, it.folders, it.found), size = 12.5.sp)
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = NxPalette.Brand)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CapsuleButton(stringResource(R.string.games_scan_phone), { roms.scanPhone() }, enabled = roms.scanning == null)
            val pickTitle = stringResource(R.string.games_add_folder)
            QuietButton(pickTitle, {
                onRequest(PickerRequest(PickerMode.DIR, emptySet(), File("/storage"), pickTitle, onPicked = { roms.addFolder(it.path) }))
            })
        }
        for (f in roms.folders) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(f, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { roms.removeFolder(f) }) { Text(stringResource(R.string.games_remove), fontSize = 12.sp) }
            }
        }

        // the games taken off the home ("Remove from Home"): the way back
        val hidden = com.nx.android.feature.switch2.RecentPlays.rememberHiddenCount(viewModel.items)
        if (hidden > 0) {
            Title(stringResource(R.string.games_set_hidden))
            Hint(stringResource(R.string.games_set_hidden_hint, hidden))
            val ctx = androidx.compose.ui.platform.LocalContext.current
            QuietButton(stringResource(R.string.games_set_hidden_show), { com.nx.android.feature.switch2.RecentPlays.showAll(ctx) })
        }

        Title(stringResource(R.string.games_set_android))
        Hint(stringResource(R.string.games_set_android_hint, viewModel.apps.games.size))
        QuietButton(stringResource(R.string.games_add_android), { pickerOpen = true })

        Title(stringResource(R.string.games_set_emulators))
        Hint(stringResource(R.string.games_set_emulators_hint))
        val systems = roms.roms.map { it.systemId }.distinct().mapNotNull { GameSystems.byId(it) }.sortedBy { it.name }
        if (systems.isEmpty()) Hint(stringResource(R.string.games_set_no_roms), size = 12.5.sp)
        for (system in systems) {
            val current = viewModel.emulators.choiceFor(system)
            val options = viewModel.emulators.candidates(system)
            var open by remember(system.id) { mutableStateOf(false) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(system.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Hint(current?.name ?: stringResource(R.string.games_no_emulator_line), size = 12.5.sp)
                }
                if (options.isNotEmpty()) {
                    Box {
                        TextButton(onClick = { open = true }) { Text(stringResource(R.string.games_change), fontSize = 12.sp) }
                        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                            for (o in options) {
                                DropdownMenuItem(text = { Text(o.name) }, onClick = { open = false; viewModel.emulators.choose(system.id, o.id) })
                            }
                        }
                    }
                }
            }
        }

        if (viewModel.emulators.installed[NxRedux.ID] != null) {
            Spacer(Modifier.height(6.dp))
            Text("NX Redux", fontWeight = FontWeight.SemiBold)
            Hint(stringResource(R.string.games_nxredux_hint), size = 12.5.sp)
            var folder by remember { mutableStateOf(viewModel.emulators.nxReduxFolder) }
            OutlinedTextField(
                value = folder,
                onValueChange = { folder = it; viewModel.emulators.keepNxReduxFolder(it) },
                label = { Text(stringResource(R.string.games_nxredux_folder)) },
                placeholder = { Text(roms.roms.firstOrNull()?.path?.let(NxRedux::topFolder) ?: "/storage/emulated/0/ROMs") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            QuietButton(
                stringResource(R.string.games_nxredux_all),
                { viewModel.emulators.useNxReduxFor(systems.map { it.id }) },
            )
        }

        Title(stringResource(R.string.games_set_art))
        Hint(stringResource(R.string.games_set_art_hint))
        Hint(stringResource(R.string.games_posters_note))
        AccountsForm(viewModel)
        viewModel.art.progress?.let { p ->
            Hint(stringResource(R.string.games_fetching_art, p.done, p.total, p.current), size = 12.5.sp)
            LinearProgressIndicator(progress = { if (p.total > 0) p.done.toFloat() / p.total else 0f }, modifier = Modifier.fillMaxWidth(), color = NxPalette.Cream)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuietButton(stringResource(R.string.games_fetch_art), { viewModel.fetchMissingArt() }, enabled = viewModel.art.progress == null)
            if (viewModel.art.progress != null) QuietButton(stringResource(R.string.common_cancel), { viewModel.art.cancel() })
        }
    }
    if (pickerOpen) AppPickerDialog(viewModel.apps, onDismiss = { pickerOpen = false })
}

@Composable
private fun Title(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth())
}

/** The four services' fields; Save writes them encrypted on the phone. */
@Composable
private fun AccountsForm(viewModel: GamesViewModel) {
    val saved = viewModel.art.accounts
    var a by remember { mutableStateOf(saved) }
    LaunchedEffect(saved) { a = saved }
    val secret = PasswordVisualTransformation()
    Text("ScreenScraper", fontWeight = FontWeight.SemiBold)
    Hint(
        if (viewModel.art.builtInDeveloper) stringResource(R.string.games_ss_builtin_dev) else stringResource(R.string.games_ss_dev_hint),
        size = 12.5.sp,
    )
    Field(stringResource(R.string.games_ss_user), a.ssUser) { a = a.copy(ssUser = it) }
    Field(stringResource(R.string.games_ss_password), a.ssPassword, secret) { a = a.copy(ssPassword = it) }
    Field(stringResource(R.string.games_ss_devid), a.ssDevId) { a = a.copy(ssDevId = it) }
    Field(stringResource(R.string.games_ss_devpassword), a.ssDevPassword, secret) { a = a.copy(ssDevPassword = it) }
    Text("TheGamesDB", fontWeight = FontWeight.SemiBold)
    Field(stringResource(R.string.games_api_key), a.tgdbKey, secret) { a = a.copy(tgdbKey = it) }
    Text("SteamGridDB", fontWeight = FontWeight.SemiBold)
    if (viewModel.art.builtInSteamGrid) Hint(stringResource(R.string.games_sgdb_builtin), size = 12.5.sp)
    Field(stringResource(R.string.games_api_key), a.sgdbKey, secret) { a = a.copy(sgdbKey = it) }
    Hint(stringResource(R.string.games_libretro_note), size = 12.5.sp)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CapsuleButton(stringResource(R.string.games_save_accounts), { viewModel.art.saveAccounts(a) }, enabled = a != saved)
        if (a == saved && saved != ArtAccounts()) Hint(stringResource(R.string.games_accounts_saved), size = 12.5.sp)
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    transformation: PasswordVisualTransformation? = null,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = transformation ?: androidx.compose.ui.text.input.VisualTransformation.None,
        modifier = Modifier.fillMaxWidth(),
    )
}
