package com.nx.android.feature.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.components.CapsuleButton
import com.nx.android.core.ui.components.Hint
import com.nx.android.core.ui.components.InfoRow
import com.nx.android.core.ui.components.NoteRow
import com.nx.android.core.ui.components.QuietButton
import com.nx.android.core.ui.components.SubtitleRow
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.layout.WidthClass
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.domain.discover.SourceKind
import com.nx.android.domain.discover.SourceStatus
import com.nx.android.feature.filepicker.PickerMode
import com.nx.android.feature.filepicker.PickerRequest
import java.io.File

/**
 * Settings > Game sources: where the Discover page, the library's "ready to port" shelf and the builds
 * page look for the player's game files - their own servers, their own Premiumize cloud, and folders on
 * this phone. Drawn with the settings page's own rows; every change reads the sources again.
 *
 * The secrets typed here (a server's password, the API key) are encrypted on the phone before they are
 * kept (data/discover/DiscoverSources.kt).
 */
@Composable
fun GameSourcesSection(viewModel: DiscoverViewModel, onRequest: (PickerRequest) -> Unit) {
    val statuses = viewModel.snapshot.statuses
    NoteRow(stringResource(R.string.discover_sources_note))
    ServersBlock(viewModel, statuses)
    PremiumizeBlock(viewModel, statuses.firstOrNull { it.kind == SourceKind.PREMIUMIZE })
    FoldersBlock(viewModel, statuses.firstOrNull { it.kind == SourceKind.LOCAL }, onRequest)
}

@Composable
private fun ServersBlock(viewModel: DiscoverViewModel, statuses: List<SourceStatus>) {
    var name by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var user by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    val narrow = LocalWindowLayout.current.widthClass == WidthClass.COMPACT
    SubtitleRow(stringResource(R.string.discover_servers_title))
    NoteRow(stringResource(R.string.discover_servers_hint))
    for (server in viewModel.sources.servers) {
        InfoRow(
            title = server.name,
            note = server.url,
            trailing = {
                TextButton(onClick = { viewModel.removeServer(server.id) }) {
                    Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error)
                }
            },
        )
        StatusText(statuses.firstOrNull { it.kind == SourceKind.SERVER && it.sourceId == server.id })
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.discover_server_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text(stringResource(R.string.discover_server_url)) },
            placeholder = { Text("http://192.168.1.20:8080/switch/") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        val userField = @Composable { modifier: Modifier ->
            OutlinedTextField(
                value = user,
                onValueChange = { user = it },
                label = { Text(stringResource(R.string.discover_server_user)) },
                singleLine = true,
                modifier = modifier,
            )
        }
        val passwordField = @Composable { modifier: Modifier ->
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(R.string.discover_server_password)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = modifier,
            )
        }
        // the user and the password side by side where they fit, one under the other on a narrow window
        if (narrow) {
            userField(Modifier.fillMaxWidth())
            passwordField(Modifier.fillMaxWidth())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                userField(Modifier.weight(1f))
                passwordField(Modifier.weight(1f))
            }
        }
        CapsuleButton(
            stringResource(R.string.discover_server_add),
            onClick = {
                if (viewModel.addServer(name, url, user, password)) {
                    name = ""; url = ""; user = ""; password = ""
                }
            },
            enabled = url.isNotBlank(),
        )
    }
}

@Composable
private fun PremiumizeBlock(viewModel: DiscoverViewModel, status: SourceStatus?) {
    var key by rememberSaveable { mutableStateOf("") }
    SubtitleRow(stringResource(R.string.discover_source_premiumize))
    NoteRow(stringResource(R.string.discover_premiumize_hint))
    if (viewModel.sources.premiumizeLinked) {
        InfoRow(
            title = stringResource(R.string.discover_premiumize_linked),
            trailing = {
                QuietButton(stringResource(R.string.discover_premiumize_unlink), onClick = { viewModel.removePremiumize() })
            },
        )
        StatusText(status)
    } else {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = key,
                onValueChange = { key = it },
                label = { Text(stringResource(R.string.discover_premiumize_key)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            CapsuleButton(
                stringResource(R.string.discover_premiumize_link),
                onClick = { viewModel.savePremiumize(key); key = "" },
                enabled = key.isNotBlank(),
            )
        }
    }
}

@Composable
private fun FoldersBlock(viewModel: DiscoverViewModel, status: SourceStatus?, onRequest: (PickerRequest) -> Unit) {
    val pickTitle = stringResource(R.string.discover_folder_pick)
    // the downloads folder is worked out once (it asks the system about the storage access)
    val downloads = remember { viewModel.sources.downloadRoot().absolutePath }
    SubtitleRow(stringResource(R.string.discover_folders_title))
    InfoRow(title = stringResource(R.string.discover_downloads_folder), note = downloads)
    for (path in viewModel.sources.folders) {
        InfoRow(
            title = File(path).name.ifEmpty { path },
            note = path,
            trailing = {
                TextButton(onClick = { viewModel.removeFolder(path) }) {
                    Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
    StatusText(status)
    Row(Modifier.padding(vertical = 6.dp)) {
        QuietButton(
            stringResource(R.string.discover_folder_add),
            onClick = {
                onRequest(
                    PickerRequest(PickerMode.DIR, emptySet(), File("/storage"), pickTitle, onPicked = { viewModel.addFolder(it) }),
                )
            },
        )
    }
}

/** How a source did on the last refresh: the count of dumps (and skipped magnets), or why none. */
@Composable
private fun StatusText(status: SourceStatus?) {
    if (status == null) return
    val error = status.error
    if (error != null) {
        Text(
            stringResource(errorLabel(error)) + if (status.detail.isNotEmpty()) " (${status.detail})" else "",
            style = MaterialTheme.typography.bodySmall,
            color = NxPalette.Danger,
            fontSize = 11.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(bottom = 4.dp),
        )
    } else {
        val files = stringResource(R.string.discover_status_files, status.files)
        val magnets = if (status.magnets > 0) " · " + stringResource(R.string.discover_status_magnets, status.magnets) else ""
        Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Hint(files + magnets, size = 11.sp)
        }
    }
}
