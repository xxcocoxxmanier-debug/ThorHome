package com.thor.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Demande le focus manette sur un élément dès que la fenêtre est prête. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AutoFocus(requester: FocusRequester) {
    val input = LocalInputModeManager.current
    LaunchedEffect(requester) {
        // Plusieurs essais : une boîte de dialogue met un instant à quitter le mode tactile
        for (wait in longArrayOf(150, 200, 250)) {
            delay(wait)
            input.requestInputMode(InputMode.Keyboard)
            runCatching { requester.requestFocus() }
        }
    }
}

/**
 * À placer DANS le contenu d'une boîte de dialogue : elle a sa propre fenêtre, qui démarre en mode
 * tactile. Sans cela aucun curseur n'apparaît et le premier appui à la manette est perdu.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun GamepadWindow() {
    val input = LocalInputModeManager.current
    LaunchedEffect(Unit) {
        for (wait in longArrayOf(60, 150, 200)) {
            delay(wait)
            input.requestInputMode(InputMode.Keyboard)
        }
    }
}

@Composable
fun DialogFrame(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        GamepadWindow()
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(20.dp))
                .background(Panel.copy(alpha = 1f))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, color = Txt, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            content()
        }
    }
}

/** Ligne de menu utilisable à la manette (A) comme au toucher. */
@Composable
fun ChoiceRow(
    label: String,
    focusRequester: FocusRequester? = null,
    icon: ImageBitmap? = null,
    trailing: String = "",
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && e.key == Key.ButtonA) { onClick(); true } else false
            }
            .clip(shape)
            .background(if (focused) PanelFocus.copy(alpha = 1f) else Color.Transparent)
            .border(if (focused) 2.dp else 1.dp, if (focused) Accent else Txt.copy(alpha = 0.1f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(28.dp))
        Text(label, color = Txt, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f))
        if (trailing.isNotEmpty()) Text(trailing, color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

/** Choix des applications de l'onglet Jeux. */
@Composable
fun AppPickerDialog(apps: List<AppItem>, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    AutoFocus(first)
    // Ordre alphabétique fixe : la ligne ne saute pas quand on la coche
    val list = apps.sortedBy { it.label.lowercase() }
    DialogFrame("Choisir les jeux à afficher", onDismiss) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            list.forEachIndexed { i, a ->
                ChoiceRow(
                    label = a.label,
                    focusRequester = if (i == 0) first else null,
                    icon = a.icon,
                    trailing = if (a.inGames) "✓" else "",
                ) { HomeState.toggleGame(a) }
            }
        }
        ChoiceRow("Terminé", onClick = onDismiss)
    }
}

/** Menu d'un élément (X ou appui long) : Jeux, favori, images personnelles… */
@Composable
fun ItemOptionsDialog(item: AppItem, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var slot by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null && slot.isNotEmpty()) {
            val id = item.pkg
            val s = slot
            scope.launch {
                val path = withContext(Dispatchers.IO) { UserImages.save(ctx, uri, id, s) }
                error = if (path == null) "Ce fichier n'est pas une image lisible (30 Mo maximum)" else ""
                HomeState.imagesChanged()
            }
        }
    }
    var choosing by rememberSaveable { mutableStateOf("") } // emplacement d'image à remplir
    // Un dossier a parfois son icône dessinée en guise de tuile : ce n'est pas une image à retirer
    val hasTile = (item.tile != null && item.tile !== item.icon) || item.cover != null || item.coverKey != null
    var online by rememberSaveable { mutableStateOf("") }
    fun fromFiles(s: String) {
        choosing = ""
        slot = s
        runCatching { picker.launch(arrayOf("image/*")) }
            .onFailure { error = "Aucun sélecteur de fichiers sur cet appareil" }
    }

    if (online.isNotEmpty()) {
        OnlinePickerDialog(item, online, onDismiss = { online = "" })
        return
    }
    if (choosing.isNotEmpty()) {
        val choice = remember { FocusRequester() }
        AutoFocus(choice)
        DialogFrame("Choisir l'image", { choosing = "" }) {
            ChoiceRow("🌐  Chercher en ligne (gratuit)", focusRequester = choice) {
                online = choosing
                choosing = ""
            }
            ChoiceRow("📂  Depuis mes fichiers") { fromFiles(choosing) }
            val filled = when (choosing) {
                UserImages.HERO -> item.hero != null
                UserImages.LOGO -> item.logo != null
                else -> hasTile
            }
            if (filled) ChoiceRow("🗑️  Retirer cette image") {
                HomeState.removeImages(item.pkg, choosing)
                choosing = ""
            }
            ChoiceRow("Annuler") { choosing = "" }
        }
        return
    }

    var editing by rememberSaveable { mutableStateOf("") }
    if (editing.isNotEmpty()) {
        val name = editing == "name"
        TextDialog(
            title = if (name) "Changer le nom (le fichier ne change pas)" else "Description",
            initial = if (name) item.label else item.desc,
            singleLine = name,
            help = if (name) "Laisse vide pour reprendre le nom d'origine." else "Affichée sur l'autre écran.",
            onSave = {
                if (name) HomeState.rename(item.pkg, it) else HomeState.setDescription(item.pkg, it)
                editing = ""
            },
            onDismiss = { editing = "" },
        )
        return
    }

    val isFolder = item.pkg.startsWith("folder:")
    val isRom = item.pkg.startsWith("rom:")
    val first = remember { FocusRequester() }
    AutoFocus(first)

    DialogFrame(item.label, onDismiss) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // En tête de liste, pour la trouver tout de suite
            if (hasTile || item.hero != null || item.logo != null) {
                ChoiceRow("🗑️  Retirer les images (icône d'origine)") {
                    HomeState.removeImages(item.pkg)
                    onDismiss()
                }
            }
            if (!isFolder) {
                ChoiceRow("✏️  Changer le nom", focusRequester = first) { editing = "name" }
                ChoiceRow("📝  Écrire une description", trailing = if (item.desc.isNotEmpty()) "✓" else "") {
                    editing = "desc"
                }
                ChoiceRow("🌐  Chercher images et description sur internet") {
                    HomeState.scrapeItem(item)
                    onDismiss()
                }
            }
            ChoiceRow(
                "🖼️  Changer l'icône (image de la tuile)",
                focusRequester = if (isFolder) first else null,
                trailing = if (hasTile) "✓" else "",
            ) { choosing = UserImages.TILE }
            ChoiceRow("🌄  Image en grand sur l'autre écran", trailing = if (item.hero != null) "✓" else "") {
                choosing = UserImages.HERO
            }
            ChoiceRow("🔤  Logo sur l'autre écran", trailing = if (item.logo != null) "✓" else "") {
                choosing = UserImages.LOGO
            }
            val onHome = HomeLayout.has(item.pkg)
            if (onHome) {
                ChoiceRow("✥  Déplacer sur l'accueil") {
                    HomeState.startMoving(item.pkg)
                    onDismiss()
                }
                ChoiceRow("⤢  Changer la taille de la case") {
                    if (!HomeLayout.resize(item.pkg)) HomeState.noteRomMessage("Pas assez de place autour")
                    onDismiss()
                }
            }
            ChoiceRow(if (onHome) "➖  Retirer de l'accueil" else "➕  Ajouter à l'accueil") {
                if (onHome) HomeLayout.removeFromHome(item.pkg) else HomeLayout.add(item.pkg)
                onDismiss()
            }
            val docked = item.pkg in HomeLayout.dock.value
            ChoiceRow(if (docked) "⬇️  Retirer de la barre du haut" else "⬆️  Mettre dans la barre du haut") {
                HomeLayout.toggleDock(item.pkg)
                onDismiss()
            }
            if (!isFolder) {
                ChoiceRow(if (item.fav) "☆  Retirer des favoris" else "★  Mettre en favori") {
                    HomeState.toggleFav(item)
                    onDismiss()
                }
            }
            if (!isFolder && !isRom) {
                ChoiceRow("🙈  Masquer l'application") {
                    HomeState.hide(item)
                    onDismiss()
                }
            }
            if (isRom && HomeState.isManualRom(item)) {
                ChoiceRow("🗑️  Retirer cette ROM (le fichier est gardé)") {
                    HomeState.removeManualRom(item)
                    onDismiss()
                }
            }
        }
        if (error.isNotEmpty()) Text(error, color = Accent, fontSize = 12.sp)
        ChoiceRow("Fermer", onClick = onDismiss)
    }
}

/** Console d'une ROM ajoutée à la main quand on ne peut pas la deviner. */
@Composable
fun ConsoleDialog(
    fileName: String,
    autoLabel: String? = null,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val first = remember { FocusRequester() }
    AutoFocus(first)
    val ext = fileName.substringAfterLast('.', "").lowercase()
    // Les consoles qui acceptent cette extension sont proposées en premier
    val systems = RomSystems.all.sortedByDescending { ext in it.exts }
    DialogFrame("Quelle console ?", onDismiss) {
        Text(fileName, color = Muted, fontSize = 12.sp, maxLines = 2)
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (autoLabel != null) ChoiceRow(autoLabel) { onPick("") }
            systems.forEachIndexed { i, s ->
                ChoiceRow(s.label, focusRequester = if (i == 0) first else null) { onPick(s.key) }
            }
        }
        ChoiceRow("Annuler", onClick = onDismiss)
    }
}

/** Créer ou modifier un thème : image de fond, style de console, couleur, assombrissement. */
@Composable
fun ThemeEditorDialog(editing: MyTheme?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val styles = remember {
        Themes.builtIn.filter { it.name.startsWith("Style ") } +
            Themes.builtIn.filterNot { it.name.startsWith("Style ") }
    }
    var name by rememberSaveable { mutableStateOf(editing?.name ?: "Mon thème") }
    var style by rememberSaveable { mutableStateOf(editing?.base ?: styles.first().name) }
    var accent by rememberSaveable { mutableStateOf(editing?.accent) }
    var image by rememberSaveable { mutableStateOf(editing?.image) }
    var dim by rememberSaveable { mutableStateOf(editing?.dim ?: 0.4f) }
    var error by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val path = withContext(Dispatchers.IO) {
                UserImages.save(ctx, uri, "theme-" + System.currentTimeMillis(), "bg")
            }
            if (path == null) error = "Ce fichier n'est pas une image lisible (30 Mo maximum)"
            else {
                image = path
                error = ""
            }
        }
    }

    var folders by rememberSaveable { mutableStateOf(false) }
    if (folders) {
        FolderStyleDialog(onDismiss = { folders = false })
        return
    }

    var ai by rememberSaveable { mutableStateOf(false) }
    if (ai) {
        AiBackgroundDialog(
            onUse = { path, _ ->
                image = path
                ai = false
            },
            onDismiss = { ai = false },
        )
        return
    }

    val index = styles.indexOfFirst { it.name == style }.coerceAtLeast(0)
    val base = styles[index]
    val preview = rememberUserImage(image, 800)
    val first = remember { FocusRequester() }
    AutoFocus(first)

    DialogFrame(if (editing == null) "Créer mon thème" else "Modifier mon thème", onDismiss) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Aperçu
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(90.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(base.bg),
            ) {
                if (preview != null) {
                    Image(preview, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
                }
                Row(
                    Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    repeat(4) { i ->
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape((base.corner / 2).dp))
                                .background(
                                    if (i == 0) accent?.let { Color(it) } ?: base.accent
                                    else base.panel.copy(alpha = 0.8f)
                                )
                        )
                    }
                }
            }
            ChoiceRow("🖼️  Choisir mon image de fond", focusRequester = first, trailing = if (image != null) "✓" else "") {
                runCatching { picker.launch(arrayOf("image/*")) }
                    .onFailure { error = "Aucun sélecteur de fichiers sur cet appareil" }
            }
            ChoiceRow("🌄  Prendre un fond fourni", trailing = "›") {
                val walls = Wallpapers.themes.mapNotNull { it.image }
                image = walls[(walls.indexOf(image) + 1) % walls.size]
            }
            ChoiceRow("✨  Créer le fond par IA") { ai = true }
            ChoiceRow("🗂️  Icônes des dossiers consoles", trailing = "›") { folders = true }
            ChoiceRow("🎮  Style : ${base.name}", trailing = "›") { style = styles[(index + 1) % styles.size].name }
            ChoiceRow("↩️  Style précédent", trailing = "‹") { style = styles[(index + styles.size - 1) % styles.size].name }
            ChoiceRow("🎨  Couleur : " + if (accent == null) "celle du style" else "perso", trailing = "●") {
                val i = accent?.let { MyThemes.accents.indexOf(it) } ?: -1
                accent = MyThemes.accents.getOrNull(i + 1)
            }
            ChoiceRow("🌑  Assombrir le fond : ${(dim * 100).toInt()} %") {
                dim = if (dim >= 0.69f) 0f else dim + 0.1f
            }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nom du thème") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Txt,
                    unfocusedTextColor = Txt,
                    cursorColor = Accent,
                    focusedBorderColor = Accent,
                    unfocusedBorderColor = Muted,
                    focusedLabelColor = Accent,
                    unfocusedLabelColor = Muted,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (error.isNotEmpty()) Text(error, color = Accent, fontSize = 12.sp)
        ChoiceRow("✅  Enregistrer et appliquer") {
            HomeState.setTheme(MyThemes.save(MyTheme(name, style, accent, image, dim), editing?.name))
            onDismiss()
        }
        if (editing != null) {
            ChoiceRow("🗑️  Supprimer ce thème") {
                MyThemes.delete(editing.name)
                onDismiss()
            }
        }
        ChoiceRow("Annuler", onClick = onDismiss)
    }
}

/** Saisie d'un texte (nom, description, clé) avec le clavier à l'écran. */
@Composable
fun TextDialog(
    title: String,
    initial: String,
    singleLine: Boolean,
    help: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by rememberSaveable { mutableStateOf(initial) }
    DialogFrame(title, onDismiss) {
        Text(help, color = Muted, fontSize = 12.sp)
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            singleLine = singleLine,
            maxLines = if (singleLine) 1 else 6,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Txt,
                unfocusedTextColor = Txt,
                cursorColor = Accent,
                focusedBorderColor = Accent,
                unfocusedBorderColor = Muted,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        ChoiceRow("✅  Enregistrer") { onSave(value) }
        ChoiceRow("Annuler", onClick = onDismiss)
    }
}

fun Modifier.focusRequesterCompat(requester: FocusRequester): Modifier = focusRequester(requester)
