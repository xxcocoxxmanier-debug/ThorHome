package com.thor.home

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.Normalizer

const val SEARCH_TOOL = "tool:search"
const val RANDOM_TOOL = "tool:random"

private fun drawIcon(draw: (Canvas, Paint) -> Unit): ImageBitmap {
    val bmp = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1 }
    draw(Canvas(bmp), paint)
    return bmp.asImageBitmap()
}

private val searchIcon: ImageBitmap by lazy {
    drawIcon { canvas, paint ->
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 16f
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawCircle(84f, 84f, 54f, paint)
        canvas.drawLine(126f, 126f, 166f, 166f, paint)
    }
}

private val randomIcon: ImageBitmap by lazy {
    drawIcon { canvas, paint ->
        // Un dé : cinq points
        canvas.drawRoundRect(RectF(30f, 30f, 162f, 162f), 30f, 30f, paint)
        paint.color = 0xFF2A2D44.toInt()
        listOf(62f to 62f, 130f to 62f, 96f to 96f, 62f to 130f, 130f to 130f)
            .forEach { (x, y) -> canvas.drawCircle(x, y, 12f, paint) }
    }
}

fun searchToolItem() = AppItem(label = "Chercher un jeu", pkg = SEARCH_TOOL, icon = searchIcon, isGame = false)
fun randomToolItem() = AppItem(label = "Jeu au hasard", pkg = RANDOM_TOOL, icon = randomIcon, isGame = false)

/** Sans accents ni majuscules, pour que « pokemon » trouve « Pokémon ». */
private fun plain(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

/** Cherche parmi les ROMs et les applications ; A lance. */
@Composable
fun SearchDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val apps by HomeState.apps.collectAsStateWithLifecycle()
    val roms by HomeState.romItems.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val words = plain(query).split(' ').filter { it.isNotBlank() }
    val found = if (words.isEmpty()) emptyList() else (roms + apps).filter { item ->
        val name = plain(item.label + " " + item.system.orEmpty())
        words.all { it in name }
    }.sortedWith(compareBy<AppItem> { !plain(it.label).startsWith(words.first()) }.thenBy { it.label.lowercase() })

    val field = remember { FocusRequester() }
    val first = remember { FocusRequester() }
    AutoFocus(field)

    DialogFrame("Chercher un jeu", onDismiss) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Nom du jeu, de l'appli ou de la console") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { runCatching { first.requestFocus() } }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Txt, unfocusedTextColor = Txt, cursorColor = Accent,
                focusedBorderColor = Accent, unfocusedBorderColor = Muted,
            ),
            modifier = Modifier.fillMaxWidth().focusRequester(field),
        )
        if (words.isNotEmpty()) Text("${found.size} résultat(s)", color = Muted, fontSize = 12.sp)
        LazyColumn(
            Modifier.weight(1f, fill = false).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            itemsIndexed(found, key = { _, g -> g.pkg }) { i, g ->
                ChoiceRow(
                    g.label + (g.system?.let { "  ·  $it" } ?: ""),
                    focusRequester = if (i == 0) first else null,
                    icon = g.tile ?: g.icon,
                ) {
                    onDismiss()
                    HomeState.launch(ctx, g)
                }
            }
        }
        ChoiceRow("Fermer", onClick = onDismiss)
    }
}

/** Propose un jeu tiré au sort parmi les ROMs (ou les jeux Android s'il n'y a pas de ROM). */
@Composable
fun RandomGameDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val apps by HomeState.apps.collectAsStateWithLifecycle()
    val roms by HomeState.romItems.collectAsStateWithLifecycle()
    val games = roms.ifEmpty { apps.filter { it.isGame } }
    var pick by rememberSaveable { mutableStateOf(games.randomOrNull()?.pkg) }
    val game = games.firstOrNull { it.pkg == pick }
    val first = remember { FocusRequester() }
    AutoFocus(first)

    DialogFrame("Jeu au hasard", onDismiss) {
        if (game == null) Text("Aucun jeu pour l'instant : ajoute un dossier de ROMs.", color = Muted, fontSize = 13.sp)
        else {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Image(game.tile ?: game.rememberCover() ?: game.icon, game.label, modifier = Modifier.size(150.dp))
            }
            Text(game.label + (game.system?.let { "  ·  $it" } ?: ""), color = Txt, fontSize = 15.sp, maxLines = 2)
            ChoiceRow("▶  Jouer", focusRequester = first) {
                onDismiss()
                HomeState.launch(ctx, game)
            }
            ChoiceRow("🎲  Un autre") { pick = games.filter { it.pkg != pick }.randomOrNull()?.pkg ?: pick }
        }
        ChoiceRow("Fermer", onClick = onDismiss)
    }
}
