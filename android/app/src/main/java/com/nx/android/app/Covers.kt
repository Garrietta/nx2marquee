package com.nx.android.app

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.nx.android.R
import com.nx.android.core.ui.components.CapsuleButton
import com.nx.android.core.ui.components.QuietButton
import com.nx.android.data.PrefsStore
import com.nx.android.data.StorageVolumes
import com.nx.android.domain.GAME_FILE_EXTENSIONS
import com.nx.android.domain.GameEntry
import com.nx.android.feature.drivers.DriverRoute
import com.nx.android.feature.environment.EnvBuildDialog
import com.nx.android.feature.environment.EnvChecklistDialog
import com.nx.android.feature.environment.EnvironmentCheckViewModel
import com.nx.android.feature.environment.GameProfilesDialog
import com.nx.android.feature.filepicker.FilePickerScreen
import com.nx.android.feature.filepicker.PickerMode
import com.nx.android.feature.filepicker.PickerRequest
import com.nx.android.feature.gamedetail.GameDetailRoute
import com.nx.android.feature.logs.LogOverlay
import com.nx.android.feature.onboarding.OnboardingViewModel
import com.nx.android.feature.switch2.EdgeCover
import com.nx.android.feature.updates.openIssues
import com.nx.android.feature.updates.openRepo
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What can lie over the whole app, one at a time: each closes, or makes way for the next. */
sealed interface Cover {
    data class Pick(val request: PickerRequest) : Cover
    data object Drivers : Cover
    data class BuildLog(val id: String) : Cover
    data object Environment : Cover
    data object Profiles : Cover
    data object ImportPack : Cover

    /** The app is free software: said once, after the first setup. */
    data object OpenSource : Cover
}

/** The one cover that is up. */
@Stable
class Covers {
    var up by mutableStateOf<Cover?>(null)
        private set

    val isEmpty: Boolean get() = up == null

    fun show(cover: Cover) {
        up = cover
    }

    fun pick(request: PickerRequest) = show(Cover.Pick(request))

    fun close() {
        up = null
    }
}

private val Scrim = Color.Black.copy(alpha = 0.6f)

/** Draws the cover that is up. The file picker and the log are the app's own pages; the rest are dialogs over a scrim. */
@Composable
internal fun CoverHost(covers: Covers, parts: AppParts, onboarding: OnboardingViewModel) {
    val ctx = LocalContext.current
    val locale = parts.locale
    val actions = parts.actions
    BackHandler(enabled = covers.up is Cover.Environment || covers.up is Cover.BuildLog) { covers.close() }
    when (val cover = covers.up) {
        null -> Unit
        is Cover.Pick -> PickCover(cover.request, covers, parts)
        Cover.Drivers -> EdgeCover(barTint = Scrim) { DriverRoute(onClose = { covers.close() }) }
        is Cover.BuildLog -> LogCover(cover.id, actions, onClose = { covers.close() })
        Cover.Environment -> {
            val checks: EnvironmentCheckViewModel = hiltViewModel()
            EdgeCover(barTint = Scrim) {
                EnvChecklistDialog(
                    viewModel = checks,
                    onboarding = onboarding,
                    portRunning = parts.port.running,
                    onPrepareEnv = { onboarding.unpack() },
                    onPickKeys = {
                        covers.pick(PickerRequest(PickerMode.FILE, emptySet(), null, locale.str(R.string.onb_choose_prod_keys), onPicked = { f -> actions.onSetKeys(f.path) }))
                    },
                    firmware = actions.firmware(),
                    onImportFirmware = {
                        covers.pick(PickerRequest(PickerMode.FILE, setOf("zip"), null, locale.str(R.string.fw_pick), onPicked = { f -> actions.onImportFirmware(f) }))
                    },
                    onImportProfiles = {
                        covers.pick(PickerRequest(PickerMode.FILE, setOf("zip"), null, locale.str(R.string.profiles_pick), onPicked = { f -> actions.onImportProfiles(f) }))
                    },
                    onProfilesUpdated = { ok -> if (ok) actions.onToast(locale.str(R.string.profiles_imported_toast, checks.checks.profilesCount)) },
                    onRunOnboarding = {
                        // the checklist first: it is drawn over the setup and would hide it
                        covers.close()
                        parts.onboarding.open()
                    },
                    onDismiss = { covers.close() },
                )
            }
        }
        Cover.Profiles -> ProfilesCover(covers, parts)
        Cover.ImportPack -> ImportPackDialog(covers, parts)
        Cover.OpenSource -> {
            fun done() {
                covers.close()
                parts.prefs.put(PrefsStore.OSS_NOTICE_SHOWN, true)
            }
            OpenSourceDialog(onClose = ::done, onRepo = { openRepo(ctx); done() })
        }
    }
    // the environment is being made again: nothing else works until it is, so nothing closes this one
    val build = parts.envBuild
    if (build.running || build.error.isNotEmpty()) EnvBuildDialog(progress = build.progress, error = build.error, onRetry = { build.retry() })
}

@Composable
private fun PickCover(request: PickerRequest, covers: Covers, parts: AppParts) {
    val ctx = LocalContext.current
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)),
    ) {
        if (parts.actions.storageOk()) {
            val volumes = remember(ctx, parts.locale.mode) { StorageVolumes.list(ctx, parts.locale) }
            FilePickerScreen(req = request, volumes = volumes, onPicked = { f -> covers.close(); request.onPicked(f) }, onCancel = { covers.close() })
            return@Box
        }
        // the app's own file list reads nothing without access to the storage: the way to give it
        BackHandler { covers.close() }
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
            Text(stringResource(R.string.app_storage_permission_needed), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.app_storage_permission_picker), style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Spacer(Modifier.weight(1f))
                QuietButton(stringResource(R.string.common_cancel), onClick = { covers.close() })
                CapsuleButton(stringResource(R.string.app_grant_permission), onClick = { covers.close(); parts.actions.onAskStorage() })
            }
        }
    }
}

/** The last part of a build's log, read when the cover opens; the rest as the player scrolls up to it. */
private data class LogStart(val text: String, val offset: Long, val length: Long)

private const val LOG_PART = 64 * 1024

@Composable
private fun LogCover(id: String, actions: AppActions, onClose: () -> Unit) {
    val page by produceState(LogStart("", 0, 0), id) {
        value = withContext(Dispatchers.IO) {
            val length = actions.buildLogLength(id)
            val offset = (length - LOG_PART).coerceAtLeast(0)
            LogStart(actions.readBuildLog(id, offset, LOG_PART), offset, length)
        }
    }
    EdgeCover(barTint = Scrim) {
        LogOverlay(
            onClose = onClose, text = page.text, title = actions.titleBuildLog(id), buildId = id, initialOffset = page.offset, initialLength = page.length,
            active = actions.isBuildActive(id), emptyText = actions.emptyBuildLogMessage(id),
            readRange = { offset, length -> actions.readBuildLog(id, offset, length) }, latestLength = { actions.buildLogLength(id) },
        )
    }
}

@Composable
private fun ProfilesCover(covers: Covers, parts: AppParts) {
    val checks: EnvironmentCheckViewModel = hiltViewModel()
    fun dismiss() {
        covers.close()
        checks.cancelPackageUpdate()
    }
    BackHandler { dismiss() }
    EdgeCover(barTint = Color.Black.copy(alpha = 0.5f)) {
        GameProfilesDialog(
            viewModel = checks,
            onLocalImport = {
                covers.pick(PickerRequest(PickerMode.FILE, setOf("zip"), null, parts.locale.str(R.string.profiles_pick), onPicked = { f -> parts.actions.onImportProfiles(f) }))
            },
            onUpdated = { ok -> if (ok) parts.actions.onToast(parts.locale.str(R.string.profiles_imported_toast, checks.checks.profilesCount)) },
            onDismiss = ::dismiss,
        )
    }
}

/** What importing another phone's data pack means, then the folder it is in. */
@Composable
private fun ImportPackDialog(covers: Covers, parts: AppParts) {
    // (the reading outlives this dialog: the folder is picked after it has closed)
    val scope = (LocalContext.current as? ComponentActivity)?.lifecycleScope
    val locale = parts.locale
    AlertDialog(
        onDismissRequest = { covers.close() },
        title = { Text(locale.str(R.string.lib_pack_import_title)) },
        text = { Text(locale.str(R.string.lib_pack_import_text)) },
        confirmButton = {
            TextButton(onClick = {
                covers.pick(
                    PickerRequest(PickerMode.DIR, emptySet(), File("/storage"), locale.str(R.string.lib_pack_import_pick), onPicked = { dir ->
                        scope?.launch {
                            val result = withContext(Dispatchers.IO) { parts.library.importPack(dir) }
                            parts.actions.onToast(
                                if (result.ok) locale.str(R.string.lib_pack_import_done, result.name.ifEmpty { result.titleId }) else locale.str(importFailureText(result.failure)),
                            )
                        }
                    }),
                )
            }) { Text(locale.str(R.string.lib_pack_import_pick)) }
        },
        dismissButton = { TextButton(onClick = { covers.close() }) { Text(locale.str(R.string.common_cancel)) } },
    )
}

/** Why a pack was not imported: the data layer says a code, this says it in words. */
private fun importFailureText(code: String?): Int = when (code) {
    "not_a_folder" -> R.string.lib_pack_import_not_folder
    "no_manifest" -> R.string.lib_pack_import_no_manifest
    "bad_title_id" -> R.string.lib_pack_import_bad_id
    "no_romfs" -> R.string.lib_pack_import_no_romfs
    "already_imported" -> R.string.lib_pack_import_already
    else -> R.string.lib_pack_import_failed
}

/** The app is free software (GPL-3.0-or-later) and its source is on GitHub: whoever paid for it was cheated. Said once. */
@Composable
private fun OpenSourceDialog(onClose: () -> Unit, onRepo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.oss_notice_title), fontWeight = FontWeight.Bold) },
        text = { Text(stringResource(R.string.oss_notice_body)) },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.oss_notice_ok), fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onRepo) { Text(stringResource(R.string.oss_notice_repo), color = MaterialTheme.colorScheme.onSurfaceVariant) } },
    )
}

/** The page of a Switch game nx2arm built: it slides in over everything, for every look. */
@Composable
internal fun BuiltGamePage(shell: Shell) {
    val lib = shell.parts.library
    val drivers by shell.parts.drivers.drivers.collectAsStateWithLifecycle()
    // what it draws while it slides out again
    val shown = remember { mutableStateOf<GameEntry?>(null) }
    LaunchedEffect(lib.selected) { if (lib.selected != null) shown.value = lib.selected }
    AnimatedVisibility(visible = lib.selected != null, enter = slideInHorizontally { it } + fadeIn(), exit = slideOutHorizontally { it } + fadeOut()) {
        val game = shown.value ?: return@AnimatedVisibility
        EdgeCover(barTint = Color(0xB30E0E0F)) {
            GameDetailRoute(
                lib, shell.parts.port, game, drivers, shell.parts.actions,
                onExportBuildCore = shell.parts.onExportBuildCore,
                onGoBuilds = { shell.build(lib.buildsTarget) },
                onRequest = { shell.covers.pick(it) },
                agentVisible = false,
                discover = shell.shop,
                onPortFile = { file -> lib.selected = null; shell.build(file) },
                onOpenDiscoverGame = { titleId -> lib.selected = null; shell.showInShop(titleId) },
                onClose = { lib.selected = null },
                navActive = shell.covers.isEmpty,
            )
        }
    }
}

/** A game nx2arm runs closed by itself: build its runtime again, port it again, or say so to its makers. */
@Composable
internal fun CrashCover(report: CrashReport, shell: Shell, onHandled: () -> Unit) {
    val ctx = LocalContext.current
    val parts = shell.parts
    val entry = parts.library.games.firstOrNull { it.titleId.equals(report.titleId, ignoreCase = true) }
    val pack = entry?.pack
    CrashDialog(
        crash = report,
        canRebuild = pack != null,
        onRebuild = {
            val p = pack ?: return@CrashDialog
            onHandled()
            parts.actions.onRunRebuild(p.pack, report.name, "")
        },
        onPortAgain = {
            onHandled()
            val src = entry?.source
            if (src != null) shell.build(src)
            // its file is not known any more: the player picks one
            else shell.covers.pick(PickerRequest(PickerMode.FILE, GAME_FILE_EXTENSIONS, File("/storage"), parts.locale.str(R.string.builds_choose_game_file), onPicked = { f -> shell.build(f) }))
        },
        onReport = { onHandled(); openIssues(ctx) },
        onClose = onHandled,
    )
}
