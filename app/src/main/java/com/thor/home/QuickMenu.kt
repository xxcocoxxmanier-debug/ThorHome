package com.thor.home

import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Bouton focusable du menu rapide (toucher ou A). */
@Composable
private fun QuickButton(
    glyph: String,
    label: String,
    modifier: Modifier,
    focus: FocusRequester? = null,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .then(if (focus != null) Modifier.focusRequester(focus) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && e.key == Key.ButtonA) { onClick(); true } else false
            }
            .clip(shape)
            .background(if (focused) Accent.copy(alpha = 0.3f) else Txt.copy(alpha = 0.07f))
            .border(if (focused) 3.dp else 1.dp, if (focused) Accent else Txt.copy(alpha = 0.12f), shape)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(glyph, fontSize = 22.sp)
        if (label.isNotEmpty()) {
            Text(label, color = Txt, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}

/** Menu rapide (bouton Start) : raccourcis et volume, sans quitter l'écran. */
@Composable
fun QuickMenu(
    onSearch: () -> Unit,
    onRandom: () -> Unit,
    onImages: () -> Unit,
    onStore: () -> Unit,
    onSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val recent by HomeState.recentItems.collectAsStateWithLifecycle()
    val last = recent.firstOrNull { it.isGame } ?: recent.firstOrNull()
    val audio = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volume by remember { mutableIntStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC)) }
    fun changeVolume(direction: Int) {
        runCatching { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0) }
        volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
    }
    fun system(action: String) {
        onDismiss()
        openSettings(ctx, action)
    }
    val status = remember { readStatus(ctx) }
    val first = remember { FocusRequester() }
    AutoFocus(first)

    DialogFrame("Menu  ·  ${status.time}" + if (status.battery >= 0) "  ·  🔋 ${status.battery} %" else "", onDismiss) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (last != null) {
                ChoiceRow("▶  Reprendre : ${last.label}", focusRequester = first, icon = last.tile ?: last.icon) {
                    onDismiss()
                    HomeState.launch(ctx, last)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickButton("🔎", "Chercher", Modifier.weight(1f), if (last == null) first else null) { onDismiss(); onSearch() }
                QuickButton("🎲", "Au hasard", Modifier.weight(1f)) { onDismiss(); onRandom() }
                QuickButton("🖼️", "Images", Modifier.weight(1f)) { onDismiss(); onImages() }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickButton("🎨", "Thèmes", Modifier.weight(1f)) { onDismiss(); onStore() }
                QuickButton("⚙️", "Réglages", Modifier.weight(1f)) { onDismiss(); onSettings() }
                QuickButton("🏠", "Accueil", Modifier.weight(1f)) { onDismiss(); HomeState.closeFolder() }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickButton("📶", "Wi-Fi", Modifier.weight(1f)) { system(Settings.ACTION_WIFI_SETTINGS) }
                QuickButton("🎧", "Bluetooth", Modifier.weight(1f)) { system(Settings.ACTION_BLUETOOTH_SETTINGS) }
                QuickButton("💡", "Luminosité", Modifier.weight(1f)) { system(Settings.ACTION_DISPLAY_SETTINGS) }
            }
            // Volume
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickButton("🔉", "", Modifier.defaultMinSize(minWidth = 56.dp)) { changeVolume(AudioManager.ADJUST_LOWER) }
                Box(
                    Modifier.weight(1f).height(10.dp).clip(CircleShape).background(Txt.copy(alpha = 0.15f)),
                ) {
                    Box(Modifier.fillMaxWidth(volume.toFloat() / max).height(10.dp).background(Accent))
                }
                QuickButton("🔊", "", Modifier.defaultMinSize(minWidth = 56.dp)) { changeVolume(AudioManager.ADJUST_RAISE) }
            }
        }
        ChoiceRow("Fermer", onClick = onDismiss)
    }
}

/** Aide manette : des pastilles façon console. */
@Composable
fun HintBar(hints: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
        hints.forEach { (button, action) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    Modifier.defaultMinSize(minWidth = 17.dp, minHeight = 17.dp).clip(CircleShape)
                        .background(Txt.copy(alpha = 0.88f)).padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(button, color = Bg, fontSize = 9.sp, lineHeight = 11.sp, fontWeight = FontWeight.Black)
                }
                Text(action, color = Muted, fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}
