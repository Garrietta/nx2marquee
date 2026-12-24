package com.nx.android.feature.recomp

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nx.android.R
import com.nx.android.core.ui.components.CapsuleButton
import com.nx.android.core.ui.components.Hint
import com.nx.android.core.ui.components.QuietButton
import com.nx.android.core.ui.components.Section
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.data.recomp.BuildQueue
import com.nx.android.data.recomp.BuildQueues
import com.nx.android.data.recomp.RecompAsk
import com.nx.android.data.recomp.RecompBuilds
import com.nx.android.data.recomp.RecompNeed
import com.nx.android.data.recomp.running
import com.nx.android.domain.recomp.RecompBuild
import com.nx.android.domain.recomp.RecompEngine
import com.nx.android.domain.recomp.RecompFix
import com.nx.android.domain.recomp.RecompRequest
import com.nx.android.domain.recomp.RecompState
import com.nx.android.feature.filepicker.PickerMode
import com.nx.android.feature.filepicker.PickerRequest

/** The step a build is in, as a player reads it. */
@Composable
internal fun stepWord(step: Int): String = stringResource(
    when (step) {
        0 -> R.string.recomp_step_import
        1 -> R.string.recomp_step_code
        2 -> R.string.recomp_step_find
        3 -> R.string.recomp_step_shaders
        4, 5 -> R.string.recomp_step_finish
        else -> R.string.recomp_step_start
    },
)

/** What kept a build from going on, as a player reads it: the 3DS engine's reasons in words of ours, the Switch engines' in their own. */
@Composable
private fun stoppedWord(build: RecompBuild): String = when {
    build.code == "cancelled" -> stringResource(R.string.recomp_you_stopped)
    build.engine == RecompEngine.N3DS -> when (build.code) {
        "stalled" -> stringResource(R.string.pocket_stop_stalled)
        "keys" -> stringResource(R.string.pocket_keys_needed)
        "space" -> Regex("needs (\\d+) GB").find(build.message)?.groupValues?.get(1)?.toIntOrNull()
            ?.let { stringResource(R.string.pocket_stop_space, it) } ?: stringResource(R.string.pocket_stop_space_plain)
        "update" -> stringResource(R.string.pocket_stop_update)
        "file" -> stringResource(R.string.pocket_stop_file)
        "gone" -> stringResource(R.string.pocket_stop_gone)
        "offline" -> stringResource(R.string.pocket_stop_offline)
        "phone" -> build.message
        else -> stringResource(R.string.pocket_stop_failed, build.message.ifBlank { stringResource(R.string.recomp_no_reason) })
    }
    // the engine's own sentence: it names the file or the version, which a word of ours could not
    else -> build.message.ifBlank { stringResource(R.string.recomp_no_reason) }
}

/** "42% · Making the shaders · about 12 min left" */
@Composable
internal fun progressWord(build: RecompBuild): String = listOfNotNull(
    "${build.percent}%",
    stepWord(build.step),
    build.minutesLeft?.let { stringResource(R.string.recomp_minutes_left, it) },
).joinToString(" · ")

/** A game's build on its own page: Build, the build as it goes, what to do when it stopped, or Play. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecompCard(recomp: RecompBuilds, titleId: String, request: RecompRequest?, onPorter: (() -> Unit)?) {
    val ctx = LocalContext.current
    val build = recomp.of(titleId)
    EngineCard {
        when {
            build != null -> BuildStatus(recomp, build, showName = false)
            recomp.isBuilt(titleId) -> {
                Title(stringResource(R.string.recomp_built))
                CapsuleButton(stringResource(R.string.port_play), { recomp.play(titleId) }, Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton({ runCatching { ctx.startActivity(recomp.enginePages()) } }) { Text(stringResource(R.string.recomp_engine_pages)) }
                    if (request != null) TextButton({ recomp.build(request) }) { Text(stringResource(R.string.recomp_rebuild)) }
                }
            }
            request != null -> {
                Title(stringResource(R.string.recomp_ready))
                Hint(filesWord(request) + " " + stringResource(R.string.recomp_ready_note))
                CapsuleButton(stringResource(R.string.recomp_build), { recomp.build(request) }, Modifier.fillMaxWidth())
                if (onPorter != null) TextButton(onPorter) { Text(stringResource(R.string.recomp_use_porter)) }
            }
            else -> {
                Title(stringResource(R.string.recomp_needs_file))
                Hint(stringResource(R.string.recomp_needs_file_note))
            }
        }
    }
}

/** What goes into the build: the base game, its update, its DLC. */
@Composable
private fun filesWord(request: RecompRequest): String = when {
    request.update != null && request.dlc.isNotEmpty() -> stringResource(R.string.recomp_files_all, request.dlc.size)
    request.update != null -> stringResource(R.string.recomp_files_update)
    request.dlc.isNotEmpty() -> stringResource(R.string.recomp_files_dlc, request.dlc.size)
    else -> stringResource(R.string.recomp_files_base)
}

/** The frame of an engine's part of a game's page. */
@Composable
internal fun EngineCard(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f), shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
internal fun Title(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)

/** One build of a queue: its progress and Stop, its place, or why it stopped and what helps. [onKeys] asks for the console's keys. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BuildStatus(queue: BuildQueue, build: RecompBuild, showName: Boolean, onKeys: (() -> Unit)? = null) {
    var confirm by remember(build.id) { mutableStateOf(false) }
    val title = when (build.state) {
        RecompState.RUNNING -> stringResource(R.string.recomp_building)
        RecompState.WAITING -> stringResource(R.string.recomp_waiting)
        RecompState.STOPPED -> stringResource(R.string.recomp_stopped)
        RecompState.READY -> stringResource(R.string.recomp_built)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showName) {
            Text(build.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
            Title(title)
        }
        when (build.state) {
            RecompState.RUNNING -> {
                Hint(progressWord(build))
                LinearProgressIndicator(
                    progress = { build.percent / 100f },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                    color = NxPalette.Building,
                )
                if (build.detail.isNotBlank()) Text(
                    build.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                QuietButton(stringResource(R.string.recomp_stop), { confirm = true }, Modifier.fillMaxWidth())
            }
            RecompState.WAITING -> {
                Hint(queue.waitsFor.ifEmpty { queue.running?.let { stringResource(R.string.recomp_waiting_behind, it.name) } ?: stringResource(R.string.recomp_waiting_soon) })
                QuietButton(stringResource(R.string.recomp_remove), { queue.cancel(build) }, Modifier.fillMaxWidth())
            }
            RecompState.STOPPED -> {
                if (showName) Text(title, style = MaterialTheme.typography.bodySmall, color = NxPalette.Danger)
                Text(stoppedWord(build), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (build.fix) {
                        RecompFix.ANYWAY -> CapsuleButton(stringResource(R.string.recomp_anyway), { queue.again(build) })
                        RecompFix.AGAIN -> CapsuleButton(stringResource(if (build.code == "cancelled" || build.code == "stalled") R.string.recomp_go_on else R.string.recomp_again), { queue.again(build) })
                        RecompFix.KEYS -> if (onKeys != null) CapsuleButton(stringResource(R.string.pocket_keys_choose), onKeys)
                        RecompFix.OTHER_FILE -> Unit
                    }
                    QuietButton(stringResource(R.string.recomp_dismiss), { queue.cancel(build) })
                }
            }
            RecompState.READY -> Unit
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.recomp_stop_title)) },
        text = { Text(stringResource(R.string.recomp_stop_text)) },
        confirmButton = { TextButton({ confirm = false; queue.cancel(build) }) { Text(stringResource(R.string.recomp_stop), color = NxPalette.Danger) } },
        dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.recomp_keep)) } },
    )
}

/** The builds page's part for the engines in the app: what builds, what waits and what stopped, a section for each console. Nothing when no queue holds anything. */
@Composable
fun RecompSection(queues: BuildQueues, onOpen: (RecompBuild) -> Unit) {
    for (queue in queues.all) {
        val rows = queue.builds.filter { it.state != RecompState.READY }.sortedBy { it.state }
        if (rows.isEmpty()) continue
        val title = when (queue) {
            queues.n3ds -> R.string.pocket_section
            queues.switch2 -> R.string.swap2card_section
            else -> R.string.recomp_section
        }
        Section(stringResource(title)) {
            for (build in rows) {
                val shape = RoundedCornerShape(12.dp)
                Column(
                    Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.04f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape).clickable { onOpen(build) }.padding(12.dp),
                ) { BuildStatus(queue, build, showName = true) }
            }
        }
    }
}

/** The activity bar's line for the running build. */
@Composable
fun RecompLine(build: RecompBuild, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = NxPalette.Building)
            Text(
                build.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Text("${build.percent}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LinearProgressIndicator(progress = { build.percent / 100f }, modifier = Modifier.fillMaxWidth().height(5.dp), color = NxPalette.Building)
    }
}

/** What a build needs first, each with its button; Build once it is all there. */
@Composable
fun RecompAskDialog(recomp: RecompBuilds, onRequest: (PickerRequest) -> Unit) {
    val ask = recomp.asking ?: return
    val pickKeys = stringResource(R.string.onb_choose_prod_keys)
    val pickFirmware = stringResource(R.string.fw_pick)
    AlertDialog(
        onDismissRequest = { recomp.dropAsk() },
        title = { Text(stringResource(R.string.recomp_ask_title, ask.name)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (RecompNeed.KEYS in ask.asked) Need(
                    ask, RecompNeed.KEYS, R.string.recomp_need_keys, R.string.recomp_need_keys_note, R.string.recomp_choose_file,
                ) { onRequest(PickerRequest(PickerMode.FILE, emptySet(), null, pickKeys, onPicked = { recomp.giveKeys(it) })) }
                if (RecompNeed.DOWNLOADS in ask.asked) Need(
                    ask, RecompNeed.DOWNLOADS, R.string.recomp_need_downloads, R.string.recomp_need_downloads_note, R.string.recomp_allow,
                ) { recomp.allowDownloads() }
                if (RecompNeed.FIRMWARE in ask.asked) Need(
                    ask, RecompNeed.FIRMWARE, R.string.recomp_need_firmware, R.string.recomp_need_firmware_note, R.string.recomp_choose_file,
                ) { onRequest(PickerRequest(PickerMode.FILE, setOf("zip"), null, pickFirmware, onPicked = { recomp.giveFirmware(it) })) }
                if (ask.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (ask.error.isNotEmpty()) Text(ask.error, style = MaterialTheme.typography.bodySmall, color = NxPalette.Danger)
            }
        },
        confirmButton = { TextButton({ recomp.buildAsked() }, enabled = ask.canBuild) { Text(stringResource(R.string.recomp_build), fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton({ recomp.dropAsk() }) { Text(stringResource(R.string.common_cancel)) } },
    )
}

@Composable
private fun Need(ask: RecompAsk, need: RecompNeed, title: Int, note: Int, action: Int, onClick: () -> Unit) {
    val done = need !in ask.needs
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(
            if (done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null,
            Modifier.padding(top = 2.dp).size(18.dp), tint = if (done) NxPalette.Ready else NxPalette.Unbuilt,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
            if (!done) {
                Text(stringResource(note), style = MaterialTheme.typography.bodySmall)
                QuietButton(stringResource(action), onClick, enabled = !ask.busy)
            }
        }
    }
}
