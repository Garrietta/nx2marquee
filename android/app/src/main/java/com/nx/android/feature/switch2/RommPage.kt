package com.nx.android.feature.switch2

import android.text.format.DateUtils
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.domain.discover.SwitchTitles
import com.nx.android.R
import com.nx.android.core.ui.components.CapsuleButton
import com.nx.android.core.ui.components.loadCover
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.theme.GlassSheet
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.data.catalog.RommError
import com.nx.android.data.discover.DownloadResult
import com.nx.android.domain.catalog.GameSystems
import com.nx.android.domain.catalog.RomFile
import com.nx.android.domain.catalog.RommGame
import com.nx.android.domain.catalog.RommMatch
import com.nx.android.domain.catalog.GameItem
import com.nx.android.feature.games.GamesViewModel

/** The game case's shape on the page's tiles: the same 104 x 170 box and red banner as the home's. */
private const val TILE_RATIO = 104f / 170f

/**
 * The player's RomM library: every game on their RomM server, by platform, with a search; each one
 * the same upright case as the home's, its cover from the server, and its state on the case — on the
 * phone (a tap plays it), downloading (its progress; a long press stops it), or a download button (a
 * tap downloads it into ROMs/<system>/, where it joins the home). Sync reads the server's list again.
 *
 * It springs up over the dimmed home like the other sheets (a centred panel on the unfolded screen).
 * Without a server set up it says where to add one.
 */
@Composable
fun RommPage(
    viewModel: GamesViewModel,
    open: Boolean,
    onDismiss: () -> Unit,
    onPlay: (GameItem) -> Unit,
    onOpenSources: () -> Unit,
) {
    BackHandler(enabled = open, onBack = onDismiss)
    AnimatedVisibility(visible = open, enter = fadeIn(tween(160)), exit = fadeOut(tween(200))) {
        val layout = LocalWindowLayout.current
        val narrow = layout.fullWidthSheets
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding(),
            contentAlignment = if (narrow) Alignment.BottomCenter else Alignment.Center,
        ) {
            GlassSheet(
                Modifier
                    .animateEnterExit(
                        enter = slideInVertically(
                            spring(dampingRatio = 0.86f, stiffness = 480f, visibilityThreshold = IntOffset.VisibilityThreshold),
                        ) { it / 3 },
                        exit = slideOutVertically(tween(180, easing = FastOutLinearInEasing)) { it / 3 },
                    )
                    .then(if (narrow) Modifier.fillMaxWidth() else Modifier.widthIn(max = 980.dp).fillMaxWidth(0.92f))
                    .fillMaxHeight(if (narrow) 0.94f else 0.92f)
                    .padding(horizontal = if (narrow) 6.dp else 0.dp, vertical = 6.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
                alpha = 0.98f,
            ) {
                RommBody(viewModel, narrow, onDismiss, onPlay, onOpenSources)
            }
        }
    }
}

@Composable
private fun RommBody(
    viewModel: GamesViewModel,
    narrow: Boolean,
    onDismiss: () -> Unit,
    onPlay: (GameItem) -> Unit,
    onOpenSources: () -> Unit,
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val focus = LocalFocusManager.current
    val romm = viewModel.romm
    val downloads = viewModel.downloads
    var query by rememberSaveable { mutableStateOf("") }
    var platform by rememberSaveable { mutableStateOf("") }

    // a finished download says how it went
    LaunchedEffect(downloads.resultSeq) {
        val ended = downloads.lastResult ?: return@LaunchedEffect
        if (!ended.key.startsWith("romm:")) return@LaunchedEffect
        when (val r = ended.result) {
            is DownloadResult.Done -> Toast.makeText(ctx, ctx.getString(R.string.romm_downloaded, ended.name), Toast.LENGTH_SHORT).show()
            is DownloadResult.Failed -> Toast.makeText(ctx, ctx.getString(R.string.romm_download_failed, ended.name, r.reason), Toast.LENGTH_LONG).show()
            DownloadResult.Cancelled -> {}
        }
    }
    // the page opens on the kept list at once; then the server is asked whether it is there (a list older than a
    // day is read again when it is, the covers not kept yet are fetched)
    LaunchedEffect(romm.ready) {
        if (romm.ready) romm.check()
    }
    val offline = romm.reachable == false

    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp)) {
        // the title, the server and the list's age; Sync and Close
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.romm_library), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                val line = when {
                    romm.origin.isBlank() -> null
                    romm.syncing != null -> stringResource(R.string.romm_syncing, romm.syncing ?: 0)
                    offline -> stringResource(
                        R.string.romm_offline_summary,
                        romm.games.size,
                        if (romm.syncedAt > 0) DateUtils.getRelativeTimeSpanString(romm.syncedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString() else "—",
                    )
                    romm.syncedAt > 0 -> stringResource(
                        R.string.romm_summary,
                        romm.origin.substringAfter("://"),
                        romm.games.size,
                        DateUtils.getRelativeTimeSpanString(romm.syncedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(),
                    )
                    else -> romm.origin.substringAfter("://")
                }
                if (line != null) {
                    Text(line, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (romm.ready) {
                RoundButton(Icons.Filled.Refresh, stringResource(R.string.romm_sync), busy = romm.syncing != null) {
                    view.switchTap()
                    romm.sync()
                }
                Spacer(Modifier.width(8.dp))
            }
            RoundButton(Icons.Filled.Close, stringResource(R.string.common_close)) { view.switchTap(); onDismiss() }
        }

        if (romm.origin.isBlank()) {
            Column(
                Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Filled.CloudDownload, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.romm_not_set), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                CapsuleButton(stringResource(R.string.romm_open_settings), { onOpenSources() })
            }
            return@Column
        }

        // away from the server the kept list is the page: no error line for that, the summary says it
        romm.error?.takeIf { !(offline && it == RommError.UNREACHABLE) }?.let { e ->
            Text(
                errorText(e), fontSize = 12.sp, color = NxPalette.SwitchRed,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.romm_search)) },
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = if (query.isNotEmpty()) {
                { Icon(Icons.Filled.Close, stringResource(R.string.poster_clear_name), Modifier.clip(CircleShape).clickable { query = "" }.padding(6.dp)) }
            } else null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            modifier = Modifier.fillMaxWidth(),
        )

        // the platforms the server has, most games first
        val platforms = remember(romm.games) {
            romm.games.groupingBy { it.platformName.ifBlank { it.platformSlug } }.eachCount()
                .entries.sortedByDescending { it.value }.map { it.key to it.value }
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Chip(stringResource(R.string.romm_all, romm.games.size), platform.isEmpty()) { platform = "" } }
            items(platforms, key = { it.first }) { (name, count) ->
                Chip("$name $count", platform == name) { platform = if (platform == name) "" else name }
            }
        }
        Spacer(Modifier.height(10.dp))

        val index = remember(viewModel.roms.roms) { RommMatch.index(viewModel.roms.roms) }
        val shown = remember(romm.games, query, platform) {
            val q = query.trim()
            romm.games.filter { g ->
                (platform.isEmpty() || g.platformName.ifBlank { g.platformSlug } == platform) &&
                    (q.isEmpty() || SwitchTitles.found(g.name, q) || g.fileName.contains(q, ignoreCase = true))
            }
        }
        if (shown.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    if (romm.syncing != null) stringResource(R.string.romm_syncing, romm.syncing ?: 0) else stringResource(R.string.romm_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = if (narrow) 104.dp else 128.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                items(shown, key = { it.id }) { game ->
                    val local = romm.localOf(game, index)
                    val progress = downloads.progressOf(romm.keyOf(game))
                    RommTile(
                        viewModel = viewModel,
                        game = game,
                        local = local,
                        progress = progress?.fraction,
                        busy = progress != null,
                        offline = offline,
                        onTap = {
                            view.switchTap()
                            when {
                                local != null -> onPlay(viewModel.items.firstOrNull { it.key == "rom:${local.path}" } ?: GameItem.Rom(local))
                                progress != null -> {}
                                game.systemId == null -> Toast.makeText(ctx, ctx.getString(R.string.romm_unsupported), Toast.LENGTH_SHORT).show()
                                offline -> Toast.makeText(ctx, ctx.getString(R.string.romm_offline_download), Toast.LENGTH_SHORT).show()
                                else -> romm.download(game)
                            }
                        },
                        onLongTap = { if (progress != null) romm.cancel(game) },
                    )
                }
            }
        }
    }
}

/** One game: its case (cover, banner, state) and its name and platform under it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RommTile(
    viewModel: GamesViewModel,
    game: RommGame,
    local: RomFile?,
    progress: Float?,
    busy: Boolean,
    offline: Boolean,
    onTap: () -> Unit,
    onLongTap: () -> Unit,
) {
    val ctx = LocalContext.current
    val romm = viewModel.romm
    val image by produceState<ImageBitmap?>(null, game.id, game.coverSmall) {
        value = romm.cover(game)?.let { loadCover(it, 360) }
    }
    val supported = game.systemId != null
    val label = when {
        local != null -> stringResource(R.string.games_play)
        busy -> stringResource(R.string.common_cancel)
        else -> stringResource(R.string.romm_download)
    }
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(TILE_RATIO)
                .clip(RoundedCornerShape(6.dp))
                .background(NxPalette.Surface)
                .combinedClickable(
                    role = Role.Button, onClickLabel = label,
                    onLongClick = onLongTap, onClick = onTap,
                ),
        ) {
            val banner = 0.045f
            image?.let {
                Image(
                    it, game.name,
                    Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop, filterQuality = FilterQuality.High,
                    alpha = if (supported) 1f else 0.45f,
                )
            } ?: Column(
                Modifier.fillMaxSize().padding(10.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    game.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center,
                    maxLines = 4, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onBackground,
                )
            }
            // the case's red banner along the top
            Box(Modifier.fillMaxWidth().fillMaxHeight(banner).background(NxPalette.SwitchRed))
            // the game's state, in the case's corner
            Box(Modifier.align(Alignment.BottomEnd).padding(6.dp)) {
                when {
                    local != null -> Icon(
                        Icons.Filled.CheckCircle, stringResource(R.string.romm_on_phone),
                        Modifier.size(26.dp).clip(CircleShape).background(Color.White), tint = Color(0xFF2EAD5B),
                    )
                    busy -> Box(Modifier.size(30.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                        if (progress != null) {
                            CircularProgressIndicator(progress = { progress }, Modifier.size(24.dp), color = NxPalette.FocusCyan, strokeWidth = 3.dp)
                        } else {
                            CircularProgressIndicator(Modifier.size(24.dp), color = NxPalette.FocusCyan, strokeWidth = 3.dp)
                        }
                    }
                    // away from the server: the download greyed out
                    supported -> Box(
                        Modifier.size(30.dp).clip(CircleShape)
                            .background(if (offline) Color(0xFF8E8E93).copy(alpha = 0.55f) else NxPalette.Cream),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (offline) Icons.Filled.CloudOff else Icons.Filled.CloudDownload,
                            stringResource(if (offline) R.string.romm_offline_download else R.string.romm_download),
                            Modifier.size(18.dp),
                            tint = if (offline) Color.White.copy(alpha = 0.85f) else NxPalette.OnCream,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            game.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            lineHeight = 15.sp, color = MaterialTheme.colorScheme.onBackground,
        )
        val system = game.systemId?.let { GameSystems.byId(it)?.name } ?: game.platformName
        val size = if (game.size > 0) " · " + Formatter.formatShortFileSize(ctx, game.size) else ""
        Text(
            if (supported) system + size else stringResource(R.string.romm_unsupported),
            fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, busy: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
            .clickable(enabled = !busy, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = NxPalette.FocusCyan, strokeWidth = 2.5.dp)
        else Icon(icon, label, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        fontSize = 13.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        color = if (selected) NxPalette.OnCream else MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) NxPalette.Cream else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.07f))
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun errorText(e: RommError): String = stringResource(
    when (e) {
        RommError.UNREACHABLE -> R.string.romm_err_unreachable
        RommError.SIGN_IN -> R.string.romm_err_sign_in
        RommError.CODE -> R.string.romm_err_code
        RommError.TOKEN -> R.string.romm_err_token
        RommError.TOO_MANY -> R.string.romm_err_too_many
        RommError.SERVER -> R.string.romm_err_server
    },
)

/** The words for a RomM failure, for the settings block too. */
@Composable
fun rommErrorText(e: RommError): String = errorText(e)
