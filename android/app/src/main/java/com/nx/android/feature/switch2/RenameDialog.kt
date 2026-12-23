package com.nx.android.feature.switch2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.nx.android.R
import com.nx.android.domain.catalog.GameItem
import com.nx.android.domain.catalog.renamed

/**
 * A game's name, as the player wants it shown: the field opens on the name it shows now, all of it
 * selected so typing replaces it; "Its own name" goes back to the file's or the app's. The name is used
 * on the home, in the library, on the launch and for the art services' searches.
 */
@Composable
fun RenameDialog(item: GameItem?, onRename: (GameItem, String?) -> Unit, onDismiss: () -> Unit) {
    val game = item ?: return
    val own = game.renamed(null).title
    var field by remember(game.key) { mutableStateOf(TextFieldValue(game.title, TextRange(0, game.title.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(game.key) { runCatching { focus.requestFocus() } }
    fun save() {
        onRename(game, field.text)
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.games_rename_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = field,
                    onValueChange = { field = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.games_rename_hint, own),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { save() }, enabled = field.text.isNotBlank()) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = {
            if (game.rename != null) {
                TextButton(onClick = { onRename(game, null); onDismiss() }) { Text(stringResource(R.string.games_rename_reset)) }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
            }
        },
    )
}
