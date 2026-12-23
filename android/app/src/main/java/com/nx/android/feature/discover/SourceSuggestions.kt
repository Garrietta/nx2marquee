package com.nx.android.feature.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.nx.android.R
import com.nx.android.core.ui.components.Hint
import com.nx.android.core.ui.components.Section
import com.nx.android.core.ui.components.StatusDot
import com.nx.android.domain.discover.ContentKind
import com.nx.android.domain.discover.SourceKind
import java.io.File

/**
 * The builds page's other way in: instead of browsing the phone for a file, the games the player can
 * port now - their dumps are in the player's sources ([DiscoverViewModel.readyToPort]). A dump on this
 * phone is handed to the builds page in one tap; one elsewhere is downloaded first (its progress is in
 * the activity bar, and the row turns to Port when it lands). Nothing shows when there is nothing ready.
 *
 * @param onPortFile the builds page's own "set the target"
 */
@Composable
fun SourceSuggestions(
    viewModel: DiscoverViewModel,
    onPortFile: (File) -> Unit,
    onOpenGame: (String) -> Unit,
    onSeeAll: () -> Unit,
) {
    val ready = viewModel.readyToPort
    if (ready.isEmpty()) return
    Section(stringResource(R.string.builds_from_sources)) {
        Hint(stringResource(R.string.builds_from_sources_hint))
        for (game in ready.take(MAX_ROWS)) {
            val local = viewModel.localBase(game.titleId)
            val base = local ?: viewModel.filesOf(game.titleId).firstOrNull { it.content == ContentKind.BASE }
            val progress = base?.let { viewModel.downloads.progressOf(it.file.key) }
            val shape = RoundedCornerShape(12.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(Color.White.copy(alpha = 0.04f))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                    .clickable { onOpenGame(game.titleId) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(readinessColor(game.readiness), size = 8.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            game.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            base?.let { SourceChip(sourceLabel(it.file), it.file.kind) }
                            Text(
                                stringResource(readinessLabel(game)),
                                style = MaterialTheme.typography.labelSmall,
                                color = readinessColor(game.readiness),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    when {
                        progress != null -> TextButton(onClick = { base?.let { viewModel.cancel(it) } }) {
                            Text(stringResource(R.string.common_cancel), style = MaterialTheme.typography.labelLarge)
                        }
                        local != null -> SmallCapsule(stringResource(if (game.recomp) R.string.recomp_build else R.string.discover_port), primary = true) {
                            viewModel.act(game, local, onPortFile)
                        }
                        base != null && base.file.kind == SourceKind.LOCAL ->
                            SmallCapsule(stringResource(R.string.discover_unpack), primary = false) {
                                viewModel.act(game, base, onPortFile)
                            }
                        base != null -> SmallCapsule(stringResource(R.string.common_download), primary = false) {
                            viewModel.act(game, base, onPortFile)
                        }
                    }
                }
                if (progress != null) TransferProgress(progress)
            }
        }
        if (ready.size > MAX_ROWS) {
            TextButton(onClick = onSeeAll) {
                Text(stringResource(R.string.builds_from_sources_more, ready.size - MAX_ROWS), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** The page lists this many; the rest are on the Discover page. */
private const val MAX_ROWS = 5
