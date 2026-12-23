package com.nx.android.feature.games

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nx.android.R
import com.nx.android.core.ui.components.Hint
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.data.catalog.AndroidGames
import com.nx.android.data.catalog.PhoneApp

/**
 * The app picker: every app on the phone with a tick for the ones that are games in the catalog. The
 * apps that say they are games come first, ticked for the player to keep or untick on the first visit.
 */
@Composable
fun AppPickerDialog(apps: AndroidGames, onDismiss: () -> Unit) {
    val list by produceState<List<PhoneApp>?>(null) { value = apps.phoneApps() }
    var picked by remember { mutableStateOf<Set<String>?>(null) }
    var query by remember { mutableStateOf("") }
    val all = list
    LaunchedEffect(all) {
        // first visit: the self-declared games are offered ticked
        if (all != null && picked == null) picked = apps.chosenPackages().ifEmpty { all.filter { it.game }.map { it.packageName }.toSet() }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // a flat sheet in the theme's own ground: no blur, no gradient, no see-through edge
        val shape = RoundedCornerShape(24.dp)
        Box(
            Modifier
                .fillMaxSize()
                .padding(12.dp)
                .widthIn(max = 640.dp)
                .clip(shape)
                .background(NxPalette.Background)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.games_pick_apps_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Hint(stringResource(R.string.games_pick_apps_hint))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.games_search)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    if (all == null) {
                        CircularProgressIndicator(Modifier.align(Alignment.Center), color = NxPalette.Cream)
                    } else {
                        val shown = all.filter { query.isBlank() || it.label.contains(query.trim(), ignoreCase = true) }
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            items(shown, key = { it.packageName }) { app ->
                                val on = picked.orEmpty().contains(app.packageName)
                                AppRow(apps, app, on) {
                                    picked = if (on) picked.orEmpty() - app.packageName else picked.orEmpty() + app.packageName
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    Hint(stringResource(R.string.games_picked, picked.orEmpty().size), Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
                    TextButton(onClick = { apps.setChosen(picked.orEmpty()); onDismiss() }, enabled = all != null) {
                        Text(stringResource(R.string.games_pick_apps_done), color = NxPalette.Cream, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppRow(apps: AndroidGames, app: PhoneApp, on: Boolean, onToggle: () -> Unit) {
    val icon by produceState<ImageBitmap?>(null, app.packageName) { value = apps.icon(app.packageName) }
    Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { icon?.let { Image(it, null, Modifier.size(40.dp)) } }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(app.label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (app.game) Text(stringResource(R.string.games_says_game), color = NxPalette.Brand, fontSize = 11.5.sp)
        }
        Checkbox(checked = on, onCheckedChange = { onToggle() })
    }
}
