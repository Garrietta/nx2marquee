package com.nx.android.feature.games

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.nx.android.R
import com.nx.android.core.ui.components.CapsuleButton
import com.nx.android.core.ui.components.CoverImage
import com.nx.android.core.ui.components.Hint
import com.nx.android.core.ui.components.QuietButton
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.theme.GlassSheet
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.data.catalog.LaunchResult
import com.nx.android.domain.catalog.GameSystems
import com.nx.android.feature.discover.DiscoverViewModel
import com.nx.android.feature.discover.Pill
import java.io.File

/**
 * The Games tab: every game on this phone, by system - nx2arm's builds (the "nx2arm" chip keeps the
 * library page as it was), the ROMs a scan found, the Android games the player added, the native ports
 * installed - as a wall of covers. A tap opens the game's sheet: its cover and info, and Play.
 */
@Composable
fun GamesRoute(
    viewModel: GamesViewModel,
    discover: DiscoverViewModel,
    onPortFile: (File) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenOnDiscover: (String) -> Unit,
    classicLibrary: @Composable () -> Unit,
) {
    val ctx = LocalContext.current
    LaunchedEffect(discover.games) { viewModel.switchNames = discover.games.associate { it.titleId.uppercase() to it.name } }
    LaunchedEffect(discover.portGames) { viewModel.portGames = discover.portGames }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshApps() }
    LaunchedEffect(viewModel.noticeSeq) {
        viewModel.notice?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() }
    }
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    val layout = LocalWindowLayout.current

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            GamesHeader(viewModel, onScan = { viewModel.roms.scanPhone() }, onAddApps = { pickerOpen = true }, onOpenSettings = onOpenSettings)
            ProgressLines(viewModel)
            Box(Modifier.fillMaxWidth().weight(1f)) {
                when {
                    viewModel.group == GamesViewModel.NX2ARM -> classicLibrary()
                    viewModel.items.isEmpty() -> EmptyGames(
                        onScan = { viewModel.roms.scanPhone() },
                        onAddApps = { pickerOpen = true },
                        onOpenSettings = onOpenSettings,
                    )
                    else -> LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = if (layout.widthClass == com.nx.android.core.ui.layout.WidthClass.COMPACT) 104.dp else 128.dp),
                        modifier = Modifier.fillMaxSize().padding(horizontal = layout.gutter),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(viewModel.shown, key = { it.key }) { item ->
                            GameTile(viewModel, item) {
                                if (item is GameItem.Built) viewModel.group = GamesViewModel.NX2ARM else viewModel.selectedKey = item.key
                            }
                        }
                        item { Spacer(Modifier.height(24.dp)) }
                    }
                }
            }
        }
        viewModel.selected?.let { item ->
            BackHandler { viewModel.selectedKey = null }
            GameSheet(viewModel, item, onPortFile, onOpenOnDiscover, onClose = { viewModel.selectedKey = null })
        }
    }
    if (pickerOpen) AppPickerDialog(viewModel.apps, onDismiss = { pickerOpen = false })
}

@Composable
private fun GamesHeader(viewModel: GamesViewModel, onScan: () -> Unit, onAddApps: () -> Unit, onOpenSettings: () -> Unit) {
    val layout = LocalWindowLayout.current
    var searching by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = layout.gutter, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (chip in viewModel.chips) {
                    val name = when (chip.id) {
                        GamesViewModel.ALL -> stringResource(R.string.games_all)
                        GamesViewModel.PORTS -> stringResource(R.string.games_ports)
                        else -> chip.name
                    }
                    Pill(if (chip.id == GamesViewModel.NX2ARM && chip.count == 0) name else "$name ${chip.count}", selected = viewModel.group == chip.id) {
                        viewModel.group = chip.id
                    }
                }
            }
            IconButton(onClick = { searching = !searching; if (!searching) viewModel.query = "" }) {
                Icon(if (searching) Icons.Filled.Close else Icons.Filled.Search, stringResource(R.string.games_search))
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.app_more)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.games_scan_phone)) }, onClick = { menu = false; onScan() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.games_add_android)) }, onClick = { menu = false; onAddApps() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.games_fetch_art)) }, onClick = { menu = false; viewModel.fetchMissingArt() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.games_settings)) }, onClick = { menu = false; onOpenSettings() })
                }
            }
        }
        if (searching) {
            OutlinedTextField(
                value = viewModel.query,
                onValueChange = { viewModel.query = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.games_search)) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** A scan or an art fetch in progress: one line each, with Cancel. */
@Composable
private fun ProgressLines(viewModel: GamesViewModel) {
    val layout = LocalWindowLayout.current
    viewModel.roms.scanning?.let { s ->
        Row(Modifier.fillMaxWidth().padding(horizontal = layout.gutter), verticalAlignment = Alignment.CenterVertically) {
            Hint(stringResource(R.string.games_scanning, s.folders, s.found), Modifier.weight(1f), size = 11.sp)
            TextButton(onClick = { viewModel.roms.cancel() }) { Text(stringResource(R.string.common_cancel), fontSize = 12.sp) }
        }
        LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = layout.gutter), color = NxPalette.Brand)
    }
    viewModel.art.progress?.let { p ->
        Row(Modifier.fillMaxWidth().padding(horizontal = layout.gutter), verticalAlignment = Alignment.CenterVertically) {
            Hint(stringResource(R.string.games_fetching_art, p.done, p.total, p.current), Modifier.weight(1f), size = 11.sp)
            TextButton(onClick = { viewModel.art.cancel() }) { Text(stringResource(R.string.common_cancel), fontSize = 12.sp) }
        }
        LinearProgressIndicator(
            progress = { if (p.total > 0) p.done.toFloat() / p.total else 0f },
            modifier = Modifier.fillMaxWidth().padding(horizontal = layout.gutter),
            color = NxPalette.Cream,
        )
    }
}

/** A game's short platform name for its tile. */
@Composable
private fun groupName(item: GameItem): String = when (item) {
    is GameItem.Built -> "nx2arm"
    is GameItem.Rom -> GameSystems.byId(item.rom.systemId)?.name ?: item.rom.systemId
    is GameItem.App -> "Android"
    is GameItem.Ported -> item.game.platform
}

@Composable
private fun GameTile(viewModel: GamesViewModel, item: GameItem, onClick: () -> Unit) {
    val info = viewModel.infoOf(item)
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.72f).clip(shape)
                .background(NxPalette.Surface.copy(alpha = 0.8f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
            contentAlignment = Alignment.Center,
        ) {
            CoverImage(info?.art, Modifier.fillMaxSize()) { Placeholder(viewModel, item) }
        }
        Text(item.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(groupName(item), color = NxPalette.Brand, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** No cover: an app's icon, or the system's name over the game's title. */
@Composable
private fun Placeholder(viewModel: GamesViewModel, item: GameItem) {
    if (item is GameItem.App) {
        val icon by produceState<ImageBitmap?>(null, item.game.packageName) { value = viewModel.apps.icon(item.game.packageName) }
        icon?.let {
            Image(it, null, Modifier.size(64.dp))
            return
        }
    }
    Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(groupName(item), color = NxPalette.Brand, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2)
        Spacer(Modifier.height(6.dp))
        Text(item.title, color = NxPalette.Cream, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis)
    }
}

/** No games yet: the three ways to bring them in. */
@Composable
private fun EmptyGames(onScan: () -> Unit, onAddApps: () -> Unit, onOpenSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(R.string.games_empty_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Hint(stringResource(R.string.games_empty_hint), Modifier.widthIn(max = 420.dp))
        Spacer(Modifier.height(18.dp))
        CapsuleButton(stringResource(R.string.games_scan_phone), onScan)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuietButton(stringResource(R.string.games_add_android), onAddApps)
            QuietButton(stringResource(R.string.games_add_folder), onOpenSettings)
        }
    }
}

/** What Play's outcome says. */
@Composable
private fun launchWords(): (LaunchResult, String) -> String? {
    val ctx = LocalContext.current
    return { r, system ->
        when (r) {
            is LaunchResult.Started -> ctx.getString(R.string.games_started, r.emulator)
            is LaunchResult.OpenedOnly -> ctx.getString(R.string.games_opened_only, r.emulator)
            LaunchResult.NoEmulator -> ctx.getString(R.string.games_no_emulator, system)
            LaunchResult.Gone -> ctx.getString(R.string.games_gone)
        }
    }
}

/** A game's sheet: its cover, what is known about it, and Play. */
@Composable
private fun GameSheet(
    viewModel: GamesViewModel,
    item: GameItem,
    onPortFile: (File) -> Unit,
    onOpenOnDiscover: (String) -> Unit,
    onClose: () -> Unit,
) {
    val layout = LocalWindowLayout.current
    val info = viewModel.infoOf(item)
    val words = launchWords()
    val systemName = groupName(item)
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        contentAlignment = if (layout.fullWidthSheets) Alignment.BottomCenter else Alignment.CenterEnd,
    ) {
        GlassSheet(
            Modifier
                .then(if (layout.fullWidthSheets) Modifier.fillMaxWidth().fillMaxHeight(0.86f) else Modifier.width(layout.sheetWidth).fillMaxHeight())
                .padding(if (layout.fullWidthSheets) 0.dp else 12.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
            alpha = 0.94f,
        ) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Box(Modifier.width(120.dp).aspectRatio(0.72f).clip(RoundedCornerShape(12.dp)).background(NxPalette.Surface)) {
                        CoverImage(info?.art, Modifier.fillMaxSize()) { Placeholder(viewModel, item) }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(item.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(systemName, color = NxPalette.Brand, fontWeight = FontWeight.SemiBold)
                        listOfNotNull(info?.year, info?.genre, info?.publisher).joinToString(" · ").takeIf { it.isNotEmpty() }?.let { Hint(it) }
                        if (item is GameItem.Rom) Hint(item.rom.path, size = 10.sp)
                    }
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, stringResource(R.string.common_close)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (item !is GameItem.Built) CapsuleButton(stringResource(R.string.games_play), { viewModel.play(item) { words(it, systemName) } })
                    if (item is GameItem.Rom && item.rom.systemId == "switch") {
                        QuietButton(stringResource(R.string.games_port_nx2arm), { onPortFile(File(item.rom.path)); onClose() })
                    }
                    if (item is GameItem.Ported) QuietButton(stringResource(R.string.games_on_discover), { onOpenOnDiscover("port:${item.game.key}"); onClose() })
                }
                if (item is GameItem.Rom) EmulatorLine(viewModel, item)
                info?.synopsis?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    QuietButton(stringResource(R.string.games_fetch_again), { viewModel.fetchAgain(item) })
                    if (item is GameItem.App) QuietButton(stringResource(R.string.games_remove_app), { viewModel.apps.remove(item.game.packageName); onClose() })
                }
                info?.source?.let { Hint(stringResource(R.string.games_art_from, it), size = 10.sp) }
            }
        }
    }
}

/** Which emulator Play uses for the ROM's system, and the others to pick from. */
@Composable
private fun EmulatorLine(viewModel: GamesViewModel, item: GameItem.Rom) {
    val system = GameSystems.byId(item.rom.systemId) ?: return
    val current = viewModel.emulators.choiceFor(system)
    val options = viewModel.emulators.candidates(system)
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Hint(
            current?.let { stringResource(R.string.games_plays_in, it.name) } ?: stringResource(R.string.games_no_emulator_line),
            Modifier.weight(1f),
        )
        if (options.size > 1) {
            Box {
                TextButton(onClick = { open = true }) { Text(stringResource(R.string.games_change), fontSize = 12.sp) }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    for (o in options) DropdownMenuItem(text = { Text(o.name) }, onClick = { open = false; viewModel.emulators.choose(system.id, o.id) })
                }
            }
        }
    }
    if (current?.id == com.nx.android.domain.catalog.EmulatorRecipes.RETROARCH) {
        Hint(stringResource(R.string.games_retroarch_core, system.core.orEmpty()), size = 10.sp)
    }
}
