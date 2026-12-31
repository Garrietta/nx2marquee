package com.nx.android.feature.switch2

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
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
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import com.nx.android.domain.catalog.WebImages
import com.nx.android.domain.catalog.GameItem
import com.nx.android.feature.games.ArtKind
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.look.WholePicture
import com.nx.android.feature.look.mediaOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A game's art, picked by the player: the picture on its icon (Spotlight and Switch 2), or the one on its box (the Shelf). They are kept
 * apart; the look that is on says which one the picker opens for, and the switch at its top goes to the other. Either is searched for by the
 * game's name (any name can be typed: an app's label is not always the game's), found in Google Images inside the picker, pasted, or taken
 * from the phone's photos ([IconBody], [PosterBody]).
 *
 * It springs up from the bottom over the dimmed home (a centred panel on the unfolded screen) and goes
 * the same way out. [item] is the game whose picker is open, null when none is.
 */
@Composable
fun ArtPicker(viewModel: GamesViewModel, item: GameItem?, onDismiss: () -> Unit) {
    val shown = rememberLatest(item)
    BackHandler(enabled = item != null, onBack = onDismiss)
    AnimatedVisibility(visible = item != null, enter = fadeIn(tween(160)), exit = fadeOut(tween(200))) {
        val game = shown ?: return@AnimatedVisibility
        val layout = LocalWindowLayout.current
        val narrow = layout.fullWidthSheets
        val density = LocalDensity.current
        val ime = WindowInsets.ime
        val keyboard by remember(density, ime) { derivedStateOf { ime.getBottom(density) > 0 } }
        val typing = remember(game.key) { Typing() }
        LaunchedEffect(keyboard, typing.naming, typing.page) {
            if (!keyboard || typing.naming || !typing.page) {
                typing.bare = false
                typing.own = keyboard && (typing.naming || typing.own)
            } else {
                // (after a search in the picker's own field the keyboard is only on its way down)
                if (typing.own) delay(400)
                typing.bare = true
            }
        }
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
                    .fillMaxHeight(if (typing.bare) 1f else if (narrow) 0.9f else 0.88f)
                    .padding(horizontal = if (narrow) 8.dp else 0.dp, vertical = 8.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
                alpha = 1f,
            ) {
                Column(Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 10.dp)) {
                    if (!typing.bare) {
                        PickerHead(game, viewModel.artKind, { viewModel.artKind = it }, onDismiss)
                        Spacer(Modifier.height(8.dp))
                    }
                    when (viewModel.artKind) {
                        ArtKind.ICON -> IconBody(viewModel, game, narrow, typing, onDismiss, Modifier.fillMaxWidth().weight(1f))
                        ArtKind.BOX -> PosterBody(viewModel, game, narrow, typing, onDismiss, Modifier.fillMaxWidth().weight(1f))
                    }
                }
            }
        }
    }
}

/** Which of the game's two pictures is picked, whose they are and where the one is shown, and the way out. */
@Composable
private fun PickerHead(game: GameItem, kind: ArtKind, onKind: (ArtKind) -> Unit, onDismiss: () -> Unit) {
    val view = LocalView.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)).padding(3.dp)) {
            for ((which, name) in listOf(ArtKind.ICON to R.string.art_icon, ArtKind.BOX to R.string.art_box)) {
                val on = which == kind
                Text(
                    stringResource(name), fontSize = 15.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (on) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .selectable(selected = on, role = Role.Tab) { if (!on) { view.switchTap(); onKind(which) } }
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                )
            }
        }
        Spacer(Modifier.weight(1f))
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
    Spacer(Modifier.height(8.dp))
    Text(game.title, color = NxPalette.Brand, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(
        stringResource(if (kind == ArtKind.ICON) R.string.art_icon_where else R.string.art_box_where), color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

/** Who has the keyboard while the picker is open: over it there is little room, and most of that belongs to what is typed in. */
@Stable
internal class Typing {
    /** The picker's own field has it. */
    var naming by mutableStateOf(false)

    /** It came up for that one. */
    var own = false

    /** Google's page is open, with a field of its own. */
    var page by mutableStateOf(false)

    /** That one is being typed in: the page has the picker to itself. */
    var bare by mutableStateOf(false)
}

/** The name the pictures are searched by, and the search. */
@Composable
internal fun NameField(term: String, onTerm: (String) -> Unit, onSearch: () -> Unit, typing: Typing) {
    val view = LocalView.current
    DisposableEffect(typing) { onDispose { typing.naming = false } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = term,
            onValueChange = onTerm,
            label = { Text(stringResource(R.string.poster_search_hint)) },
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = if (term.isNotEmpty()) {
                {
                    Icon(
                        Icons.Filled.Close, stringResource(R.string.poster_clear_name),
                        Modifier.clip(CircleShape).clickable { onTerm("") }.padding(6.dp),
                    )
                }
            } else null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            modifier = Modifier.weight(1f).onFocusChanged { typing.naming = it.isFocused },
        )
        Spacer(Modifier.width(10.dp))
        CapsuleButton(stringResource(R.string.poster_search), { view.switchTap(); onSearch() })
    }
}

/** A way to a picture at the picker's foot: an icon and its word. Four of them stand side by side on a folded phone. */
@Composable
internal fun PickerWay(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val view = LocalView.current
    TextButton(onClick = { view.switchTap(); onClick() }, enabled = enabled, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)) {
        Icon(icon, null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 14.sp, maxLines = 1, softWrap = false)
    }
}

/** The ways to a picture that is not among those found. */
@Composable
internal fun PickerWays(ways: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { ways() }
}

/** The last line of the pictures found: there would be more with a key. */
@Composable
internal fun KeyHint(text: String) {
    Text(text, fontSize = 12.5.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 2.dp))
}

/** What was copied last, as the picker takes it: a picture, or its address. */
internal fun copied(ctx: Context): Pair<Uri?, String?> {
    val clip = (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.primaryClip
    val item = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
    return item?.uri to item?.text?.toString()?.let(WebImages::linkFrom)
}

/**
 * The picture on a game's box: the posters the Steam store and SteamGridDB have for the name, then the web's, each in the shape of the
 * game's own box. A tap fetches one and closes the picker; "None" goes back to the box the app makes.
 */
@Composable
private fun PosterBody(viewModel: GamesViewModel, game: GameItem, narrow: Boolean, typing: Typing, onDismiss: () -> Unit, modifier: Modifier) {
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

    val box = mediaOf(game).box.let { it.width / it.height }
    Column(modifier) {
        if (!typing.bare) {
            NameField(term, { term = it }, ::search, typing)
            Spacer(Modifier.height(12.dp))
        }
        if (google) {
            var picked by remember(query) { mutableStateOf<PosterHit?>(null) }
            GoogleImages(
                address = WebImages.googleUrl(query),
                onPick = { picked = it },
                onBack = { if (picked != null) picked = null else google = false },
                closes = picked != null,
                typing = typing,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
            if (typing.bare) return@Column
            Spacer(Modifier.height(10.dp))
            val hit = picked
            if (hit == null) GoogleHint(stringResource(R.string.poster_google_hint))
            else PickedBar(hit, box, saving != null) {
                if (saving == null) {
                    view.switchTap()
                    saving = hit
                    scope.launch {
                        val ok = viewModel.usePoster(game, hit)
                        saving = null
                        done(ok)
                    }
                }
            }
            PickerWay(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.poster_google_back)) { google = false }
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
                            shape = box,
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
                    if (!r.steamGridReady) item(span = { GridItemSpan(maxLineSpan) }) { KeyHint(stringResource(R.string.poster_steamgrid_hint)) }
                }
            }
        }
        // Google Images, in the picker itself; a picture copied anywhere else can be pasted
        PickerWays {
            PickerWay(Icons.Filled.Search, stringResource(R.string.picker_google)) { focus.clearFocus(); google = true }
            PickerWay(Icons.Filled.PhotoLibrary, stringResource(R.string.picker_photos)) {
                photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            PickerWay(Icons.Filled.ContentPaste, stringResource(R.string.poster_paste)) {
                val (uri, link) = copied(ctx)
                when {
                    uri != null -> scope.launch { done(viewModel.usePosterFrom(game, uri)) }
                    link != null -> scope.launch { done(viewModel.usePoster(game, PosterHit(link, link, game.title, "Link"))) }
                    else -> Toast.makeText(ctx, ctx.getString(R.string.poster_paste_empty), Toast.LENGTH_LONG).show()
                }
            }
            PickerWay(Icons.Filled.HideImage, stringResource(R.string.picker_none)) {
                viewModel.clearPoster(game)
                Toast.makeText(ctx, ctx.getString(R.string.poster_cleared), Toast.LENGTH_SHORT).show()
                onDismiss()
            }
        }
    }
}

/** The line under Google's page. */
@Composable
internal fun GoogleHint(text: String) {
    Text(text, fontSize = 13.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
}

/** One poster in the shape of the game's box, the service on it, the game's name under it. */
@Composable
private fun PosterTile(hit: PosterHit, thumb: String?, shape: Float, saving: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val image by produceState<ImageBitmap?>(null, thumb) { value = thumb?.let { loadCover(it, 360) } }
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(shape)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f))
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        ) {
            image?.let { WholePicture(it, shape) }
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
