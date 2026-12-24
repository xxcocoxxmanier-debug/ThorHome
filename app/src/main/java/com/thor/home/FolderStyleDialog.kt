package com.thor.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Choix du style des icônes de dossiers, avec un aperçu de chacun. */
@Composable
fun FolderStyleDialog(onDismiss: () -> Unit) {
    val current by HomeState.folderStyle.collectAsStateWithLifecycle()
    // Trois consoles différentes dans les aperçus, pour montrer les couleurs et les formes
    val previews = remember {
        val samples = listOf("n3ds" to "3DS", "ps2" to "PS2", "gba" to "GBA", "snes" to "SNES")
        val covers = HomeState.sampleCovers()
        FolderStyle.entries.mapIndexed { i, style ->
            val (key, sigle) = samples[i % samples.size]
            FolderArt.draw(style, key, HomeState.hueOf(key), sigle, 12, null, covers).asImageBitmap()
        }
    }
    val first = remember { FocusRequester() }
    AutoFocus(first)

    DialogFrame("Icônes des dossiers", onDismiss) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FolderStyle.entries.chunked(3).forEachIndexed { row, line ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.forEachIndexed { col, style ->
                        val index = row * 3 + col
                        var focused by remember { mutableStateOf(false) }
                        val shape = RoundedCornerShape(12.dp)
                        fun pick() = HomeState.setFolderStyle(style)
                        Column(
                            Modifier
                                .weight(1f)
                                .then(if (style == current) Modifier.focusRequester(first) else Modifier)
                                .onFocusChanged { focused = it.isFocused }
                                .onKeyEvent { e ->
                                    if (e.type == KeyEventType.KeyDown && e.key == Key.ButtonA) { pick(); true } else false
                                }
                                .clip(shape)
                                .background(Txt.copy(alpha = if (focused) 0.18f else 0.05f))
                                .border(if (focused) 3.dp else 1.dp, if (focused) Accent else Txt.copy(alpha = 0.12f), shape)
                                .clickable { pick() }
                                .padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Image(
                                previews[index], style.label,
                                modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp)),
                            )
                            Text(
                                (if (style == current) "✓ " else "") + style.label,
                                color = if (style == current) Accent else Txt,
                                fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    repeat(3 - line.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
        ChoiceRow("Fermer", onClick = onDismiss)
    }
}
