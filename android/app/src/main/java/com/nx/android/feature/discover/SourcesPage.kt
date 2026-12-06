package com.nx.android.feature.discover

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.components.CapsuleButton
import com.nx.android.core.ui.components.CloseIcon
import com.nx.android.core.ui.components.Hint
import com.nx.android.core.ui.components.QuietButton
import com.nx.android.core.ui.components.Section
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.domain.discover.SourceKind
import com.nx.android.domain.discover.SourceStatus
import com.nx.android.feature.filepicker.PickerMode
import com.nx.android.feature.filepicker.PickerRequest
import java.io.File

/**
 * Where the Discover page looks: the player's own servers, their Premiumize cloud, and folders on
 * this phone. It opens in place of the list (the tab's content; the top bar stays above it) and every
 * change reads the sources again.
 *
 * Two columns, as the settings page has them: the servers on the left, the cloud and the phone's
 * folders on the right. The secrets typed here are encrypted on the phone before they are kept.
 */
@Composable
fun SourcesPage(viewModel: DiscoverViewModel, onRequest: (PickerRequest) -> Unit, onClose: () -> Unit) {
    BackHandler { onClose() }
    val statuses = viewModel.snapshot.statuses
    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.discover_sources_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            CloseIcon(onClose)
        }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(
                Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ServersSection(viewModel, statuses)
            }
            Column(
                Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PremiumizeSection(viewModel, statuses.firstOrNull { it.kind == SourceKind.PREMIUMIZE })
                FoldersSection(viewModel, statuses.firstOrNull { it.kind == SourceKind.LOCAL }, onRequest)
            }
        }
    }
}

@Composable
private fun ServersSection(viewModel: DiscoverViewModel, statuses: List<SourceStatus>) {
    var name by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var user by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    Section(stringResource(R.string.discover_servers_title)) {
        Hint(stringResource(R.string.discover_servers_hint))
        for (server in viewModel.sources.servers) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(server.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    Text(
                        server.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    StatusText(statuses.firstOrNull { it.kind == SourceKind.SERVER && it.sourceId == server.id })
                }
                TextButton(onClick = { viewModel.removeServer(server.id) }) {
                    Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error)
                }
            }
        }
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
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = user,
                onValueChange = { user = it },
                label = { Text(stringResource(R.string.discover_server_user)) },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(R.string.discover_server_password)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.weight(1f),
            )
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
private fun PremiumizeSection(viewModel: DiscoverViewModel, status: SourceStatus?) {
    var key by rememberSaveable { mutableStateOf("") }
    Section(stringResource(R.string.discover_source_premiumize)) {
        Hint(stringResource(R.string.discover_premiumize_hint))
        if (viewModel.sources.premiumizeLinked) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.discover_premiumize_linked),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NxPalette.Ready,
                        fontWeight = FontWeight.Bold,
                    )
                    StatusText(status)
                }
                QuietButton(stringResource(R.string.discover_premiumize_unlink), onClick = { viewModel.removePremiumize() })
            }
        } else {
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
private fun FoldersSection(viewModel: DiscoverViewModel, status: SourceStatus?, onRequest: (PickerRequest) -> Unit) {
    val pickTitle = stringResource(R.string.discover_folder_pick)
    // the downloads folder is worked out once (it asks the system about the storage access)
    val downloads = remember { viewModel.sources.downloadRoot().absolutePath }
    Section(stringResource(R.string.discover_folders_title)) {
        Hint(stringResource(R.string.discover_downloads_to, downloads))
        for (path in viewModel.sources.folders) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    path,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { viewModel.removeFolder(path) }) {
                    Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error)
                }
            }
        }
        StatusText(status)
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
        )
    } else {
        val files = stringResource(R.string.discover_status_files, status.files)
        val magnets = if (status.magnets > 0) " · " + stringResource(R.string.discover_status_magnets, status.magnets) else ""
        Hint(files + magnets, size = 11.sp)
    }
}
