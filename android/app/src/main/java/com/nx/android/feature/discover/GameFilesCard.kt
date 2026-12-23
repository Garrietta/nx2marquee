package com.nx.android.feature.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nx.android.R
import com.nx.android.core.ui.components.Hint
import com.nx.android.domain.discover.CatalogGame
import com.nx.android.domain.discover.ContentKind
import java.io.File

/**
 * A game's files in the player's sources, on the game's own panel in the library: an update or a DLC
 * to fetch, the base game again (a rebuild), each with the same row and action as on the Discover page.
 * The panel shows it only when there is a file; "All files" opens the game on the Discover page.
 *
 * @param label the game's name in the library (a game that is not in the porter's list is named by it)
 * @param onPortFile a base game's dump on this phone goes to the builds page
 */
@Composable
fun GameFilesCard(
    viewModel: DiscoverViewModel,
    titleId: String,
    label: String,
    onPortFile: (File) -> Unit,
    onOpenDiscover: (String) -> Unit,
) {
    val id = titleId.uppercase()
    val links = viewModel.filesOf(id)
    if (links.isEmpty()) return
    val game = viewModel.games.firstOrNull { it.titleId == id } ?: CatalogGame(id, label, false, "", emptyList())
    // the updates and the DLC first: on a game already in the library they are the news
    val shown = links.sortedBy { if (it.content == ContentKind.BASE) 1 else 0 }.take(MAX_ROWS)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.discover_files_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { onOpenDiscover(id) }) {
                Text(stringResource(R.string.lib_files_all), style = MaterialTheme.typography.labelLarge)
            }
        }
        Hint(stringResource(R.string.lib_files_hint))
        for (link in shown) {
            GameFileRow(
                link = link,
                progress = viewModel.downloads.progressOf(link.file.key),
                onAct = { viewModel.act(game, link, onPortFile) },
                onCancel = { viewModel.cancel(link) },
                act = if (game.recomp) R.string.recomp_build else R.string.discover_port,
            )
        }
    }
}

/** The panel shows this many; the rest are on the Discover page. */
private const val MAX_ROWS = 6
