package com.nx.android.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nx.android.R
import com.nx.android.appstate.PortState
import com.nx.android.core.ui.elapsedSecs
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.theme.GlassSheet
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.data.discover.GameDownloads
import com.nx.android.domain.GameIdentity
import com.nx.android.domain.recomp.RecompBuild
import com.nx.android.feature.recomp.RecompLine
import java.io.File

/**
 * What the app is busy with, always in sight at the bottom: the port (a tap opens the builds page) and
 * the downloads of game files (a tap opens Discover) - one sheet, a line for each.
 */
@Composable
internal fun ActivityBar(
    port: PortState,
    reading: Boolean,
    recomp: () -> RecompBuild?,
    transfers: GameDownloads,
    openBuilds: () -> Unit,
    openDownloads: () -> Unit,
) {
    // (read here, not by the shell that shows the bar: a transfer reports four times a second)
    val downloads = transfers.all()
    val downloadName = transfers.names.values.firstOrNull().orEmpty()
    val secs = elapsedSecs(port.startedAt)
    val layout = LocalWindowLayout.current
    GlassSheet(modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = if (layout.short) 4.dp else 8.dp)) {
        Column(Modifier.fillMaxWidth()) {
        recomp()?.let { RecompLine(it, onClick = openBuilds) }
        if (port.running || reading) Column(
            Modifier
                .fillMaxWidth()
                .clickable { openBuilds() }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = NxPalette.Building,
                )
                if (port.running) {
                    Text(
                        GameIdentity.displayName(File(port.gameFile)),
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f), maxLines = 1,
                    )
                    Text(
                        stringResource(
                            R.string.app_stage_and_time,
                            port.stageOf, port.stages, secs / 60, secs % 60
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    // 正在读选中的游戏（移植器在看它是什么）：一句话，玩家知道还在忙
                    Text(
                        stringResource(R.string.builds_info_reading),
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f), maxLines = 1,
                    )
                }
            }
            if (port.running && port.stageStep.isNotEmpty()) {
                Text(
                    "${port.stageName} · ${port.stageStep}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                )
            }
            if (port.running) {
                LinearProgressIndicator(
                    progress = { port.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp),
                    color = NxPalette.Building,
                )
            }
        }
        if (downloads.isNotEmpty()) {
            val totals = downloads.filter { it.total > 0 }
            val fraction = if (totals.isEmpty()) null
            else (totals.sumOf { it.done }.toFloat() / totals.sumOf { it.total }.coerceAtLeast(1)).coerceIn(0f, 1f)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable { openDownloads() }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.Download, null, Modifier.size(18.dp), tint = NxPalette.Building)
                    Text(
                        downloadName,
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f), maxLines = 1,
                    )
                    Text(
                        stringResource(R.string.app_downloads_count, downloads.size) +
                            (fraction?.let { " · ${(it * 100).toInt()}%" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (fraction != null) {
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth().height(4.dp),
                        color = NxPalette.Building,
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(4.dp), color = NxPalette.Building)
                }
            }
        }
        }
    }
}
