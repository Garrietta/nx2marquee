package com.nx.android.feature.handheld

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.appstate.GameLine
import com.nx.android.appstate.PortState
import com.nx.android.core.design.Detents
import com.nx.android.core.design.GameTint
import com.nx.android.core.design.HandKey
import com.nx.android.core.design.LocalInks
import com.nx.android.core.design.Wide
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.layout.WindowLayout
import com.nx.android.core.ui.nav.OnNavKey
import com.nx.android.data.recomp.RecompBuilds
import com.nx.android.domain.catalog.GameItem
import com.nx.android.domain.line.Click
import com.nx.android.domain.line.Line
import com.nx.android.domain.line.LineGame
import com.nx.android.domain.line.LineItem
import com.nx.android.domain.line.Spot
import com.nx.android.domain.line.Stop
import com.nx.android.domain.line.Verb
import com.nx.android.feature.discover.DiscoverViewModel
import com.nx.android.feature.games.GamesViewModel
import com.nx.android.feature.games.groupName
import com.nx.android.feature.games.launchWords

/** The controls stand beside the shelves, for the thumb that holds the phone's edge, when the window is wide enough; else under them. */
internal fun deckBeside(layout: WindowLayout): Boolean = layout.widthDp >= 680f && layout.widthDp > layout.heightDp

/** Where the home leads. */
class HandheldDoors(
    val onBench: () -> Unit,
    /** A dump for nx2arm's porter, on the builds page. */
    val onPort: (java.io.File) -> Unit,
    val onBuilds: () -> Unit,
    /** The shop's own page of a game, by its key there. */
    val onShopPage: (String) -> Unit,
    val onSources: () -> Unit,
    val onFolder: () -> Unit,
    val onServer: () -> Unit,
    /** A Switch game nx2arm built: play it, or open its page. */
    val onRunBuilt: (String) -> Unit,
    val onBuiltPage: (String) -> Unit,
)

/**
 * The Handheld home: the folded phone laid out as a handheld console is, the games above and the controls under the thumb.
 *
 * One line of shelves ([Line]) holds every game the app knows, nearest to being played first; one stick goes through it and does the
 * next thing for the game under it. The finder and a box's back come over the shelves; the stick stays where it is.
 *
 * @param active the home is on top: the gamepad is its
 */
@Composable
fun HandheldHome(
    line: GameLine, games: GamesViewModel, shop: DiscoverViewModel, recomp: RecompBuilds, port: PortState, hand: HandState, doors: HandheldDoors,
    active: Boolean, leftHanded: Boolean, mark: Boolean,
) {
    val inks = LocalInks.current
    val view = LocalView.current
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val layout = LocalWindowLayout.current
    val beside = deckBeside(layout)

    val made = line.line
    val empty = line.ready && games.items.isEmpty()
    val plan = remember(made, beside, density, empty) { RackPlan(made, beside, density, hand, welcome = empty) }
    // the stick keeps its place when the line changes under it, or goes on with a game that has just become playable
    val spot = remember(made, hand.spot, hand.moving) { hand.on(made, line::readyKeys) }
    LaunchedEffect(made) { hand.settle(made, line::readyKeys) }

    val finding = hand.over == Over.FIND
    val found = if (finding) rememberFound(made, hand) else Found()
    val game = if (finding) found.games.getOrNull(hand.hit) else made.game(spot)
    val tint = game?.let { hand.tints[it.key] ?: plainTint(it) } ?: GameTint(inks.print, inks.onPrint)
    val progress: (LineGame) -> Float? = remember(line) { line::progress }

    // ---- what the player does ----
    val serverAway by rememberUpdatedState(stringResource(R.string.romm_offline_download))
    val moves = remember(line, hand, view, shop, games, recomp, doors) {
        Moves(line, hand, view, shop, games, recomp, doors, onAway = { android.widget.Toast.makeText(ctx, serverAway, android.widget.Toast.LENGTH_LONG).show() })
    }
    SideEffect {
        moves.plan = plan
        moves.found = found
        moves.beside = beside
    }
    val words = launchWords()
    var pushedAt by remember { mutableStateOf(Offset.Zero) }
    val start: (LineGame) -> Unit = { g ->
        (g.item as? LineItem.Mine)?.game?.let { item ->
            games.history.record(item.key)
            if (item is GameItem.Built) doors.onRunBuilt(item.titleId) else games.play(item) { words(it, groupName(item)) }
        }
    }
    BackHandler(enabled = active && hand.over != Over.NOTHING) { hand.close() }
    OnNavKey(enabled = active && hand.starting == null) { moves.key(it) }

    // ---- what the line of facts and the box's back say ----
    val coming = remember(shop, recomp, port) { Coming(shop.downloads::progressOf, recomp::of) { port.progress } }
    val mine = (game?.item as? LineItem.Mine)?.game
    val facts = game?.let { factsOf(it, mine?.let(games::infoOf), mine?.let { m -> games.history.playedAt(m.key) }, coming) }.orEmpty()
    val putAway = stringResource(R.string.hand_put_away_done)
    val keys = backKeys(game, games, doors) { item ->
        games.history.hide(item.key)
        hand.close()
        android.widget.Toast.makeText(ctx, putAway, android.widget.Toast.LENGTH_SHORT).show()
    }
    val atStop by remember(plan, hand) { derivedStateOf { hand.spot?.takeIf { plan.inSight(it) }?.stop ?: plan.stopInSight() ?: hand.spot?.stop } }

    // the shelves are drawn again when they change, not when the stick moves: what they are given stays the same
    val onPick = remember(moves) { { to: Spot -> moves.touch(to) } }
    val onPush = remember(moves) { { _: LineGame -> moves.push() } }
    val onHold = remember(moves) { { g: LineGame -> moves.turn(g) } }
    val onGo = remember(moves) { { stop: Stop -> moves.go(stop) } }
    val onClick = remember(moves) { { click: Click -> moves.step(click) } }
    val shelves = @Composable { modifier: Modifier ->
        Box(modifier) {
            RevealPicked(plan, hand)
            Rack(plan, hand, games, shop, progress, onPick, onPush, onHold, welcome = { Welcome(games, doors) })
            Working(games, Modifier.align(Alignment.TopCenter))
            if (!beside) TurnedOver(game, tint, hand.over == Over.BACK, games, shop, hand, progress, keys, playedOf(games, mine))
            AnimatedVisibility(finding, enter = fadeIn(tween(Detents.PRESS)), exit = fadeOut(tween(Detents.PRESS))) {
                FoundGames(found, hand, beside, games, shop, progress, onPush, Modifier.background(inks.shell))
            }
        }
    }
    val controls = @Composable { stick: androidx.compose.ui.unit.Dp, key: androidx.compose.ui.unit.Dp, modifier: Modifier ->
        if (finding) FindPad(
            found, hand, game, tint, key = 50.dp,
            onKey = { c -> hand.typed = hand.typed + c; hand.hit = 0 }, onDelete = { hand.typed = hand.typed.dropLast(1); hand.hit = 0 }, onClose = { hand.close() },
            onStep = { moves.step(Click(it, 0)) }, onPush = { moves.push() }, modifier = modifier,
        )
        else if (moves.pad && !beside) PadHints(game?.let { verbWord(it.verb) }.orEmpty(), hand.over == Over.BACK, modifier.padding(vertical = 6.dp))
        else Controls(
            game, tint, if (game != null && game.busy.isNotEmpty()) ({ line.progress(game) ?: 0f }) else null, hand.over == Over.BACK, stick, key,
            onClick = onClick, onPush = { moves.push() }, onFind = { hand.find() }, onTurn = { moves.turn() },
            modifier = modifier.onGloballyPositioned { pushedAt = it.boundsInRoot().center },
        )
    }
    val bars = WindowInsets.statusBars.union(WindowInsets.displayCutout)
    Box(
        Modifier.fillMaxSize().background(inks.shell)
            // a touch: the gamepad is down, and the stick is on the screen again
            .pointerInput(moves) { awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial); if (moves.pad) moves.pad = false } } },
    ) {
        val foot = WindowInsets.navigationBars.union(WindowInsets.ime).asPaddingValues().calculateBottomPadding()
        if (beside) Row(Modifier.fillMaxSize().windowInsetsPadding(bars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
            val spine = @Composable { Spine(made, atStop, tint, 46.dp, mark, onGo, doors.onBench, Modifier.padding(bottom = foot)) }
            val deck = @Composable {
                Column(
                    Modifier.width(332.dp).fillMaxHeight().background(inks.shell).deckEdge(inks.shellLight, inks.shade, side = true, left = leftHanded).padding(bottom = foot + 18.dp),
                ) {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (game != null && maxHeight > 130.dp) TurningBox(
                            game, tint, hand.over == Over.BACK, roomFor(game, maxWidth - 48.dp, maxHeight - 44.dp), games, shop, hand, progress, keys, playedOf(games, mine),
                        )
                    }
                    TitlePlate(game, tint, hand.moved, 52.dp)
                    Facts(facts, Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp))
                    controls(150.dp, 76.dp, Modifier.padding(horizontal = 10.dp))
                }
            }
            if (leftHanded) { deck(); shelves(Modifier.weight(1f).fillMaxHeight()); spine() }
            else { spine(); shelves(Modifier.weight(1f).fillMaxHeight()); deck() }
        } else Column(Modifier.fillMaxSize().windowInsetsPadding(bars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                if (!leftHanded) Spine(made, atStop, tint, 40.dp, mark, onGo, doors.onBench)
                shelves(Modifier.weight(1f).fillMaxHeight())
                if (leftHanded) Spine(made, atStop, tint, 40.dp, mark, onGo, doors.onBench)
            }
            Column(Modifier.fillMaxWidth().background(inks.shell).deckEdge(inks.shellLight, inks.shade, side = false, left = false).padding(bottom = foot + 12.dp)) {
                TitlePlate(game, tint, hand.moved, 46.dp)
                if (!finding) Facts(facts, Modifier.padding(start = 16.dp, end = 16.dp, top = 9.dp, bottom = 5.dp))
                controls(152.dp, 92.dp, Modifier.padding(horizontal = 14.dp).padding(top = if (finding) 10.dp else 3.dp))
            }
        }
        hand.starting?.let { g ->
            Flood(
                g, hand.tints[g.key] ?: plainTint(g), pushedAt, refused = games.noticeSeq, onStart = { start(g) },
                onDone = {
                    hand.starting = null
                    // it is the first game on the first shelf now
                    line.line.find(g.key, Stop.NOW)?.let { hand.goTo(it) }
                },
            )
        }
    }
}

@Composable
private fun playedOf(games: GamesViewModel, item: GameItem?): String = playedWord(item?.let { games.history.playedAt(it.key) })

/** What else can be done with the game, on the back of its box. */
@Composable
private fun backKeys(game: LineGame?, games: GamesViewModel, doors: HandheldDoors, onPutAway: (GameItem) -> Unit): List<BackKey> {
    if (game == null) return emptyList()
    val details = stringResource(R.string.hand_details)
    val cover = stringResource(R.string.hand_cover)
    val rename = stringResource(R.string.hand_rename)
    val away = stringResource(R.string.hand_put_away)
    val page = stringResource(R.string.hand_its_page)
    val sources = stringResource(R.string.hand_sources)
    return buildList {
        val item = (game.item as? LineItem.Mine)?.game
        val shopKey = LineActions.shopKey(game)
        if (item != null) {
            add(BackKey(details) { if (item is GameItem.Built) doors.onBuiltPage(item.titleId) else games.selectedKey = item.key })
            add(BackKey(cover) { games.posterKey = item.key })
            add(BackKey(rename) { games.renameKey = item.key })
            if (item is GameItem.Ported && shopKey != null) add(BackKey(page) { doors.onShopPage(shopKey) })
            add(BackKey(away) { onPutAway(item) })
        } else {
            if (shopKey != null) add(BackKey(page) { doors.onShopPage(shopKey) })
            if (game.verb == Verb.LOOK) add(BackKey(sources) { doors.onSources() })
        }
    }
}

/** The picked box, turned over where the shelves are: it comes up large, its back to the player. A tap beside it turns it back. */
@Composable
private fun TurnedOver(
    game: LineGame?, tint: GameTint, on: Boolean, games: GamesViewModel, shop: DiscoverViewModel, hand: HandState, progress: (LineGame) -> Float?, keys: List<BackKey>, played: String,
) {
    val inks = LocalInks.current
    AnimatedVisibility(
        on && game != null,
        enter = fadeIn(tween(Detents.MOVE)) + scaleIn(Detents.open(), initialScale = 0.6f), exit = fadeOut(tween(Detents.MOVE)) + scaleOut(Detents.open(), targetScale = 0.6f),
    ) {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(inks.shell.copy(alpha = 0.88f)).clickable(remember { MutableInteractionSource() }, null) { hand.close() },
            contentAlignment = Alignment.Center,
        ) {
            var turned by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { turned = true }
            if (game != null) TurningBox(
                game, tint, turned, roomFor(game, maxWidth - 32.dp, maxHeight - 28.dp), games, shop, hand, progress, keys, played,
                Modifier.clickable(remember { MutableInteractionSource() }, null) { },
            )
        }
    }
}

/** A home without games: the three ways to bring them in. The shop's shelves go on under it. */
@Composable
private fun Welcome(games: GamesViewModel, doors: HandheldDoors) {
    val inks = LocalInks.current
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
        Text(stringResource(R.string.hand_empty), color = inks.print, style = Wide.name(23.sp))
        Text(stringResource(R.string.hand_empty_says), color = inks.soft, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
        for ((word, go) in listOf<Pair<Int, () -> Unit>>(R.string.hand_empty_scan to { games.roms.scanPhone() }, R.string.hand_empty_folder to doors.onFolder, R.string.hand_empty_server to doors.onServer)) {
            val label = stringResource(word)
            HandKey(label, go, Modifier.fillMaxWidth().height(52.dp)) { Text(label, color = inks.print, style = Wide.label(15.sp), maxLines = 1) }
        }
    }
}

/** What the app is doing with the library, in one line over the shelves while it does it. */
@Composable
private fun Working(games: GamesViewModel, modifier: Modifier) {
    val inks = LocalInks.current
    val scan = games.roms.scanning
    AnimatedVisibility(scan != null, modifier, enter = fadeIn(tween(Detents.OPEN)), exit = fadeOut(tween(Detents.OPEN))) {
        Text(
            stringResource(R.string.hand_scanning, scan?.found ?: 0), color = inks.onPrint, fontSize = 13.5.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 8.dp).background(inks.print, androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}
