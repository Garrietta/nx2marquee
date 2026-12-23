package com.nx.android.app

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nx.android.app.nav.Route
import com.nx.android.app.nav.rememberNavigator
import com.nx.android.core.common.StartClock
import com.nx.android.core.ui.ProvideAppLocale
import com.nx.android.core.ui.layout.ProvideWindowLayout
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.core.ui.theme.NxTheme
import com.nx.android.core.ui.theme.SwitchThemeMode
import com.nx.android.core.ui.theme.darkDrawn
import com.nx.android.data.PrefsStore
import com.nx.android.domain.GameConfig
import com.nx.android.domain.GameEntry
import com.nx.android.domain.look.AppLook
import com.nx.android.feature.discover.DiscoverViewModel
import com.nx.android.feature.games.GamesOverlays
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.onboarding.OnboardingScreen
import com.nx.android.feature.onboarding.OnboardingViewModel
import com.nx.android.feature.recomp.RecompAskDialog
import com.nx.android.feature.switch2.EdgeCover
import com.nx.android.feature.switch2.SwitchSystemBars
import com.nx.android.feature.updates.UpdatePopup
import com.nx.android.feature.updates.UpdateViewModel
import java.io.File
import kotlinx.coroutines.delay

/** A notification the player tapped: where it leads ([seq] counts them, so the same one twice leads there twice). */
data class Launch(val to: Route = Route.Home, val buildId: String = "", val seq: Int = 0)

/** The screens' way back to the activity's own privileges: what they may ask for, nothing else */
data class AppActions(
    val onAskStorage: () -> Unit,
    val onAskBattery: () -> Unit,
    val storageOk: () -> Boolean,
    val onSetKeys: (String) -> Unit,
    val onStartPort: (file: File, cfg: GameConfig) -> Unit,
    val onCancelPort: () -> Unit,
    val onRun: (pack: File, name: String) -> Unit,
    // 攻关修好了之后「去跑一下」：按 title ID 把那一局交到游戏页（门照旧走）
    val onRunByTitleId: (String) -> Unit = {},
    // 闪退之后的「重新构建」：重建运行库再进一次游戏；config 是点名要用的构建核心（"" = 沿用包记录）
    val onRunRebuild: (pack: File, name: String, config: String) -> Unit = { _, _, _ -> },
    // 桌面快捷方式：管理下拉里的「发送到桌面」（只对已完成的游戏出现）
    val onSendToDesktop: (GameEntry) -> Unit = { },
    val onToast: (String) -> Unit,
    val version: () -> String,
    val keys: () -> String,
    val onShareBuildLog: (String) -> Unit,
    val readBuildLog: (String, Long, Int) -> String,
    val buildLogLength: (String) -> Long,
    val isBuildActive: (String) -> Boolean,
    val emptyBuildLogMessage: (String) -> String,
    val titleBuildLog: (String) -> String,
    // the firmware: one for the machine (imported from a zip into the app's own folder, optional)
    val firmware: () -> String = { "" },
    val onImportFirmware: (File) -> Unit = {},
    val onClearFirmware: () -> Unit = {},
    // the game profiles: the app does not carry them, the player imports a package into their own folder
    val onImportProfiles: (File) -> Unit = {},
    // the file provider: the app's own folders are visible to the file managers (on by default)
    val fileProvider: () -> Boolean = { true },
    val onSetFileProvider: (Boolean) -> Unit = {},
)

/**
 * The app's root: the guided setup until it is done, the player's look after it, and over both whatever covers the whole screen.
 *
 * From the bottom: the look's shell (the home and its pages, [HandheldShell] or [ClassicShell]), the home's own overlays, a built
 * game's page, the covers ([CoverHost]), and what only a crash or a new version puts up.
 */
@Composable
fun AppRoot(parts: AppParts, launch: Launch, crash: CrashReport?, onCrashHandled: () -> Unit) {
    val prefs = parts.prefs
    val look = prefs.look
    val mode = SwitchThemeMode.fromString(prefs.themeMode)
    val systemDark = isSystemInDarkTheme()
    NxTheme(mode = mode, look = look) {
        // the phone's own bars stay, transparent over the app's ground: their icons are drawn for it
        SwitchSystemBars(dark = darkDrawn(look, mode, systemDark))
        ProvideAppLocale(parts.locale) {
            ProvideWindowLayout {
                val covers = remember { Covers() }
                val onboarding: OnboardingViewModel = hiltViewModel()
                val setup by onboarding.uiState.collectAsStateWithLifecycle()
                Box(Modifier.fillMaxSize().background(NxPalette.Background)) {
                    if (setup.active) EdgeCover(barTint = Color.Transparent) { OnboardingScreen(onboarding, parts.actions) { covers.pick(it) } }
                    else {
                        // said once: right after the setup, or at the first start of an app that was set up before this was said
                        LaunchedEffect(Unit) {
                            if (prefs.bool(PrefsStore.OB_COMPLETED) && !prefs.bool(PrefsStore.OSS_NOTICE_SHOWN)) covers.show(Cover.OpenSource)
                        }
                        Main(parts, covers, look, mode.resolve(systemDark), launch, crash, onCrashHandled)
                    }
                    CoverHost(covers, parts, onboarding)
                }
            }
        }
    }
}

/** The app once it is set up. */
@Composable
private fun Main(parts: AppParts, covers: Covers, look: AppLook, themeMode: SwitchThemeMode, launch: Launch, crash: CrashReport?, onCrashHandled: () -> Unit) {
    val nav = rememberNavigator(launch.to)
    val games: GamesViewModel = hiltViewModel()
    val shop: DiscoverViewModel = hiltViewModel()
    val shell = remember(parts, nav, covers, games, shop) { Shell(parts, nav, covers, games, shop) }
    ShellEvents(shell, launch)
    LibraryEvents(games)
    Box(Modifier.fillMaxSize()) {
        if (look == AppLook.HANDHELD) HandheldShell(shell) else ClassicShell(shell, look, themeMode)
        val updates: UpdateViewModel = hiltViewModel()
        UpdatePopup(updates)
        GamesOverlays(
            viewModel = games, onPortFile = { shell.build(it) }, onOpenOnDiscover = { shell.showInShop(it) }, onLaunched = { shell.launches++ },
            onOpenSources = { shell.settings(com.nx.android.feature.settings.SettingsSection.SOURCES) },
        )
        // (a dialog is a window of its own: it would cover the file picker it opens)
        if (covers.isEmpty) RecompAskDialog(shop.recomp) { covers.pick(it) }
        BuiltGamePage(shell)
        if (crash != null) CrashCover(crash, shell, onCrashHandled)
    }
}

/** The player's library, whichever home shows it: the apps on the phone are looked at again on every return, and missing covers are fetched once it is at rest. */
@Composable
private fun LibraryEvents(games: GamesViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var asked by remember { mutableLongStateOf(0L) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        games.refreshApps()
        // the server again as well, when the last look was a while ago: the phone may have come home, or left it
        val now = android.os.SystemClock.elapsedRealtime()
        if (asked != 0L && now - asked > 10 * 60_000L) {
            asked = now
            games.romm.check(covers = !games.art.metered())
        }
    }
    val known = games.line.ready
    LaunchedEffect(known) {
        if (!known) return@LaunchedEffect
        // the picture that has them, then the clock
        withFrameNanos { }
        withFrameNanos { }
        StartClock.games(activityOf(ctx), games.items.size)
        // the player's server is looked for as the app opens: what stands on it can be had, or it is said that it cannot
        games.romm.check(covers = !games.art.metered())
        asked = android.os.SystemClock.elapsedRealtime()
        // the shop's shelves join the player's own when those are on the screen: the start is for the games
        delay(400)
        games.line.openShop()
    }
    LaunchedEffect(games.noticeSeq) { games.notice?.let { android.widget.Toast.makeText(ctx, it, android.widget.Toast.LENGTH_LONG).show() } }
    LaunchedEffect(games.items) {
        delay(2_000)
        games.fetchMissingArtQuietly()
    }
}

/** The activity a page is on: the context may be wrapped (the app's own language is). */
private tailrec fun activityOf(ctx: android.content.Context): android.app.Activity? = when (ctx) {
    is android.app.Activity -> ctx
    is android.content.ContextWrapper -> activityOf(ctx.baseContext)
    else -> null
}
