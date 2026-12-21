package com.nx.android.feature.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nx.android.R
import com.nx.android.core.ui.components.NoteRow
import com.nx.android.core.ui.components.QuietButton
import com.nx.android.core.ui.components.SubtitleRow
import com.nx.android.core.ui.components.SwitchRow
import com.nx.android.domain.ports.PortSystems
import com.nx.android.domain.ports.SystemFamily

/**
 * Settings > Ports: which systems the Ports page shows. Every system the catalog has, by maker (Nintendo,
 * PlayStation, Xbox, the rest), each with its number of games and a switch. A system turned off is gone from the
 * page - its cards, its chip, its counts - and from the library's ready shelf. Out of the box the page shows every
 * Nintendo system, the PlayStation consoles (not the handhelds) and every Xbox; a system the catalog adds later
 * follows its maker's default until the player chooses.
 */
@Composable
fun PortSystemsSection(viewModel: DiscoverViewModel) {
    NoteRow(stringResource(R.string.set_ports_note))
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        QuietButton(stringResource(R.string.set_ports_defaults), onClick = { viewModel.defaultSystems() })
        QuietButton(stringResource(R.string.set_ports_show_all), onClick = { viewModel.showAllSystems() })
    }
    val systems = viewModel.allPlatforms
    if (systems.isEmpty()) {
        NoteRow(stringResource(R.string.discover_loading))
        return
    }
    for (family in SystemFamily.entries) {
        val ofFamily = systems.filter { PortSystems.family(it.id, it.name) == family }
        if (ofFamily.isEmpty()) continue
        SubtitleRow(stringResource(familyLabel(family)))
        for (system in ofFamily) {
            SwitchRow(
                title = system.name,
                checked = viewModel.systemShown(system.id),
                note = pluralStringResource(R.plurals.set_ports_games, system.count, system.count),
                onChange = { viewModel.setSystemShown(system.id, it) },
            )
        }
    }
}

private fun familyLabel(family: SystemFamily): Int = when (family) {
    SystemFamily.NINTENDO -> R.string.set_family_nintendo
    SystemFamily.PLAYSTATION -> R.string.set_family_playstation
    SystemFamily.XBOX -> R.string.set_family_xbox
    SystemFamily.OTHER -> R.string.set_family_other
}
