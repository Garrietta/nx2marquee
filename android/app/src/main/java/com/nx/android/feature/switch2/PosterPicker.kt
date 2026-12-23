package com.nx.android.feature.switch2

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HideImage
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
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
import com.nx.android.R
import com.nx.android.core.ui.components.CapsuleButton
import com.nx.android.core.ui.components.loadCover
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.theme.GlassSheet
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.data.catalog.PosterSearch
import com.nx.android.domain.catalog.PosterHit
import com.nx.android.domain.catalog.PosterShape
import com.nx.android.domain.catalog.WebImages
import com.nx.android.domain.catalog.GameItem
import com.nx.android.feature.games.GamesViewModel
import kotlinx.coroutines.launch

/**
 * A game's poster, picked by the player: a search field holding the game's name (any name can be typed
 * — an app's label is not always the game's), and the posters the Steam store and SteamGridDB have
 * for it, then the web's (portrait pictures of a poster's size, their size on the tile), each shown in
 * the card's own art window so what is picked is what the card will show. A tap fetches the poster,
 * fits it to the card and closes the picker; "Google Images" opens Google's results in the picker, where a tap picks a
 * picture ([GoogleImages]); "From photos" takes a picture from the phone the same way,
 * and "No poster" goes back to the cover the app makes.
 *
 * It springs up from the bottom over the dimmed home (a centred panel on the unfolded screen) and goes
 * the same way out. [item] is the game whose picker is open, null when none is.
 */
@Composable
fun PosterPicker(viewModel: GamesViewModel, item: GameItem?, onDismiss: () -> Unit) {
    val shown = rememberLatest(item)
    BackHandler(enabled = item != null, onBack = onDismiss)
    AnimatedVisibility(visible = item != null, enter = fadeIn(tween(160)), exit = fadeOut(tween(200))) {
        val game = shown ?: return@AnimatedVisibility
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
                            spring(dampingRatio = 0.86f, stiffness = 480f, visibilityThreshold = IntOffset.VisibilityThreshold)
                        ) { it / 3 },
                        exit = slideOutVertically(tween(180, easing = FastOutLinearInEasing)) { it / 3 },
                    )
                    .then(if (narrow) Modifier.fillMaxWidth() else Modifier.widthIn(max = 680.dp).fillMaxWidth(0.86f))
                    .fillMaxHeight(if (narrow) 0.9f else 0.88f)
                    .padding(horizontal = if (narrow) 8.dp else 0.dp, vertical = 8.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
                alpha = 0.98f,
            ) {
                PickerBody(viewModel, game, narrow, onDismiss)
            }
        }
    }
}

@Composable
private fun PickerBody(viewModel: GamesViewModel, game: GameItem, narrow: Boolean, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    // what is in the field, and the name last searched (the game's own when the picker opens)
    var term by rememberSaveable(game.key) { mutableStateOf(game.title) }
    var query by rememberSaveable(game.key) { mutableStateOf(game.title) }
    // Google Images has the picker's page (else the posters the services have)
    var google by rememberSaveable(game.key) { mutableStateOf(false) }
    var saving by remember(game.key) { mutableStateOf<PosterHit?>(null) }
    val result by produceState<PosterSearch?>(null, game.key, query) {
        value = null
        value = viewModel.searchPosters(game, query)
    }
    fun search() {
        focus.clearFocus()
        query = term.trim().ifEmpty { game.title }
    }
    fun done(ok: Boolean) {
        Toast.makeText(ctx, ctx.getString(if (ok) R.string.poster_set else R.string.poster_failed), Toast.LENGTH_SHORT).show()
        if (ok) onDismiss()
    }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { done(viewModel.usePosterFrom(game, uri)) }
    }

    Column(Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.poster_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    game.title, color = NxPalette.Brand, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            val closeLabel = stringResource(R.string.common_close)
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
                    .clickable(role = Role.Button, onClickLabel = closeLabel) { view.switchTap(); onDismiss() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Close, closeLabel, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onBackground)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = term,
                onValueChange = { term = it },
                label = { Text(stringResource(R.string.poster_search_hint)) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = if (term.isNotEmpty()) {
                    {
                        Icon(
                            Icons.Filled.Close, stringResource(R.string.poster_clear_name),
                            Modifier.clip(CircleShape).clickable { term = "" }.padding(6.dp),
                        )
                    }
                } else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search() }),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            CapsuleButton(stringResource(R.string.poster_search), { view.switchTap(); search() })
        }
        Spacer(Modifier.height(12.dp))
        if (google) {
            GoogleImages(
                query = query,
                saving = saving != null,
                onUse = { hit, whole ->
                    if (saving == null) {
                        view.switchTap()
                        saving = hit
                        scope.launch {
                            val ok = viewModel.usePoster(game, hit, whole)
                            saving = null
                            done(ok)
                        }
                    }
                },
                onBack = { google = false },
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { view.switchTap(); google = false }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.poster_google_back))
                }
            }
            return@Column
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            val r = result
            when {
                r == null -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = NxPalette.FocusCyan)
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.poster_searching), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                r.hits.isEmpty() -> Text(
                    if (r.reached) stringResource(R.string.poster_none_found, query) else stringResource(R.string.poster_offline),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
                )
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = if (narrow) 100.dp else 124.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(r.hits, key = { it.source + it.url }) { hit ->
                        PosterTile(
                            hit = hit,
                            thumb = r.thumbs[hit],
                            saving = saving == hit,
                            enabled = saving == null,
                        ) {
                            view.switchTap()
                            saving = hit
                            scope.launch {
                                val ok = viewModel.usePoster(game, hit)
                                saving = null
                                done(ok)
                            }
                        }
                    }
                }
            }
        }
        if (result?.steamGridReady == false) {
            Text(
                stringResource(R.string.poster_steamgrid_hint), fontSize = 12.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 6.dp),
            )
        }
        // Google Images, in the picker itself; a picture copied anywhere else can be pasted
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { view.switchTap(); focus.clearFocus(); google = true }) {
                Icon(Icons.Filled.Search, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.poster_google))
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = {
                view.switchTap()
                val clip = (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)?.primaryClip
                val item = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
                val uri = item?.uri
                val link = item?.text?.toString()?.let(com.nx.android.domain.catalog.WebImages::linkFrom)
                when {
                    uri != null -> scope.launch { done(viewModel.usePosterFrom(game, uri)) }
                    link != null -> scope.launch { done(viewModel.usePoster(game, PosterHit(link, link, game.title, "Link"))) }
                    else -> Toast.makeText(ctx, ctx.getString(R.string.poster_paste_empty), Toast.LENGTH_LONG).show()
                }
            }) {
                Icon(Icons.Filled.ContentPaste, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.poster_paste))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = {
                view.switchTap()
                photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) {
                Icon(Icons.Filled.PhotoLibrary, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.poster_from_photos))
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = {
                view.switchTap()
                viewModel.clearPoster(game)
                Toast.makeText(ctx, ctx.getString(R.string.poster_cleared), Toast.LENGTH_SHORT).show()
                onDismiss()
            }) {
                Icon(Icons.Filled.HideImage, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.poster_use_none))
            }
        }
    }
}

/** One poster: its picture in the card's art window, the service on it, the game's name under it. */
@Composable
private fun PosterTile(hit: PosterHit, thumb: String?, saving: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val image by produceState<ImageBitmap?>(null, thumb) { value = thumb?.let { loadCover(it, 360) } }
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(PosterShape.RATIO)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f))
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        ) {
            image?.let {
                Image(it, hit.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
            }
            val source = if (hit.source == WebImages.SOURCE) stringResource(R.string.poster_source_web) else hit.source
            Text(
                if (hit.width > 0 && hit.height > 0) "$source · ${hit.width}×${hit.height}" else source,
                color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
            if (saving) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(hit.name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onBackground)
    }
}
