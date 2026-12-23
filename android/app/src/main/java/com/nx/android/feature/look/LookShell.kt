package com.nx.android.feature.look

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.nx.android.domain.look.places
import com.nx.android.feature.switch2.HomeMenu
import com.nx.android.feature.switch2.HomeMenuActions
import com.nx.android.feature.switch2.ShellInsets
import com.nx.android.feature.switch2.SwitchSheet
import com.nx.android.feature.switch2.switchTap

/*
 * The shell of the Spotlight and the Shelf looks: one header with the page's name, the way to the four places and a
 * few round buttons; on the folded phone held upright the places move to the bottom, under the thumb. The pages are
 * full pages that fade over the home, not sheets.
 */

/** The places are in the header where there is room for them; a narrow upright window has them at the bottom. */
fun lookTopNav(layout: WindowLayout): Boolean = layout.widthDp >= 600f

private fun headerHeight(layout: WindowLayout): Dp = if (layout.short) 58.dp else 70.dp

private val BottomNav = 60.dp

/** What the looks' header and navigation cover, for the pages under them. */
@Composable
fun lookInsets(layout: WindowLayout, activityBar: Dp): ShellInsets {
    val density = LocalDensity.current
    val top = WindowInsets.safeDrawing.only(WindowInsetsSides.Top).getTop(density)
    val bottom = WindowInsets.navigationBars.getBottom(density)
    return with(density) {
        val dock = bottom.toDp() + if (lookTopNav(layout)) 14.dp else BottomNav + 10.dp
        ShellInsets(top = top.toDp() + headerHeight(layout), dock = dock, bottom = dock + activityBar)
    }
}

/** A look's name, as Settings and the menu say it. */
@Composable
fun lookName(look: AppLook): String = stringResource(
    when (look) {
        AppLook.HANDHELD -> R.string.look_handheld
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

/** The header's words: the app's name in Spotlight, the page's in Shelf. */
@Composable
private fun headerTitle(look: AppLook, page: SwitchSheet?): String =
    if (look != AppLook.SHELF) stringResource(R.string.look_wordmark)
    else stringResource(
        when (page) {
            null -> R.string.look_your_shelf
            SwitchSheet.PORTS -> R.string.look_the_shop
            SwitchSheet.BUILDS -> R.string.look_place_workshop
            SwitchSheet.COMMUNITY -> R.string.app_tab_community
            SwitchSheet.SETTINGS -> R.string.app_tab_settings
            SwitchSheet.FAQ -> R.string.app_faq
            SwitchSheet.GAMES -> R.string.look_every_game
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
 * The header: the name, the places (where there is room), the downloads while there are some, a mark when the porting
 * environment needs a look, the search, the page's own button and the menu.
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
    menu: HomeMenuActions,
    modifier: Modifier = Modifier,
) {
    val layout = LocalWindowLayout.current
    val topNav = lookTopNav(layout)
    val shelf = look == AppLook.SHELF
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .height(headerHeight(layout))
            .padding(start = if (topNav) 28.dp else 22.dp, end = if (topNav) 20.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // the wordmark gives way first: the places matter more than the app's name
        val titleShown = !topNav || layout.widthDp >= if (shelf) 840f else 780f
        if (titleShown) {
            Text(
                headerTitle(look, page),
                color = Color.White,
                fontSize = if (shelf) (if (topNav) 28.sp else 30.sp) else 21.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.3).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (topNav) Modifier.padding(end = 18.dp) else Modifier.weight(1f),
            )
        }
        if (topNav) {
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(2.dp, if (shelf) Alignment.End else Alignment.Start),
                verticalAlignment = Alignment.CenterVertically,
            ) { Places(look, page, navFocus, onPlace) }
            Spacer(Modifier.width(8.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DownloadsPill(look, downloads, onDownloads)
            if (chip == EnvCheck.Chip.NOT_READY || chip == EnvCheck.Chip.HINT) {
                HeaderButton(look, Icons.Filled.PriorityHigh, stringResource(R.string.env_chip_not_ready), NxPalette.Building, onChip)
            }
            if (onSearch != null) HeaderButton(look, Icons.Filled.Search, stringResource(R.string.store_search), onClick = onSearch)
            if (onSystems != null) HeaderButton(look, Icons.Filled.FilterList, stringResource(R.string.store_choose_systems), onClick = onSystems)
            else if (!shelf && page != SwitchSheet.SETTINGS) {
                HeaderButton(look, Icons.Filled.Settings, stringResource(R.string.app_tab_settings)) { onPlace(LookPlace.SETTINGS) }
            }
            Box {
                HeaderButton(look, Icons.Filled.MoreVert, stringResource(R.string.app_more)) { menuOpen = true }
                HomeMenu(menuOpen, { menuOpen = false }, menu)
            }
        }
    }
}

/** A round button of the header (a square one in Shelf, as its other buttons are). */
@Composable
private fun HeaderButton(look: AppLook, icon: ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) {
    val view = LocalView.current
    val shape: Shape = if (look == AppLook.SHELF) RoundedCornerShape(12.dp) else CircleShape
    Box(
        Modifier
            .size(46.dp)
            .clip(shape)
            .background(if (look == AppLook.SHELF) ShelfRoom.Well else NxPalette.Background.copy(alpha = 0.55f))
            .clickable(role = Role.Button, onClickLabel = label) { view.switchTap(); onClick() },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(22.dp), tint = tint) }
}

@Composable
private fun DownloadsPill(look: AppLook, read: () -> List<DownloadProgress>, onClick: () -> Unit) {
    val downloads = read()
    if (downloads.isEmpty()) return
    val known = downloads.filter { it.total > 0 }
    val percent = if (known.isEmpty()) null
    else (known.sumOf { it.done } * 100 / known.sumOf { it.total }.coerceAtLeast(1)).toInt().coerceIn(0, 100)
    Row(
        Modifier
            .heightIn(min = 46.dp)
            .clip(if (look == AppLook.SHELF) RoundedCornerShape(12.dp) else RoundedCornerShape(50))
            .background(if (look == AppLook.SHELF) ShelfRoom.Well else NxPalette.Background.copy(alpha = 0.55f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Filled.Download, stringResource(R.string.app_downloads), Modifier.size(18.dp), tint = Color.White)
        Text(if (percent != null) "$percent%" else "${downloads.size}", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** The ground under those places: the page fades out just over them, so nothing shows through their words. */
fun Modifier.placesFloor(): Modifier = drawBehind {
    val ground = NxPalette.Background
    val melt = 22.dp.toPx()
    drawRect(
        Brush.verticalGradient(0f to ground.copy(alpha = 0f), 1f to ground, startY = -melt, endY = 0f),
        Offset(0f, -melt), Size(size.width, melt),
    )
    drawRect(ground)
}

/** The places at the foot of a narrow upright window. */
@Composable
fun LookBottomNav(look: AppLook, page: SwitchSheet?, navFocus: Int?, onPlace: (LookPlace) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
            .height(BottomNav + 6.dp)
            .padding(start = 14.dp, end = 14.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) { Places(look, page, navFocus, onPlace) }
}

@Composable
private fun Places(look: AppLook, page: SwitchSheet?, navFocus: Int?, onPlace: (LookPlace) -> Unit) {
    val view = LocalView.current
    val at = placeOf(page)
    look.places().forEachIndexed { i, place ->
        PlacePill(look, placeName(look, place), chosen = place == at, focused = navFocus == i) {
            view.switchTap()
            onPlace(place)
        }
    }
}

@Composable
private fun PlacePill(look: AppLook, label: String, chosen: Boolean, focused: Boolean, onClick: () -> Unit) {
    val shelf = look == AppLook.SHELF
    val shape: Shape = if (shelf) RoundedCornerShape(12.dp) else RoundedCornerShape(50)
    val on = if (shelf) ShelfRoom.Wood else Color.White
    val ground by animateColorAsState(if (chosen) on else on.copy(alpha = 0f), tween(180), label = "place")
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(ground)
            .then(if (focused) Modifier.border(3.dp, NxPalette.Accent, shape) else Modifier)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { selected = chosen }
            .padding(horizontal = if (lookTopNav(LocalWindowLayout.current)) 14.dp else 17.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (!chosen) Color.White else if (shelf) ShelfRoom.Ink else NxPalette.OnCream,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** The pages over the home: each a full page on [ground], faded in; no page (null) leaves the home in sight. */
@Composable
fun LookPageHost(page: SwitchSheet?, ground: Color, content: @Composable (SwitchSheet) -> Unit) {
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
                .background(ground)
                // the page keeps its touches: nothing falls through to the home under it
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
        ) { holder.SaveableStateProvider(shown.name) { content(shown) } }
    }
}
