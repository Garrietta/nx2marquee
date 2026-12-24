package com.nx.android.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nx.android.app.nav.Route
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.layout.WindowLayout
import com.nx.android.core.ui.nav.NavKey
import com.nx.android.core.ui.nav.OnNavKey
import com.nx.android.core.ui.theme.LocalPanelFace
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.core.ui.theme.SwitchThemeMode
import com.nx.android.domain.catalog.GameItem
import com.nx.android.domain.look.AppLook
import com.nx.android.domain.look.LookPlace
import com.nx.android.domain.look.places
import com.nx.android.domain.discover.DiscoverFilter
import com.nx.android.feature.discover.storeBar
import com.nx.android.feature.environment.EnvironmentCheckViewModel
import com.nx.android.feature.games.GamesRoute
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.library.HeroBackground
import com.nx.android.feature.library.LibraryRoute
import com.nx.android.feature.library.LibraryViewModel
import com.nx.android.feature.look.LookBottomNav
import com.nx.android.feature.look.LookHeader
import com.nx.android.feature.look.LookPageHost
import com.nx.android.feature.look.ShelfNav
import com.nx.android.feature.look.SlateFace
import com.nx.android.feature.look.lookInsets
import com.nx.android.feature.look.lookTopNav
import com.nx.android.feature.look.placesFloor
import com.nx.android.feature.look.shelfWall
import com.nx.android.feature.settings.SettingsSection
import com.nx.android.feature.switch2.DockTarget
import com.nx.android.feature.switch2.HomeMenuActions
import com.nx.android.feature.switch2.LocalShellInsets
import com.nx.android.feature.switch2.RecentPlays
import com.nx.android.feature.switch2.SwitchDock
import com.nx.android.feature.switch2.SwitchHeader
import com.nx.android.feature.switch2.SwitchSheet
import com.nx.android.feature.switch2.SwitchSheetHost
import com.nx.android.feature.switch2.dockPanel
import com.nx.android.feature.switch2.fadingEdges
import com.nx.android.feature.switch2.railVertical
import com.nx.android.feature.switch2.sheetBackdrop
import com.nx.android.feature.switch2.shellInsets
import kotlinx.coroutines.delay

/** Where the arrows are on the home: the games, or the places beside them (the dock, the look's tabs). */
@Stable
private class HomeFocus(game: Int = 0, place: Int = 0, onPlaces: Boolean = false) {
    var game by mutableIntStateOf(game)
    var place by mutableIntStateOf(place)
    var onPlaces by mutableStateOf(onPlaces)

    fun movePlace(by: Int) {
        place = (place + by).coerceIn(0, 3)
    }

    companion object {
        val Saver = listSaver<HomeFocus, Int>(
            save = { listOf(it.game, it.place, if (it.onPlaces) 1 else 0) }, restore = { HomeFocus(it[0], it[1], it[2] == 1) },
        )
    }
}

/** The looks' name for a place, for their dock, header and sheets; null at the home. */
private fun sheetOf(route: Route): SwitchSheet? = when (route) {
    Route.Home -> null
    Route.Games -> SwitchSheet.GAMES
    Route.Builds -> SwitchSheet.BUILDS
    Route.Ports -> SwitchSheet.PORTS
    Route.Community -> SwitchSheet.COMMUNITY
    is Route.Settings -> SwitchSheet.SETTINGS
    Route.Help -> SwitchSheet.FAQ
}

private fun routeOf(place: LookPlace): Route = when (place) {
    LookPlace.HOME -> Route.Home
    LookPlace.PORTS -> Route.Ports
    LookPlace.BUILDS -> Route.Builds
    LookPlace.GAMES -> Route.Games
    LookPlace.SETTINGS -> Route.Settings()
}

private fun routeOf(target: DockTarget): Route = when (target) {
    DockTarget.BUILDS -> Route.Builds
    DockTarget.PORTS -> Route.Ports
    DockTarget.COMMUNITY -> Route.Community
    DockTarget.SETTINGS -> Route.Settings()
    DockTarget.NONE -> Route.Home
}

private val DockOrder = listOf(DockTarget.BUILDS, DockTarget.PORTS, DockTarget.COMMUNITY, DockTarget.SETTINGS)

/** What the shoulder buttons go through: the look's places as they stand on the screen, the home first. */
private fun shoulderOrder(look: AppLook): List<Route> =
    if (look == AppLook.SWITCH2) listOf(Route.Home) + DockOrder.map { routeOf(it) } else look.places().map { routeOf(it) }

/**
 * The shell of the app's three looks. The Switch 2 look has its rail under a header, a dock of circles and
 * sheets; Spotlight and Shelf have a header, their places at the foot and full pages. Where the
 * player is comes from the same graph as everywhere; this file is only how these looks draw it.
 */
@Composable
internal fun AppShell(shell: Shell, look: AppLook, themeMode: SwitchThemeMode) {
    val parts = shell.parts
    val nav = shell.nav
    val games = shell.games
    val shop = shell.shop
    val ctx = LocalContext.current
    val layout = LocalWindowLayout.current
    val density = LocalDensity.current
    val classic = look == AppLook.SWITCH2
    val dark = !classic || themeMode == SwitchThemeMode.BLACK
    val focus = rememberSaveable(saver = HomeFocus.Saver) { HomeFocus() }
    val shelfNav = remember { ShelfNav() }
    // the search button was pressed, and the games' page has not put its cursor in the field yet
    var typing by remember { mutableStateOf(false) }
    val builds = buildsViewModel()
    HandOver(shell, builds)

    // a built game opened from the games' page: its library page is under the home
    LaunchedEffect(games.group) { if (games.group == GamesViewModel.NX2ARM && nav.top == Route.Games) nav.home() }

    LaunchedEffect(shell.launches) {
        if (shell.launches > 0) {
            focus.game = 0
            focus.onPlaces = false
        }
    }

    val sheet = sheetOf(nav.top)
    val homeOnTop = nav.atHome && !shell.covered
    val keysAreHomes = homeOnTop && !games.overlayUp

    fun goHome() {
        nav.home()
        games.group = GamesViewModel.ALL
        focus.onPlaces = false
    }

    /** A place of the look's navigation; the one already on screen (asked for now, not as it was when this was drawn) goes home. */
    fun go(to: Route) {
        val here = sheetOf(nav.top)
        if (to == Route.Home || here != null && sheetOf(to) == here) goHome()
        else if (to is Route.Settings) nav.open(to) else nav.root(to)
    }

    ShoulderKeys(enabled = !shell.covered && !games.overlayUp, places = remember(look) { shoulderOrder(look) }, at = nav.top) { go(it) }
    val last = (RecentPlays.rememberEntries(games.items).size - 1).coerceAtLeast(0)
    if (classic) RailKeys(keysAreHomes, focus, last, down = railVertical(layout)) { go(routeOf(DockOrder[it])) }
    else LookKeys(keysAreHomes, look, focus, last, shelfNav, layout) { go(routeOf(look.places()[it])) }

    // B on the places: back up to the games
    BackHandler(enabled = keysAreHomes && focus.onPlaces) { focus.onPlaces = false }

    // the shop searches itself, every other page the games; a gamepad's X does the same
    val search: () -> Unit = {
        if (nav.top == Route.Ports) {
            if (shop.searchOpen) shop.closeSearch() else { shop.closeDetail(); shop.searchOpen = true }
        } else {
            if (nav.top != Route.Games) nav.root(Route.Games)
            typing = true
        }
    }
    OnNavKey(enabled = !shell.covered && !games.overlayUp) { if (it == NavKey.Find) search() }

    val checks: EnvironmentCheckViewModel = hiltViewModel()
    val environment by checks.uiState.collectAsStateWithLifecycle()
    val downloads = shop.downloads
    val queues = shop.queues
    val building by remember(queues) { derivedStateOf { queues.running != null } }
    var barHeight by remember { mutableStateOf(0.dp) }
    val busy = parts.port.running || builds.gameInfo.reading || downloads.keys.isNotEmpty() ||
        building && sheet != SwitchSheet.BUILDS   // the builds page has the build itself
    val room = if (busy) barHeight else 0.dp
    val insets = if (classic) shellInsets(layout, room) else lookInsets(look, layout, room)
    val covered = animateFloatAsState(if (sheet != null) 1f else 0f, tween(280, easing = FastOutSlowInEasing), label = "sheetBackdrop")
    // the server's downloads are on its page; the others in the shop
    val openDownloads = { if (downloads.keys.all { it.startsWith("romm:") }) games.rommOpen = true else nav.root(Route.Ports) }
    val menu = HomeMenuActions(
        look = look,
        onLook = { parts.prefs.writeLook(it) },
        onImportPack = { shell.covers.show(Cover.ImportPack) },
        onRomm = { games.rommOpen = true },
        onRefresh = { parts.library.rescan(); shop.refresh(); games.romm.sync() },
        onFaq = { nav.open(Route.Help) },
        onCommunity = if (classic) null else ({ nav.root(Route.Community) }),
        onSources = if (sheet != SwitchSheet.PORTS || classic) null else ({ shell.settings(SettingsSection.SOURCES) }),
    )
    if (look == AppLook.SPOTLIGHT) WidePictures(shell, focus.game)

    CompositionLocalProvider(LocalShellInsets provides insets, LocalPanelFace provides SlateFace.takeIf { look == AppLook.SHELF }) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().then(if (classic) Modifier.sheetBackdrop(progress = { covered.value }, dim = if (dark) 0.45f else 0.28f) else Modifier)) {
                if (classic) Box(Modifier.fillMaxSize().background(NxPalette.Background))
                LookHome(shell, look, focus, shelfNav, homeOnTop, keysAreHomes && !focus.onPlaces, tinting = sheet != SwitchSheet.PORTS)
                if (classic) SwitchHeader(
                    downloads = { downloads.all() }, onDownloads = openDownloads, onRomm = { games.rommOpen = true }, rommReady = games.romm.ready,
                    chip = environment.chip, onChip = { shell.covers.show(Cover.Environment) }, menu = menu, onSearch = search,
                )
                // a tap on the dimmed home above an open sheet goes home
                if (sheet != null && classic) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { goHome() } })
            }
            // Back on a page: to what is under it; on one of the look's own places, home with the focus on the games
            BackHandler(enabled = sheet != null && !shell.covered) {
                if (sheet == SwitchSheet.SETTINGS || sheet == SwitchSheet.FAQ) nav.back() else goHome()
            }
            val page: @Composable (SwitchSheet) -> Unit = { shown ->
                // the page that is sliding out is not the one on top any more: it keeps what it was
                val route = nav.top.takeIf { sheetOf(it) == shown } ?: routeOfSheet(shown)
                PageOf(route, shell, active = !shell.covered && shown == sheet, typing = typing, onTyping = { typing = false })
            }
            if (classic) SwitchSheetHost(
                sheet = sheet, onHome = { goHome() },
                bar = { shown ->
                    // the shop's own bar: the eShop's red, or the chosen system's maker's colour
                    if (shown != SwitchSheet.PORTS) null
                    else storeBar(shop, onOpenSystems = { shell.settings(SettingsSection.PORTS) }, onOpenSources = { shell.settings(SettingsSection.SOURCES) })
                },
                // Basic Black keeps the selected game's art behind the submenus
                underlay = { if (dark) HeroBackground(parts.library.visible().getOrNull(parts.library.heroIndex)) },
            ) { page(it) }
            else {
                LookPageHost(sheet, if (look == AppLook.SHELF) Modifier.shelfWall() else Modifier.background(NxPalette.Background)) { shown ->
                    // the shop and the games lay themselves out under the header; the others start below it
                    if (shown == SwitchSheet.PORTS || shown == SwitchSheet.GAMES) page(shown)
                    else Box(Modifier.fillMaxSize().padding(top = insets.top, bottom = insets.bottom).fadingEdges(bottom = 18.dp)) { page(shown) }
                }
                LookHeader(
                    look = look, page = sheet, navFocus = focus.place.takeIf { focus.onPlaces && homeOnTop }, onPlace = { go(routeOf(it)) },
                    downloads = { downloads.all() }, onDownloads = openDownloads, chip = environment.chip, onChip = { shell.covers.show(Cover.Environment) },
                    onSearch = search,
                    onSystems = if (sheet != SwitchSheet.PORTS) null else ({ shell.settings(SettingsSection.PORTS) }),
                    // the shelves' order is the home's own
                    sort = parts.prefs.shelfSort.takeIf { look == AppLook.SHELF && sheet == null && games.items.isNotEmpty() && games.group != GamesViewModel.NX2ARM },
                    onSort = { parts.prefs.writeShelfSort(it) },
                    menu = menu,
                )
            }
            // what the app is busy with, and the look's places under it
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().then(
                    when {
                        classic -> Modifier.dockPanel(whole = railVertical(layout)) { 1f - covered.value }
                        // the Spotlight home has its own ground at its foot, the bookcase its plinth
                        sheet == null || look == AppLook.SHELF -> Modifier
                        else -> Modifier.placesFloor()
                    },
                ),
            ) {
                AnimatedVisibility(
                    busy, enter = expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(220)),
                    exit = shrinkVertically(tween(200, easing = FastOutSlowInEasing)) + fadeOut(tween(160)),
                ) {
                    Box(Modifier.onSizeChanged { barHeight = with(density) { it.height.toDp() } }) {
                        ActivityBar(
                            parts.port, reading = builds.gameInfo.reading, recomp = { queues.running.takeIf { sheet != SwitchSheet.BUILDS } }, transfers = downloads,
                            openBuilds = { nav.root(Route.Builds) }, openDownloads = { nav.root(Route.Ports) },
                        )
                    }
                }
                if (classic) SwitchDock(
                    selected = sheet?.dock ?: DockTarget.NONE, dockFocus = focus.place, dockFocused = focus.onPlaces && homeOnTop, mode = themeMode,
                    downloading = downloads.keys.isNotEmpty(), onSelect = { go(routeOf(it)) },
                    // a tap moves the dock's own focus, not the arrows' zone: the rail keeps its own for when the player comes home
                    onFocusChange = { focus.place = it },
                )
                else if (lookTopNav(layout)) Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                else LookBottomNav(look, sheet, focus.place.takeIf { focus.onPlaces && homeOnTop }, onPlace = { go(routeOf(it)) })
            }
        }
    }
}

private fun routeOfSheet(sheet: SwitchSheet): Route = when (sheet) {
    SwitchSheet.BUILDS -> Route.Builds
    SwitchSheet.PORTS -> Route.Ports
    SwitchSheet.COMMUNITY -> Route.Community
    SwitchSheet.SETTINGS -> Route.Settings()
    SwitchSheet.FAQ -> Route.Help
    SwitchSheet.GAMES -> Route.Games
}

/** The look's home: every game in a rail, a spotlight or on shelves; nx2arm's own library page is one level under it. */
@Composable
private fun BoxScope.LookHome(shell: Shell, look: AppLook, focus: HomeFocus, shelfNav: ShelfNav, active: Boolean, focused: Boolean, tinting: Boolean) {
    val parts = shell.parts
    val nav = shell.nav
    val library: LibraryViewModel = hiltViewModel()
    val layout = LocalWindowLayout.current
    GamesRoute(
        viewModel = shell.games,
        onOpenSettings = { shell.settings(SettingsSection.GAMES) },
        onOpenPorts = { nav.root(Route.Ports) },
        railFocus = focus.game, onRailFocus = { focus.game = it; focus.onPlaces = false }, railFocused = focused,
        // the rail runs down the cover screen held upright, across everywhere else
        railVertical = railVertical(layout), active = active, look = look,
        wideArt = { item: GameItem -> shell.shop.wideFor(item) }, tinting = tinting,
        shelfSort = parts.prefs.shelfSort, shelfNav = shelfNav,
    ) {
        LibraryRoute(
            library, parts.port, parts.actions,
            onGoBuilds = { shell.build(parts.library.buildsTarget) },
            onRequest = { shell.covers.pick(it) },
            agentVisible = false, navActive = active,
            // the games the player can build now: the shelf under the library's own
            discover = shell.shop, onOpenDiscoverGame = { shell.showInShop(it) },
            onSeeAllReady = { shell.shop.openList(DiscoverFilter.READY); nav.root(Route.Ports) },
            onPortFile = { shell.build(it) },
        )
    }
}

/** Spotlight's backdrop: the wide pictures of the games beside the focused one, a moment after the focus settles. */
@Composable
private fun WidePictures(shell: Shell, at: Int) {
    val ctx = LocalContext.current
    LaunchedEffect(at, shell.games.items, shell.shop.storeArtKnown) {
        delay(250)
        val entries = RecentPlays.entries(ctx, shell.games.items)
        for (i in at - 1..at + 2) (entries.getOrNull(i) as? RecentPlays.RailEntry.Game)?.let { shell.shop.wantWideFor(it.item) }
    }
}

/** The shoulder buttons go through the places, round and round. */
@Composable
private fun ShoulderKeys(enabled: Boolean, places: List<Route>, at: Route, onGo: (Route) -> Unit) {
    OnNavKey(enabled = enabled) { key ->
        val by = if (key == NavKey.TabLeft) -1 else if (key == NavKey.TabRight) 1 else 0
        if (by != 0) {
            val now = places.indexOfFirst { sheetOf(it) == sheetOf(at) }.coerceAtLeast(0)
            onGo(places[(now + by + places.size) % places.size])
        }
    }
}

/** The Switch 2 look's arrows: along the rail, off its end to the dock, along the dock, and back up. */
@Composable
private fun RailKeys(enabled: Boolean, focus: HomeFocus, last: Int, down: Boolean, onPlace: (Int) -> Unit) {
    fun move(by: Int) { focus.game = (focus.game + by).coerceIn(0, last) }
    OnNavKey(enabled = enabled) { key ->
        if (focus.onPlaces) when (key) {
            NavKey.Left -> focus.movePlace(-1)
            NavKey.Right -> focus.movePlace(1)
            NavKey.Up -> focus.onPlaces = false
            NavKey.Confirm -> onPlace(focus.place)
            else -> {}
        } else when (key) {
            NavKey.Up -> if (down) move(-1)
            NavKey.Down -> if (down && focus.game < last) move(1) else focus.onPlaces = true
            NavKey.Left -> if (!down) move(-1)
            NavKey.Right -> if (!down) move(1)
            else -> {}
        }
    }
}

/** Spotlight's and Shelf's arrows: the places are under the home (over it on a short window), and the shelves say themselves where an arrow leads. */
@Composable
private fun LookKeys(enabled: Boolean, look: AppLook, focus: HomeFocus, last: Int, shelves: ShelfNav, layout: WindowLayout, onPlace: (Int) -> Unit) {
    val above = lookTopNav(layout)
    OnNavKey(enabled = enabled) { key ->
        val away = if (above) NavKey.Up else NavKey.Down
        val back = if (above) NavKey.Down else NavKey.Up
        if (focus.onPlaces) when (key) {
            NavKey.Left -> focus.movePlace(-1)
            NavKey.Right -> focus.movePlace(1)
            back -> focus.onPlaces = false
            NavKey.Confirm -> onPlace(focus.place)
            else -> {}
        } else if (key == NavKey.Left || key == NavKey.Right || key == NavKey.Up || key == NavKey.Down) {
            val to = when {
                look == AppLook.SHELF -> shelves.step(focus.game, key)
                key == NavKey.Left -> (focus.game - 1).takeIf { it >= 0 }
                key == NavKey.Right -> (focus.game + 1).takeIf { it <= last }
                else -> null
            }
            if (to != null) focus.game = to else if (key == away) focus.onPlaces = true
        }
    }
}
