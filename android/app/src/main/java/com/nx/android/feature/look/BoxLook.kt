package com.nx.android.feature.look

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import com.nx.android.core.image.readable
import com.nx.android.data.catalog.GameArt
import com.nx.android.data.look.BoxLooks
import com.nx.android.domain.look.BoxLook
import com.nx.android.domain.look.BoxPaint
import com.nx.android.domain.look.BoxSource
import com.nx.android.domain.look.ShelfMedia
import com.nx.android.domain.catalog.GameItem
import com.nx.android.feature.games.GamesViewModel

/**
 * The look the picture at [picture] gives a box; null until it is worked out. [icon]: the picture itself, when it is an app's icon
 * and no file.
 */
@Composable
internal fun rememberBoxLook(looks: BoxLooks, picture: String?, media: ShelfMedia, source: BoxSource, icon: ImageBitmap? = null): BoxLook? {
    if (picture == null) return null
    val look = looks.of(picture, media, source)
    LaunchedEffect(picture, media, source, icon != null) {
        if (icon != null) looks.want(picture, media, source) { readable(icon.asAndroidBitmap()) } else looks.want(picture, media, source)
    }
    return look
}

/**
 * The colours of a game's spine, from the same picture its front would show: a shelf of spines must not decode a hundred posters.
 */
@Composable
internal fun rememberSpinePaint(viewModel: GamesViewModel, item: GameItem, media: ShelfMedia): BoxPaint? {
    if (media.sheet.plainSpine) return null
    val scan = viewModel.boxScanUrl(item)?.let { viewModel.boxScan(it) }
    val info = viewModel.infoOf(item)
    val art = info?.art
    val pkg = item.packageName
    return when {
        scan != null -> rememberBoxLook(viewModel.looks, scan, media, BoxSource.SCAN)
        art != null && info.picked -> rememberBoxLook(viewModel.looks, art + GameArt.WHOLE, media, BoxSource.PICKED)
            ?: rememberBoxLook(viewModel.looks, art, media, BoxSource.ART)
        art != null -> rememberBoxLook(viewModel.looks, art, media, BoxSource.ART)
        // no picture: the app's own icon, if it is one
        pkg != null -> viewModel.looks.of(BoxLooks.icon(pkg), media, BoxSource.ART).also {
            LaunchedEffect(pkg) { viewModel.looks.want(BoxLooks.icon(pkg), media, BoxSource.ART) { viewModel.apps.icon(pkg)?.let { i -> readable(i.asAndroidBitmap()) } } }
        }
        else -> null
    }?.paint
}
