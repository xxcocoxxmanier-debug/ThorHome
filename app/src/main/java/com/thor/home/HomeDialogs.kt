package com.thor.home

import android.appwidget.AppWidgetProviderInfo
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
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
                    entry(6, "▶  Dernier jeu (grand)", "widget:last", null)
                    entry(3, "🔍  Trouver les images", IMAGE_TOOL, null)
                    entry(4, "🔎  Chercher un jeu", SEARCH_TOOL, null)
                    entry(5, "🎲  Jeu au hasard", RANDOM_TOOL, null)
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

/** Vignettes déjà chargées : on ne les retélécharge pas en remontant la liste (32 Mo au plus). */
private val thumbCache = object : LruCache<String, ImageBitmap>(32 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4 / 1024
}

/** Vignette d'une image proposée en ligne. */
@Composable
private fun Thumb(c: Candidate, modifier: Modifier, ratio: Float, focus: FocusRequester?, crop: Boolean, onPick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val image by produceState(thumbCache.get(c.preview), c.preview) {
        if (value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = Online.download(c.preview) ?: Online.download(c.url) ?: return@runCatching null
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
                var sample = 1
                while (o.outWidth / sample > 500) sample *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                    ?.also { thumbCache.put(c.preview, it.asImageBitmap()) }
                    ?.asImageBitmap()
            }.getOrNull()
        }
    }
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .aspectRatio(ratio)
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
        if (img != null) Image(img, c.source, contentScale = if (crop) ContentScale.Crop else ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(3.dp))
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
    // Pour la tuile, on cherche d'abord des icônes ; un bouton passe aux jaquettes
    var icons by rememberSaveable { mutableStateOf(true) }
    val searchSlot = if (slot == UserImages.TILE && icons) Online.ICON else slot
    val results by produceState<SearchResult?>(null, query, searchSlot) {
        value = null
        withContext(Dispatchers.IO) {
            Online.candidates(HomeState.systemOf(item.pkg), query, searchSlot, key) { value = it }
        }
    }
    val first = remember(query, searchSlot) { FocusRequester() }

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

    DialogFrame("Images en ligne", onDismiss) {
        // Titre, recherche et fermeture sur une seule ligne : la place reste aux images
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("Titre à chercher") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { query = text.trim() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Txt, unfocusedTextColor = Txt, cursorColor = Accent,
                    focusedBorderColor = Accent, unfocusedBorderColor = Muted,
                ),
                modifier = Modifier.weight(1f),
            )
            Box(Modifier.width(56.dp)) { ChoiceRow("🔎") { query = text.trim() } }
            Box(Modifier.width(56.dp)) { ChoiceRow("✕", onClick = onDismiss) }
        }
        if (status.isNotEmpty()) Text(status, color = Accent, fontSize = 12.sp)
        // Les grandes images sont larges : deux par ligne, au format paysage
        if (slot == UserImages.TILE) {
            ChoiceRow(if (icons) "🔲  Icônes" else "🃏  Jaquettes", trailing = if (icons) "Voir les jaquettes ›" else "Voir les icônes ›") {
                icons = !icons
            }
        }
        val square = searchSlot == Online.ICON
        val columns = if (square) 4 else if (slot == UserImages.TILE) 3 else 2
        val ratio = if (square) 1f else if (slot == UserImages.TILE) 0.8f else 16f / 9f
        val list = results?.images.orEmpty()
        val searching = results?.done != true
        Text(
            when {
                searching && list.isEmpty() -> "Recherche…"
                searching -> "${list.size} images, la recherche continue…"
                list.isEmpty() -> "Rien trouvé. Essaie avec le titre exact, en anglais."
                else -> "${list.size} images"
            },
            color = Muted, fontSize = 12.sp,
        )
        // Le curseur va sur la première image dès qu'elle arrive, puis ne bouge plus tout seul
        if (list.isNotEmpty()) AutoFocus(first)
        // Seules les vignettes visibles sont téléchargées
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.weight(1f, fill = false),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(list, key = { _, c -> c.url }) { i, c ->
                Thumb(c, Modifier.fillMaxWidth(), ratio, if (i == 0) first else null, square) { keep(c.url) }
            }
            // Ce que chaque source a répondu, en bas de liste
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(results?.report.orEmpty(), color = Muted, fontSize = 10.sp)
            }
        }
    }
}
