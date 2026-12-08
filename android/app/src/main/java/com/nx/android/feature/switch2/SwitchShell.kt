package com.nx.android.feature.switch2

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.layout.WindowLayout
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.core.ui.theme.SwitchThemeMode
import com.nx.android.domain.EnvCheck
import com.nx.android.data.discover.DownloadProgress
import com.nx.android.feature.environment.EnvChip
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Which of the dock's four circles a tab or page is. */
enum class DockTarget { BUILDS, PORTS, COMMUNITY, SETTINGS, NONE }

/**
 * The Switch home's top status bar: the player's avatar on the left, and on the right the clock,
 * Wi-Fi and battery the system would draw — the app draws them itself, the way the Switch does.
 * Between them sit the things the old top bar carried: the downloads chip, the environment chip,
 * and the secondary actions folded into a menu (import pack, refresh, FAQ).
 */
@Composable
fun SwitchStatusBar(
    layout: WindowLayout,
    mode: SwitchThemeMode,
    downloads: List<DownloadProgress>,
    onDownloads: () -> Unit,
    onRefresh: () -> Unit,
    onImportPack: () -> Unit,
    onFaq: () -> Unit,
    chip: EnvCheck.Chip,
    onChip: () -> Unit,
) {
    val portrait = layout.portrait
    val ctx = LocalContext.current
    val time by produceState(initialValue = "") {
        val format = SimpleDateFormat("HH:mm", Locale.getDefault())
        while (true) {
            value = format.format(Date())
            delay(10_000)
        }
    }
    // Wi-Fi and battery are read off the phone (a sticky battery broadcast, the active network);
    // they refresh on the same slow loop as the clock, which is often enough for a status bar.
    val wifi by produceState(initialValue = false, ctx) {
        while (true) {
            value = isWifiOn(ctx)
            delay(30_000)
        }
    }
    val battery by produceState(initialValue = 0 to false, ctx) {
        while (true) {
            value = batteryLevel(ctx)
            delay(30_000)
        }
    }
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = layout.gutter, vertical = if (portrait) 10.dp else 12.dp),
    ) {
        // the player's avatar: a red circle with their initial (Garrett's G), the way the Switch
        // draws the profile in the top-left corner
        Box(
            Modifier.size(if (portrait) 38.dp else 44.dp)
                .clip(RoundedCornerShape(50))
                .background(
                    Brush.radialGradient(
                        listOf(Color(0xFFFF5A4E), NxPalette.SwitchRed),
                        radius = 60f,
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "G",
                color = Color.White,
                fontSize = if (portrait) 19.sp else 22.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.weight(1f))
        if (downloads.isNotEmpty()) {
            SwitchDownloadsChip(downloads, onDownloads)
            Spacer(Modifier.width(6.dp))
        }
        // the environment chip says its word where there is room; on a narrow window its dot says it
        EnvChip(chip, onChip, compact = layout.widthDp < 720f)
        Spacer(Modifier.width(6.dp))
        Box {
            Icon(
                Icons.Filled.MoreVert, stringResource(R.string.app_more),
                Modifier.size(22.dp).clip(RoundedCornerShape(50)).clickable { menuOpen = true }.padding(10.dp),
                tint = MaterialTheme.colorScheme.onBackground,
            )
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.lib_pack_import_action)) },
                    leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(18.dp)) },
                    onClick = { menuOpen = false; onImportPack() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.app_refresh_library)) },
                    leadingIcon = { Icon(Icons.Filled.Refresh, null, Modifier.size(18.dp)) },
                    onClick = { menuOpen = false; onRefresh() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.app_faq)) },
                    leadingIcon = { Icon(Icons.Filled.HelpOutline, null, Modifier.size(18.dp)) },
                    onClick = { menuOpen = false; onFaq() },
                )
            }
        }
        Text(
            time,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 2.dp, end = 8.dp),
        )
        Icon(
            if (wifi) Icons.Filled.Wifi else Icons.Filled.WifiOff, null,
            Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        BatteryIcon(level = battery.first, charging = battery.second, dark = mode == SwitchThemeMode.BLACK)
    }
}

/** The phone's battery as the Switch draws it: an outline, a fill by level, a nub. */
@Composable
private fun BatteryIcon(level: Int, charging: Boolean, dark: Boolean) {
    val ink = if (dark) Color(0xFFF5F5F7) else Color(0xFF111111)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(width = 25.dp, height = 12.dp)
                .border(1.5.dp, ink.copy(alpha = 0.6f), RoundedCornerShape(3.dp))
                .padding(1.5.dp),
        ) {
            Box(
                Modifier.fillMaxWidth(level.coerceIn(0, 100) / 100f)
                    .background(if (charging) NxPalette.Ready else ink, RoundedCornerShape(1.5.dp)),
            )
        }
        Box(
            Modifier.size(width = 2.dp, height = 5.dp)
                .background(ink.copy(alpha = 0.6f), RoundedCornerShape(0.dp, 2.dp, 2.dp, 0.dp)),
        )
    }
}

private fun isWifiOn(context: Context): Boolean {
    // getActiveNetwork()/getNetworkCapabilities() need ACCESS_NETWORK_STATE; on Android 17
    // they throw SecurityException without it. The manifest declares it, but a permission
    // problem must never crash startup — the Wi-Fi icon simply stays off instead.
    return try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    } catch (_: SecurityException) {
        false
    } catch (_: Exception) {
        false
    }
}

private fun batteryLevel(context: Context): Pair<Int, Boolean> {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        ?: return 0 to false
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
    val charging = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1) == BatteryManager.BATTERY_STATUS_CHARGING
    return pct to charging
}

/** The downloads in the status bar: how many, and how far along they are together. */
@Composable
private fun SwitchDownloadsChip(downloads: List<DownloadProgress>, onClick: () -> Unit) {
    val totals = downloads.filter { it.total > 0 }
    val percent = if (totals.isEmpty()) null
    else ((totals.sumOf { it.done } * 100) / totals.sumOf { it.total }.coerceAtLeast(1)).toInt().coerceIn(0, 100)
    Row(
        Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(50)).clickable(onClick = onClick)
            .background(NxPalette.Building.copy(alpha = 0.16f)).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Filled.Download, stringResource(R.string.app_downloads), Modifier.size(16.dp), tint = NxPalette.Building)
        Text(
            if (percent != null) "${downloads.size} · $percent%" else "${downloads.size}",
            style = MaterialTheme.typography.labelLarge,
            color = NxPalette.Building,
            maxLines = 1,
        )
    }
}

/**
 * The Switch home's dock: four circles in a row, centered — Builds, Ports, Community, Settings.
 * The unfocused circles are grey; the focused one is white, 1.15×, with a cyan ring, and its label
 * shows underneath it only. A tap opens the circle's page; the arrows move the focus between them.
 * The label's space is always reserved, so the dock never shifts when the focus moves.
 */
@Composable
fun SwitchDock(
    selected: DockTarget,
    dockFocus: Int,
    dockFocused: Boolean,
    mode: SwitchThemeMode,
    downloading: Boolean,
    onSelect: (DockTarget) -> Unit,
    onFocusChange: (Int) -> Unit,
) {
    val layout = LocalWindowLayout.current
    val portrait = layout.portrait
    val circle = if (portrait) 54.dp else 70.dp
    val gap = if (portrait) 14.dp else 32.dp
    val dark = mode == SwitchThemeMode.BLACK
    val circles = listOf(
        DockTarget.BUILDS to (Icons.Filled.Inventory2 to R.string.app_tab_builds),
        DockTarget.PORTS to (Icons.Filled.SportsEsports to R.string.games_ports),
        DockTarget.COMMUNITY to (Icons.Filled.People to R.string.app_tab_community),
        DockTarget.SETTINGS to (Icons.Filled.Settings to R.string.app_tab_settings),
    )
    Row(
        Modifier.fillMaxWidth().padding(bottom = if (portrait) 20.dp else 26.dp, top = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.Top,
    ) {
        circles.forEachIndexed { index, (target, iconAndLabel) ->
            val (icon, label) = iconAndLabel
            val focused = dockFocused && dockFocus == index
            val chosen = target == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = gap / 2),
            ) {
                Box {
                    Box(
                        Modifier.size(circle)
                            .clip(RoundedCornerShape(50))
                            .background(
                                when {
                                    focused -> if (dark) Color(0xFFF5F5F7) else Color.White
                                    chosen -> if (dark) Color(0xFF3A3A3C) else Color(0xFFD9D9D9)
                                    else -> if (dark) Color(0xFF3A3A3C) else Color(0xFFD9D9D9)
                                }
                            )
                            .border(
                                width = if (focused) 3.dp else 0.dp,
                                color = if (focused) NxPalette.FocusCyan else Color.Transparent,
                                shape = RoundedCornerShape(50),
                            )
                            .clickable { onFocusChange(index); onSelect(target) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            icon, stringResource(label), Modifier.size(circle.value.dp * 0.44f),
                            tint = if (focused || chosen) {
                                if (dark && focused) Color(0xFF111111) else MaterialTheme.colorScheme.onBackground
                            } else if (dark) Color(0xFFE8E8EA) else Color(0xFF333333),
                        )
                    }
                    if (target == DockTarget.PORTS && downloading) {
                        Box(
                            Modifier.align(Alignment.TopEnd).size(10.dp)
                                .clip(RoundedCornerShape(5.dp)).background(NxPalette.Building),
                        )
                    }
                }
                Text(
                    stringResource(label),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (focused) FontWeight.Bold else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    modifier = Modifier.height(18.dp).alpha(if (focused) 1f else 0f),
                )
            }
        }
    }
}

