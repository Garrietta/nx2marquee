package com.nx.android.feature.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.nx.android.R
import com.nx.android.data.AppVersion
import com.nx.android.data.Configs

/**
 * 设置 → 构建核心：全部游戏的构建配置都在这页管——导入配置档案包、删除、去发布站看看。
 * 重建运行库的弹窗只是选择器；增删只在这里。
 */
@Composable
fun BuildCoresSection(viewModel: BuildCoresViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val appVersion = remember { AppVersion.of(context) }
    var deleteCandidate by remember { mutableStateOf<Configs.Entry?>(null) }
    val sameWord = stringResource(R.string.build_core_import_same)
    val pickConfig = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        viewModel.import(context, uri) { result ->
            result
                .onSuccess { imported ->
                    val word = if (imported.result == "parked") {
                        context.getString(R.string.build_core_imported, imported.title)
                    } else sameWord
                    Toast.makeText(context, word, Toast.LENGTH_SHORT).show()
                }
                .onFailure {
                    val reason = if (it is IllegalArgumentException) {
                        context.getString(R.string.build_core_import_not_package)
                    } else it.message.orEmpty()
                    Toast.makeText(context,
                        context.getString(R.string.build_core_import_failed, reason),
                        Toast.LENGTH_SHORT).show()
                }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // 头部：导入 + 发布站
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                enabled = !viewModel.importing,
                onClick = { pickConfig.launch(arrayOf("application/zip", "application/octet-stream")) },
            ) {
                if (viewModel.importing) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.FileUpload, null, Modifier.size(16.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.build_core_import))
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Configs.PACKAGES_URL)))
                }
            }) {
                Text(stringResource(R.string.build_core_browse_all))
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Filled.OpenInNew, null, Modifier.size(14.dp))
            }
        }
        Text(
            stringResource(R.string.build_core_manage_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
        )
        HorizontalDivider(Modifier.fillMaxWidth())

        if (viewModel.rows.isEmpty()) {
            Text(
                stringResource(R.string.build_core_manage_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        var lastGame = ""
        for (row in viewModel.rows) {
            val e = row.entry
            val gameLabel = e.gameName.ifEmpty { e.game }
            if (gameLabel != lastGame) {
                lastGame = gameLabel
                Text(
                    gameLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(e.title, style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = when {
                        row.drifted -> stringResource(R.string.build_core_drift)
                        e.porter -> stringResource(R.string.build_core_porter)
                        e.base.isNotEmpty() && !Configs.fitsApp(e.base, appVersion) ->
                            stringResource(R.string.build_core_base_version, e.base)
                        else -> e.description
                    }
                    if (sub.isNotEmpty()) {
                        Text(sub, style = MaterialTheme.typography.bodySmall,
                            color = if (row.drifted) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                IconButton(onClick = { deleteCandidate = e }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Delete, stringResource(R.string.common_delete),
                        Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    // 删除二次确认：只删那个配置文件夹；已编好的运行库不动，下次构建回落 main
    deleteCandidate?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text(stringResource(R.string.common_delete)) },
            text = { Text(stringResource(R.string.build_core_delete_confirm) + "\n" + entry.title) },
            confirmButton = {
                TextButton(onClick = {
                    deleteCandidate = null
                    viewModel.delete(entry.name)
                }) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
}
