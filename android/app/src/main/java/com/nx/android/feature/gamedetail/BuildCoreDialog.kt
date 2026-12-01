package com.nx.android.feature.gamedetail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.data.Configs
import kotlinx.coroutines.launch
import java.io.File

/**
 * 「重建运行库」前的构建核心选择：main 与这局的全部配置，默认选中包记录的那一份（被删了标出来并回落
 * main），漂移的给一句提示。每行带删除入口（只删那个文件夹，二次确认）。
 *
 * 选中值通过 [onConfirm] 交回："" = main，否则是 configs/ 下的文件夹名。
 */
@Composable
fun BuildCoreDialog(
    viewModel: GameDetailViewModel,
    pack: File,
    titleId: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var choice by remember { mutableStateOf<GameDetailViewModel.BuildCoreChoice?>(null) }
    var selected by remember { mutableStateOf<String?>(null) }   // null = 还没读出来
    var deleteCandidate by remember { mutableStateOf<Configs.Entry?>(null) }
    var refresh by remember { mutableStateOf(0) }

    LaunchedEffect(refresh) {
        val loaded = viewModel.buildCoreChoice(pack, titleId)
        choice = loaded
        if (selected == null) {
            selected = if (loaded.recorded.isNotEmpty() && !loaded.recordedMissing) loaded.recorded else ""
        } else if (selected != "" && loaded.configs.none { it.name == selected }) {
            selected = ""   // 选中的那份刚被删了：回落 main
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.build_core_title)) },
        text = {
            val c = choice
            if (c == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            } else {
                Column {
                    // main：不用任何配置，纯主代码（排障的对照组）
                    CoreRow(
                        title = stringResource(R.string.build_core_main),
                        description = "",
                        drift = false,
                        selected = selected == "",
                        onClick = { selected = "" },
                    )
                    if (c.recordedMissing) {
                        Text(
                            stringResource(R.string.build_core_deleted) + ": " + c.recorded,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 11.sp,
                        )
                    }
                    for (entry in c.configs) {
                        CoreRow(
                            title = entry.title,
                            description = entry.description,
                            drift = entry.name in c.drifted,
                            porter = entry.porter,
                            selected = selected == entry.name,
                            onClick = { selected = entry.name },
                            onDelete = { deleteCandidate = entry },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selected != null,
                onClick = { onConfirm(selected.orEmpty()) },
            ) { Text(stringResource(R.string.common_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )

    // 删除二次确认：只删那个配置文件夹，游戏下次构建回落 main
    deleteCandidate?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text(stringResource(R.string.common_delete)) },
            text = { Text(stringResource(R.string.build_core_delete_confirm) + "\n" + entry.title) },
            confirmButton = {
                TextButton(onClick = {
                    deleteCandidate = null
                    scope.launch {
                        viewModel.deleteBuildCore(entry.name, titleId)
                        refresh++   // 重读列表（选中项没了会在上面回落 main）
                    }
                }) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
}

/** 一行一个核心：单选圈 + 标题（+ 描述/漂移/改移植器提示），配置行尾带删除 */
@Composable
private fun CoreRow(
    title: String,
    description: String,
    drift: Boolean,
    porter: Boolean = false,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            when {
                drift -> Text(
                    stringResource(R.string.build_core_drift),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 11.sp,
                )
                porter -> Text(
                    stringResource(R.string.build_core_porter),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    fontSize = 11.sp,
                )
                description.isNotEmpty() -> Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                )
            }
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.Delete, stringResource(R.string.common_delete),
                    Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Spacer(Modifier.width(32.dp))
        }
    }
}
