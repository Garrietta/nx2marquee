package com.nx.android.feature.handheld

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.design.GameTint
import com.nx.android.core.design.HandKey
import com.nx.android.core.design.LocalInks
import com.nx.android.core.design.Wide
import com.nx.android.core.design.groove
import com.nx.android.core.design.well
import com.nx.android.domain.discover.SwitchTitles
import com.nx.android.domain.line.Keypad
import com.nx.android.domain.line.Line
import com.nx.android.domain.line.LineGame
import com.nx.android.domain.line.Stop
import com.nx.android.feature.discover.DiscoverViewModel
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.look.onShelf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the finder found: the games, the best first, how many there are, and the keys that lead on. */
@Immutable
internal data class Found(val games: List<LineGame> = emptyList(), val count: Int = 0, val keys: Set<Char> = emptySet())

/** The most that is worth showing: past it, another letter is quicker than scrolling. */
private const val SHOWN = 60

/** Looks the typed keys (or words) up, away from the main thread: the pad answers the thumb at once whatever the library's size. */
@Composable
internal fun rememberFound(line: Line, hand: HandState): Found {
    val pad by produceState<Pair<List<LineGame>, Keypad<LineGame>>?>(null, line) {
        value = withContext(Dispatchers.Default) {
            val all = line.stops.filter { it.stop != Stop.NOW }.flatMap { s -> s.shelves.flatMap { it.games } }
            all to Keypad(all, { it.title }, { it.stop.ordinal })
        }
    }
    val typed = hand.typed
    val words = hand.words
    val found by produceState(Found(), pad, typed, words) {
        val (all, keypad) = pad ?: return@produceState
        value = withContext(Dispatchers.Default) {
            val hits = when {
                words != null && words.isNotBlank() -> all.filter { SwitchTitles.found(it.title, words.trim()) }.sortedBy { it.stop.ordinal }
                // nothing asked yet: the games played lately, then what is ready
                typed.isEmpty() -> (line.stops.take(2).flatMap { s -> s.shelves.flatMap { it.games } }).distinctBy { it.key }
                else -> keypad.find(typed)
            }
            Found(hits.take(SHOWN), if (typed.isEmpty() && words.isNullOrBlank()) all.size else hits.size, keypad.next(typed))
        }
    }
    return found
}

/** The games found, over the shelves: one row of large boxes on the folded phone, rows of them on the large screen. A tap picks one, a tap on the picked one is a push. */
@Composable
internal fun FoundGames(
    found: Found, hand: HandState, wide: Boolean, games: GamesViewModel, shop: DiscoverViewModel, progress: (LineGame) -> Float?, onPush: (LineGame) -> Unit, modifier: Modifier = Modifier,
) {
    val inks = LocalInks.current
    val asked = hand.typed.isNotEmpty() || !hand.words.isNullOrBlank()
    val box = @Composable { i: Int, game: LineGame, scale: Float ->
        val on = i == hand.hit
        LineBox(
            game, scale, games, shop, hand,
            Modifier.underStick(on).light(rememberLight(game, progress), inks).onShelf(game.title, onClick = { if (on) onPush(game) else hand.hit = i }, onLongClick = null),
        )
    }
    Column(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                when {
                    !asked -> stringResource(if (hand.words != null) R.string.hand_find_type else R.string.hand_find_first)
                    found.games.isEmpty() -> stringResource(R.string.hand_find_none)
                    else -> androidx.compose.ui.res.pluralStringResource(R.plurals.hand_found, found.count, found.count)
                },
                color = inks.print, style = Wide.style(24.sp, 800, 116), maxLines = 1, modifier = Modifier.semantics { heading() },
            )
            Text(
                if (hand.typed.isEmpty() || hand.words != null) stringResource(R.string.hand_find_hint)
                else hand.typed.map { c -> Keypad.letters(c).uppercase().ifEmpty { "01" } }.joinToString("  "),
                color = inks.soft, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1,
            )
        }
        if (found.games.isEmpty()) return@Column
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val across = maxWidth
            if (!wide) {
                val tallest = found.games.maxOf { mediaOf(it).box.height }
                val scale = ((maxHeight - 52.dp).value / tallest).coerceIn(0.7f, 1.62f)
                val row = rememberLazyListState()
                LaunchedEffect(hand.hit, found) { row.animateScrollToItem(hand.hit.coerceIn(0, found.games.lastIndex), if (hand.hit == 0) 0 else -90) }
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height((tallest * scale).dp + 40.dp)) {
                    Box(Modifier.padding(top = 26.dp, bottom = 12.dp).fillMaxSize().groove(inks))
                    LazyRow(
                        state = row, modifier = Modifier.padding(bottom = 12.dp).fillMaxSize(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 180.dp, bottom = 2.dp),
                    ) { itemsIndexed(found.games, key = { _, g -> g.key }) { i, g -> box(i, g, scale) } }
                }
            } else {
                val rows = remember(found, across) { packed(found.games, (across - 32.dp).value) }
                val column = rememberLazyListState()
                LaunchedEffect(hand.hit, rows) {
                    val at = rows.indexOfFirst { hand.hit in it }
                    val seen = column.layoutInfo.visibleItemsInfo.firstOrNull { it.index == at }
                    if (at >= 0 && (seen == null || seen.offset < 0 || seen.offset + seen.size > column.layoutInfo.viewportEndOffset)) column.animateScrollToItem(at)
                }
                LazyColumn(state = column, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 6.dp, bottom = 90.dp)) {
                    items(rows, key = { it.first }) { row ->
                        val tall = (found.games.slice(row).maxOf { mediaOf(it).box.height } * FOUND_SCALE).dp
                        Box(Modifier.fillMaxWidth().height(tall + 36.dp)) {
                            Box(Modifier.padding(top = 24.dp).fillMaxSize().groove(inks))
                            Row(Modifier.fillMaxSize().padding(start = 16.dp, bottom = 2.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                for (i in row) box(i, found.games[i], FOUND_SCALE)
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val FOUND_SCALE = 1f

/** The games in rows of [room] dp, in their order: each row's places in the list. */
private fun packed(games: List<LineGame>, room: Float): List<IntRange> {
    val rows = ArrayList<IntRange>()
    var from = 0
    var used = 0f
    games.forEachIndexed { i, g ->
        val w = mediaOf(g).box.across * FOUND_SCALE + 12f
        if (i > from && used + w > room) {
            rows += from until i
            from = i
            used = 0f
        }
        used += w
    }
    if (games.isNotEmpty()) rows += from..games.lastIndex
    return rows
}

/** The twelve keys, and beside them the way back, the way to take a letter back, and the push. */
@Composable
internal fun FindPad(
    found: Found, hand: HandState, picked: LineGame?, tint: GameTint, key: Dp, onKey: (Char) -> Unit, onDelete: () -> Unit, onClose: () -> Unit,
    onStep: (Int) -> Unit, onPush: () -> Unit, modifier: Modifier = Modifier,
) {
    val inks = LocalInks.current
    val gap = 8.dp
    val icon = @Composable { image: ImageVector -> Icon(image, null, Modifier.size(24.dp), tint = inks.print) }
    val push: @Composable (Modifier) -> Unit = { m ->
        val word = picked?.let { verbWord(it.verb) }.orEmpty()
        HandKey(word, onPush, m, enabled = picked != null, face = tint.color, side = lerp(tint.color, androidx.compose.ui.graphics.Color.Black, 0.34f)) {
            if (picked != null) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(verbIcon(picked.verb), null, Modifier.size(28.dp), tint = tint.ink)
                Text(word, color = tint.ink, style = Wide.style(13.5.sp, 800, 100), maxLines = 1, softWrap = false)
            }
        }
    }
    val words = hand.words
    if (words != null) {
        // the phone's own keyboard: for a title in another script, or a name that is easier to write
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        Row(modifier.fillMaxWidth().height(key), horizontalArrangement = Arrangement.spacedBy(gap)) {
            Box(Modifier.weight(1f).fillMaxHeight().well(inks, 16.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                BasicTextField(
                    words, { hand.words = it; hand.hit = 0 }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
                    textStyle = TextStyle(color = inks.print, fontSize = 18.sp, fontWeight = FontWeight.SemiBold), cursorBrush = SolidColor(inks.print),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { onPush() }),
                )
            }
            HandKey(stringResource(R.string.hand_pad), { hand.words = null; hand.hit = 0 }, Modifier.size(key + 8.dp, key)) { icon(Icons.Filled.Dialpad) }
            HandKey(stringResource(R.string.common_back), onClose, Modifier.size(key + 8.dp, key)) { icon(Icons.AutoMirrored.Filled.ArrowBack) }
        }
        return
    }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
        Column(Modifier.weight(3f), verticalArrangement = Arrangement.spacedBy(gap)) {
            for (row in listOf("123", "456", "789")) Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (c in row) {
                    val letters = Keypad.letters(c).uppercase().ifEmpty { "01" }
                    val leads = c in found.keys
                    HandKey(letters, { onKey(c) }, Modifier.weight(1f).height(key), corner = 15.dp, enabled = leads) {
                        Text(letters, color = inks.print.copy(alpha = if (leads) 1f else 0.34f), style = Wide.style(if (letters.length > 3) 15.5.sp else 17.sp, 700, 110), maxLines = 1, softWrap = false)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                HandKey(stringResource(R.string.hand_keyboard), { hand.words = ""; hand.hit = 0 }, Modifier.weight(1f).height(key), corner = 15.dp) { icon(Icons.Filled.Keyboard) }
                HandKey(stringResource(R.string.hand_previous), { onStep(-1) }, Modifier.weight(1f).height(key), corner = 15.dp) { icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft) }
                HandKey(stringResource(R.string.hand_next), { onStep(1) }, Modifier.weight(1f).height(key), corner = 15.dp) { icon(Icons.AutoMirrored.Filled.KeyboardArrowRight) }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
            HandKey(stringResource(R.string.common_back), onClose, Modifier.fillMaxWidth().height(key), corner = 15.dp) { icon(Icons.AutoMirrored.Filled.ArrowBack) }
            HandKey(stringResource(R.string.hand_delete), onDelete, Modifier.fillMaxWidth().height(key), corner = 15.dp, enabled = hand.typed.isNotEmpty()) {
                Icon(Icons.AutoMirrored.Filled.Backspace, null, Modifier.size(24.dp), tint = inks.print.copy(alpha = if (hand.typed.isNotEmpty()) 1f else 0.34f))
            }
            push(Modifier.fillMaxWidth().height(key * 2 + gap))
        }
    }
}
