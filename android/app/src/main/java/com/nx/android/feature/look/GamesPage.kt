package com.nx.android.feature.look

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.domain.discover.SwitchTitles
import com.nx.android.R
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.nav.NavKey
import com.nx.android.core.ui.nav.OnNavKey
import com.nx.android.core.ui.nav.UiInput
import com.nx.android.core.ui.theme.NxLook
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.core.ui.theme.ShelfRoom
import com.nx.android.domain.catalog.GameItem
import com.nx.android.domain.look.AppLook
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.switch2.LocalShellInsets
import kotlinx.coroutines.flow.drop

/**
 * Every game on the phone, to search and pick from: the Spotlight look's Library, and where every look's search goes. A
 * tap opens the game's own sheet (Play, its cover, what is known about it), a long press its options. A gamepad goes from
 * game to game with the arrows; A or Start opens the options, Play first.
 *
 * @param active the page is on top: the gamepad is its
 * @param typing the page was asked for with the search button: the cursor goes into the field, once ([onTyping] says it did)
 */
@Composable
fun GamesPage(viewModel: GamesViewModel, active: Boolean, typing: Boolean, onTyping: () -> Unit) {
    val shell = LocalShellInsets.current
    val layout = LocalWindowLayout.current
    var query by rememberSaveable { mutableStateOf("") }
    var system by rememberSaveable { mutableStateOf<String?>(null) }
    val state = rememberLazyGridState()
    val items = viewModel.items
    val systems = remember(items) {
        items.groupingBy(::systemNameOf).eachCount().entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
    }
    val shown = remember(items, query, system) {
        val q = query.trim()
        items.filter { (system == null || systemNameOf(it) == system) && (q.isEmpty() || SwitchTitles.found(it.title, q)) }
    }
    // the gamepad's place among the games shown, and how many stand side by side
    var at by rememberSaveable { mutableIntStateOf(0) }
    val across = remember { mutableIntStateOf(1) }
    LaunchedEffect(Unit) { snapshotFlow { query to system }.drop(1).collect { at = 0; state.scrollToItem(0) } }
    OnNavKey(enabled = active && !viewModel.overlayUp) { key ->
        fun move(by: Int) { (at + by).takeIf { it in shown.indices }?.let { at = it } }
        when (key) {
            NavKey.Left -> move(-1)
            NavKey.Right -> move(1)
            NavKey.Up -> move(-across.intValue)
            // (down from the row over a last one that is not full: to its end)
            NavKey.Down -> if (at + across.intValue in shown.indices) move(across.intValue) else if (at / across.intValue < shown.lastIndex / across.intValue) at = shown.lastIndex
            NavKey.Confirm, NavKey.Menu -> shown.getOrNull(at)?.let { viewModel.optionsKey = it.key }
            else -> {}
        }
    }
    // the game the gamepad is on stays in sight, whole
    LaunchedEffect(at) {
        val info = state.layoutInfo
        val cell = info.visibleItemsInfo.firstOrNull { it.index == at }
        val whole = cell != null && cell.offset.y >= info.viewportStartOffset && cell.offset.y + cell.size.height <= info.viewportEndOffset - info.afterContentPadding
        if (!whole && UiInput.byPad) state.animateScrollToItem(at)
    }
    BackHandler(enabled = query.isNotEmpty() || system != null) { query = ""; system = null }
    val gutter = if (layout.widthDp < 600f) 22.dp else 32.dp
    // the Switch 2 look has its pages in a sheet that keeps clear of the header and the dock itself
    val sheet = NxLook.look == AppLook.SWITCH2
    Column(Modifier.fillMaxSize().padding(top = if (sheet) 4.dp else shell.top)) {
        SearchField(query, { query = it }, typing, onTyping, Modifier.padding(horizontal = gutter))
        Row(
            Modifier.fillMaxWidth().padding(vertical = 10.dp).horizontalScroll(rememberScrollState()).padding(horizontal = gutter),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LookChip("${stringResource(R.string.look_all)} ${items.size}", system == null) { system = null }
            for ((name, count) in systems) LookChip("$name $count", system == name) { system = if (system == name) null else name }
        }
        val foot = 24.dp + if (sheet) 0.dp else shell.bottom
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            if (shown.isEmpty()) Text(
                stringResource(R.string.look_no_games), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp,
                modifier = Modifier.padding(horizontal = gutter, vertical = 24.dp),
            )
            if (NxLook.shelf) Shelved(viewModel, shown, state, maxWidth, foot, at, across)
            else {
                val gap = 16.dp
                val columns = (((maxWidth - gutter * 2 + gap) / (128.dp + gap)).toInt()).coerceIn(2, 8)
                val cell = (maxWidth - gutter * 2 - gap * (columns - 1)) / columns
                SideEffect { across.intValue = columns }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    state = state,
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    contentPadding = PaddingValues(start = gutter, end = gutter, top = 4.dp, bottom = foot),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(shown, key = { _, item -> item.key }) { i, item ->
                        Column(Modifier.game(viewModel, item)) {
                            val shape = RoundedCornerShape(cell * 0.09f)
                            Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).background(NxPalette.Surface)) {
                                CoverFace(viewModel, item, cell, cell)
                                if (UiInput.byPad && i == at) Box(Modifier.matchParentSize().border(4.dp, NxPalette.Accent, shape))
                            }
                            Text(
                                item.title, color = MaterialTheme.colorScheme.onBackground, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold,
                                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp),
                            )
                            Text(systemNameOf(item), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/** The Shelf look's own: every box front out on lit shelves, all at one scale (the widest of those shown fits its place), a paper label under each. */
@Composable
private fun Shelved(viewModel: GamesViewModel, shown: List<GameItem>, state: LazyGridState, across: Dp, foot: Dp, at: Int, count: MutableIntState) {
    val columns = (across / 150.dp).toInt().coerceIn(2, 8)
    SideEffect { count.intValue = columns }
    val cell = across / columns
    val boxes = remember(shown) { shown.map { mediaOf(it).box }.distinct() }
    val scale = ((cell.value - 18f) / (boxes.maxOfOrNull { it.across } ?: 1f)).coerceAtMost(1.05f)
    val tall = ((boxes.maxOfOrNull { it.height } ?: 0f) * scale).dp
    val stand = LampRoom + tall - StandIn
    LazyVerticalGrid(columns = GridCells.Fixed(columns), state = state, contentPadding = PaddingValues(bottom = foot), modifier = Modifier.fillMaxSize()) {
        itemsIndexed(shown, key = { _, item -> item.key }) { i, item ->
            Column(Modifier.gridShelf(across, stand, i / columns).game(viewModel, item), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.height(LampRoom + tall), contentAlignment = Alignment.BottomCenter) { ItemBox(viewModel, item, scale) }
                PaperTag(
                    item.title, systemNameOf(item), ShelfRoom.InkSoft, lit = UiInput.byPad && i == at,
                    modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = Plank - StandIn + 11.dp, bottom = UnderPlank).fillMaxWidth(),
                )
            }
        }
    }
    HeaderShade { state.canScrollBackward }
}

/** What a tap and a long press do on a game of this page. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.game(viewModel: GamesViewModel, item: GameItem): Modifier = combinedClickable(
    onClickLabel = item.title,
    onLongClickLabel = stringResource(R.string.home_options),
    onLongClick = { viewModel.optionsKey = item.key },
    onClick = { viewModel.group = GamesViewModel.ALL; viewModel.query = ""; viewModel.selectedKey = item.key },
)

/** A chip of a look: the chosen one filled; [color]: a system maker's own ground. */
@Composable
internal fun LookChip(label: String, chosen: Boolean, color: Color? = null, onClick: () -> Unit) {
    if (NxLook.shelf) ShelfChip(label, chosen, color ?: ShelfRoom.Night.copy(alpha = 0.32f), onClick)
    else Box(
        Modifier
            .height(44.dp)
            .clip(RoundedCornerShape(50))
            // (the main action's own ground: white in Spotlight, the console's red or cream in Switch 2)
            .background(if (chosen) NxPalette.Cream else color ?: NxPalette.Surface)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = chosen }
            .padding(horizontal = 17.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, color = if (chosen) NxPalette.OnCream else if (color != null) Color.White else MaterialTheme.colorScheme.onSurface,
            fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        )
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, typing: Boolean, onTyping: () -> Unit, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(typing) {
        if (!typing) return@LaunchedEffect
        runCatching { focus.requestFocus() }
        // (the cursor may be there already, with its keyboard put away)
        keyboard?.show()
        onTyping()
    }
    val shape = if (NxLook.shelf) RoundedCornerShape(12.dp) else RoundedCornerShape(50)
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        modifier.fillMaxWidth().height(52.dp).clip(shape).background(NxPalette.Surface).padding(start = 18.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, null, Modifier.size(22.dp), tint = ink)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text(stringResource(R.string.look_search_games), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp, maxLines = 1)
            BasicTextField(
                value = query, onValueChange = onQuery, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = ink, fontSize = 16.sp),
                cursorBrush = SolidColor(ink),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) {
            Icon(Icons.Filled.Close, stringResource(R.string.common_close), Modifier.size(20.dp), tint = ink)
        }
    }
}
