package com.nx.android.feature.discover

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.components.Hint
import com.nx.android.core.ui.components.sizeText
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.domain.discover.SourceFile

/**
 * A game's magnet links from the player's server list (Marquee's magnet section): each with Copy, which
 * puts the link on the clipboard for the player's torrent app. The app is not a torrent client, so a
 * magnet is never downloaded here; once its file is in a folder the sources read, it shows up as a file.
 */
@Composable
internal fun MagnetLinks(magnets: List<SourceFile>) {
    if (magnets.isEmpty()) return
    val ctx = LocalContext.current
    Text(
        stringResource(R.string.discover_magnets_title),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 4.dp),
    )
    Hint(stringResource(R.string.discover_magnets_hint), size = 12.5.sp)
    for (m in magnets) MagnetRow(m) { copyMagnet(ctx, m) }
}

@Composable
private fun MagnetRow(magnet: SourceFile, onCopy: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.04f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(magnet.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MagnetChip()
            Hint(sourceLabel(magnet), size = 12.5.sp)
            magnet.sizeBytes?.takeIf { it > 0 }?.let { Hint(sizeText(it), size = 12.5.sp) }
            Spacer(Modifier.weight(1f))
            SmallCapsule(stringResource(R.string.discover_copy_link), primary = false, onClick = onCopy)
        }
    }
}

/** The small "magnet" tag: on a magnet row, and on a list row whose game has magnet links. */
@Composable
internal fun MagnetChip() {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(NxPalette.Brand.copy(alpha = 0.16f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(Icons.Filled.Link, null, Modifier.size(11.dp), tint = NxPalette.Brand)
        Text(stringResource(R.string.discover_magnet), color = NxPalette.Brand, fontSize = 11.5.sp, maxLines = 1)
    }
}

/** The link onto the clipboard; below Android 13 a toast says so (from 13 on the system shows its own). */
private fun copyMagnet(ctx: Context, magnet: SourceFile) {
    val clipboard = ctx.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(magnet.name, magnet.location))
    if (Build.VERSION.SDK_INT < 33) Toast.makeText(ctx, R.string.discover_link_copied, Toast.LENGTH_SHORT).show()
}
