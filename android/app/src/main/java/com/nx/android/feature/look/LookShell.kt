package com.nx.android.feature.look

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.layout.LocalWindowLayout
import com.nx.android.core.ui.layout.WindowLayout
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.core.ui.theme.ShelfRoom
import com.nx.android.data.discover.DownloadProgress
import com.nx.android.domain.EnvCheck
import com.nx.android.domain.look.AppLook
import com.nx.android.domain.look.LookPlace
import com.nx.android.domain.look.ShelfSort
import com.nx.android.domain.look.places
import com.nx.android.feature.switch2.HomeMenu
import com.nx.android.feature.switch2.HomeMenuActions
import com.nx.android.feature.switch2.ShellInsets
import com.nx.android.feature.switch2.SwitchSheet
import com.nx.android.feature.switch2.switchTap

/*
 * The shell of the Spotlight and the Shelf looks: a header with the page's name and a few buttons, and the four places at
 * the foot, under the thumb, folded and unfolded alike. Only a window too short for both (the cover screen on its side)
 * has the places in its header. The pages are full pages that fade over the home, not sheets.
 */

/** Room for two panes: the unfolded phone, a tablet, the cover screen on its side. */
fun lookWide(layout: WindowLayout): Boolean = layout.widthDp >= 600f

/** The places are in the header: there is no height to give away at the foot. */
fun lookTopNav(layout: WindowLayout): Boolean = layout.short && lookWide(layout)

private fun headerHeight(layout: WindowLayout): Dp = if (layout.short) 54.dp else 60.dp

/** How tall the places at the foot are, over the phone's own bar. */
private fun navHeight(look: AppLook, layout: WindowLayout): Dp = when {
    look == AppLook.SHELF -> if (lookWide(layout)) 62.dp else 70.dp
    else -> if (lookWide(layout)) 60.dp else 66.dp
}

/** What the looks' header and navigation cover, for the pages under them. */
@Composable
fun lookInsets(look: AppLook, layout: WindowLayout, activityBar: Dp): ShellInsets {
    val density = LocalDensity.current
    val top = WindowInsets.safeDrawing.only(WindowInsetsSides.Top).getTop(density)
    val bottom = WindowInsets.navigationBars.getBottom(density)
    return with(density) {
        val dock = bottom.toDp() + if (lookTopNav(layout)) 8.dp else navHeight(look, layout)
        ShellInsets(top = top.toDp() + headerHeight(layout), dock = dock, bottom = dock + activityBar)
    }
}

/** A look's name, as Settings and the menu say it. */
@Composable
fun lookName(look: AppLook): String = stringResource(
    when (look) {
        AppLook.SPOTLIGHT -> R.string.look_spotlight
        AppLook.SHELF -> R.string.look_shelf
        AppLook.SWITCH2 -> R.string.look_switch2
    },
)

@Composable
private fun placeName(look: AppLook, place: LookPlace): String = stringResource(
    when (place) {
        LookPlace.HOME -> if (look == AppLook.SHELF) R.string.look_place_shelf else R.string.home_go_home
        LookPlace.PORTS -> if (look == AppLook.SHELF) R.string.look_place_shop else R.string.games_ports
        LookPlace.GAMES -> R.string.look_place_library
        LookPlace.BUILDS -> if (look == AppLook.SHELF) R.string.look_place_workshop else R.string.app_tab_builds
        LookPlace.SETTINGS -> R.string.app_tab_settings
    },
)

/** Books on a shelf, for the Shelf look's home: no icon of the set has them. */
private val Books: ImageVector by lazy(LazyThreadSafetyMode.PUBLICATION) {
    ImageVector.Builder("Books", 24.dp, 24.dp, 24f, 24f)
        .addPath(addPathNodes("M4 3h3v14H4zM8.5 3h3v14h-3zM13.2 4l3-.8L20 16.6l-3 .8zM3 18.6h18V21H3z"), fill = SolidColor(Color.Black))
        .build()
}

private fun placeIcon(look: AppLook, place: LookPlace): ImageVector = when (place) {
    LookPlace.HOME -> if (look == AppLook.SHELF) Books else Icons.Filled.Home
    LookPlace.PORTS -> Icons.Filled.Storefront
    LookPlace.GAMES -> Icons.Filled.GridView
    LookPlace.BUILDS -> Icons.Filled.Build
    LookPlace.SETTINGS -> Icons.Filled.Settings
}

/** The header's words: the page's name; on the Spotlight home the app's. */
@Composable
private fun headerTitle(look: AppLook, page: SwitchSheet?): String = stringResource(
    when (page) {
        null -> if (look == AppLook.SHELF) R.string.look_your_shelf else R.string.look_wordmark
        SwitchSheet.PORTS -> if (look == AppLook.SHELF) R.string.look_the_shop else R.string.games_ports
        SwitchSheet.BUILDS -> if (look == AppLook.SHELF) R.string.look_place_workshop else R.string.app_tab_builds
        SwitchSheet.COMMUNITY -> R.string.app_tab_community
        SwitchSheet.SETTINGS -> R.string.app_tab_settings
        SwitchSheet.FAQ -> R.string.app_faq
        SwitchSheet.GAMES -> if (look == AppLook.SHELF) R.string.look_every_game else R.string.look_place_library
    },
)

/** Which place a page is: null for one that is in the menu only. */
fun placeOf(page: SwitchSheet?): LookPlace? = when (page) {
    null -> LookPlace.HOME
    SwitchSheet.PORTS -> LookPlace.PORTS
    SwitchSheet.GAMES -> LookPlace.GAMES
    SwitchSheet.BUILDS -> LookPlace.BUILDS
    SwitchSheet.SETTINGS -> LookPlace.SETTINGS
    SwitchSheet.COMMUNITY, SwitchSheet.FAQ -> null
}

/**
 * The header: the page's name, the places on a short window, the downloads while there are some, a mark when the porting
 * environment needs a look, the shelf's order, the search, the page's own button and the menu.
 */
@Composable
fun LookHeader(
    look: AppLook,
    page: SwitchSheet?,
    navFocus: Int?,
    onPlace: (LookPlace) -> Unit,
    downloads: () -> List<DownloadProgress>,
    onDownloads: () -> Unit,
    chip: EnvCheck.Chip,
    onChip: () -> Unit,
    onSearch: (() -> Unit)?,
    /** The Ports page's own button: which systems it shows. */
    onSystems: (() -> Unit)?,
    /** The Shelf home's order, and what changes it. */
    sort: ShelfSort?,
    onSort: (ShelfSort) -> Unit,
    menu: HomeMenuActions,
    modifier: Modifier = Modifier,
) {
    val layout = LocalWindowLayout.current
    val topNav = lookTopNav(layout)
    val wide = lookWide(layout)
    val shelf = look == AppLook.SHELF
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .height(headerHeight(layout))
            .padding(start = if (!wide) 22.dp else if (shelf) 28.dp else 36.dp, end = if (wide) 14.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // on a short window the places matter more than the page's name
        if (!topNav || layout.widthDp >= 840f) Text(
            headerTitle(look, page),
            color = Color.White,
            fontSize = if (shelf) 25.sp else 19.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.25).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (topNav) Modifier.padding(end = 18.dp) else Modifier.weight(1f),
        )
        if (topNav) {
            FirstFit(
                listOf<@Composable () -> Unit>(
                    { ShortPlaces(look, page, navFocus, everyName = true, onPlace) },
                    { ShortPlaces(look, page, navFocus, everyName = false, onPlace) },
                ),
                Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
        }
        DownloadsPill(look, downloads, onDownloads)
        if (sort != null) SortMenu(sort, onSort)
        if (chip == EnvCheck.Chip.NOT_READY || chip == EnvCheck.Chip.HINT) {
            HeaderButton(Icons.Filled.PriorityHigh, stringResource(R.string.env_chip_not_ready), NxPalette.Building, onChip)
        }
        if (onSearch != null) HeaderButton(Icons.Filled.Search, stringResource(R.string.store_search), onClick = onSearch)
        if (onSystems != null) HeaderButton(Icons.Filled.FilterList, stringResource(R.string.store_choose_systems), onClick = onSystems)
        else if (!shelf && page != SwitchSheet.SETTINGS) {
            HeaderButton(Icons.Filled.Settings, stringResource(R.string.app_tab_settings)) { onPlace(LookPlace.SETTINGS) }
        }
        Box {
            HeaderButton(Icons.Filled.MoreVert, stringResource(R.string.app_more)) { menuOpen = true }
            HomeMenu(menuOpen, { menuOpen = false }, menu)
        }
    }
}

/** A button of the header: an icon on nothing, with the room of a finger round it. */
@Composable
private fun HeaderButton(icon: ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) {
    val view = LocalView.current
    Box(
        Modifier
            .size(width = 46.dp, height = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = label) { view.switchTap(); onClick() },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(24.dp), tint = tint) }
}

/** The order of the shelves: one button that says what it is, and the others in its menu. */
@Composable
private fun SortMenu(sort: ShelfSort, onSort: (ShelfSort) -> Unit) {
    val view = LocalView.current
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(end = 2.dp)) {
        Row(
            Modifier
                .height(44.dp)
                .padding(vertical = 3.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ShelfRoom.Night.copy(alpha = 0.32f))
                .clickable(role = Role.DropdownList) { view.switchTap(); open = true }
                .padding(start = 13.dp, end = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(sortName(sort), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(24.dp), tint = Color.White)
        }
        DropdownMenu(open, onDismissRequest = { open = false }, shape = RoundedCornerShape(12.dp), containerColor = ShelfRoom.Paper) {
            for (s in ShelfSort.entries) DropdownMenuItem(
                text = { Text(sortName(s), color = ShelfRoom.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
                trailingIcon = { if (s == sort) Icon(Icons.Filled.Check, null, Modifier.size(20.dp), tint = ShelfRoom.Ink) },
                onClick = { open = false; onSort(s) },
                modifier = if (s == sort) Modifier.background(ShelfRoom.PaperPicked) else Modifier,
            )
        }
    }
}

@Composable
private fun sortName(sort: ShelfSort): String = stringResource(
    when (sort) {
        ShelfSort.CONSOLE -> R.string.look_sort_console
        ShelfSort.RECENT -> R.string.look_sort_recent
        ShelfSort.NAME -> R.string.look_sort_name
    },
)

@Composable
private fun DownloadsPill(look: AppLook, read: () -> List<DownloadProgress>, onClick: () -> Unit) {
    val downloads = read()
    if (downloads.isEmpty()) return
    val known = downloads.filter { it.total > 0 }
    val percent = if (known.isEmpty()) null
    else (known.sumOf { it.done } * 100 / known.sumOf { it.total }.coerceAtLeast(1)).toInt().coerceIn(0, 100)
    Row(
        Modifier
            .padding(end = 4.dp)
            .heightIn(min = 38.dp)
            .clip(if (look == AppLook.SHELF) RoundedCornerShape(10.dp) else RoundedCornerShape(50))
            .background(if (look == AppLook.SHELF) ShelfRoom.Night.copy(alpha = 0.32f) else Color.White.copy(alpha = 0.18f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(Icons.Filled.Download, stringResource(R.string.app_downloads), Modifier.size(18.dp), tint = Color.White)
        Text(if (percent != null) "$percent%" else "${downloads.size}", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** The ground under the places over a page: the page fades out just over them, so nothing shows through their words. */
fun Modifier.placesFloor(): Modifier = drawBehind {
    val ground = NxPalette.Background
    val melt = 22.dp.toPx()
    drawRect(
        Brush.verticalGradient(0f to ground.copy(alpha = 0f), 1f to ground, startY = -melt, endY = 0f),
        Offset(0f, -melt), Size(size.width, melt),
    )
    drawRect(ground)
}

// ---- the places ---------------------------------------------------------------------------------------------

/**
 * The places at the foot of the window. Spotlight: words and icons on the page itself, a small lamp over the one that is
 * open. Shelf: the bookcase's plinth, the open one on a piece of maple.
 */
@Composable
fun LookBottomNav(look: AppLook, page: SwitchSheet?, navFocus: Int?, onPlace: (LookPlace) -> Unit, modifier: Modifier = Modifier) {
    val layout = LocalWindowLayout.current
    val wide = lookWide(layout)
    val shelf = look == AppLook.SHELF
    val at = placeOf(page)
    val board = if (shelf) Maple.board() else null
    Row(
        modifier
            .fillMaxWidth()
            .then(if (shelf) Modifier.plinth() else Modifier)
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .height(navHeight(look, layout))
            .padding(horizontal = if (wide && !shelf) 24.dp else 10.dp, vertical = if (shelf) 7.dp else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        look.places().forEachIndexed { i, place ->
            Place(
                placeIcon(look, place), placeName(look, place), chosen = place == at, focused = navFocus == i, beside = wide, shape = if (shelf) RoundedCornerShape(11.dp) else RoundedCornerShape(16.dp),
                chosenInk = if (shelf) ShelfRoom.Ink else Color.White, ink = if (shelf) ShelfRoom.PlinthInk else Color.White.copy(alpha = 0.66f),
                ground = { on -> if (shelf) Modifier.mapleChip(board, on) else Modifier.lampOverPlace(on) },
                modifier = if (wide && !shelf) Modifier else Modifier.weight(1f),
            ) { onPlace(place) }
        }
    }
}

/** One place: its icon with its name under it, or beside it where there is room; not [named], the icon alone. */
@Composable
private fun Place(
    icon: ImageVector, label: String, chosen: Boolean, focused: Boolean, beside: Boolean, shape: Shape, chosenInk: Color, ink: Color,
    ground: (() -> Float) -> Modifier, modifier: Modifier, named: Boolean = true, onClick: () -> Unit,
) {
    val view = LocalView.current
    val on by animateFloatAsState(if (chosen) 1f else 0f, tween(200, easing = FastOutSlowInEasing), label = "place")
    val color = lerp(ink, chosenInk, on)
    val body = modifier
        .fillMaxHeight()
        .clip(shape)
        .then(ground { on })
        .then(if (focused) Modifier.border(3.dp, NxPalette.Accent, shape) else Modifier)
        .clickable(role = Role.Tab) { view.switchTap(); onClick() }
        .semantics { selected = chosen }
    val words = @Composable {
        Text(label, color = color, fontSize = if (beside) 15.sp else 12.5.sp, lineHeight = 16.sp, fontWeight = if (chosen) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
    if (beside) Row(
        body.padding(horizontal = if (named) 20.dp else 15.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, if (named) null else label, Modifier.size(23.dp), tint = color)
        if (named) words()
    } else Column(body, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, Modifier.size(24.dp), tint = color)
        words()
    }
}

/** Spotlight's mark over the open place: a small lamp at the top edge, its light falling on the icon. */
private fun Modifier.lampOverPlace(on: () -> Float): Modifier = drawWithCache {
    val mid = size.width / 2
    val bar = Size(32.dp.toPx(), 3.dp.toPx())
    val light = softLight(mid, 0f, 40.dp.toPx(), 34.dp.toPx(), 0f to Color.White.copy(alpha = 0.34f), 0.5f to Color.White.copy(alpha = 0.12f), 1f to Color.White.copy(alpha = 0f))
    onDrawBehind {
        val a = on()
        if (a < 0.01f) return@onDrawBehind
        drawRect(light, alpha = a)
        val w = bar.width * (0.4f + 0.6f * a)
        drawRoundRect(Color.White.copy(alpha = a), Offset(mid - w / 2, 0f), Size(w, bar.height), CornerRadius(bar.height / 2))
    }
}

/** The bookcase's plinth: dark paint, a line of light along its top, and the shade over it. */
private fun Modifier.plinth(): Modifier = drawBehind {
    val fall = 18.dp.toPx()
    drawRect(Brush.verticalGradient(listOf(ShelfRoom.Night.copy(alpha = 0f), ShelfRoom.Night.copy(alpha = 0.46f)), startY = -fall, endY = 0f), Offset(0f, -fall), Size(size.width, fall))
    drawRect(ShelfRoom.Plinth)
    drawRect(ShelfRoom.Lamp.copy(alpha = 0.46f), size = Size(size.width, 1.5.dp.toPx()))
}

/** The places in the header of a short window, the open one filled; without [everyName] only that one says its name. */
@Composable
private fun ShortPlaces(look: AppLook, page: SwitchSheet?, navFocus: Int?, everyName: Boolean, onPlace: (LookPlace) -> Unit) {
    val at = placeOf(page)
    val shelf = look == AppLook.SHELF
    val board = if (shelf) Maple.board() else null
    val shape: Shape = if (shelf) RoundedCornerShape(11.dp) else RoundedCornerShape(50)
    Row(Modifier.height(46.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        look.places().forEachIndexed { i, place ->
            Place(
                placeIcon(look, place), placeName(look, place), chosen = place == at, focused = navFocus == i, beside = true, shape = shape,
                chosenInk = if (shelf) ShelfRoom.Ink else NxPalette.OnCream, ink = Color.White.copy(alpha = 0.8f),
                ground = { on -> if (shelf) Modifier.mapleChip(board, on) else Modifier.drawBehind { drawRect(Color.White.copy(alpha = on())) } },
                modifier = Modifier, named = everyName || place == at,
            ) { onPlace(place) }
        }
    }
}

/** The pages over the home: each a full page on [ground], faded in; no page (null) leaves the home in sight. */
@Composable
fun LookPageHost(page: SwitchSheet?, ground: Modifier, content: @Composable (SwitchSheet) -> Unit) {
    val holder = rememberSaveableStateHolder()
    AnimatedContent(
        targetState = page,
        transitionSpec = {
            (fadeIn(tween(200)) + scaleIn(tween(260, easing = FastOutSlowInEasing), initialScale = 0.985f)) togetherWith fadeOut(tween(150))
        },
        label = "lookPage",
        modifier = Modifier.fillMaxSize(),
    ) { shown ->
        if (shown == null) Box(Modifier.fillMaxSize())
        else Box(
            Modifier
                .fillMaxSize()
                .then(ground)
                // the page keeps its touches: nothing falls through to the home under it
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
        ) { holder.SaveableStateProvider(shown.name) { content(shown) } }
    }
}
