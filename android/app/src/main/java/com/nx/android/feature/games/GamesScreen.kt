package com.nx.android.feature.games

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.components.CapsuleButton
import com.nx.android.core.ui.components.CoverImage
import com.nx.android.core.ui.components.Hint
import com.nx.android.core.ui.components.QuietButton
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.theme.GlassSheet
import com.nx.android.core.ui.theme.NxLook
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.data.catalog.EmulatorChoice
import com.nx.android.data.catalog.LaunchResult
import com.nx.android.domain.catalog.GameItem
import com.nx.android.domain.catalog.GameSystems
import com.nx.android.domain.look.AppLook
import com.nx.android.domain.look.ShelfSort
import com.nx.android.feature.look.GameTile
import com.nx.android.feature.look.Maple
import com.nx.android.feature.look.ShelfHome
import com.nx.android.feature.look.ShelfNav
import com.nx.android.feature.look.SpotlightHome
import com.nx.android.feature.look.TILE_CORNER
import com.nx.android.feature.look.mapleChip
import com.nx.android.feature.switch2.ArtPicker
import com.nx.android.feature.switch2.LocalShellInsets
import com.nx.android.feature.switch2.RecentPlays
import com.nx.android.feature.switch2.SwitchLaunchSplash
import com.nx.android.feature.switch2.rememberLatest
import com.nx.android.feature.switch2.switchLaunch
import com.nx.android.feature.switch2.RenameDialog
import com.nx.android.feature.switch2.RommPage
import com.nx.android.feature.switch2.SwitchOptionsPopup
import com.nx.android.feature.switch2.SwitchRail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import java.io.File

/**
 * The Games tab, as the Switch home: every game on this phone in one rail of game-box cards,
 * most-recent first — nx2arm's builds (a tap opens the library page as it was), the ROMs a scan
 * found, the Android games the player added, the native ports installed. A tap on the focused card
 * launches it (a built game opens its library page instead); a long press opens the game's options.
 *
 * This is the home layer only: it runs under the shell's header and dock, and stays composed while a
 * submenu's sheet is up over it. Its overlays (the game's sheet, the options, the launch splash, the
 * app picker) are drawn by [GamesOverlays], above the dock.
 */
@Composable
fun GamesRoute(
    viewModel: GamesViewModel,
    onOpenSettings: () -> Unit,
    onOpenPorts: () -> Unit,
    railFocus: Int,
    onRailFocus: (Int) -> Unit,
    railFocused: Boolean,
    railVertical: Boolean,
    active: Boolean,
    look: AppLook = AppLook.SWITCH2,
    /** A wide picture for a game that has one (the Spotlight look's backdrop). */
    wideArt: (GameItem) -> String? = { null },
    /** The Spotlight home gives the app its colours (the Ports page, while it is up, its own game's). */
    tinting: Boolean = true,
    shelfSort: ShelfSort = ShelfSort.CONSOLE,
    shelfNav: ShelfNav = ShelfNav(),
    classicLibrary: @Composable () -> Unit,
) {
    // the rail shows every game, so a chip or a search left over from the old tab must not filter it
    LaunchedEffect(Unit) { viewModel.group = GamesViewModel.ALL; viewModel.query = "" }
    val layout = LocalWindowLayout.current
    val shell = LocalShellInsets.current
    val launch = gameLauncher(viewModel, onLaunched = { onRailFocus(0) })
    // the library page is one level under the rail: Back goes up to the rail
    BackHandler(enabled = active && viewModel.group == GamesViewModel.NX2ARM) { viewModel.group = GamesViewModel.ALL }

    if (look != AppLook.SWITCH2 && viewModel.group != GamesViewModel.NX2ARM && viewModel.items.isNotEmpty()) {
        Box(Modifier.fillMaxSize()) {
            if (look == AppLook.SPOTLIGHT) SpotlightHome(
                viewModel, railFocus, onRailFocus, railFocused, onLaunch = launch, onOpenPorts = onOpenPorts, wideArt = wideArt, tinting = tinting,
            ) else ShelfHome(
                viewModel, railFocus, onRailFocus, railFocused, onLaunch = launch, onOpenPorts = onOpenPorts,
                sort = shelfSort, nav = shelfNav,
            )
            // a scan or an art fetch says how far it is, over the home
            Column(Modifier.fillMaxWidth().padding(top = shell.top)) { ProgressLines(viewModel) }
        }
        return
    }
    Column(Modifier.fillMaxSize().padding(top = shell.top)) {
        ProgressLines(viewModel)
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when {
                viewModel.group == GamesViewModel.NX2ARM -> Column(Modifier.fillMaxSize().padding(bottom = shell.bottom)) {
                    // the library page as it was, with the way back to the rail
                    Row(Modifier.fillMaxWidth().padding(horizontal = layout.gutter, vertical = 4.dp)) {
                        QuietButton("‹ ${stringResource(R.string.games_all)}", onClick = { viewModel.group = GamesViewModel.ALL })
                    }
                    classicLibrary()
                }
                // the kept lists are still being read: nothing is said about a library that may be full
                viewModel.items.isEmpty() && !viewModel.ready -> Unit
                viewModel.items.isEmpty() -> EmptyGames(
                    onScan = { viewModel.roms.scanPhone() },
                    onAddApps = { viewModel.pickerOpen = true },
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier.padding(bottom = shell.bottom),
                )
                else -> SwitchRail(
                    viewModel = viewModel,
                    focusedIndex = railFocus,
                    onFocusChange = onRailFocus,
                    railFocused = railFocused,
                    vertical = railVertical,
                    onLaunch = launch,
                    onOpenPorts = onOpenPorts,
                )
            }
        }
    }
}

/**
 * The home's overlays, drawn above the shell's dock: the game's sheet (it slides in from the edge it
 * docks to), the long-press options (they spring up from the bottom), the launch splash (it fades in
 * with a slight settle) and the Android-games picker. Each animates out as well as in.
 */
@Composable
fun GamesOverlays(
    viewModel: GamesViewModel,
    onPortFile: (File) -> Unit,
    onOpenOnDiscover: (String) -> Unit,
    onLaunched: () -> Unit,
    onOpenSources: () -> Unit = {},
    onPick: ((com.nx.android.feature.filepicker.PickerRequest) -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val layout = LocalWindowLayout.current
    val launch = gameLauncher(viewModel, onLaunched)

    val selected = viewModel.selected
    val lastSelected = rememberLatest(selected)
    BackHandler(enabled = selected != null) { viewModel.selectedKey = null }
    AnimatedVisibility(visible = selected != null, enter = fadeIn(tween(180)), exit = fadeOut(tween(220))) {
        lastSelected?.let { item ->
            val panelSpring = spring(dampingRatio = 0.88f, stiffness = 420f, visibilityThreshold = IntOffset.VisibilityThreshold)
            GameSheet(
                viewModel, item, onPortFile, onOpenOnDiscover,
                onClose = { viewModel.selectedKey = null },
                onPick = onPick,
                panel = Modifier.animateEnterExit(
                    enter = if (layout.fullWidthSheets) slideInVertically(panelSpring) { it } else slideInHorizontally(panelSpring) { it },
                    exit = if (layout.fullWidthSheets) slideOutVertically(tween(220, easing = FastOutLinearInEasing)) { it }
                    else slideOutHorizontally(tween(220, easing = FastOutLinearInEasing)) { it },
                ),
            )
        }
    }

    SwitchOptionsPopup(
        viewModel = viewModel,
        item = viewModel.optionsKey?.let { key -> viewModel.items.firstOrNull { it.key == key } },
        onDismiss = { viewModel.optionsKey = null },
        onPlay = { item -> viewModel.optionsKey = null; launch(item) },
        onDetails = { item -> viewModel.optionsKey = null; viewModel.selectedKey = item.key },
        onArt = { item -> viewModel.optionsKey = null; viewModel.pickArt(item) },
        onRename = { item -> viewModel.optionsKey = null; viewModel.renameKey = item.key },
        onOpenOnDiscover = { item ->
            viewModel.optionsKey = null
            if (item is GameItem.Ported) onOpenOnDiscover("port:${item.game.key}")
        },
        onRemoveFromHome = { item ->
            viewModel.optionsKey = null
            RecentPlays.hide(ctx, item.key)
            Toast.makeText(ctx, ctx.getString(R.string.home_removed_toast), Toast.LENGTH_SHORT).show()
        },
    )

    ArtPicker(
        viewModel = viewModel,
        item = viewModel.posterKey?.let { key -> viewModel.items.firstOrNull { it.key == key } },
        onDismiss = viewModel::closeArtPicker,
    )

    RenameDialog(
        item = viewModel.renameKey?.let { key -> viewModel.items.firstOrNull { it.key == key } },
        onRename = { item, name -> viewModel.rename(item, name) },
        onDismiss = { viewModel.renameKey = null },
    )

    RommPage(
        viewModel = viewModel,
        open = viewModel.rommOpen,
        onDismiss = { viewModel.rommOpen = false },
        onPlay = { item -> viewModel.rommOpen = false; launch(item) },
        onOpenSources = { viewModel.rommOpen = false; onOpenSources() },
    )

    val splash = viewModel.splash
    val lastSplash = rememberLatest(splash)
    AnimatedVisibility(
        visible = splash != null,
        enter = fadeIn(tween(220)) + scaleIn(tween(320, easing = FastOutSlowInEasing), initialScale = 1.04f),
        exit = fadeOut(tween(260)),
    ) {
        lastSplash?.let { item ->
            SwitchLaunchSplash(
                viewModel = viewModel,
                item = item,
                onDone = { viewModel.splash = null },
                onBack = { viewModel.splash = null },
            )
        }
    }

    if (viewModel.pickerOpen) AppPickerDialog(viewModel.apps, onDismiss = { viewModel.pickerOpen = false })
}

/**
 * Launches a game from the home: it goes to the front of the recent list, the splash comes up and the
 * game plays; [onLaunched] then moves the rail's focus to the front, where the game now is. A built
 * game opens the library page instead.
 */
@Composable
private fun gameLauncher(viewModel: GamesViewModel, onLaunched: () -> Unit): (GameItem) -> Unit {
    val ctx = LocalContext.current
    val view = LocalView.current
    val words = launchWords()
    return { item ->
        if (item is GameItem.Built) {
            viewModel.group = GamesViewModel.NX2ARM
        } else if (item is GameItem.Peanuts && !item.ready) {
            // not built yet: to its page, where Build is
            viewModel.toBuild = item.titleId
        } else {
            view.switchLaunch()
            RecentPlays.record(ctx, item.key)
            viewModel.splash = item
            viewModel.play(item) { words(it, groupName(item)) }
            onLaunched()
        }
    }
}

/** A scan or an art fetch in progress: one line each, with Cancel. */
@Composable
private fun ProgressLines(viewModel: GamesViewModel) {
    val layout = LocalWindowLayout.current
    viewModel.roms.scanning?.let { s ->
        Row(Modifier.fillMaxWidth().padding(horizontal = layout.gutter), verticalAlignment = Alignment.CenterVertically) {
            Hint(stringResource(R.string.games_scanning, s.folders, s.found), Modifier.weight(1f), size = 12.5.sp)
            TextButton(onClick = { viewModel.roms.cancel() }) { Text(stringResource(R.string.common_cancel), fontSize = 12.sp) }
        }
        LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = layout.gutter), color = NxPalette.Brand)
    }
    viewModel.art.progress?.let { p ->
        Row(Modifier.fillMaxWidth().padding(horizontal = layout.gutter), verticalAlignment = Alignment.CenterVertically) {
            Hint(stringResource(R.string.games_fetching_art, p.done, p.total, p.current), Modifier.weight(1f), size = 12.5.sp)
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
internal fun groupName(item: GameItem): String = when (item) {
    is GameItem.Built -> "nx2arm"
    is GameItem.Rom -> GameSystems.byId(item.rom.systemId)?.name ?: item.rom.systemId
    is GameItem.App -> "Android"
    is GameItem.Ported -> item.game.platform
    is GameItem.Peanuts -> "Switch"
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
        Text(groupName(item), color = NxPalette.Brand, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2)
        Spacer(Modifier.height(6.dp))
        Text(item.title, color = NxPalette.Cream, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis)
    }
}

/** No games yet: the three ways to bring them in. */
@Composable
private fun EmptyGames(onScan: () -> Unit, onAddApps: () -> Unit, onOpenSettings: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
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
internal fun launchWords(): (LaunchResult, String) -> String? {
    val ctx = LocalContext.current
    return { r, system ->
        when (r) {
            is LaunchResult.Started -> ctx.getString(R.string.games_started, r.emulator)
            is LaunchResult.OpenedOnly -> ctx.getString(R.string.games_opened_only, r.emulator)
            LaunchResult.NoEmulator -> ctx.getString(R.string.games_no_emulator, system)
            LaunchResult.Gone -> ctx.getString(R.string.games_gone)
            is LaunchResult.NotInLibrary -> ctx.getString(R.string.games_nxredux_not_listed)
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
    onPick: ((com.nx.android.feature.filepicker.PickerRequest) -> Unit)? = null,
    panel: Modifier = Modifier,
) {
    val layout = LocalWindowLayout.current
    val info = viewModel.infoOf(item)
    val words = launchWords()
    val systemName = groupName(item)
    val ctx = LocalContext.current
    // on the folded phone it comes up from the foot, as tall as what it says; on a wide window it is the right edge's
    val low = layout.fullWidthSheets
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose)
            .windowInsetsPadding((if (low) WindowInsets.statusBars else WindowInsets.systemBars).union(WindowInsets.displayCutout)),
        contentAlignment = if (low) Alignment.BottomCenter else Alignment.CenterEnd,
    ) {
        GlassSheet(
            panel
                .then(if (low) Modifier.padding(top = 40.dp).fillMaxWidth() else Modifier.width(layout.sheetWidth).fillMaxHeight().padding(12.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
            alpha = 1f,
            shape = if (low) RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp) else RoundedCornerShape(20.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp)
                    .then(if (low) Modifier.windowInsetsPadding(WindowInsets.navigationBars) else Modifier),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    if (NxLook.shelf) Box(Modifier.width(120.dp).aspectRatio(0.72f).clip(RoundedCornerShape(12.dp)).background(NxPalette.Surface)) {
                        CoverImage(info?.art, Modifier.fillMaxSize()) { Placeholder(viewModel, item) }
                    } else Box(Modifier.size(136.dp).clip(RoundedCornerShape(136.dp * TILE_CORNER)).background(NxPalette.Surface)) { GameTile(viewModel, item, 136.dp) }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(item.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(systemName, color = NxPalette.Brand, fontWeight = FontWeight.SemiBold)
                        listOfNotNull(info?.year, info?.genre, info?.publisher).joinToString(" · ").takeIf { it.isNotEmpty() }?.let { Hint(it) }
                        if (item is GameItem.Rom) Hint(item.rom.path, size = 12.sp)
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
                if (item is GameItem.Rom) {
                    // what Play starts instead of the emulator: the 3DS game's build, or Fulldex for a DS or GBA game it plays; a
                    // Switch 2 game has no emulator to speak of
                    val native = when (item.rom.systemId) {
                        "switch2" -> true
                        "3ds" -> com.nx.android.feature.recomp.playsBuilt(viewModel.pocket, item.rom.path)
                        else -> com.nx.android.feature.recomp.playsWide(viewModel.fulldex, item.rom.path, item.rom.systemId)
                    }
                    if (!native) EmulatorLine(viewModel, item)
                    when (item.rom.systemId) {
                        "switch2" -> com.nx.android.feature.recomp.Swap2Card(viewModel.swap2, item.rom.path)
                        "3ds" -> com.nx.android.feature.recomp.PocketCard(viewModel.pocket, item.rom.path, item.title, onPick)
                        else -> com.nx.android.feature.recomp.FulldexCard(viewModel.fulldex, item.rom.path, item.rom.systemId)
                    }
                }
                info?.synopsis?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    QuietButton(stringResource(if (NxLook.shelf) R.string.art_change_box else R.string.art_change_icon), { viewModel.pickArt(item) })
                    QuietButton(stringResource(R.string.games_rename), { viewModel.renameKey = item.key })
                    QuietButton(stringResource(R.string.games_fetch_again), { viewModel.fetchAgain(item) })
                    if (item is GameItem.App) QuietButton(stringResource(R.string.games_remove_app), { viewModel.apps.remove(item.game.packageName); onClose() })
                }
                (if (NxLook.shelf) info?.source else info?.icon?.source ?: info?.source)?.let { Hint(stringResource(R.string.games_art_from, it), size = 12.sp) }
            }
            // the strip of wood the shelf's sheets hang from
            if (low && NxLook.shelf) Box(Modifier.fillMaxWidth().height(7.dp).mapleChip(Maple.board()) { 1f })
        }
    }
}

/** Which emulator Play uses for the ROM's system, and the others to pick from. */
@Composable
private fun EmulatorLine(viewModel: GamesViewModel, item: GameItem.Rom) {
    val system = GameSystems.byId(item.rom.systemId) ?: return
    // asked away from the main thread (the package manager and the app's own cores are), and again when a choice changes
    val found by produceState<Pair<EmulatorChoice?, List<EmulatorChoice>>?>(null, system.id) {
        snapshotFlow { viewModel.emulators.choiceFor(system) to viewModel.emulators.candidates(system) }.flowOn(Dispatchers.IO).collect { value = it }
    }
    val (current, options) = found ?: return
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
        Hint(stringResource(R.string.games_retroarch_core, system.core.orEmpty()), size = 12.sp)
    }
    // NX Redux opens the game by its own library path: which one, so a game it cannot find says why
    if (current?.id == com.nx.android.domain.catalog.NxRedux.ID) {
        val path by produceState<String?>(null, item.rom.path) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { viewModel.emulators.nxReduxPath(item.rom.path) }.orEmpty()
        }
        path?.let {
            Hint(
                if (it.isNotEmpty()) stringResource(R.string.games_nxredux_path, it) else stringResource(R.string.games_nxredux_not_listed),
                size = 12.sp,
            )
        }
    }
}
