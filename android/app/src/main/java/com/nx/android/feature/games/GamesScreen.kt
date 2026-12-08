package com.nx.android.feature.games

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import com.nx.android.feature.switch2.RecentPlays
import com.nx.android.feature.switch2.SwitchLaunchSplash
import com.nx.android.feature.switch2.SwitchOptionsPopup
import com.nx.android.feature.switch2.SwitchRail
import java.io.File

/**
 * The Games tab, as the Switch home: every game on this phone in one rail of game-box cards,
 * most-recent first — nx2arm's builds (a tap opens the library page as it was), the ROMs a scan
 * found, the Android games the player added, the native ports installed. A tap launches (a built
 * game opens its library page instead); a long press opens the game's options.
 */
@Composable
fun GamesRoute(
    viewModel: GamesViewModel,
    discover: DiscoverViewModel,
    onPortFile: (File) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenOnDiscover: (String) -> Unit,
    onOpenPorts: () -> Unit,
    railFocus: Int,
    onRailFocus: (Int) -> Unit,
    railFocused: Boolean,
    classicLibrary: @Composable () -> Unit,
) {
    val ctx = LocalContext.current
    LaunchedEffect(discover.games) { viewModel.switchNames = discover.games.associate { it.titleId.uppercase() to it.name } }
    LaunchedEffect(discover.portGames) { viewModel.portGames = discover.portGames }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshApps() }
    LaunchedEffect(viewModel.noticeSeq) {
        viewModel.notice?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() }
    }
    // the rail shows every game, so a chip or a search left over from the old tab must not filter it
    LaunchedEffect(Unit) { viewModel.group = GamesViewModel.ALL; viewModel.query = "" }
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    var splashItem by remember { mutableStateOf<GameItem?>(null) }
    val layout = LocalWindowLayout.current
    val words = launchWords()

    /** Launch a game from the rail: it goes to the front of the recent list, then plays. */
    fun launch(item: GameItem) {
        if (item is GameItem.Built) {
            viewModel.group = GamesViewModel.NX2ARM
            return
        }
        RecentPlays.record(ctx, item.key)
        splashItem = item
        viewModel.play(item) { words(it, groupName(item)) }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ProgressLines(viewModel)
            Box(Modifier.fillMaxWidth().weight(1f)) {
                when {
                    viewModel.group == GamesViewModel.NX2ARM -> Column(Modifier.fillMaxSize()) {
                        // the library page as it was, with the way back to the rail
                        Row(Modifier.fillMaxWidth().padding(horizontal = layout.gutter, vertical = 4.dp)) {
                            QuietButton("‹ ${stringResource(R.string.games_all)}", onClick = { viewModel.group = GamesViewModel.ALL })
                        }
                        classicLibrary()
                    }
                    viewModel.items.isEmpty() -> EmptyGames(
                        onScan = { viewModel.roms.scanPhone() },
                        onAddApps = { pickerOpen = true },
                        onOpenSettings = onOpenSettings,
                    )
                    else -> SwitchRail(
                        viewModel = viewModel,
                        focusedIndex = railFocus,
                        onFocusChange = onRailFocus,
                        railFocused = railFocused,
                        onLaunch = ::launch,
                        onOpenPorts = onOpenPorts,
                    )
                }
            }
        }
        viewModel.selected?.let { item ->
            BackHandler { viewModel.selectedKey = null }
            GameSheet(viewModel, item, onPortFile, onOpenOnDiscover, onClose = { viewModel.selectedKey = null })
        }
        viewModel.optionsKey?.let { key ->
            viewModel.items.firstOrNull { it.key == key }?.let { item ->
                SwitchOptionsPopup(
                    item = item,
                    onDismiss = { viewModel.optionsKey = null },
                    onPlay = { viewModel.optionsKey = null; launch(item) },
                    onDetails = { viewModel.optionsKey = null; viewModel.selectedKey = item.key },
                    onOpenOnDiscover = {
                        viewModel.optionsKey = null
                        if (item is GameItem.Ported) onOpenOnDiscover("port:${item.game.key}")
                    },
                    onRemoveFromHome = {
                        viewModel.optionsKey = null
                        RecentPlays.hide(ctx, item.key)
                        Toast.makeText(ctx, ctx.getString(R.string.home_removed_toast), Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }
        splashItem?.let { item ->
            SwitchLaunchSplash(
                item = item,
                artPath = viewModel.infoOf(item)?.art,
                onDone = { splashItem = null },
                onBack = { splashItem = null },
            )
        }
    }
    if (pickerOpen) AppPickerDialog(viewModel.apps, onDismiss = { pickerOpen = false })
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
private fun groupName(item: GameItem): String = when (item) {
    is GameItem.Built -> "nx2arm"
    is GameItem.Rom -> GameSystems.byId(item.rom.systemId)?.name ?: item.rom.systemId
    is GameItem.App -> "Android"
    is GameItem.Ported -> item.game.platform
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
    val ctx = LocalContext.current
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
                    if (item !is GameItem.Built) CapsuleButton(stringResource(R.string.games_play), {
                        RecentPlays.record(ctx, item.key)
                        viewModel.play(item) { words(it, systemName) }
                    })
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
