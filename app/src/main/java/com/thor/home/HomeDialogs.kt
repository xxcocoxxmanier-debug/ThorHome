package com.thor.home

import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.net.Uri
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Menu « Ajouter à l'accueil ». */
@Composable
fun AddDialog(
    page: Int,
    x: Int,
    y: Int,
    onRomFile: () -> Unit,
    onRomFolder: () -> Unit,
    onAndroidWidget: (AppWidgetProviderInfo) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val apps by HomeState.apps.collectAsStateWithLifecycle()
    val roms by HomeState.romItems.collectAsStateWithLifecycle()
    val folders by HomeState.romFolders.collectAsStateWithLifecycle()
    val slots by HomeLayout.slots.collectAsStateWithLifecycle()
    var section by rememberSaveable { mutableStateOf("") }
    val first = remember(section) { FocusRequester() }
    AutoFocus(first)

    fun onHome(id: String) = slots.any { it.id == id }
    fun toggle(id: String) {
        if (onHome(id)) HomeLayout.removeFromHome(id) else HomeLayout.add(id, page, x, y)
    }

    val title = when (section) {
        "apps" -> "Applications"
        "consoles" -> "Consoles et dossiers"
        "roms" -> "Jeux (ROMs)"
        "thor" -> "Widgets Thor"
        "android" -> "Widgets Android"
        else -> "Ajouter à l'accueil"
    }
    DialogFrame(title, onDismiss) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            @Composable
            fun entry(i: Int, label: String, id: String, icon: androidx.compose.ui.graphics.ImageBitmap?) {
                ChoiceRow(label, focusRequester = if (i == 0) first else null, icon = icon,
                    trailing = if (onHome(id)) "✓" else "") { toggle(id) }
            }
            when (section) {
                "apps" -> apps.sortedBy { it.label.lowercase() }.forEachIndexed { i, a -> entry(i, a.label, a.pkg, a.icon) }
                "consoles" -> (listOf(allAppsFolder(apps.size)) + folders)
                    .forEachIndexed { i, f -> entry(i, f.label, f.pkg, f.icon) }
                "roms" -> {
                    if (roms.isEmpty()) Text("Aucune ROM : ajoute un dossier de ROMs.", color = Muted, fontSize = 13.sp)
                    // Liste limitée pour rester fluide : le reste se trouve dans les dossiers de consoles
                    roms.take(200).forEachIndexed { i, r ->
                        entry(i, "${r.label}  ·  ${r.system.orEmpty()}", r.pkg, r.icon)
                    }
                    if (roms.size > 200) {
                        Text("Les autres : ouvre leur console, puis X ▸ Ajouter à l'accueil.", color = Muted, fontSize = 12.sp)
                    }
                }
                "thor" -> {
                    entry(0, "🕒  Horloge", "widget:clock", null)
                    entry(1, "🔋  Batterie", "widget:battery", null)
                    entry(2, "↺  Derniers lancés", "widget:recent", null)
                    entry(3, "🔍  Trouver les images", IMAGE_TOOL, null)
                }
                "android" -> {
                    val providers = remember {
                        val pm = ctx.packageManager
                        Widgets.manager(ctx).installedProviders
                            .map { it to "${it.loadLabel(pm)}" }
                            .sortedBy { it.second.lowercase() }
                    }
                    if (providers.isEmpty()) Text("Aucun widget installé.", color = Muted, fontSize = 13.sp)
                    providers.forEachIndexed { i, (info, label) ->
                        ChoiceRow(label, focusRequester = if (i == 0) first else null) { onAndroidWidget(info) }
                    }
                }
                else -> {
                    ChoiceRow("📱  Des applications", focusRequester = first) { section = "apps" }
                    ChoiceRow("🎮  Une console / un dossier") { section = "consoles" }
                    ChoiceRow("🕹️  Un jeu (ROM)") { section = "roms" }
                    ChoiceRow("📁  Choisir un dossier de ROMs sur la console", onClick = onRomFolder)
                    ChoiceRow("📄  Ajouter un seul fichier ROM", onClick = onRomFile)
                    ChoiceRow("🕒  Widget Thor (horloge, batterie…)") { section = "thor" }
                    ChoiceRow("🧩  Widget Android d'une application") { section = "android" }
                }
            }
        }
        if (section.isNotEmpty()) ChoiceRow("‹  Retour") { section = "" }
        ChoiceRow("Terminé", onClick = onDismiss)
    }
}

/** Menu d'un widget posé sur l'accueil. */
@Composable
fun WidgetDialog(id: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val first = remember { FocusRequester() }
    AutoFocus(first)
    DialogFrame("Case", onDismiss) {
        ChoiceRow("✥  Déplacer", focusRequester = first) {
            HomeState.startMoving(id)
            onDismiss()
        }
        ChoiceRow("⤢  Changer la taille") {
            if (!HomeLayout.resize(id)) HomeState.noteRomMessage("Pas assez de place autour")
            onDismiss()
        }
        ChoiceRow("➖  Retirer de l'accueil") {
            Widgets.delete(ctx, id)
            HomeLayout.remove(id)
            onDismiss()
        }
        ChoiceRow("Fermer", onClick = onDismiss)
    }
}

/** Dossiers de ROMs choisis un par un. */
@Composable
fun RomFoldersDialog(onAdd: () -> Unit, onDismiss: () -> Unit) {
    val folders by HomeState.extraFolders.collectAsStateWithLifecycle()
    val first = remember { FocusRequester() }
    AutoFocus(first)
    DialogFrame("Mes dossiers de ROMs", onDismiss) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            ChoiceRow("＋  Ajouter un dossier", focusRequester = first, onClick = onAdd)
            folders.forEach { f ->
                val console = f.system?.let { RomSystems.byKey[it]?.label } ?: "auto"
                ChoiceRow("📁  ${HomeState.romFolderName(f.tree)}  ·  $console", trailing = "✕") {
                    HomeState.removeExtraFolder(f.tree)
                }
            }
        }
        ChoiceRow("Fermer", onClick = onDismiss)
    }
}

/** Vignette d'une image proposée en ligne. */
@Composable
private fun Thumb(c: Candidate, modifier: Modifier, focus: FocusRequester?, onPick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val image by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, c.url) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = Online.download(c.url) ?: return@runCatching null
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
                var sample = 1
                while (o.outWidth / sample > 500) sample *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                    ?.asImageBitmap()
            }.getOrNull()
        }
    }
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .aspectRatio(1f)
            .then(if (focus != null) Modifier.focusRequesterCompat(focus) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && e.key == Key.ButtonA) { onPick(); true } else false
            }
            .clip(shape)
            .background(Txt.copy(alpha = 0.08f))
            .border(if (focused) 3.dp else 1.dp, if (focused) Accent else Txt.copy(alpha = 0.15f), shape)
            .clickable(onClick = onPick),
        contentAlignment = Alignment.Center,
    ) {
        val img = image
        if (img != null) Image(img, c.source, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(3.dp))
        else Text("…", color = Muted)
        Text(c.source, color = Muted, fontSize = 9.sp, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

/** Choix d'une image parmi celles trouvées gratuitement sur internet. */
@Composable
fun OnlinePickerDialog(item: AppItem, slot: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val key by HomeState.sgdbKey.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf(item.label) }
    var query by rememberSaveable { mutableStateOf(item.label) }
    var status by remember { mutableStateOf("") }
    val results by produceState<SearchResult?>(null, query) {
        value = null
        value = withContext(Dispatchers.IO) { Online.candidates(HomeState.systemOf(item.pkg), query, slot, key) }
    }
    var pasting by rememberSaveable { mutableStateOf(false) }
    val first = remember(results) { FocusRequester() }
    AutoFocus(first)

    fun keep(url: String) {
        status = "Téléchargement…"
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    Online.download(url)?.let { UserImages.saveBytes(ctx, it, item.pkg, slot) }
                }.getOrNull() != null
            }
            if (ok) {
                HomeState.imagesChanged()
                onDismiss()
            } else status = "Téléchargement impossible : ce lien n'est pas une image"
        }
    }

    if (pasting) {
        TextDialog(
            title = "Lien d'une image",
            initial = "",
            singleLine = true,
            help = "Dans le navigateur : appui long sur l'image ▸ Copier l'adresse de l'image, puis colle ici.",
            onSave = {
                pasting = false
                if (it.isNotBlank()) keep(it.trim())
            },
            onDismiss = { pasting = false },
        )
        return
    }

    DialogFrame("Images en ligne", onDismiss) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text("Titre à chercher") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Txt, unfocusedTextColor = Txt, cursorColor = Accent,
                focusedBorderColor = Accent, unfocusedBorderColor = Muted,
                focusedLabelColor = Accent, unfocusedLabelColor = Muted,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        ChoiceRow("🔎  Chercher") { query = text.trim() }
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val list = results?.images
            if (list == null) Text("Recherche…", color = Muted, fontSize = 13.sp)
            else if (list.isEmpty()) Text("Rien trouvé. Essaie avec le titre exact, en anglais.", color = Muted, fontSize = 13.sp)
            else list.chunked(3).forEachIndexed { r, line ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.forEachIndexed { i, c ->
                        Thumb(c, Modifier.weight(1f), if (r == 0 && i == 0) first else null) { keep(c.url) }
                    }
                    repeat(3 - line.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
        results?.let { Text(it.report, color = Muted, fontSize = 10.sp) }
        ChoiceRow("🌍  Chercher sur Google Images") {
            val what = when (slot) {
                UserImages.HERO -> "wallpaper"
                UserImages.LOGO -> "logo png"
                else -> "box art"
            }
            runCatching {
                ctx.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?tbm=isch&q=" + Uri.encode("$query $what")))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }.onFailure { status = "Aucun navigateur sur cet appareil" }
        }
        ChoiceRow("🔗  Coller le lien d'une image") { pasting = true }
        if (status.isNotEmpty()) Text(status, color = Accent, fontSize = 12.sp)
        ChoiceRow("Fermer", onClick = onDismiss)
    }
}
