package com.nx.android.app

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nx.android.R
import com.nx.android.appstate.LibraryState
import com.nx.android.appstate.EnvBuildState
import com.nx.android.appstate.OnboardingState
import com.nx.android.appstate.PageFacts
import com.nx.android.appstate.PageState
import com.nx.android.appstate.PageStateStore
import com.nx.android.appstate.PlayerState
import com.nx.android.appstate.PortState
import com.nx.android.appstate.lastBuildOf
import com.nx.android.core.ui.ProvideAppLocale
import com.nx.android.core.ui.components.CapsuleButton
import com.nx.android.core.ui.components.QuietButton
import com.nx.android.core.ui.elapsedSecs
import com.nx.android.core.ui.nav.NavKey
import com.nx.android.core.ui.nav.OnNavKey
import com.nx.android.core.ui.theme.GlassSheet
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.core.ui.theme.NxTheme
import com.nx.android.core.ui.theme.SwitchThemeMode
import com.nx.android.domain.look.AppLook
import com.nx.android.domain.look.LookPlace
import com.nx.android.domain.look.places
import com.nx.android.feature.games.GameItem
import com.nx.android.feature.look.GamesPage
import com.nx.android.feature.look.LookBottomNav
import com.nx.android.feature.look.LookHeader
import com.nx.android.feature.look.LookPageHost
import com.nx.android.feature.look.ShelfNav
import com.nx.android.feature.look.lookInsets
import com.nx.android.feature.look.lookTopNav
import com.nx.android.feature.look.placeOf
import com.nx.android.feature.look.placesFloor
import com.nx.android.feature.switch2.DockTarget
import com.nx.android.feature.switch2.EdgeCover
import com.nx.android.feature.switch2.HomeMenuActions
import com.nx.android.feature.switch2.LocalShellInsets
import com.nx.android.feature.switch2.RecentPlays
import com.nx.android.feature.switch2.SwitchDock
import com.nx.android.feature.switch2.SwitchHeader
import com.nx.android.feature.switch2.SwitchSheet
import com.nx.android.feature.switch2.SwitchSheetHost
import com.nx.android.feature.switch2.SwitchSystemBars
import com.nx.android.feature.switch2.dockFloor
import com.nx.android.feature.switch2.fadingEdges
import com.nx.android.feature.switch2.railVertical
import com.nx.android.feature.switch2.sheetBackdrop
import com.nx.android.feature.switch2.shellInsets
import com.nx.android.core.storage.AppPaths
import com.nx.android.data.AppLocale
import com.nx.android.data.PrefsStore
import com.nx.android.data.StorageVolumes
import com.nx.android.domain.GAME_FILE_EXTENSIONS
import com.nx.android.domain.GameConfig
import com.nx.android.domain.GameEntry
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import com.nx.android.domain.GameIdentity
import com.nx.android.domain.drivers.DriverRepository
import com.nx.android.domain.environment.EnvironmentSetup
import com.nx.android.agent.ui.AgentPalette
import com.nx.android.agent.ui.AgentScreen
import com.nx.android.feature.builds.BuildsRoute
import com.nx.android.feature.builds.BuildsViewModel
import com.nx.android.feature.community.CommunityRoute
import com.nx.android.feature.discover.DiscoverRoute
import com.nx.android.feature.discover.DiscoverEntry
import com.nx.android.feature.games.GamesOverlays
import com.nx.android.feature.games.GamesRoute
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.discover.DiscoverViewModel
import com.nx.android.feature.discover.noticeText
import com.nx.android.domain.discover.DiscoverFilter
import com.nx.android.data.discover.DownloadProgress
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.layout.ProvideWindowLayout
import com.nx.android.feature.drivers.DriverRoute
import com.nx.android.feature.environment.EnvBuildDialog
import com.nx.android.feature.environment.EnvBuildViewModel
import com.nx.android.feature.environment.EnvChecklistDialog
import com.nx.android.feature.environment.EnvironmentCheckViewModel
import com.nx.android.feature.environment.GameProfilesDialog
import com.nx.android.feature.filepicker.FilePickerScreen
import com.nx.android.feature.filepicker.PickerMode
import com.nx.android.domain.UpdatePhase
import com.nx.android.feature.filepicker.PickerRequest
import com.nx.android.agent.ui.AgentDrawerHost
import com.nx.android.agent.ui.AgentConversationState
import com.nx.android.feature.faq.FaqScreen
import com.nx.android.feature.gamedetail.GameDetailRoute
import com.nx.android.feature.library.HeroBackground
import com.nx.android.feature.library.LibraryRoute
import com.nx.android.feature.library.LibraryViewModel
import com.nx.android.feature.logs.LogOverlay
import com.nx.android.feature.onboarding.OnboardingScreen
import com.nx.android.feature.onboarding.OnboardingViewModel
import com.nx.android.agent.runtime.AgentSetup
import com.nx.android.agent.ui.AgentIntroDialog
import com.nx.android.agent.ui.AgentSettingsViewModel
import com.nx.android.agent.ui.AgentSettingsSection
import com.nx.android.feature.settings.SettingsScreen
import com.nx.android.feature.settings.SettingsSection
import com.nx.android.feature.storage.StorageViewModel
import com.nx.android.feature.updates.UpdatePopup
import com.nx.android.feature.updates.UpdateViewModel
import com.nx.android.feature.updates.openIssues
import com.nx.android.feature.updates.openRepo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The main screen's pages */
enum class Tab(@StringRes val label: Int, val icon: ImageVector) {
    LIBRARY(R.string.app_tab_library, Icons.Filled.SportsEsports),
    BUILDS(R.string.app_tab_builds, Icons.Filled.Inventory2),
    COMMUNITY(R.string.app_tab_community, Icons.Filled.Public),
    // the games the porter knows, and the player's own files for them (feature/discover): last, so the
    // tabs' numbers the notifications carry (EXTRA_TAB) stay what they were
    DISCOVER(R.string.app_tab_discover, Icons.Filled.TravelExplore);

    companion object {
        /**
         * The order the tabs are shown in (the ordinals stay what the notifications carry): the library,
         * then where the games come from, then the port, then the community's builds.
         */
        val displayOrder = listOf(LIBRARY, DISCOVER, BUILDS, COMMUNITY)

        /** The tab [delta] steps from [current] in the shown order (the shoulder keys). */
        fun step(current: Int, delta: Int): Int {
            val at = displayOrder.indexOf(entries[current])
            return displayOrder[(at + delta).coerceIn(0, displayOrder.lastIndex)].ordinal
        }
    }
}

/**
 * 手柄导航现在归谁：谁在最上面，谁拿走手柄。
 *
 * 判断只在这一处做（页面的根），页面自己只管「我收到这个动作时做什么」——
 * 这样不会出现两个页面同时响应，也不会要动一处就想起另一处。
 */
private enum class NavHost { NONE, LIBRARY, PANEL, SETTINGS, FAQ, AGENT }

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

/** The app's root: the guided setup until it is done, the main shell after */
/**
 * The app's root: the guided setup until it is done, the main shell after.
 *
 * The pages that cover the whole screen (the file picker, the driver page) are composed here, above
 * the pages themselves: a page's own content sits in a scrolling column, and a cover inside one never fills
 * the screen — it is laid out in the column's flow instead.
 */
@Composable
fun AppRoot(
    prefs: PrefsStore,
    locale: AppLocale,
    port: PortState,
    library: LibraryState,
    onboarding: OnboardingState,
    drivers: DriverRepository,
    environmentSetup: EnvironmentSetup,
    actions: AppActions,
    startTab: Int,
    launchBuildId: String,
    agentSetup: AgentSetup,
    agentState: AgentConversationState,
    pageState: PageStateStore,
    // counts the notifications tapped while the app is open: each one goes to [startTab]
    launchSeq: Int = 0,
    // the assistant's full chat page: the portrait room (the activity turns the screen portrait for it);
    // the quick surface — the ball and the side panel — lives inside MainScreen and needs no orientation
    agentFullOpen: Boolean = false,
    onAgentFull: (Boolean) -> Unit = {},
    crash: CrashReport? = null,
    onCrashHandled: () -> Unit = {},
    /** 导出一局用的构建包（这局不是 main 构建的时候才有） */
    onExportBuildCore: ((String, String) -> Unit)? = null,
) {
    NxTheme(mode = SwitchThemeMode.fromString(prefs.themeMode), look = prefs.look) {
        // the real status and navigation bars, transparent over the app's flat ground: dark icons on
        // Basic White, light ones on Basic Black (the window is edge to edge; nothing is hidden)
        SwitchSystemBars(dark = prefs.look != AppLook.SWITCH2 || SwitchThemeMode.fromString(prefs.themeMode).resolve(androidx.compose.foundation.isSystemInDarkTheme()) == SwitchThemeMode.BLACK)
        // 界面语言：整棵树读同一份资源，玩家在设置里换语言时这里跟着换
        ProvideAppLocale(locale) {
          // the window's shape (folded, unfolded, upright, on its side): every page reads it
          ProvideWindowLayout {
            var pickerReq by remember { mutableStateOf<PickerRequest?>(null) }
            var driversOpen by remember { mutableStateOf(false) }
            var buildLogId by remember { mutableStateOf("") }
            var envCheckOpen by remember { mutableStateOf(false) }
            var ossNotice by rememberSaveable { mutableStateOf(false) }
            val ctx = LocalContext.current
            val onboardingViewModel: OnboardingViewModel = hiltViewModel()
            val onboardingUiState by onboardingViewModel.uiState.collectAsStateWithLifecycle()
            val environmentCheckViewModel: EnvironmentCheckViewModel = hiltViewModel()
            val envBuildViewModel: EnvBuildViewModel = hiltViewModel()
            // 开源声明：引导走完的那一刻弹一次，老用户（早已完成引导）升级后第一次启动也弹；记在 prefs 里，只此一次
            LaunchedEffect(onboardingUiState.active) {
                if (!onboardingUiState.active
                    && prefs.bool(PrefsStore.OB_COMPLETED)
                    && !prefs.bool(PrefsStore.OSS_NOTICE_SHOWN)
                ) ossNotice = true
            }
            Box(Modifier
                .fillMaxSize()
                .background(NxPalette.Background)) {
                if (onboardingUiState.active) {
                    EdgeCover(barTint = Color.Transparent) {
                        OnboardingScreen(onboardingViewModel, actions) { pickerReq = it }
                    }
                } else {
                    // 这一层之外还盖着东西吗（文件选择器、驱动页、清单、开源声明）：
                    // 盖着的时候手柄的键不落到里面的页面上
                    val outerOverlayOpen = pickerReq != null || driversOpen ||
                            buildLogId.isNotEmpty() || envCheckOpen || ossNotice
                    MainScreen(
                        prefs,
                        locale,
                        port,
                        library,
                        onboarding,
                        envBuildViewModel.build,
                        drivers,
                        environmentSetup,
                        actions,
                        startTab,
                        launchBuildId,
                        agentSetup = agentSetup,
                        agentState = agentState,
                        pageState = pageState,
                        launchSeq = launchSeq,
                        agentFullOpen = agentFullOpen,
                        onAgentFull = onAgentFull,
                        outerOverlayOpen = outerOverlayOpen,
                        onRequest = { pickerReq = it },
                        onDrivers = { driversOpen = true },
                        onLog = { id -> buildLogId = id },
                                onEnvCheck = { envCheckOpen = true },
                        crash = crash,
                        onCrashHandled = onCrashHandled,
                        onExportBuildCore = onExportBuildCore,
                    )
                }
            val volumes = remember(ctx, locale.mode) { StorageVolumes.list(ctx, locale) }
            pickerReq?.let { req ->
                Box(Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
                    if (!actions.storageOk()) {
                        // 内置文件管理器读不了没有全文件访问的存储：给授权入口
                        Column(
                            Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(
                                12.dp,
                                Alignment.CenterVertically
                            ),
                        ) {
                            Spacer(Modifier.weight(1f))
                            Text(
                                stringResource(R.string.app_storage_permission_needed),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                stringResource(R.string.app_storage_permission_picker),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Spacer(Modifier.weight(1f))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Spacer(Modifier.weight(1f))
                                QuietButton(
                                    stringResource(R.string.common_cancel),
                                    onClick = { pickerReq = null })
                                CapsuleButton(
                                    stringResource(R.string.app_grant_permission),
                                    onClick = {
                                        pickerReq = null
                                        actions.onAskStorage()
                                    })
                            }
                        }
                    } else {
                        FilePickerScreen(
                            req = req,
                            volumes = volumes,
                            onPicked = { f ->
                                pickerReq = null
                                req.onPicked(f)
                            },
                            onCancel = { pickerReq = null },
                        )
                    }
                }
            }
                // 驱动页：盖住整屏，在页面之外
                if (driversOpen) {
                    EdgeCover(barTint = Color.Black.copy(alpha = 0.6f)) {
                        DriverRoute(onClose = { driversOpen = false })
                    }
                }
                // 环境的重建：跳不过去的弹框，盖住所有页面（环境没好之前没什么可用的）
                val envBuild = envBuildViewModel.build
                if (envBuild.running || envBuild.error.isNotEmpty()) {
                    EnvBuildDialog(
                        progress = envBuild.progress,
                        error = envBuild.error,
                        onRetry = { envBuild.retry() },
                    )
                }
                // 环境检查清单：顶栏胶囊点开的，盖住整屏
                if (envCheckOpen) {
                    BackHandler { envCheckOpen = false }
                    EdgeCover(barTint = Color.Black.copy(alpha = 0.6f)) {
                    EnvChecklistDialog(
                        viewModel = environmentCheckViewModel,
                        onboarding = onboardingViewModel,
                        portRunning = port.running,
                        onPrepareEnv = { onboardingViewModel.unpack() },
                        onPickKeys = {
                            envCheckOpen = false
                            pickerReq = PickerRequest(
                                PickerMode.FILE, emptySet(), null,
                                locale.str(R.string.onb_choose_prod_keys),
                                onPicked = { f -> actions.onSetKeys(f.path) })
                        },
                        firmware = actions.firmware(),
                        onImportFirmware = {
                            envCheckOpen = false
                            pickerReq = PickerRequest(
                                PickerMode.FILE, setOf("zip"), null,
                                locale.str(R.string.fw_pick),
                                onPicked = { f -> actions.onImportFirmware(f) })
                        },
                        onImportProfiles = {
                            envCheckOpen = false
                            pickerReq = PickerRequest(
                                PickerMode.FILE, setOf("zip"), null,
                                locale.str(R.string.profiles_pick),
                                onPicked = { f -> actions.onImportProfiles(f) })
                        },
                        // 在线更新导入完了：档案行自己会变，这里只是说一声
                        onProfilesUpdated = { ok ->
                            if (ok) actions.onToast(
                                locale.str(
                                    R.string.profiles_imported_toast,
                                    environmentCheckViewModel.checks.profilesCount
                                )
                            )
                        },
                        onRunOnboarding = {
                            // the checklist first: it is drawn over the setup and would hide it
                            envCheckOpen = false
                            onboarding.open()
                        },
                        onDismiss = { envCheckOpen = false },
                    )
                    }
                }
                if (buildLogId.isNotEmpty()) {
                    BackHandler { buildLogId = "" }
                    data class InitialBuildLog(val text: String, val offset: Long, val length: Long)

                    val page by produceState(initialValue = InitialBuildLog("", 0, 0), buildLogId) {
                        val length =
                            withContext(Dispatchers.IO) { actions.buildLogLength(buildLogId) }
                        val offset = (length - 64 * 1024).coerceAtLeast(0)
                        val text = withContext(Dispatchers.IO) {
                            actions.readBuildLog(
                                buildLogId,
                                offset,
                                64 * 1024
                            )
                        }
                        value = InitialBuildLog(text, offset, length)
                    }
                    EdgeCover(barTint = Color.Black.copy(alpha = 0.6f)) {
                    LogOverlay(
                        onClose = { buildLogId = "" }, text = page.text,
                        title = actions.titleBuildLog(buildLogId), buildId = buildLogId,
                        initialOffset = page.offset, initialLength = page.length,
                        active = actions.isBuildActive(buildLogId),
                        emptyText = actions.emptyBuildLogMessage(buildLogId),
                        readRange = { offset, length ->
                            actions.readBuildLog(
                                buildLogId,
                                offset,
                                length
                            )
                        },
                        latestLength = { actions.buildLogLength(buildLogId) },
                    )
                    }
                }
                // 开源声明：盖在最后面，玩家先看到它
                if (ossNotice) {
                    OpenSourceNoticeDialog(
                        onClose = {
                            ossNotice = false
                            prefs.put(PrefsStore.OSS_NOTICE_SHOWN, true)
                        },
                        onRepo = {
                            openRepo(ctx)
                            ossNotice = false
                            prefs.put(PrefsStore.OSS_NOTICE_SHOWN, true)
                        },
                    )
                }
            }
          }
        }
    }
}

/**
 * 开源声明：这个软件是自由软件（GPL-3.0-or-later），源码在 GitHub 上；花钱买到的请联系卖家退款。
 *
 * 它只出现一次：记在 prefs 里，关掉就不再出现。
 */
@Composable
private fun OpenSourceNoticeDialog(onClose: () -> Unit, onRepo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.oss_notice_title), fontWeight = FontWeight.Bold) },
        text = { Text(stringResource(R.string.oss_notice_body)) },
        confirmButton = {
            TextButton(onClick = onClose) {
                Text(stringResource(R.string.oss_notice_ok), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onRepo) { Text(stringResource(R.string.oss_notice_repo), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        },
    )
}

@Composable
fun MainScreen(
    prefs: PrefsStore, locale: AppLocale, port: PortState, library: LibraryState,
    onboarding: OnboardingState, envBuild: EnvBuildState, drivers: DriverRepository,
    environmentSetup: EnvironmentSetup, actions: AppActions, startTab: Int,
    launchBuildId: String,
    agentSetup: AgentSetup,
    agentState: AgentConversationState,
    pageState: PageStateStore,
    launchSeq: Int = 0,
    agentFullOpen: Boolean = false,
    onAgentFull: (Boolean) -> Unit = {},
    outerOverlayOpen: Boolean = false,
    onRequest: (PickerRequest) -> Unit,
    onDrivers: () -> Unit,
    onLog: (String) -> Unit,
    onEnvCheck: () -> Unit,
    crash: CrashReport? = null,
    onCrashHandled: () -> Unit = {},
    /** 导出一局用的构建包（这局不是 main 构建的时候才有） */
    onExportBuildCore: ((String, String) -> Unit)? = null,
) {
    var tab by rememberSaveable { mutableIntStateOf(startTab) }
    // the Switch home's focus: the rail's card and the dock's circle, one zone at a time.
    // The arrows move inside the zone that owns it; Down off the rail's last card drops to the
    // dock, Up from the dock climbs back to the rail.
    var railFocus by rememberSaveable { mutableIntStateOf(0) }
    var dockFocus by rememberSaveable { mutableIntStateOf(0) }
    var homeZone by rememberSaveable { mutableIntStateOf(0) } // 0 = the rail, 1 = the dock
    val layout = LocalWindowLayout.current
    // 设置是一整页，盖住顶栏与下面的页面：从顶栏的设置图标进来，关掉才回到底下的页面
    var settingsOpen by remember { mutableStateOf(false) }
    var settingsSection by remember { mutableStateOf(SettingsSection.ENVIRONMENT) }
    // 导入别人导出的数据包：顶栏的加号先进这个说明框，框里的按钮再去选文件夹
    var importPackHelp by remember { mutableStateOf(false) }
    // 导入要读那个文件夹：不在主线程上做
    val scope = rememberCoroutineScope()
    // 常见问题：也是一整页，从顶栏设置旁边的那个图标进来
    var faqOpen by remember { mutableStateOf(false) }
    // the player's look (Settings > Look): its own home, navigation and Ports page
    val look = prefs.look
    val classic = look == AppLook.SWITCH2
    // every game on the phone, a page of the Spotlight and Shelf looks; the search button counts its presses
    var gamesPageOpen by rememberSaveable { mutableStateOf(false) }
    var searchSeq by remember { mutableIntStateOf(0) }
    if (classic && gamesPageOpen) LaunchedEffect(Unit) { gamesPageOpen = false }
    val shelfNav = remember { ShelfNav() }
    // 助手的侧面板：从悬浮球进来（悬浮球自己也是这层画的），盖在页面内容的右缘。
    // 面板是横屏原生的：它不转竖屏，只有面板里的「展开详聊」才进竖屏的全屏页
    var agentPanelOpen by remember { mutableStateOf(false) }
    // 抽屉第一次打开之后就一直留在组合里（滚动位置与排版缓存都在），冷启动时先不组合它——
    // 组合里没有位置可保（第一次打开本来就没有），省下的却是真金白银的启动开销
    var agentEverOpened by rememberSaveable { mutableStateOf(false) }
    // 档案的处理弹窗：在线更新还是本地导入。构建页的「去导入」叫醒它。
    // 它盖住整屏，所以画在这一层（页面里画的遮罩只盖得到顶栏下面那一条缝）
    var profilesOpen by remember { mutableStateOf(false) }
    val padCtx = LocalContext.current
    val lib = library
    // 手柄导航归谁：谁在最上面，谁拿走手柄。
    // 外面盖着东西的时候（设置页、资料库、档案面板），手柄的键就不发给这一层。
    val navHost = when {
        outerOverlayOpen || profilesOpen -> NavHost.NONE
        agentFullOpen -> NavHost.AGENT
        settingsOpen -> NavHost.SETTINGS
        faqOpen -> NavHost.FAQ
        lib.selected != null -> NavHost.PANEL
        else -> NavHost.LIBRARY
    }

    // 肩键切页签：页签的状态在这一层，所以切页也在这里做（浮层开着时不切）。
    OnNavKey(enabled = navHost == NavHost.LIBRARY) { key ->
        when (key) {
            NavKey.TabLeft -> tab = Tab.step(tab, -1)
            NavKey.TabRight -> tab = Tab.step(tab, +1)
            else -> {}
        }
    }
    val libraryViewModel: LibraryViewModel = hiltViewModel()
    val buildsViewModel: BuildsViewModel = hiltViewModel()
    // The player's game files (feature/discover): one state for every page that shows them - the
    // Discover tab, the library's "ready to port" shelf, the builds page, the game's panel, the
    // settings' sources and the downloads in the top bar and the activity bar
    val discoverViewModel: DiscoverViewModel = hiltViewModel()
    // nx2marquee: the Games tab's view model, shared with Settings -> Games
    val gamesViewModel: GamesViewModel = hiltViewModel()
    val downloads = discoverViewModel.downloads
    // a download that ends is said wherever the player is (not only on the Discover tab)
    LaunchedEffect(discoverViewModel.noticeSeq) {
        val word = noticeText(padCtx, discoverViewModel.notice)
        if (word != null) {
            actions.onToast(word)
            discoverViewModel.clearNotice()
        }
    }
    // the Switch engine's builds: followed from the start, wherever they were started from
    val recomp = discoverViewModel.recomp
    LaunchedEffect(Unit) { recomp.start() }
    LaunchedEffect(recomp.refusedSeq) { if (recomp.refused.isNotEmpty()) actions.onToast(recomp.refused) }
    // the Switch home's focus (the arrows): the rail's cards, then the dock's circles. Only while
    // the home tab is on top and no sheet or options cover it — a sheet or a popup owns the keys
    // while it is open. The rail's own Confirm (launch the focused card) lives in the rail itself,
    // where the launch is; this handler moves the focus and opens the dock's circles.
    val railLast = (RecentPlays.rememberEntries(gamesViewModel.items).size - 1).coerceAtLeast(0)
    // the rail runs down the cover screen held upright (the stack), across everywhere else (the shelf)
    val railDown = railVertical(layout)
    // the submenu whose sheet is up over the home (null: the home is all there is)
    val sheet: SwitchSheet? = when {
        settingsOpen -> SwitchSheet.SETTINGS
        faqOpen -> SwitchSheet.FAQ
        tab == Tab.BUILDS.ordinal -> SwitchSheet.BUILDS
        tab == Tab.DISCOVER.ordinal -> SwitchSheet.PORTS
        tab == Tab.COMMUNITY.ordinal -> SwitchSheet.COMMUNITY
        gamesPageOpen && !classic -> SwitchSheet.GAMES
        else -> null
    }
    // the home is on top: no sheet over it, nothing else covering it
    val homeOnTop = navHost == NavHost.LIBRARY && tab == Tab.LIBRARY.ordinal && !gamesPageOpen
    // a built game opened from the games' page: its library page is under the home
    LaunchedEffect(gamesViewModel.group) { if (gamesViewModel.group == GamesViewModel.NX2ARM) gamesPageOpen = false }
    val homeNavActive = homeOnTop && gamesViewModel.selectedKey == null && gamesViewModel.optionsKey == null &&
        gamesViewModel.posterKey == null && !gamesViewModel.rommOpen && gamesViewModel.renameKey == null &&
        gamesViewModel.splash == null

    /**
     * Back to the main game screen, from any submenu: every sheet closes (Settings and the FAQ too),
     * the library page under the rail goes back to the rail, and the rail takes the focus again.
     */
    fun goHome() {
        settingsOpen = false
        faqOpen = false
        gamesPageOpen = false
        tab = Tab.LIBRARY.ordinal
        gamesViewModel.group = GamesViewModel.ALL
        homeZone = 0
    }

    /** A tab's sheet, over whatever sheet is up (Settings and the FAQ close for it). */
    fun openTab(t: Tab) {
        settingsOpen = false
        faqOpen = false
        gamesPageOpen = false
        tab = t.ordinal
    }

    /** A place of the Spotlight and Shelf looks' navigation; the one already on screen goes home. */
    fun goPlace(place: LookPlace) {
        if (place == LookPlace.HOME || (sheet != null && placeOf(sheet) == place)) {
            goHome()
            return
        }
        when (place) {
            LookPlace.PORTS -> openTab(Tab.DISCOVER)
            LookPlace.BUILDS -> openTab(Tab.BUILDS)
            LookPlace.GAMES -> { settingsOpen = false; faqOpen = false; tab = Tab.LIBRARY.ordinal; gamesPageOpen = true }
            LookPlace.SETTINGS -> { faqOpen = false; settingsOpen = true }
            LookPlace.HOME -> {}
        }
    }

    /** A dock circle: its sheet — or home, when its sheet is the one already up. */
    fun selectDock(target: DockTarget) {
        if (sheet != null && sheet.dock == target) {
            goHome()
            return
        }
        when (target) {
            DockTarget.BUILDS -> openTab(Tab.BUILDS)
            DockTarget.PORTS -> openTab(Tab.DISCOVER)
            DockTarget.COMMUNITY -> openTab(Tab.COMMUNITY)
            DockTarget.SETTINGS -> { faqOpen = false; settingsOpen = true }
            DockTarget.NONE -> {}
        }
    }

    // the same keys in the Spotlight and Shelf looks: the places stand over the home on a wide window, under it on a
    // narrow one, and the shelves say themselves where an arrow leads
    val navAbove = lookTopNav(layout)
    OnNavKey(enabled = homeNavActive && !classic) { key ->
        val away = if (navAbove) NavKey.Up else NavKey.Down
        val back = if (navAbove) NavKey.Down else NavKey.Up
        if (homeZone == 1) when (key) {
            NavKey.Left -> dockFocus = (dockFocus - 1).coerceIn(0, 3)
            NavKey.Right -> dockFocus = (dockFocus + 1).coerceIn(0, 3)
            back, NavKey.Back -> homeZone = 0
            NavKey.Confirm -> goPlace(look.places()[dockFocus])
            else -> {}
        } else when (key) {
            NavKey.Left, NavKey.Right, NavKey.Up, NavKey.Down -> {
                val to = if (look == AppLook.SHELF) shelfNav.step(railFocus, key) else when (key) {
                    NavKey.Left -> (railFocus - 1).takeIf { it >= 0 }
                    NavKey.Right -> (railFocus + 1).takeIf { it <= railLast }
                    else -> null
                }
                if (to != null) railFocus = to else if (key == away) homeZone = 1
            }
            else -> {}
        }
    }
    OnNavKey(enabled = homeNavActive && classic) { key ->
        when (key) {
            NavKey.Up -> if (railDown) {
                if (homeZone == 0) railFocus = (railFocus - 1).coerceIn(0, railLast)
                else homeZone = 0
            } else if (homeZone == 1) homeZone = 0
            NavKey.Down -> if (railDown) {
                if (homeZone == 0) {
                    if (railFocus >= railLast) homeZone = 1 else railFocus++
                }
            } else if (homeZone == 0) homeZone = 1
            NavKey.Left -> if (homeZone == 1) {
                dockFocus = (dockFocus - 1).coerceIn(0, 3)
            } else if (!railDown) railFocus = (railFocus - 1).coerceIn(0, railLast)
            NavKey.Right -> if (homeZone == 1) {
                dockFocus = (dockFocus + 1).coerceIn(0, 3)
            } else if (!railDown) railFocus = (railFocus + 1).coerceIn(0, railLast)
            NavKey.Confirm -> if (homeZone == 1) {
                when (dockFocus) {
                    0 -> selectDock(DockTarget.BUILDS)
                    1 -> selectDock(DockTarget.PORTS)
                    2 -> selectDock(DockTarget.COMMUNITY)
                    3 -> selectDock(DockTarget.SETTINGS)
                }
            }
            NavKey.Back -> if (homeZone == 1) homeZone = 0
            else -> {}
        }
    }
    // The assistant: the drawer beside the page where the window has the room for it (700dp), its full
    // page otherwise - and an open drawer becomes the full page when the window narrows (folding)
    fun openAgent() {
        if (layout.agentDrawer) agentPanelOpen = true else onAgentFull(true)
    }
    LaunchedEffect(layout.agentDrawer) {
        if (!layout.agentDrawer && agentPanelOpen) {
            agentPanelOpen = false
            onAgentFull(true)
        }
    }
    /** Opens a game of the library: the Discover page's "open in library", the shelf's own games. */
    fun openInLibrary(titleId: String) {
        val visible = lib.visible()
        val index = visible.indexOfFirst { it.titleId.equals(titleId, ignoreCase = true) }
        tab = Tab.LIBRARY.ordinal
        if (index >= 0) {
            lib.selectHero(index, visible.size)
            lib.selected = visible[index]
        }
    }
    /** Opens a game on the Discover page (from the library's shelf, the builds page, the game's panel). */
    fun openOnDiscover(titleId: String) {
        discoverViewModel.openGame(titleId)
        tab = Tab.DISCOVER.ordinal
    }
    // a Switch game that is not built yet was played from the home: its page has Build
    LaunchedEffect(gamesViewModel.toBuild) {
        gamesViewModel.toBuild?.let { gamesPageOpen = false; openOnDiscover(it); gamesViewModel.toBuild = null }
    }
    // a notification tapped while the app is open (a download, a port): its page, over whatever sheet is up
    LaunchedEffect(launchSeq) {
        if (launchSeq > 0) openTab(Tab.entries.getOrElse(startTab) { Tab.LIBRARY })
    }
    LaunchedEffect(launchBuildId) {
        if (launchBuildId.isNotBlank()) {
            tab = Tab.BUILDS.ordinal
            buildsViewModel.openBuild(launchBuildId)
        }
    }
    val storageViewModel: StorageViewModel = hiltViewModel()
    val updateViewModel: UpdateViewModel = hiltViewModel()
    val environmentCheckViewModel: EnvironmentCheckViewModel = hiltViewModel()
    val environmentCheckUiState by environmentCheckViewModel.uiState.collectAsStateWithLifecycle()
    val agentSettingsViewModel: AgentSettingsViewModel = hiltViewModel()
    val installedDrivers by drivers.drivers.collectAsStateWithLifecycle()
    // 助手准备好了才有入口：开关、引擎与模型都齐了才是
    // nx2marquee: the assistant's floating button is gone from the library, the builds page and the game
    // panel (the owner's choice); the assistant's settings stay where they are.
    val agentButton = false
    // 引擎随环境来：环境换过（新装的、覆盖安装的），助手的事实要重读一遍，入口才跟着出现
    LaunchedEffect(environmentCheckViewModel.checks.preparing) {
        if (!environmentCheckViewModel.checks.preparing) agentSetup.refresh()
    }

    // The shell, in layers. The home (the game rail under its header) is the base and stays put; a
    // submenu opens as a sheet over it, the home blurring and dimming behind; the dock and the activity
    // bar float above both with no bar of their own - the rail and the pages run on under them. The
    // game's overlays and the full covers come last, over everything.
    // agent 抽屉的磨砂：这几层被抽屉捕获做背景模糊（hazeSource → hazeBlur）
    // the player's choice (Settings shows it) and the theme drawn (Automatic resolved by the phone's dark mode)
    val themeChoice = SwitchThemeMode.fromString(prefs.themeMode)
    val themeMode = themeChoice.resolve(androidx.compose.foundation.isSystemInDarkTheme())
    val dark = !classic || themeMode == SwitchThemeMode.BLACK
    val density = LocalDensity.current
    var activityBarHeight by remember { mutableStateOf(0.dp) }
    val activityShowing = port.running || buildsViewModel.gameInfo.reading || downloads.active.isNotEmpty() ||
        (recomp.running != null && sheet != SwitchSheet.BUILDS)   // the builds page has the build itself
    val activityRoom = if (activityShowing) activityBarHeight else 0.dp
    val shell = if (classic) shellInsets(layout, activityRoom) else lookInsets(layout, activityRoom)
    val sheetProgress = animateFloatAsState(
        if (sheet != null) 1f else 0f, tween(280, easing = FastOutSlowInEasing), label = "sheetBackdrop",
    )
    // RomM's downloads are on its page; the others on Discover's
    val openDownloads = {
        if (downloads.active.keys.all { it.startsWith("romm:") }) gamesViewModel.rommOpen = true
        else openTab(Tab.DISCOVER)
    }
    val homeMenu = HomeMenuActions(
        look = look,
        onLook = { prefs.writeLook(it) },
        onImportPack = { importPackHelp = true },
        onRomm = { gamesViewModel.rommOpen = true },
        onRefresh = { lib.rescan(); discoverViewModel.refresh(); gamesViewModel.romm.sync() },
        onFaq = { settingsOpen = false; faqOpen = true },
        onCommunity = if (classic) null else ({ openTab(Tab.COMMUNITY) }),
        onSources = if (sheet != SwitchSheet.PORTS || classic) null else ({ settingsSection = SettingsSection.SOURCES; settingsOpen = true }),
    )
    // the wide pictures of the games that have one (a port's key art, a Switch game's store art), for Spotlight's backdrop
    val wideArt: (GameItem) -> String? = { item -> discoverViewModel.wideFor(item) }
    LaunchedEffect(look, railFocus, gamesViewModel.items, discoverViewModel.storeArtKnown) {
        if (look != AppLook.SPOTLIGHT) return@LaunchedEffect
        delay(250)
        val entries = RecentPlays.entries(padCtx, gamesViewModel.items)
        for (i in railFocus - 1..railFocus + 2) (entries.getOrNull(i) as? RecentPlays.RailEntry.Game)?.let { discoverViewModel.wantWideFor(it.item) }
    }
    val agentHaze = rememberHazeState()
    Box(Modifier.fillMaxSize()) {
      CompositionLocalProvider(LocalShellInsets provides shell) {
        Box(Modifier.fillMaxSize().hazeSource(agentHaze)) {
            // the home: the rail, under its header
            Box(
                Modifier.fillMaxSize().then(
                    if (classic) Modifier.sheetBackdrop(progress = { sheetProgress.value }, dim = if (dark) 0.45f else 0.28f) else Modifier,
                ),
            ) {
                // the Switch 2's ground: a soft arc and a warm corner under the rail
                if (classic) com.nx.android.feature.switch2.HomeBackdrop(dark)
                // nx2marquee: the home is the Games tab - every game on the phone in one rail; a built
                // game's card opens the library page as it was (feature/games)
                GamesRoute(
                    viewModel = gamesViewModel,
                    discover = discoverViewModel,
                    onOpenSettings = { settingsSection = SettingsSection.GAMES; settingsOpen = true },
                    onOpenPorts = { openTab(Tab.DISCOVER) },
                    railFocus = railFocus,
                    onRailFocus = { railFocus = it; homeZone = 0 },
                    railFocused = homeZone == 0 && homeNavActive,
                    railVertical = railDown,
                    active = homeOnTop,
                    look = look,
                    wideArt = wideArt,
                    tinting = sheet != SwitchSheet.PORTS,
                    shelfSort = prefs.shelfSort,
                    onShelfSort = { prefs.writeShelfSort(it) },
                    shelfNav = shelfNav,
                ) { LibraryRoute(
                    libraryViewModel, port, actions,
                    onGoBuilds = {
                        buildsViewModel.setTarget(lib.buildsTarget); tab = Tab.BUILDS.ordinal
                    }, onRequest = onRequest,
                    // 助手的入口由页面自己画（右下角，不拖）：这一层只报意图
                    onOpenAgent = { openAgent() },
                    agentVisible = agentButton,
                    navActive = homeOnTop,
                    // the games the player can port now: the shelf under the library's own
                    discover = discoverViewModel,
                    onOpenDiscoverGame = { titleId -> openOnDiscover(titleId) },
                    onSeeAllReady = {
                        discoverViewModel.openList(DiscoverFilter.READY); tab = Tab.DISCOVER.ordinal
                    },
                    onPortFile = { file -> buildsViewModel.setTarget(file); tab = Tab.BUILDS.ordinal },
                ) }
                if (classic) SwitchHeader(
                    downloads = downloads.active.values.toList(),
                    onDownloads = openDownloads,
                    onRomm = { gamesViewModel.rommOpen = true },
                    rommReady = gamesViewModel.romm.ready,
                    chip = environmentCheckUiState.chip,
                    onChip = onEnvCheck,
                    menu = homeMenu,
                )
                // a tap on the dimmed home above an open sheet goes home
                if (sheet != null && classic) {
                    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { goHome() } })
                }
            }
            // 有新版本时的弹框：冷启动查到了新版本才出现
            UpdatePopup(updateViewModel)
            // 助手的引导框：排在更新框之后（两个框不叠在一起），助手还没配好时每个版本问一次
            val updateState by updateViewModel.uiState.collectAsStateWithLifecycle()
            val updateShowing = updateState.phase == UpdatePhase.AVAILABLE && !updateState.later
            // nx2marquee: with the assistant's button gone, its intro is not offered either
            if (agentButton && !updateShowing && agentSetup.shouldIntroduce && prefs.bool(PrefsStore.OB_COMPLETED)) {
                AgentIntroDialog(
                    onOpenSettings = {
                        agentSetup.markIntroduced()
                        settingsSection = SettingsSection.AGENT
                        settingsOpen = true
                    },
                    onDismiss = { agentSetup.markIntroduced() },
                )
            }
            // Back on a sheet: Settings and the FAQ close back to what is under them (their own handlers,
            // composed later, take it first); any other sheet goes home
            BackHandler(enabled = sheet != null && (navHost == NavHost.LIBRARY || navHost == NavHost.SETTINGS || navHost == NavHost.FAQ)) {
                when {
                    settingsOpen -> settingsOpen = false
                    faqOpen -> faqOpen = false
                    else -> goHome()
                }
            }
            // the submenus' pages: the same in every look, on a sheet over the home (Switch 2) or as full pages
            val pages: @Composable (SwitchSheet) -> Unit = { page ->
                when (page) {
                    SwitchSheet.BUILDS -> BuildsRoute(
                        buildsViewModel,
                        prefs.keys,
                        environmentSetup.ready,
                        actions,
                        onRequest,
                        onLog,
                        // 档案的弹框盖整屏，所以画在这一层：页面只报意图
                        onOpenProfiles = { profilesOpen = true },
                        // the list of the games the porter knows is the Discover page (with the player's files)
                        onOpenGameList = {
                            discoverViewModel.openList(DiscoverFilter.ALL, DiscoverEntry.SWITCH); tab = Tab.DISCOVER.ordinal
                        },
                        onOpenAgent = { openAgent() },
                        onOpenSettings = { settingsOpen = true },
                        onManageBuildCores = {
                            settingsSection = SettingsSection.BUILD_CORES
                            settingsOpen = true
                        },
                        agentVisible = agentButton,
                        discover = discoverViewModel,
                        onOpenDiscoverGame = { titleId -> openOnDiscover(titleId) },
                    )

                    SwitchSheet.COMMUNITY -> CommunityRoute(
                        onGoBuilds = { tab = Tab.BUILDS.ordinal },
                    )

                    // a dump on the phone goes to the builds page as its target, the same door the
                    // library's "build" takes; the folder picker is the shell's (it covers the screen)
                    SwitchSheet.PORTS -> DiscoverRoute(
                        onPort = { file -> buildsViewModel.setTarget(file); tab = Tab.BUILDS.ordinal },
                        // the sources are set in Settings > Game sources
                        onOpenSources = {
                            settingsSection = SettingsSection.SOURCES
                            settingsOpen = true
                        },
                        onOpenInLibrary = { titleId -> openInLibrary(titleId) },
                        navActive = navHost == NavHost.LIBRARY,
                        // which systems the page shows: Settings > Ports
                        onOpenSystems = {
                            settingsSection = SettingsSection.PORTS
                            settingsOpen = true
                        },
                        viewModel = discoverViewModel,
                    )

                    // 设置页：在 sheet 里，关掉才回到底下的页面
                    SwitchSheet.SETTINGS -> SettingsScreen(
                        onboarding, envBuild, installedDrivers, drivers, updateViewModel,
                        storageViewModel, agentSettingsViewModel, actions,
                        onRequest, onDrivers,
                        section = settingsSection, onSelectSection = { settingsSection = it },
                        onClose = { settingsOpen = false },
                        // 构建核心页的「浏览全部」：关掉设置进社区页
                        onOpenCommunity = { settingsOpen = false; tab = Tab.COMMUNITY.ordinal },
                        navActive = navHost == NavHost.SETTINGS,
                        discover = discoverViewModel,
                        games = gamesViewModel,
                        themeMode = themeChoice,
                        onThemeMode = { prefs.writeThemeMode(it.key) },
                        tileStyle = prefs.tileStyle,
                        onTileStyle = { prefs.writeTileStyle(it) },
                        look = look,
                        onLook = { prefs.writeLook(it) },
                        focusStyle = prefs.focusStyle,
                        onFocusStyle = { prefs.writeFocusStyle(it) },
                    )

                    SwitchSheet.GAMES -> GamesPage(gamesViewModel, searchSeq)

                    // 常见问题页：也在 sheet 里，关掉才回到底下的页面
                    SwitchSheet.FAQ -> FaqScreen(
                        onClose = { faqOpen = false },
                        navActive = navHost == NavHost.FAQ,
                    )
                }
            }
            // the submenus, as one sheet over the home: Builds, Ports, Community, Settings, the FAQ
            if (classic) SwitchSheetHost(
                sheet = sheet,
                onHome = { goHome() },
                // the Ports store's own bar: the eShop's red, or the chosen system's maker's colour
                bar = { page ->
                    if (page != SwitchSheet.PORTS) null
                    else com.nx.android.feature.discover.storeBar(
                        discoverViewModel,
                        onOpenSystems = { settingsSection = SettingsSection.PORTS; settingsOpen = true },
                        onOpenSources = { settingsSection = SettingsSection.SOURCES; settingsOpen = true },
                    )
                },
                // Basic Black keeps the selected game's art behind the submenus, as it always had
                underlay = { if (dark) HeroBackground(lib.visible().getOrNull(lib.heroIndex)) },
            ) { page -> pages(page) }
            else {
                // the Spotlight and Shelf looks: full pages under the look's own header
                LookPageHost(sheet, NxPalette.Background) { page ->
                    // Ports and the games lay themselves out under the header; the others start below it
                    if (page == SwitchSheet.PORTS || page == SwitchSheet.GAMES) pages(page)
                    else Box(Modifier.fillMaxSize().padding(top = shell.top, bottom = shell.bottom).fadingEdges(bottom = 18.dp)) { pages(page) }
                }
                LookHeader(
                    look = look,
                    page = sheet,
                    navFocus = if (homeZone == 1 && homeOnTop) dockFocus else null,
                    onPlace = { goPlace(it) },
                    downloads = downloads.active.values.toList(),
                    onDownloads = openDownloads,
                    chip = environmentCheckUiState.chip,
                    onChip = onEnvCheck,
                    // the Ports page searches itself, every other page the games
                    onSearch = {
                        if (sheet == SwitchSheet.PORTS) {
                            if (discoverViewModel.searchOpen) discoverViewModel.closeSearch() else { discoverViewModel.closeDetail(); discoverViewModel.searchOpen = true }
                        } else {
                            if (sheet != SwitchSheet.GAMES) goPlace(LookPlace.GAMES)
                            searchSeq++
                        }
                    },
                    onSystems = if (sheet != SwitchSheet.PORTS) null else ({ settingsSection = SettingsSection.PORTS; settingsOpen = true }),
                    menu = homeMenu,
                )
            }
            // the floating chrome: the activity bar (when the app is busy), and the dock under it
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    // the Spotlight home has its own ground at its foot; the look's pages run on under the places
                    .then(
                        if (classic) Modifier.dockFloor { 1f - sheetProgress.value }
                        else if (sheet == null && look == AppLook.SPOTLIGHT) Modifier
                        else Modifier.placesFloor(),
                    )
            ) {
                AnimatedVisibility(
                    visible = activityShowing,
                    enter = expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(220)),
                    exit = shrinkVertically(tween(200, easing = FastOutSlowInEasing)) + fadeOut(tween(160)),
                ) {
                    Box(Modifier.onSizeChanged { activityBarHeight = with(density) { it.height.toDp() } }) {
                        ActivityBar(
                            port,
                            reading = buildsViewModel.gameInfo.reading,
                            recomp = recomp.running.takeIf { sheet != SwitchSheet.BUILDS },
                            downloads = downloads.active.values.toList(),
                            downloadName = downloads.names.values.firstOrNull().orEmpty(),
                            openBuilds = { openTab(Tab.BUILDS) },
                            openDownloads = { openTab(Tab.DISCOVER) },
                        )
                    }
                }
                // the dock: four circles, evenly spaced - each opens its sheet, and the lit one goes home
                if (!classic) {
                    if (navAbove) Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                    else LookBottomNav(look, sheet, if (homeZone == 1 && homeOnTop) dockFocus else null, onPlace = { goPlace(it) })
                } else SwitchDock(
                    selected = sheet?.dock ?: DockTarget.NONE,
                    dockFocus = dockFocus,
                    dockFocused = homeZone == 1 && homeOnTop,
                    mode = themeMode,
                    downloading = downloads.active.isNotEmpty(),
                    onSelect = { target -> selectDock(target) },
                    // a tap moves the dock's gamepad focus with it, but not the gamepad's zone: the rail
                    // keeps its own focus for when the player comes home
                    onFocusChange = { dockFocus = it },
                )
            }
        }
      }
        // the home's overlays (the game's sheet, its options, the launch splash, the app picker): over the dock
        GamesOverlays(
            viewModel = gamesViewModel,
            onPortFile = { file -> buildsViewModel.setTarget(file); openTab(Tab.BUILDS) },
            onOpenOnDiscover = { key -> openOnDiscover(key) },
            onLaunched = { railFocus = 0; homeZone = 0 },
            onOpenSources = {
                settingsSection = SettingsSection.SOURCES
                settingsOpen = true
            },
        )
        // (a dialog is a window of its own: it would cover the file picker it opens)
        if (!outerOverlayOpen) com.nx.android.feature.recomp.RecompAskDialog(recomp, onRequest)
        // 配置面板画在最上层：它的遮罩要盖住顶栏与整块页面
        val panelFile = remember { mutableStateOf<GameEntry?>(null) }
        LaunchedEffect(lib.selected) { if (lib.selected != null) panelFile.value = lib.selected }
        AnimatedVisibility(
            visible = lib.selected != null,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
        ) {
            panelFile.value?.let { f ->
              EdgeCover(barTint = Color(0xB30E0E0F)) {
                GameDetailRoute(
                    lib, port, f, installedDrivers, actions,
                    onExportBuildCore = onExportBuildCore,
                    onGoBuilds = {
                        buildsViewModel.setTarget(lib.buildsTarget); tab = Tab.BUILDS.ordinal
                    }, onRequest = onRequest,
                    // 面板盖住页面的右下角，所以入口由面板自己带
                    onOpenAgent = { openAgent() },
                    // this game's files in the player's sources (an update, a DLC, the base game again)
                    discover = discoverViewModel,
                    onPortFile = { file ->
                        lib.selected = null
                        buildsViewModel.setTarget(file); tab = Tab.BUILDS.ordinal
                    },
                    onOpenDiscoverGame = { titleId -> lib.selected = null; openOnDiscover(titleId) },
                    agentVisible = agentButton,
                    onClose = { lib.selected = null },
                    navActive = navHost == NavHost.PANEL
                )
              }
            }
        }
        // 档案的处理弹窗：盖住整屏（顶栏也在下面），关掉才回到底下的页面。
        // 构建页的「去导入」叫醒它；本地导入接着开文件选择器（那一层盖得更上面）
        if (profilesOpen) {
            BackHandler { profilesOpen = false; environmentCheckViewModel.cancelPackageUpdate() }
            EdgeCover(barTint = Color.Black.copy(alpha = 0.5f)) {
            GameProfilesDialog(
                viewModel = environmentCheckViewModel,
                onLocalImport = {
                    profilesOpen = false
                    onRequest(PickerRequest(PickerMode.FILE, setOf("zip"), null, locale.str(R.string.profiles_pick),
                        onPicked = { f -> actions.onImportProfiles(f) }))
                },
                onUpdated = { ok ->
                    if (ok) actions.onToast(
                        locale.str(R.string.profiles_imported_toast, environmentCheckViewModel.checks.profilesCount)
                    )
                },
                onDismiss = { profilesOpen = false; environmentCheckViewModel.cancelPackageUpdate() },
            )
            }
        }
        // The assistant's chat page: also a full cover, and portrait while it is open (the activity turns
        // the screen for it). It is the assistant's "read and type" room — the quick surface is the side
        // panel with the floating ball, drawn further down
        if (agentFullOpen) {
          EdgeCover(barTint = AgentPalette.Ground) {
            AgentScreen(
                conversation = agentState,
                onClose = { onAgentFull(false) },
                onOpenSettings = {
                    onAgentFull(false)
                    settingsSection = SettingsSection.AGENT
                    settingsOpen = true
                },
                navActive = navHost == NavHost.AGENT,
                // 修好了之后「去跑一下」：按 title ID 回到游戏页
                onRunGame = { titleId -> actions.onRunByTitleId(titleId) },
            )
          }
        }
        // The assistant's side panel: it docks on the right edge over the page's own content and takes
        // taps — the page beneath keeps its gamepad keys. The entry that opens it is the page's own button
        // (bottom right, pinned — the pages draw it, so it never floats over another page's content). The
        // rail's quick questions follow the page the player is on (the light version of the context-aware
        // chips — the assistant reads the page state snapshot itself, so the chips need nothing extra)
        val agentChips = when (Tab.entries[tab]) {
            Tab.LIBRARY -> listOf(R.string.agent_chip_crash, R.string.agent_chip_no_build, R.string.agent_chip_playable)
            Tab.BUILDS -> listOf(R.string.agent_chip_build_fail, R.string.agent_chip_build_log, R.string.agent_chip_build_why)
            else -> listOf(R.string.agent_chip_save_backup, R.string.agent_chip_env)
        }
        // 助手看得见的页面状态：写进一份快照文件，它自己读（不夹带在玩家的话里）。
        // 最近一次构建与构建阶段是全局事实：「构建失败/无法构建」从哪一页都会问出来。
        val hero = lib.visible().getOrNull(lib.heroIndex)
        val buildGame = buildsViewModel.gameInfo.info
        val lastRecord = port.history.firstOrNull()
        LaunchedEffect(
            tab, hero?.titleId, buildGame?.titleId,
            port.phase, port.stageOf, port.stages, port.stageName,
            lastRecord?.id, lastRecord?.phase,
        ) {
            val facts = PageFacts.builds(
                stage = if (port.running) "${port.stageOf}/${port.stages} ${port.stageName}".trim() else null,
                last = lastBuildOf(port, lastRecord, lib, AppPaths(padCtx).nxHome),
            )
            val state = when (Tab.entries[tab]) {
                Tab.LIBRARY -> PageState("library", hero?.titleId.orEmpty(), hero?.label.orEmpty(), facts)
                Tab.BUILDS -> PageState("builds", buildGame?.titleId.orEmpty(), buildGame?.name.orEmpty(), facts)
                Tab.COMMUNITY -> PageState("community", "", "", facts)
                Tab.DISCOVER -> PageState("discover", "", "", facts)
            }
            pageState.setMain(state)
        }
        // The drawer stays in the tree and slides out of the screen when it closes: the scroll
        // position, the laid-out markdown and the half-typed words are still there when it comes back.
        // Before the first open there is nothing to keep, so it is not composed at all — the cold
        // start does not pay for a 700dp sheet nobody has opened yet.
        LaunchedEffect(agentPanelOpen) { if (agentPanelOpen) agentEverOpened = true }
        if (agentEverOpened) {
            AgentDrawerHost(
                open = agentPanelOpen && !agentFullOpen,
                conversation = agentState,
                chips = agentChips,
                haze = agentHaze,
                onCollapse = { agentPanelOpen = false },
                onExpand = {
                    agentPanelOpen = false
                    onAgentFull(true)
                },
                onOpenSettings = {
                    agentPanelOpen = false
                    settingsSection = SettingsSection.AGENT
                    settingsOpen = true
                },
                // 修好了之后「去跑一下」：按 title ID 回到游戏页
                onRunGame = { titleId -> actions.onRunByTitleId(titleId) },
            )
        }
        // 导入的说明框：顶栏那个加号先进这里，框里的按钮再去选文件夹
        if (importPackHelp) {
            AlertDialog(
                onDismissRequest = { importPackHelp = false },
                title = { Text(locale.str(R.string.lib_pack_import_title)) },
                text = { Text(locale.str(R.string.lib_pack_import_text)) },
                confirmButton = {
                    TextButton(onClick = {
                        importPackHelp = false
                        onRequest(PickerRequest(PickerMode.DIR, emptySet(), File("/storage"),
                            locale.str(R.string.lib_pack_import_pick),
                            onPicked = { dir ->
                                // 登记要读那个文件夹（还要把包自己的行指到它现在的位置）：不在主线程上做
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) { lib.importPack(dir) }
                                    actions.onToast(
                                        if (result.ok) locale.str(R.string.lib_pack_import_done, result.name.ifEmpty { result.titleId })
                                        else locale.str(importFailureText(result.failure))
                                    )
                                }
                            }))
                    }) { Text(locale.str(R.string.lib_pack_import_pick)) }
                },
                dismissButton = {
                    TextButton(onClick = { importPackHelp = false }) { Text(locale.str(R.string.common_cancel)) }
                },
            )
        }
        // 闪退的弹框：盖在最上面。三条路，从轻到重——重新构建、重新移植、反馈。
        crash?.let { report ->
            val entry = lib.games.firstOrNull { it.titleId.equals(report.titleId, ignoreCase = true) }
            val pack = entry?.pack
            CrashDialog(
                crash = report,
                canRebuild = pack != null,
                onRebuild = {
                    val p = pack ?: return@CrashDialog
                    onCrashHandled()
                    actions.onRunRebuild(p.pack, report.name, "")
                },
                onPortAgain = {
                    onCrashHandled()
                    val src = entry?.source
                    if (src != null) {
                        buildsViewModel.setTarget(src)
                        tab = Tab.BUILDS.ordinal
                    } else {
                        // 源文件不在了：请玩家重新选一个（和详情抽屉里的「构建」一样）
                        onRequest(PickerRequest(PickerMode.FILE, GAME_FILE_EXTENSIONS, File("/storage"),
                            locale.str(R.string.builds_choose_game_file),
                            onPicked = { f ->
                                buildsViewModel.setTarget(f)
                                tab = Tab.BUILDS.ordinal
                            }))
                    }
                },
                onReport = {
                    onCrashHandled()
                    openIssues(padCtx)
                },
                onClose = onCrashHandled,
            )
        }
    }
}

/** 导入没有成功的原因：数据层给的是代码，这里把它说成一句话 */
private fun importFailureText(code: String?): Int = when (code) {
    "not_a_folder" -> R.string.lib_pack_import_not_folder
    "no_manifest" -> R.string.lib_pack_import_no_manifest
    "bad_title_id" -> R.string.lib_pack_import_bad_id
    "no_romfs" -> R.string.lib_pack_import_no_romfs
    "already_imported" -> R.string.lib_pack_import_already
    else -> R.string.lib_pack_import_failed
}

/**
 * What the app is busy with, always in sight at the bottom: the port (a tap opens the builds page) and
 * the downloads of game files (a tap opens Discover) - one sheet, a line for each.
 */
@Composable
private fun ActivityBar(
    port: PortState,
    reading: Boolean,
    recomp: com.nx.android.domain.recomp.RecompBuild?,
    downloads: List<DownloadProgress>,
    downloadName: String,
    openBuilds: () -> Unit,
    openDownloads: () -> Unit,
) {
    val secs = elapsedSecs(port.startedAt)
    val layout = LocalWindowLayout.current
    GlassSheet(modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = if (layout.short) 4.dp else 8.dp)) {
        Column(Modifier.fillMaxWidth()) {
        recomp?.let { com.nx.android.feature.recomp.RecompLine(it, onClick = openBuilds) }
        if (port.running || reading) Column(
            Modifier
                .fillMaxWidth()
                .clickable { openBuilds() }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = NxPalette.Building,
                )
                if (port.running) {
                    Text(
                        GameIdentity.displayName(File(port.gameFile)),
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f), maxLines = 1,
                    )
                    Text(
                        stringResource(
                            R.string.app_stage_and_time,
                            port.stageOf, port.stages, secs / 60, secs % 60
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    // 正在读选中的游戏（移植器在看它是什么）：一句话，玩家知道还在忙
                    Text(
                        stringResource(R.string.builds_info_reading),
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f), maxLines = 1,
                    )
                }
            }
            if (port.running && port.stageStep.isNotEmpty()) {
                Text(
                    "${port.stageName} · ${port.stageStep}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                )
            }
            if (port.running) {
                LinearProgressIndicator(
                    progress = { port.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp),
                    color = NxPalette.Building,
                )
            }
        }
        if (downloads.isNotEmpty()) {
            val totals = downloads.filter { it.total > 0 }
            val fraction = if (totals.isEmpty()) null
            else (totals.sumOf { it.done }.toFloat() / totals.sumOf { it.total }.coerceAtLeast(1)).coerceIn(0f, 1f)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable { openDownloads() }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.Download, null, Modifier.size(18.dp), tint = NxPalette.Building)
                    Text(
                        downloadName,
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f), maxLines = 1,
                    )
                    Text(
                        stringResource(R.string.app_downloads_count, downloads.size) +
                            (fraction?.let { " · ${(it * 100).toInt()}%" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (fraction != null) {
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth().height(4.dp),
                        color = NxPalette.Building,
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(4.dp), color = NxPalette.Building)
                }
            }
        }
        }
    }
}
