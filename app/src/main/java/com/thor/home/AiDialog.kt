package com.thor.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val ideas = listOf(
    "Château flottant" to "floating castle above the clouds, golden sunset, anime art",
    "Ville cyberpunk" to "cyberpunk city at night, neon rain, reflections",
    "Forêt magique" to "enchanted forest, glowing mushrooms, fantasy painting",
    "Galaxie" to "colorful galaxy and planets, deep space art",
    "Japon" to "japanese temple, cherry blossoms, mountain, ukiyo-e style",
    "Pixel art" to "pixel art landscape, 16-bit, mountains and lake",
)

/** Décrire un fond, le faire dessiner, puis le garder. `onUse` reçoit le chemin de l'image. */
@Composable
fun AiBackgroundDialog(onUse: (path: String, title: String) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope() // annulé avec la fenêtre
    var text by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf("Fond IA") }
    var result by rememberSaveable { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val preview = rememberUserImage(result, 900)
    val first = remember { FocusRequester() }
    AutoFocus(first)

    fun generate(prompt: String, name: String) {
        if (busy || prompt.isBlank()) return
        busy = true
        title = name.take(24)
        scope.launch {
            val path = withContext(Dispatchers.IO) {
                runCatching {
                    AiImages.generate(prompt, { status = it }, { !isActive })
                        ?.let { UserImages.saveBytes(ctx, it, "theme-" + System.currentTimeMillis(), "bg") }
                }.getOrNull()
            }
            busy = false
            if (path != null) result = path
            status = if (path != null) "" else "Les services d'IA ne répondent pas. Réessaie dans un moment."
        }
    }

    DialogFrame("Créer un fond par IA", onDismiss) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (preview != null) {
                Image(preview, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            }
            val path = result
            if (path != null) ChoiceRow("✅  Utiliser ce fond") { onUse(path, title) }
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Décris ton fond (l'anglais marche mieux)") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Txt, unfocusedTextColor = Txt, cursorColor = Accent,
                    focusedBorderColor = Accent, unfocusedBorderColor = Muted,
                    focusedLabelColor = Accent, unfocusedLabelColor = Muted,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            ChoiceRow(if (busy) "⏳  En cours…" else "✨  Dessiner ma description") { generate(text, text) }
            Text("Ou une idée toute prête :", color = Muted, fontSize = 12.sp)
            ideas.forEachIndexed { i, (name, prompt) ->
                ChoiceRow(name, focusRequester = if (i == 0) first else null) { generate(prompt, name) }
            }
        }
        if (status.isNotEmpty()) Text(status, color = Accent, fontSize = 12.sp)
        ChoiceRow("Fermer", onClick = onDismiss)
    }
}
