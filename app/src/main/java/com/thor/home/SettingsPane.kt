package com.thor.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Un réglage. [toggle] non nul : un interrupteur ; sinon [value] (ou un chevron) à droite. */
class Setting(
    val glyph: String,
    val title: String,
    val help: String,
    val value: String = "",
    val toggle: Boolean? = null,
    val action: () -> Unit,
)

class SettingCategory(val glyph: String, val label: String, val settings: List<Setting>)

/** Catégories à gauche, réglages à droite. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SettingsPane(
    categories: List<SettingCategory>,
    selected: Int,
    onSelect: (Int) -> Unit,
    firstFocus: FocusRequester,
    onFocus: () -> Unit,
) {
    val rail = remember(categories.size) { List(categories.size) { FocusRequester() } }
    val current = selected.coerceIn(0, categories.lastIndex)

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.width(116.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            categories.forEachIndexed { i, c ->
                var focused by remember { mutableStateOf(false) }
                val active = i == current
                val shape = RoundedCornerShape(16.dp)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .focusRequester(rail[i])
                        .onFocusChanged {
                            focused = it.isFocused
                            if (it.isFocused) {
                                onSelect(i)
                                onFocus()
                            }
                        }
                        .onKeyEvent { e ->
                            if (e.type == KeyEventType.KeyDown && e.key == Key.ButtonA) {
                                onSelect(i)
                                runCatching { firstFocus.requestFocus() }
                                true
                            } else false
                        }
                        .clip(shape)
                        .background(if (active) Accent.copy(alpha = 0.22f) else Panel.copy(alpha = 0.55f))
                        .border(
                            if (focused) 3.dp else 1.dp,
                            if (focused) Accent else Txt.copy(alpha = 0.1f),
                            shape,
                        )
                        .clickable { onSelect(i) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(c.glyph, fontSize = 22.sp)
                    Text(
                        c.label, color = if (active) Txt else Muted, fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1,
                    )
                }
            }
        }

        // Chaque catégorie repart du haut, pour que le curseur trouve sa première ligne
        val list = remember(current) { LazyListState() }
        LazyColumn(
            Modifier.weight(1f).fillMaxHeight(),
            state = list,
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            itemsIndexed(categories[current].settings, key = { i, _ -> "$current-$i" }) { i, s ->
                SettingRow(
                    s,
                    // Gauche revient à la catégorie affichée, sans en changer au passage
                    Modifier
                        .then(if (i == 0) Modifier.focusRequester(firstFocus) else Modifier)
                        .focusProperties { left = rail[current] },
                    onFocus,
                )
            }
        }
    }
}

@Composable
private fun SettingRow(s: Setting, modifier: Modifier, onFocus: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier
            .fillMaxWidth()
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocus()
            }
            .onKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && e.key == Key.ButtonA) { s.action(); true } else false
            }
            .clip(shape)
            .background(if (focused) PanelFocus.copy(alpha = 0.95f) else Panel.copy(alpha = 0.72f))
            .border(if (focused) 3.dp else 1.dp, if (focused) Accent else Txt.copy(alpha = 0.08f), shape)
            .clickable(onClick = s.action)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Accent.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center,
        ) { Text(s.glyph, fontSize = 18.sp) }
        Column(Modifier.weight(1f)) {
            Text(s.title, color = Txt, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.help, color = Muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        val on = s.toggle
        if (on != null) {
            // Interrupteur
            Box(
                Modifier.width(42.dp).height(24.dp).clip(CircleShape)
                    .background(if (on) Accent else Txt.copy(alpha = 0.18f))
                    .padding(3.dp),
                contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                Box(Modifier.size(18.dp).clip(CircleShape).background(Color.White))
            }
        } else {
            Text(
                s.value.ifEmpty { "›" }, color = Accent, fontSize = if (s.value.isEmpty()) 20.sp else 12.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
