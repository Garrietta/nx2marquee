package com.nx.android.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nx.android.agent.ui.AgentSettingsViewModel
import com.nx.android.app.nav.Route
import com.nx.android.core.ui.theme.SwitchThemeMode
import com.nx.android.feature.builds.BuildsRoute
import com.nx.android.feature.community.CommunityRoute
import com.nx.android.feature.discover.DiscoverEntry
import com.nx.android.domain.discover.DiscoverFilter
import com.nx.android.feature.discover.DiscoverRoute
import com.nx.android.feature.faq.FaqScreen
import com.nx.android.feature.look.GamesPage
import com.nx.android.feature.settings.SettingsScreen
import com.nx.android.feature.settings.SettingsSection
import com.nx.android.feature.storage.StorageViewModel
import com.nx.android.feature.updates.UpdateViewModel

/**
 * The page of a place: the same page in every look, on whatever the look's shell puts it on. Each makes its own view model when it
 * is first opened, so the home does not pay for pages nobody has asked for.
 *
 * @param active the page is on top: the gamepad is its
 * @param typing the search button was pressed: the games' page opens its keyboard, and says so with [onTyping]
 */
@Composable
internal fun PageOf(route: Route, shell: Shell, active: Boolean, typing: Boolean = false, onTyping: () -> Unit = {}) {
    val parts = shell.parts
    val nav = shell.nav
    when (route) {
        Route.Home -> Unit
        Route.Games -> GamesPage(shell.games, typing, onTyping)
        Route.Builds -> {
            val builds = buildsViewModel()
            HandOver(shell, builds)
            BuildsRoute(
                builds, parts.prefs.keys, parts.environment.ready, parts.actions,
                onRequest = { shell.covers.pick(it) },
                onLog = { shell.covers.show(Cover.BuildLog(it)) },
                onOpenProfiles = { shell.covers.show(Cover.Profiles) },
                // the games the porter knows are the shop's Switch shelf, with the player's own files beside them
                onOpenGameList = { shell.shop.openList(DiscoverFilter.ALL, DiscoverEntry.SWITCH); nav.root(Route.Ports) },
                onOpenSettings = { shell.settings(SettingsSection.ENVIRONMENT) },
                onManageBuildCores = { shell.settings(SettingsSection.BUILD_CORES) },
                agentVisible = false,
                discover = shell.shop,
                onOpenDiscoverGame = { shell.showInShop(it) },
            )
        }
        Route.Community -> CommunityRoute(onGoBuilds = { nav.root(Route.Builds) })
        Route.Ports -> DiscoverRoute(
            onPort = { shell.build(it) },
            onOpenSources = { shell.settings(SettingsSection.SOURCES) },
            onOpenInLibrary = { shell.openBuilt(it) },
            navActive = active,
            onOpenSystems = { shell.settings(SettingsSection.PORTS) },
            viewModel = shell.shop,
        )
        is Route.Settings -> SettingsPage(route.section, shell, active)
        Route.Help -> FaqScreen(onClose = { nav.back() }, navActive = active)
    }
}

@Composable
private fun SettingsPage(section: SettingsSection, shell: Shell, active: Boolean) {
    val parts = shell.parts
    val prefs = parts.prefs
    val nav = shell.nav
    val updates: UpdateViewModel = hiltViewModel()
    val storage: StorageViewModel = hiltViewModel()
    val agent: AgentSettingsViewModel = hiltViewModel()
    val drivers by parts.drivers.drivers.collectAsStateWithLifecycle()
    SettingsScreen(
        parts.onboarding, parts.envBuild, drivers, parts.drivers, updates, storage, agent, parts.actions,
        onRequest = { shell.covers.pick(it) },
        onDrivers = { shell.covers.show(Cover.Drivers) },
        section = section, onSelectSection = { nav.open(Route.Settings(it)) },
        onClose = { nav.back() },
        onOpenCommunity = { nav.root(Route.Community) },
        navActive = active,
        discover = shell.shop,
        games = shell.games,
        themeMode = SwitchThemeMode.fromString(prefs.themeMode),
        onThemeMode = { prefs.writeThemeMode(it.key) },
        tileStyle = prefs.tileStyle, onTileStyle = { prefs.writeTileStyle(it) },
        look = prefs.look, onLook = { prefs.writeLook(it) },
        focusStyle = prefs.focusStyle, onFocusStyle = { prefs.writeFocusStyle(it) },
    )
}
