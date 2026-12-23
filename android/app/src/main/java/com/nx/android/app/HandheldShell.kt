package com.nx.android.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nx.android.R
import com.nx.android.app.nav.NavigatorBack
import com.nx.android.app.nav.Route
import com.nx.android.core.design.Detents
import com.nx.android.core.design.LocalInks
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.theme.SwitchThemeMode
import com.nx.android.domain.EnvCheck
import com.nx.android.feature.environment.EnvironmentCheckViewModel
import com.nx.android.feature.filepicker.PickerMode
import com.nx.android.feature.filepicker.PickerRequest
import com.nx.android.feature.handheld.BenchDoors
import com.nx.android.feature.handheld.BenchKey
import com.nx.android.feature.handheld.BenchPage
import com.nx.android.feature.handheld.HandheldDoors
import com.nx.android.feature.handheld.HandheldHome
import com.nx.android.feature.handheld.Workbench
import com.nx.android.feature.handheld.deckBeside
import com.nx.android.feature.handheld.rememberHandState
import com.nx.android.feature.settings.SettingsSection
import com.nx.android.feature.switch2.LocalShellInsets
import com.nx.android.feature.switch2.ShellInsets
import com.nx.android.feature.switch2.rememberLatest

/**
 * The Handheld look's shell: the home, and over it the workbench and the pages it leads to. There is no bar, no dock and no tab:
 * the home is where the games are, the bench is where everything else is, and Back goes the way the player came.
 */
@Composable
internal fun HandheldShell(shell: Shell) {
    val inks = LocalInks.current
    val nav = shell.nav
    val parts = shell.parts
    val layout = LocalWindowLayout.current
    val hand = rememberHandState()
    val checks: EnvironmentCheckViewModel = hiltViewModel()
    val environment by checks.uiState.collectAsStateWithLifecycle()
    val mark = environment.chip == EnvCheck.Chip.NOT_READY || environment.chip == EnvCheck.Chip.HINT || shell.shop.recomp.stopped.isNotEmpty()
    // a place of the older looks that this one does not have
    LaunchedEffect(nav.top) { if (nav.top == Route.Games) nav.home() }

    val pickFolder = stringResource(R.string.games_add_folder)
    val doors = remember(shell) {
        HandheldDoors(
            onBench = { nav.open(Route.Bench) },
            onPort = { shell.build(it) },
            onBuilds = { nav.root(Route.Builds) },
            onShopPage = { shell.showInShop(it) },
            onSources = { shell.settings(SettingsSection.SOURCES) },
            onFolder = { shell.covers.pick(PickerRequest(PickerMode.DIR, emptySet(), null, pickFolder, onPicked = { dir -> shell.games.roms.addFolder(dir.path) })) },
            onServer = { shell.settings(SettingsSection.SOURCES) },
            onRunBuilt = { parts.actions.onRunByTitleId(it) },
            onBuiltPage = { shell.openBuilt(it) },
        )
    }
    val bench = remember(shell) {
        BenchDoors(
            onBuilds = { nav.open(Route.Builds) }, onShop = { nav.open(Route.Ports) },
            onSources = { shell.settings(SettingsSection.SOURCES) },
            onServer = { if (shell.games.romm.ready) shell.games.rommOpen = true else shell.settings(SettingsSection.SOURCES) },
            onGames = { shell.settings(SettingsSection.GAMES) }, onCommunity = { nav.open(Route.Community) },
            onTools = { shell.covers.show(Cover.Environment) }, onStorage = { shell.settings(SettingsSection.STORAGE) },
            onSettings = { shell.settings(SettingsSection.LOOK) }, onHelp = { nav.open(Route.Help) },
        )
    }
    val active = nav.atHome && !shell.covered && !shell.games.overlayUp
    Box(Modifier.fillMaxSize().background(inks.shell)) {
        HandheldHome(shell.games.line, shell.games, shell.shop, shell.shop.recomp, parts.port, hand, doors, active, parts.prefs.leftHanded, mark)
        NavigatorBack(nav, enabled = !shell.covered)
        val holder = rememberSaveableStateHolder()
        val from = if (parts.prefs.leftHanded) -1 else 1
        AnimatedVisibility(
            !nav.atHome,
            enter = slideInHorizontally(Detents.open()) { it / 5 * from } + fadeIn(tween(Detents.PRESS)),
            exit = slideOutHorizontally(Detents.open()) { it / 5 * from } + fadeOut(tween(Detents.PRESS)),
        ) {
            // the page that slides out is the one that was there, not the home under it
            val top = rememberLatest(nav.top.takeIf { it != Route.Home }) ?: return@AnimatedVisibility
            val foot = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            Box(
                Modifier.fillMaxSize().background(inks.shell)
                    // the page keeps its touches: nothing it does not handle falls through to the home
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
            ) {
                AnimatedContent(top, transitionSpec = { fadeIn(tween(Detents.MOVE)) togetherWith fadeOut(tween(Detents.PRESS)) }, contentKey = { it.word().substringBefore('/') }, label = "page") { route ->
                    BenchPage(titleOf(route), onBack = { nav.back() }, tools = { if (route == Route.Ports) ShopTools(shell) }) {
                        holder.SaveableStateProvider(route.word().substringBefore('/')) {
                            CompositionLocalProvider(LocalShellInsets provides ShellInsets(bottom = foot)) {
                                if (route == Route.Bench) Workbench(
                                    shell.games, shell.shop, parts.port, environment.chip, bench,
                                    theme = SwitchThemeMode.fromString(parts.prefs.themeMode), onTheme = { parts.prefs.writeThemeMode(it.key) },
                                    leftHanded = parts.prefs.leftHanded, onLeftHanded = { parts.prefs.writeLeftHanded(it) },
                                    wide = deckBeside(layout), padding = PaddingValues(bottom = foot),
                                )
                                // the shop's list runs on under the gesture bar; the other pages end above it
                                else Box(Modifier.fillMaxSize().padding(bottom = if (route == Route.Ports) 0.dp else foot)) {
                                    PageOf(route, shell, active = !shell.covered && !shell.games.overlayUp && route == nav.top)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun titleOf(route: Route): String = stringResource(
    when (route) {
        Route.Home, Route.Games -> R.string.app_name
        Route.Bench -> R.string.hand_bench
        Route.Builds -> R.string.hand_bench_builds
        Route.Ports -> R.string.hand_bench_shop
        Route.Community -> R.string.hand_bench_community
        is Route.Settings -> R.string.hand_bench_settings
        Route.Help -> R.string.hand_bench_help
    },
)

/** The shop's own keys, in its page's head: search, and which systems it shows. */
@Composable
private fun ShopTools(shell: Shell) {
    val shop = shell.shop
    BenchKey(Icons.Filled.Search, stringResource(R.string.hand_find)) {
        if (shop.searchOpen) shop.closeSearch() else { shop.closeDetail(); shop.searchOpen = true }
    }
    BenchKey(Icons.Filled.Tune, stringResource(R.string.set_section_ports)) { shell.settings(SettingsSection.PORTS) }
}
