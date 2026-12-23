package com.nx.android.feature.handheld

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.appstate.PortState
import com.nx.android.core.design.HandKey
import com.nx.android.core.design.LocalInks
import com.nx.android.core.design.Wide
import com.nx.android.core.design.well
import com.nx.android.core.ui.components.sizeText
import com.nx.android.core.ui.theme.SwitchThemeMode
import com.nx.android.domain.EnvCheck
import com.nx.android.domain.GameIdentity
import com.nx.android.feature.discover.DiscoverViewModel
import com.nx.android.feature.games.GamesViewModel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Where the workbench leads. */
class BenchDoors(
    val onBuilds: () -> Unit, val onShop: () -> Unit, val onSources: () -> Unit, val onServer: () -> Unit, val onGames: () -> Unit,
    val onCommunity: () -> Unit, val onTools: () -> Unit, val onStorage: () -> Unit, val onSettings: () -> Unit, val onHelp: () -> Unit,
)

/** One of the bench's drawers: what it is, how it stands, and whether it wants the player. */
private class Drawer(val icon: ImageVector, val name: String, val says: String, val mark: Color? = null, val open: () -> Unit)

/**
 * The workbench: everything that is not a game, each drawer with how it stands right now, so that most visits end here without
 * opening one. The two settings a hand reaches for are on it: the light, and the side the stick is on.
 */
@Composable
fun Workbench(
    games: GamesViewModel, shop: DiscoverViewModel, port: PortState, chip: EnvCheck.Chip, doors: BenchDoors,
    theme: SwitchThemeMode, onTheme: (SwitchThemeMode) -> Unit, leftHanded: Boolean, onLeftHanded: (Boolean) -> Unit, wide: Boolean, padding: PaddingValues,
) {
    val inks = LocalInks.current
    val free by produceState<Long?>(null) { value = withContext(Dispatchers.IO) { runCatching { games.romm.romsRoot().let { if (it.exists()) it else it.parentFile ?: it }.usableSpace }.getOrNull()?.takeIf { it > 0 } } }
    val running = shop.recomp.running
    val builds = when {
        port.running -> stringResource(R.string.hand_bench_builds_running, GameIdentity.displayName(File(port.gameFile)), (port.progress * 100).toInt())
        running != null -> stringResource(R.string.hand_bench_builds_running, running.name, running.percent)
        shop.recomp.stopped.isNotEmpty() -> stringResource(R.string.hand_stopped)
        shop.recomp.waiting.isNotEmpty() -> stringResource(R.string.hand_bench_builds_waiting, shop.recomp.waiting.size)
        else -> stringResource(R.string.hand_bench_builds_idle)
    }
    val folders = shop.sources.folders.size
    val servers = shop.sources.servers.size + if (shop.sources.premiumizeLinked) 1 else 0
    val sources = listOfNotNull(
        if (folders > 0) stringResource(R.string.hand_bench_folders, folders) else null, if (servers > 0) stringResource(R.string.hand_bench_servers, servers) else null,
    ).joinToString(", ").ifEmpty { stringResource(R.string.hand_bench_sources_none) }
    val romm = games.romm
    val needs = chip == EnvCheck.Chip.NOT_READY || chip == EnvCheck.Chip.HINT
    val drawers = listOf(
        Drawer(Icons.Filled.Handyman, stringResource(R.string.hand_bench_builds), builds, if (shop.recomp.stopped.isNotEmpty()) inks.bad else null, doors.onBuilds),
        Drawer(Icons.Filled.Storefront, stringResource(R.string.hand_bench_shop), stringResource(R.string.hand_bench_shop_says, shop.entries.size), null, doors.onShop),
        Drawer(Icons.Filled.Folder, stringResource(R.string.hand_bench_sources), sources, null, doors.onSources),
        Drawer(
            Icons.Filled.Dns, stringResource(R.string.hand_bench_server),
            when {
                !romm.ready -> stringResource(R.string.hand_bench_server_off)
                romm.reachable == false -> stringResource(R.string.hand_bench_server_away)
                else -> stringResource(R.string.hand_bench_server_on, romm.games.size)
            },
            if (romm.ready && romm.reachable == false) inks.warn else null, doors.onServer,
        ),
        Drawer(Icons.Filled.SportsEsports, stringResource(R.string.hand_bench_games), stringResource(R.string.hand_bench_games_says), null, doors.onGames),
        Drawer(
            Icons.Filled.Build, stringResource(R.string.hand_bench_tools),
            stringResource(
                when {
                    needs -> R.string.hand_bench_tools_need
                    chip == EnvCheck.Chip.READY -> R.string.hand_bench_tools_ready
                    else -> R.string.hand_bench_tools_wait
                },
            ),
            if (needs) inks.bad else null, doors.onTools,
        ),
        Drawer(Icons.Filled.SdStorage, stringResource(R.string.hand_bench_storage), free?.let { stringResource(R.string.hand_bench_storage_says, sizeText(it)) }.orEmpty(), null, doors.onStorage),
        Drawer(Icons.Filled.People, stringResource(R.string.hand_bench_community), stringResource(R.string.hand_bench_community_says), null, doors.onCommunity),
        Drawer(Icons.Filled.Settings, stringResource(R.string.hand_bench_settings), stringResource(R.string.hand_bench_settings_says), null, doors.onSettings),
        Drawer(Icons.AutoMirrored.Filled.Help, stringResource(R.string.hand_bench_help), stringResource(R.string.hand_bench_help_says), null, doors.onHelp),
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        Column(Modifier.fillMaxWidth().well(inks, 22.dp).padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 7.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (line in drawers.chunked(if (wide) 2 else 1)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (d in line) DrawerKey(d, Modifier.weight(1f))
                if (line.size == 1 && wide) Spacer(Modifier.weight(1f))
            }
        }
        val light = @Composable { modifier: Modifier ->
            Choice(
                stringResource(R.string.hand_light), listOf(SwitchThemeMode.AUTO to R.string.hand_light_auto, SwitchThemeMode.WHITE to R.string.hand_light_day, SwitchThemeMode.BLACK to R.string.hand_light_night),
                theme, onTheme, modifier,
            )
        }
        val side = @Composable { modifier: Modifier -> Choice(stringResource(R.string.hand_side), listOf(true to R.string.hand_side_left, false to R.string.hand_side_right), leftHanded, onLeftHanded, modifier) }
        if (wide) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { light(Modifier.weight(1f)); side(Modifier.weight(1f)) }
        else { light(Modifier.fillMaxWidth()); side(Modifier.fillMaxWidth()) }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun DrawerKey(drawer: Drawer, modifier: Modifier) {
    val inks = LocalInks.current
    HandKey(drawer.name, drawer.open, modifier.heightIn(min = 66.dp), corner = 17.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(drawer.icon, null, Modifier.size(25.dp), tint = drawer.mark ?: inks.print)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(drawer.name, color = inks.print, style = Wide.style(16.sp, 700, 108), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (drawer.says.isNotEmpty()) Text(
                    drawer.says, color = drawer.mark ?: inks.soft, fontSize = 13.5.sp, lineHeight = 17.sp, fontWeight = if (drawer.mark != null) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A choice of a few: keys in one well, the chosen one up, the others flat in it. */
@Composable
private fun <T> Choice(name: String, options: List<Pair<T, Int>>, chosen: T, onChoose: (T) -> Unit, modifier: Modifier) {
    val inks = LocalInks.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(name, color = inks.print, style = Wide.style(15.sp, 700, 112), modifier = Modifier.padding(start = 4.dp))
        Row(Modifier.fillMaxWidth().well(inks, 18.dp).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((value, word) in options) {
                val on = value == chosen
                val label = stringResource(word)
                HandKey(
                    label, { onChoose(value) }, Modifier.weight(1f).height(50.dp).semantics { selected = on }, corner = 13.dp,
                    face = if (on) inks.key else Color.Transparent, side = if (on) inks.keySide else Color.Transparent,
                ) { Text(label, color = inks.print, style = Wide.style(14.sp, 700, 96), maxLines = 1, softWrap = false) }
            }
        }
    }
}

/** The frame round every page the bench leads to: its name on the shell, and the way back beside it, under the thumb's side. */
@Composable
fun BenchPage(title: String, onBack: () -> Unit, tools: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    val inks = LocalInks.current
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 14.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { com.nx.android.core.design.PlateText(title, inks.print, 27.dp, Modifier.fillMaxWidth()) }
            tools()
            BenchKey(Icons.AutoMirrored.Filled.KeyboardReturn, stringResource(R.string.common_back), onBack)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
    }
}

/** A small key of a page's head. */
@Composable
fun BenchKey(icon: ImageVector, label: String, onClick: () -> Unit) {
    val inks = LocalInks.current
    HandKey(label, onClick, Modifier.size(56.dp, 52.dp), corner = 15.dp) { Icon(icon, label, Modifier.size(23.dp), tint = inks.print) }
}
