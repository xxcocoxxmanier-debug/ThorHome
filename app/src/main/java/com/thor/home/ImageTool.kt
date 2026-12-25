package com.thor.home

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

const val IMAGE_TOOL = "tool:images"

private val toolIcon: ImageBitmap by lazy {
    val bmp = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = -1
        style = Paint.Style.STROKE
        strokeWidth = 14f
        strokeCap = Paint.Cap.ROUND
    }
    // Un cadre avec une montagne et un soleil
    canvas.drawRoundRect(26f, 40f, 166f, 152f, 18f, 18f, paint)
    paint.style = Paint.Style.FILL
    canvas.drawPath(
        Path().apply { moveTo(42f, 138f); lineTo(80f, 90f); lineTo(104f, 118f); lineTo(124f, 100f); lineTo(152f, 138f); close() },
        paint,
    )
    paint.color = 0xFF5CE1E6.toInt()
    canvas.drawCircle(128f, 72f, 13f, paint)
    bmp.asImageBitmap()
}

fun imageToolItem() = AppItem(label = "Images", pkg = IMAGE_TOOL, icon = toolIcon, isGame = false)

private val slots = listOf(
    UserImages.TILE to "Tuile (jaquette)",
    UserImages.HERO to "Grand écran",
    UserImages.LOGO to "Logo",
)

private fun has(item: AppItem, slot: String): Boolean = when (slot) {
    UserImages.HERO -> item.hero != null
    UserImages.LOGO -> item.logo != null
    else -> item.tile != null || item.cover != null || item.coverKey != null
}

/** L'outil : tout remplir d'un coup, ou passer les jeux un par un. */
@Composable
fun ImageToolDialog(onDismiss: () -> Unit) {
    val apps by HomeState.apps.collectAsStateWithLifecycle()
    val roms by HomeState.romItems.collectAsStateWithLifecycle()
    val scrape by HomeState.scrape.collectAsStateWithLifecycle()
    var slotIndex by rememberSaveable { mutableStateOf(0) }
    var target by rememberSaveable { mutableStateOf<String?>(null) }
    val (slot, slotName) = slots[slotIndex]

    val games = roms + apps.filter { it.inGames || (it.isGame && it.system == null) }
    val item = games.firstOrNull { it.pkg == target }
    if (item != null) {
        OnlinePickerDialog(item, slot, onDismiss = { target = null })
        return
    }

    val missing = games.count { !has(it, slot) }
    // Ceux qui n'ont pas encore d'image d'abord
    val list = games.sortedWith(compareBy<AppItem> { has(it, slot) }.thenBy { it.label.lowercase() })
    val first = remember { FocusRequester() }
    AutoFocus(first)

    DialogFrame("Trouver les images", onDismiss) {
        ChoiceRow(
            if (scrape.running) "⏹  Arrêter (${scrape.done}/${scrape.total})" else "✨  Tout trouver automatiquement",
            focusRequester = first,
        ) { HomeState.searchAllImages() }
        ChoiceRow("🖼️  Image à choisir : $slotName", trailing = "›") { slotIndex = (slotIndex + 1) % slots.size }
        if (scrape.message.isNotBlank()) Text(scrape.message, color = Accent, fontSize = 12.sp)
        Text("$missing jeu(x) sans image sur ${games.size}. Touche un jeu pour choisir.", color = Muted, fontSize = 12.sp)
        LazyColumn(
            Modifier.weight(1f, fill = false).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            itemsIndexed(list, key = { _, g -> g.pkg }) { _, g ->
                ChoiceRow(
                    g.label + (g.system?.let { "  ·  $it" } ?: ""),
                    icon = g.tile ?: g.icon,
                    trailing = if (has(g, slot)) "✓" else "",
                ) { target = g.pkg }
            }
        }
        ChoiceRow("Fermer", onClick = onDismiss)
    }
}
