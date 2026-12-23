package com.nx.android.feature.settings

import com.nx.android.feature.games.GamesSettingsSection
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.discover.GameSourcesSection
import com.nx.android.feature.discover.PortSystemsSection
import com.nx.android.feature.discover.DiscoverViewModel
import com.nx.android.core.ui.layout.WidthClass
import com.nx.android.core.ui.layout.LocalWindowLayout
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.appstate.EnvBuildState
import com.nx.android.appstate.OnboardingState
import com.nx.android.feature.storage.StorageViewModel
import com.nx.android.feature.storage.StorageSection
import com.nx.android.agent.ui.AgentSettingsSection
import com.nx.android.agent.ui.AgentSettingsViewModel
import com.nx.android.feature.updates.UpdateViewModel
import com.nx.android.data.AppLocale
import com.nx.android.domain.drivers.Driver
import com.nx.android.domain.drivers.DriverRepository
import com.nx.android.app.AppActions
import com.nx.android.core.ui.LocalAppLocale
import com.nx.android.core.ui.components.ActionRow
import com.nx.android.core.ui.components.ChoiceRow
import com.nx.android.core.ui.components.CloseIcon
import com.nx.android.core.ui.components.FirmwareHint
import com.nx.android.core.ui.components.FirmwareRow
import com.nx.android.core.ui.components.Hint
import com.nx.android.core.ui.components.InfoRow
import com.nx.android.core.ui.components.NoteRow
import com.nx.android.feature.filepicker.PickerMode
import com.nx.android.feature.filepicker.PickerRequest
import com.nx.android.core.ui.components.QuietButton
import com.nx.android.core.ui.components.StatusDot
import com.nx.android.core.ui.components.SubtitleRow
import com.nx.android.core.ui.components.SwitchRow
import com.nx.android.core.ui.components.rememberPageScroll
import com.nx.android.core.ui.components.step
import com.nx.android.core.ui.failureText
import com.nx.android.core.ui.nav.NavKey
import com.nx.android.core.ui.nav.OnNavKey
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.core.ui.theme.SwitchThemeMode
import com.nx.android.domain.look.AppLook
import com.nx.android.feature.look.LookPicker
import com.nx.android.feature.updates.UpdateCheckRow
import com.nx.android.feature.updates.openRepo
import kotlinx.coroutines.launch
import java.io.File

/**
 * 设置页：左边一栏分区，右边一栏内容。
 *
 * 它是一整页，盖住顶栏与下面的页面（从顶栏的设置图标进来，关掉才回到底下的页面）。
 * 分区固定五个（见 [SettingsSection]），顺序不变，内容按分区给。左栏选中的那一个在右边
 * 展开，右边自己滚；分区换了，右边的滚动位置回到顶上。
 *
 * 设置的内容还是原来那些：环境的状态与准备/重置、prod.keys 的路径、Vulkan 驱动（装/删/
 * 下载/导入）、版本与检查更新、界面语言、重跑引导。每一项占一行
 * （见 `ui/components/SettingsRows.kt` 的行）。日志不在这里：构建那一次的在构建页该次任务
 * 的详情里，游戏的在游戏详情抽屉的「分享日志」里。存储占用是第五个分区（见
 * `ui/settings/StorageSection.kt`）：它只报数字。
 *
 * 分区是外面给的状态（[section] 与 [onSelectSection]）：关掉这一页再打开，玩家上次看的
 * 那一区还在；从别处带着一个分区进来也可以。
 *
 * 驱动下载页盖住整屏，它在更上面组合（App.kt），所以这个页面只请它。
 */
enum class SettingsSection(@StringRes val title: Int) {
    // nx2marquee: how the app looks (feature/look), its theme and the home's tiles
    LOOK(R.string.set_section_look),
    ENVIRONMENT(R.string.env_section),
    // nx2marquee: the Games tab's ROMs, Android games, emulators and art services (feature/games)
    GAMES(R.string.set_section_games),
    // where the player's game files are (feature/discover): the Discover page, the library's shelf and the
    // builds page read them
    SOURCES(R.string.set_section_sources),
    // which systems the Ports page shows (feature/discover/PortSystemsSection.kt)
    PORTS(R.string.set_section_ports),
    STORAGE(R.string.set_section_storage),
    DRIVERS(R.string.driver_section),
    BUILD_CORES(R.string.set_section_build_cores),
    AGENT(R.string.set_section_agent),
    ABOUT(R.string.set_section_about),
}

@Composable
fun SettingsScreen(ob: OnboardingState, build: EnvBuildState, drivers: List<Driver>, driverRepository: DriverRepository, update: UpdateViewModel,
                   storageViewModel: StorageViewModel, agentViewModel: AgentSettingsViewModel,
                   actions: AppActions, onRequest: (PickerRequest) -> Unit,
                   onDrivers: () -> Unit,
                   section: SettingsSection, onSelectSection: (SettingsSection) -> Unit,
                   onClose: () -> Unit, onOpenCommunity: () -> Unit = {}, navActive: Boolean = false,
                   discover: DiscoverViewModel? = null,
                   games: GamesViewModel? = null,
                   themeMode: SwitchThemeMode = SwitchThemeMode.AUTO,
                   onThemeMode: (SwitchThemeMode) -> Unit = {},
                   tileStyle: String = "box",
                   focusStyle: String = "switch2",
                   onFocusStyle: (String) -> Unit = {},
                   onTileStyle: (String) -> Unit = {},
                   look: AppLook = AppLook.SWITCH2,
                   onLook: (AppLook) -> Unit = {}) {
    val scroll = rememberPageScroll()
    LaunchedEffect(section) { scroll.scrollTo(0) }
    BackHandler { onClose() }
    // 手柄的返回键：跟系统的返回键一条路（这一页只做「能关掉」）
    OnNavKey(enabled = navActive) { key ->
        if (key == NavKey.Back) onClose()
    }

    val layout = LocalWindowLayout.current
    // 它是一页，不是一个浮在上面的东西：整块盖住，连边框圆角都不留
    Box(Modifier.fillMaxSize().then(if (look == AppLook.SWITCH2) Modifier.background(NxPalette.Surface) else Modifier)) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = if (layout.widthClass == WidthClass.COMPACT) 14.dp else 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // the page's head, as the Switch 2's System Settings has it: a gear, the name, a line under them
            // (the Shelf look's header and the Handheld one's page head carry the name already)
            if (look != AppLook.SHELF && look != AppLook.HANDHELD) Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Icon(
                        androidx.compose.material.icons.Icons.Outlined.Settings, null,
                        Modifier.size(26.dp), tint = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        stringResource(R.string.app_tab_settings),
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp),
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    CloseIcon(onClose)
                }
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.25f))
            }
            // the sections the page has (Game sources only where the Discover page's state is at hand)
            val sections = SettingsSection.entries.filter {
                (it != SettingsSection.SOURCES && it != SettingsSection.PORTS) || discover != null
            }
            val content = @Composable { modifier: Modifier ->
                Column(
                    modifier.verticalScroll(scroll),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    when (section) {
                        SettingsSection.ENVIRONMENT -> EnvironmentSection(ob, build, actions, onRequest)
                        SettingsSection.SOURCES -> discover?.let { GameSourcesSection(it, onRequest, romm = games?.romm) }
                        SettingsSection.PORTS -> discover?.let { PortSystemsSection(it) }
                        SettingsSection.GAMES -> games?.let { GamesSettingsSection(it, onRequest) }
                        SettingsSection.STORAGE -> StorageSection(storageViewModel)
                        SettingsSection.BUILD_CORES -> BuildCoresSection(onOpenCommunity = onOpenCommunity)
                        SettingsSection.DRIVERS -> DriversSection(drivers, driverRepository, actions, onRequest, onDrivers)
                        SettingsSection.AGENT -> AgentSettingsSection(agentViewModel)
                        SettingsSection.ABOUT -> AboutSection(ob, update, actions)
                        SettingsSection.LOOK -> LookSection(look, onLook, themeMode, onThemeMode, tileStyle, onTileStyle, focusStyle, onFocusStyle)
                    }
                }
            }
            if (layout.widthClass == WidthClass.COMPACT) {
                // A narrow window (the cover screen held upright): the sections become a row of tabs that
                // scrolls sideways above the content (the chosen one blue, underlined), which then has the whole width
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    sections.forEach { s ->
                        SectionTab(stringResource(s.title), s == section) { onSelectSection(s) }
                    }
                }
                content(Modifier.fillMaxWidth().weight(1f))
            } else {
                Row(Modifier.fillMaxSize()) {
                    // the sections down the left, the Switch 2's way: a line between them, the chosen one blue
                    // with a bar at its edge
                    Column(Modifier.width(190.dp).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        sections.forEachIndexed { i, s ->
                            RailItem(stringResource(s.title), s == section, Modifier.fillMaxWidth()) { onSelectSection(s) }
                            if (i < sections.lastIndex) {
                                HorizontalDivider(
                                    Modifier.padding(start = 14.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                            }
                        }
                    }
                    Box(Modifier.fillMaxHeight().width(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    Spacer(Modifier.width(24.dp))
                    // a tablet's width is not stretched across: the rows keep a reading width
                    content(Modifier.weight(1f).widthIn(max = layout.readingWidth).fillMaxHeight())
                }
            }
        }
    }
}

/** A section in the left column: its name; the chosen one in the settings blue with a bar at its left edge. */
@Composable
private fun RailItem(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(IntrinsicSize.Min).clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(4.dp).fillMaxHeight().padding(vertical = 8.dp)
                .background(if (selected) NxPalette.Accent else Color.Transparent, RoundedCornerShape(2.dp)),
        )
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
            color = if (selected) NxPalette.Accent else MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
        )
    }
}

/** A section on the narrow window's row: its name; the chosen one in the settings blue, underlined. */
@Composable
private fun SectionTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.width(IntrinsicSize.Max).clip(RoundedCornerShape(8.dp)).clickable { onClick() }.padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) NxPalette.Accent else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Spacer(Modifier.height(5.dp))
        Box(
            Modifier.fillMaxWidth().height(3.dp)
                .background(if (selected) NxPalette.Accent else Color.Transparent, RoundedCornerShape(2.dp)),
        )
    }
}

/**
 * 环境：移植环境的状态、准备与重置、prod.keys 的路径。
 *
 * 环境检查的入口是顶栏的胶囊（另有一处），这一行是设置页里改路径的地方。
 */
@Composable
private fun EnvironmentSection(ob: OnboardingState, build: EnvBuildState, actions: AppActions, onRequest: (PickerRequest) -> Unit) {
    val locale = LocalAppLocale.current

    InfoRow(
        title = stringResource(R.string.env_check_env),
        note = when {
            build.running -> stringResource(R.string.onb_building, build.progress)
            ob.envReady -> if (ob.lastCheck.isEmpty()) stringResource(R.string.env_ready)
                           else stringResource(R.string.env_ready_detail, ob.lastCheck)
            else -> stringResource(R.string.env_not_ready)
        },
        leading = {
            if (build.running) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = NxPalette.Cream)
            } else {
                StatusDot(if (ob.envReady) NxPalette.Ready else NxPalette.Danger)
            }
        },
    )
    ActionRow(
        title = stringResource(R.string.onb_prepare_env),
        label = stringResource(R.string.common_prepare),
        enabled = !build.running,
    ) { ob.unpack() }
    KeysRow(actions, onRequest)
    // 固件：整机级的一份（可选）。导入 zip 解到 App 的私有目录，移植时统一带给移植器
    FirmwareRow(
        imported = actions.firmware(),
        onImport = {
            onRequest(PickerRequest(PickerMode.FILE, setOf("zip"), null, locale.str(R.string.fw_pick),
                onPicked = { f -> actions.onImportFirmware(f) }))
        },
        onClear = { actions.onClearFirmware() },
    )
    FirmwareHint()
}

/** prod.keys 的路径行：状态点 + 路径 + 修改 */
@Composable
private fun KeysRow(actions: AppActions, onRequest: (PickerRequest) -> Unit) {
    val locale = LocalAppLocale.current
    val keys = actions.keys()
    InfoRow(
        title = "prod.keys",
        value = keys.ifEmpty { stringResource(R.string.set_keys_not_set) },
        leading = { StatusDot(if (keys.isNotBlank() && File(keys).isFile()) NxPalette.Ready else NxPalette.Danger, 8.dp) },
        trailing = {
            QuietButton(stringResource(R.string.common_modify), onClick = {
                onRequest(PickerRequest(PickerMode.FILE, emptySet(), null, locale.str(R.string.onb_choose_prod_keys),
                    onPicked = { f -> actions.onSetKeys(f.path) }))
            })
        },
    )
}

/**
 * Vulkan 驱动：设备级的驱动在这里装、删、下载。游戏用哪一个驱动是每个游戏自己的事，在库页的
 * 抽屉里选（那里写的是数据包的 env.txt）。
 */
@Composable
private fun DriversSection(drivers: List<Driver>, repository: DriverRepository, actions: AppActions, onRequest: (PickerRequest) -> Unit,
                           onDrivers: () -> Unit) {
    val locale = LocalAppLocale.current
    val scope = rememberCoroutineScope()

    // 装好的驱动。App 自带的那一个也在这里：它是 App 的一部分，没有「装上」这一步，也删不掉
    for (d in drivers) {
        InfoRow(
            title = d.label,
            note = listOfNotNull(d.vendor.takeIf { it.isNotEmpty() }, d.library.name).joinToString(" · "),
            leading = { StatusDot(NxPalette.Ready) },
            trailing = {
                if (d.shipped) {
                    Hint(stringResource(R.string.driver_builtin), size = 11.sp)
                } else {
                    QuietButton(stringResource(R.string.common_delete), {
                        scope.launch {
                            if (repository.remove(d.id)) actions.onToast(locale.str(R.string.driver_deleted, d.name))
                            else actions.onToast(locale.str(R.string.driver_delete_failed))
                        }
                    })
                }
            },
        )
    }
    ActionRow(title = stringResource(R.string.driver_download_action), label = stringResource(R.string.common_download)) {
        onDrivers()
    }
    ActionRow(title = stringResource(R.string.driver_import_from_file), label = stringResource(R.string.common_import)) {
        onRequest(PickerRequest(PickerMode.FILE, setOf("zip", "so"), null, locale.str(R.string.driver_choose), onPicked = { f ->
            scope.launch {
                val r = repository.install(f)
                r.fold(
                    onSuccess = { actions.onToast(locale.str(R.string.driver_installed, it.label)) },
                    onFailure = { actions.onToast(locale.str(R.string.lib_import_failed, failureText(locale, it))) },
                )
            }
        }))
    }
    NoteRow(stringResource(R.string.driver_installed_hint))
}


/**
 * 关于：版本号（点一下去 GitHub 仓库）、检查更新、界面的语言、重跑引导。
 *
 * 语言是 App 自己的语言，跟游戏自己的语言是两件事：游戏的语言在库页的抽屉里，一个游戏一个。
 */
@Composable
private fun AboutSection(
    ob: OnboardingState, update: UpdateViewModel, actions: AppActions,
) {
    val ctx = LocalContext.current
    val locale = LocalAppLocale.current
    // 文件管理器能不能看见 App 的私有目录（运行时、存档、日志）。这一份跟着设置走。
    var fileProviderOn by remember { mutableStateOf(actions.fileProvider()) }

    // 版本号点一下去 GitHub 仓库
    InfoRow(title = stringResource(R.string.set_version), value = actions.version(), onClick = { openRepo(ctx) })
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    // 有没有新版本：玩家自己查一次，结果当场摆出来
    UpdateCheckRow(update)
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    // 界面语言：玩家选的那个，没选就是跟随系统。换了立刻生效（整棵树读的资源换一份）
    val modes = AppLocale.Mode.entries.toList()
    ChoiceRow(
        title = stringResource(R.string.set_language_title),
        value = languageLabel(locale.mode),
        note = stringResource(R.string.set_language_note),
        onPrev = { locale.pick(step(modes, locale.mode, -1)) },
        onNext = { locale.pick(step(modes, locale.mode, +1)) },
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    // 私有目录交给文件管理器：系统文档提供器把 App 的目录挂成一个根，玩家能在文件管理器里
    // 看见运行时、存档、日志，也能自己改。关掉它，那一个根就消失。
    SwitchRow(
        title = stringResource(R.string.set_file_provider_title),
        checked = fileProviderOn,
        note = stringResource(R.string.set_file_provider_note),
        onChange = { on ->
            actions.onSetFileProvider(on)
            fileProviderOn = on
        },
    )
    ActionRow(
        title = stringResource(R.string.set_rerun_onboarding),
        label = stringResource(R.string.set_run_onboarding),
        note = stringResource(R.string.set_rerun_onboarding_hint),
    ) { ob.open() }
}

/**
 * Look: the three looks as small pictures, a tap switches the whole app at once. The theme, the tiles and the focus
 * ring are the Switch 2 look's own, so they show while it is on; the others bring their own colours.
 */
@Composable
private fun LookSection(
    look: AppLook, onLook: (AppLook) -> Unit,
    themeMode: SwitchThemeMode, onThemeMode: (SwitchThemeMode) -> Unit,
    tileStyle: String, onTileStyle: (String) -> Unit,
    focusStyle: String, onFocusStyle: (String) -> Unit,
) {
    LookPicker(look, onLook)
    if (look != AppLook.SWITCH2 && look != AppLook.HANDHELD) return
    Spacer(Modifier.height(10.dp))
    // 主题：Basic White 或 Basic Black，整个 App 都跟着变（Switch 主页的那两套）
    val themeModes = SwitchThemeMode.entries.toList()
    ChoiceRow(
        title = stringResource(R.string.set_theme_title),
        value = themeLabel(themeMode),
        note = stringResource(R.string.set_theme_note),
        onPrev = { onThemeMode(step(themeModes, themeMode, -1)) },
        onNext = { onThemeMode(step(themeModes, themeMode, +1)) },
    )
    if (look != AppLook.SWITCH2) return
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    // nx2marquee: the home's game tiles, upright game boxes or squircle icons
    val tileStyles = listOf("box", "icon")
    ChoiceRow(
        title = stringResource(R.string.set_tiles_title),
        value = stringResource(if (tileStyle == "icon") R.string.set_tiles_icon else R.string.set_tiles_box),
        note = stringResource(R.string.set_tiles_note),
        onPrev = { onTileStyle(step(tileStyles, tileStyle, -1)) },
        onNext = { onTileStyle(step(tileStyles, tileStyle, +1)) },
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    // the home's focus ring: the Switch 2's colour sweep, or the red halo
    val focusStyles = listOf("switch2", "red")
    ChoiceRow(
        title = stringResource(R.string.set_focus_title),
        value = stringResource(if (focusStyle == "red") R.string.set_focus_red else R.string.set_focus_sweep),
        onPrev = { onFocusStyle(step(focusStyles, focusStyle, -1)) },
        onNext = { onFocusStyle(step(focusStyles, focusStyle, +1)) },
    )
}

/** 语言那一行中间的值：当前是哪一档 */
@Composable
private fun languageLabel(mode: AppLocale.Mode): String = when (mode) {
    AppLocale.Mode.SYSTEM -> stringResource(R.string.set_language_system)
    AppLocale.Mode.ZH -> stringResource(R.string.set_language_zh)
    AppLocale.Mode.EN -> stringResource(R.string.set_language_en)
}

/** 主题那一行中间的值：当前是哪一套 */
@Composable
private fun themeLabel(mode: SwitchThemeMode): String = when (mode) {
    SwitchThemeMode.AUTO -> stringResource(R.string.set_theme_auto)
    SwitchThemeMode.WHITE -> stringResource(R.string.set_theme_white)
    SwitchThemeMode.BLACK -> stringResource(R.string.set_theme_black)
}
