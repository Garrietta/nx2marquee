package com.nx.android.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.nx.android.app.nav.Navigator
import com.nx.android.app.nav.Route
import com.nx.android.appstate.EnvBuildState
import com.nx.android.appstate.LibraryState
import com.nx.android.appstate.OnboardingState
import com.nx.android.appstate.PortState
import com.nx.android.data.AppLocale
import com.nx.android.data.PrefsStore
import com.nx.android.domain.drivers.DriverRepository
import com.nx.android.domain.environment.EnvironmentSetup
import com.nx.android.feature.builds.BuildsViewModel
import com.nx.android.feature.discover.DiscoverViewModel
import com.nx.android.feature.discover.noticeText
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.settings.SettingsSection
import java.io.File

/** What the app is made of, for the screens under the root: the state that lives as long as the app, and what only the activity may do. */
@Stable
class AppParts(
    val prefs: PrefsStore, val locale: AppLocale, val port: PortState, val library: LibraryState, val onboarding: OnboardingState,
    val envBuild: EnvBuildState, val drivers: DriverRepository, val environment: EnvironmentSetup, val actions: AppActions,
    val onExportBuildCore: ((String, String) -> Unit)?,
)

/**
 * What every look's shell shares: where the player is ([nav]), what lies over the pages ([covers]), and what one page asks of
 * another - a dump to build, a game to show in the shop, a built game to open.
 */
@Stable
class Shell(val parts: AppParts, val nav: Navigator, val covers: Covers, val games: GamesViewModel, val shop: DiscoverViewModel) {

    /** Counts the games started from a page or an overlay: the home goes to its first card, where the game now is. */
    var launches by mutableIntStateOf(0)

    /** A dump another page handed to the builds page, until that page takes it. */
    var toBuild by mutableStateOf<File?>(null)

    /** A build the player asked to see (a notification's). */
    var buildToShow by mutableStateOf("")

    /** The builds page, with [file] as what is to be built (null: whatever is there). */
    fun build(file: File?) {
        toBuild = file
        nav.root(Route.Builds)
    }

    /** A game's own page in the shop. */
    fun showInShop(key: String) {
        shop.openGame(key)
        nav.open(Route.Ports)
    }

    /** The page of the game a build is of: a Switch game's is in the shop, a Switch 2 or 3DS game's with the player's games. */
    fun showBuild(build: com.nx.android.domain.recomp.RecompBuild) = when (build.engine) {
        com.nx.android.domain.recomp.RecompEngine.SWITCH -> showInShop(build.titleId)
        com.nx.android.domain.recomp.RecompEngine.N3DS, com.nx.android.domain.recomp.RecompEngine.SWITCH2 -> games.showBuild(build)
    }

    fun settings(section: SettingsSection) = nav.open(Route.Settings(section))

    /** The page of a Switch game nx2arm built; false when the library does not have it. */
    fun openBuilt(titleId: String): Boolean {
        val lib = parts.library
        val visible = lib.visible()
        val index = visible.indexOfFirst { it.titleId.equals(titleId, ignoreCase = true) }
        nav.home()
        if (index < 0) return false
        lib.selectHero(index, visible.size)
        lib.selected = visible[index]
        return true
    }

    /** Something lies over the pages: the gamepad is not theirs. */
    val covered: Boolean get() = !covers.isEmpty || parts.library.selected != null
}

/** Takes what other pages left for the builds page ([Shell.toBuild], [Shell.buildToShow]) when it is on screen. */
@Composable
internal fun HandOver(shell: Shell, builds: BuildsViewModel) {
    val file = shell.toBuild
    LaunchedEffect(file) {
        if (file != null) {
            builds.setTarget(file)
            shell.toBuild = null
        }
    }
    val id = shell.buildToShow
    LaunchedEffect(id) {
        if (id.isNotBlank()) {
            builds.openBuild(id)
            shell.buildToShow = ""
        }
    }
}

/** What happens to the app whatever is on screen: a download's end is said, the engine's queue is followed, a notification leads to its page. */
@Composable
internal fun ShellEvents(shell: Shell, launch: Launch) {
    val ctx = LocalContext.current
    val shop = shell.shop
    val say = shell.parts.actions.onToast
    LaunchedEffect(shop.noticeSeq) {
        noticeText(ctx, shop.notice)?.let { word ->
            say(word)
            shop.clearNotice()
        }
    }
    val recomp = shop.recomp
    LaunchedEffect(Unit) { recomp.start() }
    LaunchedEffect(recomp.refusedSeq) { if (recomp.refused.isNotEmpty()) say(recomp.refused) }
    LaunchedEffect(launch) {
        if (launch.buildId.isNotBlank()) shell.buildToShow = launch.buildId
        // (the first one is where the navigator started)
        if (launch.seq > 0) shell.nav.root(launch.to)
    }
    // a Switch game that is not built yet was played from one of the older homes: its page has Build
    LaunchedEffect(shell.games.toBuild) {
        shell.games.toBuild?.let { shell.showInShop(it); shell.games.toBuild = null }
    }
}

/** The builds page's view model: made when a page needs it, one for the app. */
@Composable
internal fun buildsViewModel(): BuildsViewModel = hiltViewModel()
