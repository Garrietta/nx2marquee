package com.nx.android.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.PictureInPicture
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nx.android.R

private val Red = Color(0xFFE60012)
private val Ink = Color(0xFF2D2D2D)
private val Soft = Color(0xFF8A8A8A)
private val Card = Color(0xFFF5F5F5)
private val Focus = Color(0xFF00C3E3)

/**
 * What the player draws over the game: the loading card, an error with a way out, and the pause menu - a white
 * Switch-style sheet whose rows a finger, the D-pad or a controller's buttons work.
 */
@Composable
fun PlayerOverlay(
    title: String,
    systemName: String,
    loading: Boolean,
    error: String?,
    menuOpen: Boolean,
    padShown: Boolean,
    /** Whether a two-screen console shows one screen large; null for the others. */
    oneScreen: Boolean?,
    hasSlot: Boolean,
    onResume: () -> Unit,
    onSaveState: () -> Unit,
    onLoadState: () -> Unit,
    onReset: () -> Unit,
    onTogglePad: () -> Unit,
    onToggleOne: () -> Unit,
    onSwap: () -> Unit,
    onQuit: () -> Unit,
) {
    when {
        error != null -> Scrim {
            Sheet {
                Text(title, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                Text(error, color = Ink, fontSize = 14.sp)
                Spacer(Modifier.height(18.dp))
                MenuRow(Icons.AutoMirrored.Filled.ExitToApp, stringResource(R.string.player_close), first = true, onClick = onQuit)
            }
        }
        loading -> Scrim(dark = 1f) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(Red), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.height(16.dp))
                Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp))
                Text(systemName, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
            }
        }
        menuOpen -> Scrim {
            Sheet {
                Text(title, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(systemName, color = Soft, fontSize = 13.sp)
                Spacer(Modifier.height(14.dp))
                MenuRow(Icons.Filled.PlayArrow, stringResource(R.string.player_resume), first = true, onClick = onResume)
                MenuRow(Icons.Filled.Save, stringResource(R.string.player_save_state), onClick = onSaveState)
                if (hasSlot) MenuRow(Icons.Filled.Download, stringResource(R.string.player_load_state), onClick = onLoadState)
                MenuRow(Icons.Filled.RestartAlt, stringResource(R.string.player_reset), onClick = onReset)
                if (oneScreen != null) {
                    if (oneScreen) MenuRow(Icons.Filled.SwapVert, stringResource(R.string.player_swap), onClick = onSwap)
                    MenuRow(Icons.Filled.PictureInPicture, stringResource(if (oneScreen) R.string.player_both_screens else R.string.player_one_screen), onClick = onToggleOne)
                }
                MenuRow(
                    Icons.Filled.Gamepad,
                    stringResource(if (padShown) R.string.player_hide_pad else R.string.player_show_pad),
                    onClick = onTogglePad,
                )
                MenuRow(Icons.AutoMirrored.Filled.ExitToApp, stringResource(R.string.player_quit), danger = true, onClick = onQuit)
            }
        }
    }
}

@Composable
private fun Scrim(dark: Float = 0.55f, content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = dark))
            // the scrim takes the touches, so none reaches the game or the pad under it
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun Sheet(content: @Composable () -> Unit) {
    Column(
        Modifier
            .padding(20.dp)
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) { content() }
}

@Composable
private fun MenuRow(icon: ImageVector, label: String, first: Boolean = false, danger: Boolean = false, onClick: () -> Unit) {
    val focus = remember { FocusRequester() }
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    if (first) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .focusRequester(focus)
            .clip(shape)
            .background(Card)
            .border(if (focused) 3.dp else 0.dp, if (focused) Focus else Color.Transparent, shape)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = if (danger) Red else Ink, modifier = Modifier.size(22.dp))
        Text(label, color = if (danger) Red else Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}
