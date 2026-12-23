package com.nx.android.feature.look

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.domain.discover.SwitchTitles
import com.nx.android.R
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.theme.NxLook
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.core.ui.theme.ShelfRoom
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.switch2.LocalShellInsets
import kotlinx.coroutines.flow.drop

/**
 * Every game on the phone, to search and pick from: the Spotlight look's Library, and where both looks' search goes. A
 * tap opens the game's own sheet (Play, its cover, what is known about it), a long press its options.
 *
 * @param searchSeq counts the presses on the search button: each one puts the cursor in the field
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GamesPage(viewModel: GamesViewModel, searchSeq: Int) {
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
    LaunchedEffect(Unit) { snapshotFlow { query to system }.drop(1).collect { state.scrollToItem(0) } }
    BackHandler(enabled = query.isNotEmpty() || system != null) { query = ""; system = null }
    val gutter = if (layout.widthDp < 600f) 22.dp else 32.dp
    Column(Modifier.fillMaxSize().padding(top = shell.top)) {
        SearchField(query, { query = it }, searchSeq, Modifier.padding(horizontal = gutter))
        Row(
            Modifier.fillMaxWidth().padding(vertical = 10.dp).horizontalScroll(rememberScrollState()).padding(horizontal = gutter),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LookChip("${stringResource(R.string.look_all)} ${items.size}", system == null) { system = null }
            for ((name, count) in systems) LookChip("$name $count", system == name) { system = if (system == name) null else name }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val gap = 16.dp
            val columns = (((maxWidth - gutter * 2 + gap) / (128.dp + gap)).toInt()).coerceIn(2, 8)
            val cell = (maxWidth - gutter * 2 - gap * (columns - 1)) / columns
            // the Shelf look: every box at one scale, so that the widest of those shown fits
            val boxes = if (NxLook.shelf) shown.map { mediaOf(it).box }.distinct() else emptyList()
            val scale = cell.value / (boxes.maxOfOrNull { it.across } ?: 1f)
            val tallest = ((boxes.maxOfOrNull { it.height } ?: 0f) * scale).dp
            if (shown.isEmpty()) Text(
                stringResource(R.string.look_no_games), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp,
                modifier = Modifier.padding(horizontal = gutter, vertical = 24.dp),
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                state = state,
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                contentPadding = PaddingValues(start = gutter, end = gutter, top = 4.dp, bottom = shell.bottom + 24.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(shown, key = { it.key }) { item ->
                    Column(
                        Modifier.combinedClickable(
                            onClickLabel = item.title,
                            onLongClickLabel = stringResource(R.string.home_options),
                            onLongClick = { viewModel.optionsKey = item.key },
                            onClick = { viewModel.group = GamesViewModel.ALL; viewModel.query = ""; viewModel.selectedKey = item.key },
                        ),
                    ) {
                        if (NxLook.shelf) Box(Modifier.height(tallest), contentAlignment = Alignment.BottomStart) { ItemBox(viewModel, item, scale) }
                        else Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(cell * 0.14f)).background(NxPalette.Surface)) {
                            TileFace(viewModel, item, cell)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            item.title, color = Color.White, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        Text(systemNameOf(item), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** A chip of a look: the chosen one filled; [color]: a system maker's own ground. */
@Composable
internal fun LookChip(label: String, chosen: Boolean, color: Color? = null, onClick: () -> Unit) {
    if (NxLook.shelf) ShelfChip(label, chosen, color ?: ShelfRoom.Well, onClick)
    else Box(
        Modifier
            .height(44.dp)
            .clip(RoundedCornerShape(50))
            .background(if (chosen) Color.White else color ?: NxPalette.Surface)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = chosen }
            .padding(horizontal = 17.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (chosen) NxPalette.OnCream else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, seq: Int, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(seq) { if (seq > 0) runCatching { focus.requestFocus() } }
    val shape = if (NxLook.shelf) RoundedCornerShape(12.dp) else RoundedCornerShape(50)
    Row(
        modifier.fillMaxWidth().height(52.dp).clip(shape).background(NxPalette.Surface).padding(start = 18.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, null, Modifier.size(22.dp), tint = Color.White)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text(stringResource(R.string.look_search_games), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp, maxLines = 1)
            BasicTextField(
                value = query, onValueChange = onQuery, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White, fontSize = 16.sp),
                cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) {
            Icon(Icons.Filled.Close, stringResource(R.string.common_close), Modifier.size(20.dp), tint = Color.White)
        }
    }
}
