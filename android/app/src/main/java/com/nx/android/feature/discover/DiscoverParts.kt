package com.nx.android.feature.discover

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.components.Hint
import com.nx.android.core.ui.components.sizeText
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.data.discover.DownloadProgress
import com.nx.android.domain.discover.CatalogGame
import com.nx.android.domain.discover.ContentKind
import com.nx.android.domain.discover.DiscoverFilter
import com.nx.android.domain.discover.LinkedFile
import com.nx.android.domain.discover.MatchBy
import com.nx.android.domain.discover.Readiness
import com.nx.android.domain.discover.SourceError
import com.nx.android.domain.discover.SourceFile
import com.nx.android.domain.discover.SourceKind
import com.nx.android.domain.discover.SourceStatus

/*
 * The pieces every page draws the player's files with: the Discover page, the library's "ready to port"
 * shelf, the builds page's suggestions and the game's panel all show a file the same way - its kind,
 * its name, where it is, and its one action - so a file looks the same wherever it turns up.
 */

/**
 * One file of a game: what it is, where it is, and the one thing to do with it - Port a base game's
 * dump on this phone, Unpack a zip on this phone, Download a file elsewhere. An update or a DLC on this
 * phone has no action: the porter reads it beside the base game.
 */
@Composable
internal fun GameFileRow(
    link: LinkedFile,
    progress: DownloadProgress?,
    onAct: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    /** What the base game's button says; null: the page has that button elsewhere. */
    act: Int? = R.string.discover_port,
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.04f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KindTag(link.content)
            Text(
                link.file.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SourceChip(sourceLabel(link.file), link.file.kind)
            link.file.sizeBytes?.takeIf { it > 0 }?.let { Hint(sizeText(it), size = 12.5.sp) }
            if (link.by == MatchBy.NAME) Hint(stringResource(R.string.discover_by_name), size = 12.5.sp)
            if (link.archive) Hint(stringResource(R.string.discover_zip), size = 12.5.sp)
            Spacer(Modifier.weight(1f))
            when {
                progress != null -> TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.common_cancel), fontSize = 12.sp)
                }
                link.file.kind == SourceKind.LOCAL && link.archive ->
                    SmallCapsule(stringResource(R.string.discover_unpack), primary = false, onClick = onAct)
                link.file.kind == SourceKind.LOCAL && link.content == ContentKind.BASE ->
                    if (act != null) SmallCapsule(stringResource(act), primary = true, onClick = onAct)
                    else Hint(stringResource(R.string.port_on_phone), size = 12.5.sp)
                link.file.kind == SourceKind.LOCAL ->
                    Hint(stringResource(R.string.discover_beside_base), size = 12.5.sp)
                else -> SmallCapsule(stringResource(R.string.common_download), primary = false, onClick = onAct)
            }
        }
        if (progress != null) TransferProgress(progress)
    }
}

/** A transfer's bar and its numbers (a download, or the unpacking of a zip). */
@Composable
internal fun TransferProgress(progress: DownloadProgress) {
    val fraction = progress.fraction
    if (fraction != null) {
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().height(4.dp),
            color = NxPalette.Building,
        )
    } else {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(4.dp), color = NxPalette.Building)
    }
    val amount = if (progress.total > 0) "${sizeText(progress.done)} / ${sizeText(progress.total)}" else sizeText(progress.done)
    Hint(
        if (progress.unpacking) stringResource(R.string.discover_unpacking, amount)
        else stringResource(R.string.discover_downloading, amount),
        size = 12.5.sp,
    )
}

/** One of the three things a port needs, ticked when it is there. */
@Composable
internal fun ReadyStep(done: Boolean, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            if (done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
            null,
            Modifier.size(16.dp),
            tint = if (done) NxPalette.Ready else NxPalette.Unbuilt,
        )
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (done) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A filter: the app's selection pill (cream when chosen, the quiet ground otherwise). */
@Composable
internal fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) NxPalette.Cream else NxPalette.Surface.copy(alpha = 0.7f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

/** Where a file is: a small tinted capsule (this phone green, the cloud orange, a server cream). */
@Composable
internal fun SourceChip(text: String, kind: SourceKind) {
    val color = sourceColor(kind)
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** The color of a source: this phone green, the cloud orange, a server cream. */
internal fun sourceColor(kind: SourceKind): Color = when (kind) {
    SourceKind.LOCAL -> NxPalette.Ready
    SourceKind.PREMIUMIZE -> NxPalette.Brand
    SourceKind.SERVER -> NxPalette.Cream
}

/** What a file is: base game, update or DLC. */
@Composable
internal fun KindTag(kind: ContentKind) {
    val text = stringResource(
        when (kind) {
            ContentKind.BASE -> R.string.discover_kind_base
            ContentKind.UPDATE -> R.string.discover_kind_update
            ContentKind.DLC -> R.string.discover_kind_dlc
        },
    )
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** A row's action: a small capsule, cream for the main one (Port), quiet for the rest. */
@Composable
internal fun SmallCapsule(text: String, primary: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
        colors = if (primary) {
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        } else {
            ButtonDefaults.buttonColors(
                containerColor = NxPalette.Cream.copy(alpha = 0.16f),
                contentColor = NxPalette.Cream,
            )
        },
        modifier = Modifier.height(32.dp),
    ) {
        Text(text, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
    }
}

/** A source's name on a page: this phone and Premiumize by kind, a server by its own name. */
@Composable
internal fun sourceLabel(file: SourceFile): String = when (file.kind) {
    SourceKind.LOCAL -> stringResource(R.string.discover_source_local)
    SourceKind.PREMIUMIZE -> stringResource(R.string.discover_source_premiumize)
    SourceKind.SERVER -> file.sourceName
}

@Composable
internal fun statusName(status: SourceStatus): String = when (status.kind) {
    SourceKind.LOCAL -> stringResource(R.string.discover_source_local)
    SourceKind.PREMIUMIZE -> stringResource(R.string.discover_source_premiumize)
    SourceKind.SERVER -> status.name
}

@StringRes
internal fun errorLabel(error: SourceError?): Int = when (error) {
    SourceError.AUTH -> R.string.discover_error_auth
    SourceError.NOT_A_LISTING -> R.string.discover_error_listing
    SourceError.HTTP -> R.string.discover_error_http
    SourceError.NETWORK, null -> R.string.discover_error_network
}

@StringRes
internal fun filterLabel(filter: DiscoverFilter): Int = when (filter) {
    DiscoverFilter.ALL -> R.string.discover_filter_all
    DiscoverFilter.PORTED -> R.string.discover_filter_ported
    DiscoverFilter.HAS_FILES -> R.string.discover_filter_files
    DiscoverFilter.READY -> R.string.discover_filter_ready
}

/** One status color per kind of game, the same palette the library and the builds page use. */
internal fun readinessColor(readiness: Readiness): Color = when (readiness) {
    Readiness.PLAYABLE -> NxPalette.Ready
    Readiness.IN_PROGRESS -> NxPalette.Building
    Readiness.EXPERIMENTAL -> NxPalette.Brand
    Readiness.PROFILE_ONLY -> NxPalette.Unbuilt
}

@StringRes
internal fun readinessLabel(game: CatalogGame): Int = when (game.readiness) {
    Readiness.PLAYABLE -> R.string.discover_status_playable
    Readiness.EXPERIMENTAL -> R.string.discover_status_experimental
    Readiness.PROFILE_ONLY -> R.string.discover_status_profile
    Readiness.IN_PROGRESS -> if (game.status == "boots") R.string.discover_status_boots else R.string.discover_status_wip
}
