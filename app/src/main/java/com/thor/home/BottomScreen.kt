package com.thor.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.launch
import android.content.Intent
import android.provider.Settings
import android.net.Uri
import android.view.SoundEffectConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

private enum class Tab(val label: String) {
    GAMES("Jeux"),
    APPS("Apps"),
    ROMS("ROMs"),
    STORE("Boutique"),
    SETTINGS("Réglages"),
}

private const val ADD_GAME = "action:add_game"
private const val ADD_ROM = "action:add_rom"

private val plusIcon: ImageBitmap by lazy {
    val bmp = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66808898 }
    val canvas = Canvas(bmp)
    canvas.drawCircle(96f, 96f, 88f, paint)
    paint.color = -1
    canvas.drawRoundRect(48f, 86f, 144f, 106f, 10f, 10f, paint)
    canvas.drawRoundRect(86f, 48f, 106f, 144f, 10f, 10f, paint)
    bmp.asImageBitmap()
}

private fun actionTile(id: String, label: String) =
    AppItem(label = label, pkg = id, icon = plusIcon, isGame = false)

private data class SettingEntry(val glyph: String, val label: String, val action: () -> Unit)

private fun openSettings(ctx: Context, action: String) {
    runCatching {
        ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Interface (petit écran) : onglets Jeux / Apps / Boutique / Réglages, jouable à la manette. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun BottomScreen() {
    val ctx = LocalContext.current
    val apps by HomeState.apps.collectAsStateWithLifecycle()
    val gameOnTop by HomeState.gameOnTop.collectAsStateWithLifecycle()
    val homeBringsTop by HomeState.homeBringsTop.collectAsStateWithLifecycle()
    val homeTick by HomeState.homeTick.collectAsStateWithLifecycle()
    val themeName by HomeState.themeName.collectAsStateWithLifecycle()
    val remoteThemes by Themes.remote.collectAsStateWithLifecycle()
    val tileSize by HomeState.tileSize.collectAsStateWithLifecycle()
    val soundsOn by HomeState.sounds.collectAsStateWithLifecycle()
    val animationsOn by HomeState.animations.collectAsStateWithLifecycle()
    val swapOn by HomeState.swapScreens.collectAsStateWithLifecycle()
    val hiddenCount by HomeState.hiddenCount.collectAsStateWithLifecycle()
    val scrape by HomeState.scrape.collectAsStateWithLifecycle()
    val creds by HomeState.scraperCreds.collectAsStateWithLifecycle()
    var showScraper by remember { mutableStateOf(false) }
    var showEmus by remember { mutableStateOf(false) }
    val emuTick by HomeState.emuTick.collectAsStateWithLifecycle()
    val romItems by HomeState.romItems.collectAsStateWithLifecycle()
    val romFolders by HomeState.romFolders.collectAsStateWithLifecycle()
    val openFolder by HomeState.openFolder.collectAsStateWithLifecycle()
    val romFolder by HomeState.romFolder.collectAsStateWithLifecycle()
    val romMessage by HomeState.romMessage.collectAsStateWithLifecycle()
    // Sélecteur de dossier Android (SAF) pour choisir où sont les ROMs
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) HomeState.setRomFolder(uri)
    }
    // Jeux Android et ROMs qui n'ont pas encore de jaquette
    val missingCovers = apps.count { it.isGame && it.system == null && it.cover == null } +
        romItems.count { it.coverKey == null }

    val palette = LocalPalette.current
    val allThemes = remember(remoteThemes, myThemes) { Themes.all() }
    val catalogUrl by HomeState.catalogUrl.collectAsStateWithLifecycle()
    val themeMessage by HomeState.themeMessage.collectAsStateWithLifecycle()
    val hasCatalog = catalogUrl.isNotBlank()
    var showCatalog by remember { mutableStateOf(false) }

    // Catégories de la boutique (L2 / R2)
    val myThemes by MyThemes.list.collectAsStateWithLifecycle()
    val themeCats = listOf("Tous", "Animés", "Consoles", "Clairs", "Sombres", "Mes thèmes")
    var themeCat by rememberSaveable { mutableIntStateOf(0) }
    val shownThemes = allThemes.filter { t ->
        when (themeCat) {
            1 -> t.backdrop.ordinal >= Backdrop.STARS.ordinal
            2 -> t.name.startsWith("Style ")
            3 -> t.bg.luminance() > 0.5f
            4 -> t.bg.luminance() <= 0.5f
            5 -> myThemes.any { it.name == t.name }
            else -> true
        }
    }

    val tabs = Tab.entries
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(homeTick) {
        if (homeTick > 0) {
            tabIndex = 0
            HomeState.closeFolder() // Home ramène à la racine
        }
    }

    // Filtre par console dans les onglets Jeux et ROMs (L2 / R2)
    var filterIndex by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(tabIndex) { filterIndex = 0 }
    // (l'onglet ROMs n'a pas ce filtre : ses consoles sont des dossiers)
    val games = (apps + romItems).filter { it.inGames }
        .sortedWith(compareByDescending<AppItem> { it.fav }.thenBy { it.label.lowercase() })
    val systems = games.mapNotNull { it.system }.distinct().sorted()
    val filters: List<String?> = listOf<String?>(null) + systems
    val filter = filters.getOrNull(filterIndex) // hors limite => null => tout afficher
    val hasFilter = tabs[tabIndex] == Tab.GAMES && filters.size > 1

    val status by produceState(readStatus(ctx)) {
        while (true) {
            delay(15_000)
            value = readStatus(ctx)
        }
    }

    // La tuile « ➕ » (ajouter un jeu / une ROM) est toujours à la fin de sa liste
    val shown = when (tabs[tabIndex]) {
        Tab.GAMES -> games.filter { filter == null || it.system == filter } +
            actionTile(ADD_GAME, "Ajouter des jeux")
        Tab.APPS -> apps.filter { !it.inGames }
        Tab.ROMS -> openFolder?.let { HomeState.folderContent(it, romItems) }
            ?: (romFolders + actionTile(ADD_ROM, "Ajouter une ROM"))
        else -> emptyList()
    }

    // Fenêtres : choix des jeux, menu d'un élément, ajout d'une ROM, éditeur de thème
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var optionsFor by rememberSaveable { mutableStateOf<String?>(null) }
    var newRom by rememberSaveable { mutableStateOf<String?>(null) }
    var showEditor by rememberSaveable { mutableStateOf(false) }
    var editorName by rememberSaveable { mutableStateOf<String?>(null) }
    val romPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val (name, system) = HomeState.describeRom(uri)
            if (system != null) HomeState.addManualRom(uri, name, system) else newRom = uri.toString()
        }
    }
    val openItem: (AppItem) -> Unit = { item ->
        when (item.pkg) {
            ADD_GAME -> showPicker = true
            ADD_ROM -> runCatching { romPicker.launch(arrayOf("*/*")) }
                .onFailure { HomeState.noteRomMessage("Aucun sélecteur de fichiers sur cet appareil") }
            else -> HomeState.launch(ctx, item)
        }
    }
    val openOptions: (AppItem) -> Unit = { item ->
        if (!item.pkg.startsWith("action:")) optionsFor = item.pkg
    }

    // Donne le focus à la première tuile quand on change d'onglet, et le rend s'il a été perdu
    val firstFocus = remember(tabIndex, filter, openFolder) { FocusRequester() }
    val inputMode = LocalInputModeManager.current
    val focusManager = LocalFocusManager.current
    var hasFocus by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun focusFirst() {
        inputMode.requestInputMode(InputMode.Keyboard)
        runCatching { firstFocus.requestFocus() }
        if (!hasFocus) focusManager.moveFocus(FocusDirection.Next)
    }
    LaunchedEffect(tabIndex, filter, openFolder, shown.size) {
        delay(120)
        focusFirst()
    }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(windowFocused) {
        if (windowFocused) {
            delay(150)
            if (!hasFocus) focusFirst()
        }
    }
    val currentFocusFirst by rememberUpdatedState<() -> Unit>({ focusFirst() })
    DisposableEffect(Unit) {
        HomeState.restoreFocus = { if (!hasFocus) scope.launch { currentFocusFirst() } }
        onDispose { HomeState.restoreFocus = null }
    }

    val settings = listOf(
        SettingEntry("📶", "Wi-Fi") { openSettings(ctx, Settings.ACTION_WIFI_SETTINGS) },
        SettingEntry("🎧", "Bluetooth") { openSettings(ctx, Settings.ACTION_BLUETOOTH_SETTINGS) },
        SettingEntry("🔊", "Son") { openSettings(ctx, Settings.ACTION_SOUND_SETTINGS) },
        SettingEntry("🖥️", "Affichage") { openSettings(ctx, Settings.ACTION_DISPLAY_SETTINGS) },
        SettingEntry("🔋", "Batterie") { openSettings(ctx, Settings.ACTION_BATTERY_SAVER_SETTINGS) },
        SettingEntry("⚙️", "Android") { openSettings(ctx, Settings.ACTION_SETTINGS) },
        SettingEntry("🏠", "Launcher par défaut") { openSettings(ctx, Settings.ACTION_HOME_SETTINGS) },
        SettingEntry("🎮", "Jeux sur l'autre écran : ${if (gameOnTop) "ON" else "OFF"}") {
            HomeState.setGameOnTop(!gameOnTop)
        },
        SettingEntry("🔝", "Home recentre l'autre écran : ${if (homeBringsTop) "ON" else "OFF"}") {
            HomeState.setHomeBringsTop(!homeBringsTop)
        },
        SettingEntry("🔲", "Taille des tuiles : $tileSize") {
            HomeState.cycleTileSize()
        },
        SettingEntry("✨", "Fonds animés : ${if (animationsOn) "ON" else "OFF"}") {
            HomeState.setAnimations(!animationsOn)
        },
        SettingEntry("🔈", "Sons : ${if (soundsOn) "ON" else "OFF"}") {
            HomeState.setSounds(!soundsOn)
        },
        SettingEntry(
            "🖼️",
            if (scrape.running) "Scraping ${scrape.done}/${scrape.total} (A : arrêter)"
            else "Scraper les jaquettes ($missingCovers)",
        ) { HomeState.toggleScrape() },
        SettingEntry(
            "📁",
            "Dossier de ROMs : " + if (romFolder.isBlank()) "à choisir" else HomeState.romFolderName(romFolder),
        ) { folderPicker.launch(null) },
        SettingEntry("🔎", "Chercher mes ROMs partout (mémoire + carte SD)") { HomeState.scanStorage() },
        SettingEntry("🔍", "Scanner les ROMs (${romItems.size})") { HomeState.scanRoms() },
        SettingEntry(
            "🌐",
            "Catalogue de thèmes : " + if (catalogUrl.isBlank()) "à saisir"
            else catalogUrl.removePrefix("https://").substringBefore('/'),
        ) { showCatalog = true },
        SettingEntry("🕹️", "Émulateur par console") {
            if (HomeState.romSystemsPresent().isEmpty()) HomeState.noteRomMessage("Scanne d'abord tes ROMs")
            else showEmus = true
        },
        SettingEntry("🔑", "Identifiants ScreenScraper : ${if (creds.hasDev) "OK" else "à saisir"}") {
            showScraper = true
        },
        SettingEntry("🗑️", "Supprimer les jaquettes") { HomeState.clearCovers() },
        SettingEntry("🔄", "Inverser les écrans : ${if (swapOn) "ON" else "OFF"}") {
            HomeState.setSwapScreens(!swapOn)
        },
        SettingEntry("🙈", "Apps masquées : $hiddenCount" + if (hiddenCount > 0) " (A : tout réafficher)" else "") {
            HomeState.unhideAll()
        },
    )

    Column(
        Modifier
            .fillMaxSize()
            .themedBackground()
            .onFocusChanged { hasFocus = it.hasFocus }
            .onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown) {
                    when (e.key) {
                        Key.ButtonL1 -> { tabIndex = (tabIndex + tabs.size - 1) % tabs.size; true }
                        Key.ButtonR1 -> { tabIndex = (tabIndex + 1) % tabs.size; true }
                        Key.ButtonB, Key.Back ->
                            if (tabs[tabIndex] == Tab.ROMS && openFolder != null) {
                                HomeState.closeFolder(); true
                            } else false
                        Key.ButtonL2 ->
                            if (tabs[tabIndex] == Tab.STORE) {
                                themeCat = (themeCat + themeCats.size - 1) % themeCats.size; true
                            } else if (tabs[tabIndex] == Tab.ROMS) {
                                // Dans un dossier : L2 / R2 passent au dossier voisin
                                if (openFolder != null) { HomeState.stepFolder(-1); true } else false
                            } else if (hasFilter) {
                                filterIndex = (filterIndex.coerceIn(0, filters.size - 1) + filters.size - 1) % filters.size
                                true
                            } else false
                        Key.ButtonR2 ->
                            if (tabs[tabIndex] == Tab.STORE) {
                                themeCat = (themeCat + 1) % themeCats.size; true
                            } else if (tabs[tabIndex] == Tab.ROMS) {
                                if (openFolder != null) { HomeState.stepFolder(1); true } else false
                            } else if (hasFilter) {
                                filterIndex = (filterIndex.coerceIn(0, filters.size - 1) + 1) % filters.size
                                true
                            } else false
                        Key.ButtonY -> { HomeState.resumeLast(ctx); true }
                        Key.ButtonStart -> {
                            val s = HomeState.selected.value
                            if (s != null) { HomeState.hide(s); true } else false
                        }
                        Key.ButtonSelect -> {
                            val s = HomeState.selected.value
                            if (s != null) { HomeState.toggleFav(s); true } else false
                        }
                        else -> false
                    }
                } else false
            }
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        // ---- En-tête : titre + batterie/heure
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Accent)
            )
            Spacer(Modifier.width(8.dp))
            Text("Thor Home", color = Txt, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            if (scrape.running) {
                Text("🖼️ ${scrape.done}/${scrape.total}    ", color = Accent, fontSize = 13.sp)
            }
            val battery = if (status.battery >= 0) "🔋 ${status.battery}%    " else ""
            Text("$battery${status.time}", color = Txt, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }

        Spacer(Modifier.size(10.dp))

        // ---- Onglets
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(
                if (palette.tabs == TabStyle.PILLS) 8.dp else 14.dp,
                Alignment.CenterHorizontally,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { i, t ->
                val active = i == tabIndex
                if (palette.tabs == TabStyle.PILLS) {
                    Text(
                        text = t.label,
                        color = if (active) Bg else Txt,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (active) Accent else Panel)
                            .clickable { tabIndex = i }
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                    )
                } else {
                    // Onglets "texte" : titre + petit trait sous l'onglet actif
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clickable { tabIndex = i }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = t.label,
                            color = if (active) Txt else Muted,
                            fontSize = if (active) 17.sp else 14.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        )
                        Spacer(Modifier.size(3.dp))
                        Box(
                            Modifier
                                .height(3.dp)
                                .width(if (active) 28.dp else 0.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Accent)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.size(12.dp))

        // ---- Boutique : catégorie affichée (toucher ou L2 / R2)
        if (tabs[tabIndex] == Tab.STORE) {
            Text(
                text = "‹  ${themeCats[themeCat]} (${shownThemes.size})  ›",
                color = Accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { themeCat = (themeCat + 1) % themeCats.size }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
            Spacer(Modifier.size(6.dp))
        }

        // ---- Dossier ouvert : fil d'Ariane
        if (tabs[tabIndex] == Tab.ROMS && openFolder != null) {
            val title = romFolders.firstOrNull { it.pkg == "folder:$openFolder" }
            Text(
                text = "◀  ${title?.label ?: ""}" + (title?.system?.let { "   ·   $it" } ?: ""),
                color = Accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { HomeState.closeFolder() }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
            Spacer(Modifier.size(6.dp))
        }

        // ---- Contenu (apparaît en fondu avec un léger zoom à chaque changement d'onglet ou de dossier)
        val appear = remember(tabIndex, openFolder) { Animatable(0f) }
        LaunchedEffect(appear) { appear.animateTo(1f, tween(220)) }
        Box(
            Modifier
                .weight(1f)
                .graphicsLayer {
                    alpha = appear.value
                    val k = 0.94f + 0.06f * appear.value
                    scaleX = k
                    scaleY = k
                }
        ) {
            when (tabs[tabIndex]) {
                Tab.SETTINGS -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(tileSize.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(settings, key = { i, _ -> "s$i" }) { i, s ->
                            Tile(
                                label = s.label,
                                glyph = s.glyph,
                                icon = null,
                                focusRequester = if (i == 0) firstFocus else null,
                                onFocus = { HomeState.select(null) },
                                onClick = s.action,
                                onX = null,
                            )
                        }
                    }
                }

                Tab.STORE -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(140.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Première tuile : télécharger / actualiser le catalogue en ligne
                        item(key = "catalog") {
                            Tile(
                                label = if (hasCatalog) "Actualiser le catalogue" else "Ajouter un catalogue en ligne",
                                glyph = if (hasCatalog) "🔄" else "🌐",
                                icon = null,
                                focusRequester = firstFocus,
                                onFocus = { HomeState.select(null) },
                                onClick = { if (hasCatalog) HomeState.refreshThemes() else showCatalog = true },
                                // X : changer l'adresse du catalogue
                                onX = { showCatalog = true },
                            )
                        }
                        item(key = "create") {
                            Tile(
                                label = "Créer mon thème",
                                glyph = "🎨",
                                icon = null,
                                focusRequester = null,
                                onFocus = { HomeState.select(null) },
                                onClick = { editorName = null; showEditor = true },
                                onX = null,
                            )
                        }
                        itemsIndexed(shownThemes, key = { _, t -> "t_" + t.name }) { _, t ->
                            ThemeCard(
                                // X sur un thème personnel : le modifier ou le supprimer
                                onX = if (myThemes.any { it.name == t.name }) {
                                    { editorName = t.name; showEditor = true }
                                } else null,
                                p = t,
                                active = t.name == themeName,
                                focusRequester = null,
                                onFocus = { HomeState.select(null) },
                                onClick = { HomeState.setTheme(t.name) },
                            )
                        }
                    }
                }

                else -> {
                    AppCollection(shown, palette.layout, tileSize, firstFocus, openItem, openOptions)
                    val hint = when {
                        tabs[tabIndex] == Tab.GAMES && games.isEmpty() ->
                            "Ton onglet Jeux est vide : appuie sur ➕ pour choisir tes jeux.\nTu peux aussi ajouter une ROM depuis son menu (X)."
                        tabs[tabIndex] == Tab.ROMS && romFolders.isEmpty() ->
                            "➕ pour ajouter une ROM, ou Réglages ▸ Chercher mes ROMs partout."
                        else -> ""
                    }
                    if (hint.isNotEmpty()) {
                        Text(
                            text = hint,
                            color = Txt,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp),
                        )
                    }
                }
            }
        }

        // ---- Résultat du scraper (le cas échéant)
        if (scrape.message.isNotBlank() && !scrape.running) {
            Text(
                text = scrape.message,
                color = Accent,
                fontSize = 12.sp,
                maxLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                textAlign = TextAlign.Center,
            )
        }

        if ((tabs[tabIndex] == Tab.STORE || tabs[tabIndex] == Tab.SETTINGS) && themeMessage.isNotBlank()) {
            Text(
                text = themeMessage,
                color = Accent,
                fontSize = 12.sp,
                maxLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                textAlign = TextAlign.Center,
            )
        }

        if (romMessage.isNotBlank()) {
            Text(
                text = romMessage,
                color = Accent,
                fontSize = 12.sp,
                maxLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                textAlign = TextAlign.Center,
            )
        }

        // ---- Aide manette
        Text(
            text = buildString {
                when (tabs[tabIndex]) {
                    Tab.STORE -> append("A appliquer · X modifier mon thème · L2/R2 catégorie · L1/R1 onglets")
                    Tab.SETTINGS -> append("A changer   L1/R1 onglets")
                    Tab.ROMS -> append(
                        if (openFolder == null) "A ouvrir · X images · Y dernier jeu · L1/R1 onglets"
                        else "A lancer · X options · B retour · L2/R2 autre dossier · L1/R1 onglets"
                    )
                    else -> {
                        append("A lancer · X ou appui long : options et images · Y dernier jeu · Select ★ · L1/R1 onglets")
                        if (hasFilter) {
                            append(" · L2/R2 console : ${filter ?: "Toutes"}")
                        }
                    }
                }
            },
            color = Muted,
            fontSize = 11.sp,
            maxLines = 2,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            textAlign = TextAlign.Center,
        )
    }

    if (showPicker) {
        AppPickerDialog(apps = apps, onDismiss = { showPicker = false })
    }

    optionsFor?.let { id ->
        val item = (apps + romItems + romFolders).firstOrNull { it.pkg == id }
        if (item != null) ItemOptionsDialog(item = item, onDismiss = { optionsFor = null })
    }

    newRom?.let { address ->
        val uri = remember(address) { Uri.parse(address) }
        val name = remember(address) { HomeState.describeRom(uri).first }
        ConsoleDialog(
            fileName = name,
            onPick = {
                HomeState.addManualRom(uri, name, it)
                newRom = null
            },
            onDismiss = { newRom = null },
        )
    }

    if (showEditor) {
        ThemeEditorDialog(editing = editorName?.let { MyThemes.find(it) }, onDismiss = { showEditor = false })
    }

    if (showCatalog) {
        CatalogDialog(
            initial = catalogUrl,
            onSave = {
                HomeState.setCatalogUrl(it)
                showCatalog = false
            },
            onDismiss = { showCatalog = false },
        )
    }

    if (showEmus) {
        EmulatorDialog(tick = emuTick, onDismiss = { showEmus = false })
    }

    if (showScraper) {
        ScraperDialog(
            initial = creds,
            onSave = {
                HomeState.setScraperCreds(it)
                showScraper = false
            },
            onDismiss = { showScraper = false },
        )
    }
}

/** Affiche les jeux / apps selon la disposition du thème actif. */
@Composable
private fun AppCollection(
    items: List<AppItem>,
    layout: ListLayout,
    tileSize: Int,
    firstFocus: FocusRequester,
    onOpen: (AppItem) -> Unit,
    onOptions: (AppItem) -> Unit,
) {
    when (layout) {
        ListLayout.GRID -> LazyVerticalGrid(
            columns = GridCells.Adaptive(tileSize.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(items, key = { _, item -> item.pkg }) { i, item ->
                Tile(
                    label = if (item.fav) "★ ${item.label}" else item.label,
                    glyph = null,
                    icon = item.rememberArt(),
                    focusRequester = if (i == 0) firstFocus else null,
                    onFocus = { HomeState.select(item.takeIf { !it.pkg.startsWith("action:") }) },
                    onClick = { onOpen(item) },
                    onX = { onOptions(item) },
                    iconFraction = if (item.pkg.startsWith("folder:")) 0.78f else 0.58f,
                    photo = item.tile,
                )
            }
        }

        ListLayout.CHANNELS -> LazyVerticalGrid(
            columns = GridCells.Adaptive((tileSize + 70).dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(items, key = { _, item -> item.pkg }) { i, item ->
                Tile(
                    label = if (item.fav) "★ ${item.label}" else item.label,
                    glyph = null,
                    icon = item.rememberArt(),
                    focusRequester = if (i == 0) firstFocus else null,
                    onFocus = { HomeState.select(item.takeIf { !it.pkg.startsWith("action:") }) },
                    onClick = { onOpen(item) },
                    onX = { onOptions(item) },
                    aspect = 1.45f,
                    iconFraction = if (item.pkg.startsWith("folder:")) 0.45f else 0.30f,
                    photo = item.tile,
                )
            }
        }

        ListLayout.CARDS -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            ) {
                itemsIndexed(items, key = { _, item -> item.pkg }) { i, item ->
                    Box(Modifier.width((tileSize + 50).dp)) {
                        Tile(
                            label = if (item.fav) "★ ${item.label}" else item.label,
                            glyph = null,
                            icon = item.rememberArt(),
                            focusRequester = if (i == 0) firstFocus else null,
                            onFocus = { HomeState.select(item.takeIf { !it.pkg.startsWith("action:") }) },
                            onClick = { onOpen(item) },
                            onX = { onOptions(item) },
                            aspect = 0.9f,
                            iconFraction = if (item.pkg.startsWith("folder:")) 0.85f else 0.62f,
                            photo = item.tile,
                        )
                    }
                }
            }
        }

        ListLayout.SHELF -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            LazyRow(
                verticalAlignment = Alignment.CenterVertically,
                contentPadding = PaddingValues(horizontal = 20.dp),
            ) {
                itemsIndexed(items, key = { _, item -> item.pkg }) { i, item ->
                    ShelfItem(
                        label = if (item.fav) "★ ${item.label}" else item.label,
                        icon = item.rememberArt(),
                        focusRequester = if (i == 0) firstFocus else null,
                        onFocus = { HomeState.select(item.takeIf { !it.pkg.startsWith("action:") }) },
                        onClick = { onOpen(item) },
                        onX = { onOptions(item) },
                    )
                }
            }
        }
    }
}

/** Élément de la rangée "étagère" : l'icône sélectionnée grossit et son nom apparaît dessous. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelfItem(
    label: String,
    icon: ImageBitmap,
    focusRequester: FocusRequester?,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    onX: () -> Unit,
) {
    val view = LocalView.current
    val sounds by HomeState.sounds.collectAsStateWithLifecycle()
    var focused by remember { mutableStateOf(false) }
    val size by animateDpAsState(if (focused) 118.dp else 78.dp, label = "shelfSize")
    val shape = RoundedCornerShape((LocalPalette.current.corner + 6).dp)

    Column(
        modifier = Modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) {
                    onFocus()
                    if (sounds) view.playSoundEffect(SoundEffectConstants.NAVIGATION_DOWN)
                }
            }
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.ButtonA -> { onClick(); true }
                    Key.ButtonX -> { onX(); true }
                    else -> false
                }
            }
            .combinedClickable(
                onLongClick = onX,
                onClick = {
                    if (sounds) view.playSoundEffect(SoundEffectConstants.CLICK)
                    onClick()
                },
            )
            .width(size + 18.dp)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(124.dp), contentAlignment = Alignment.BottomCenter) {
            Image(
                bitmap = icon,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(size)
                    .shadow(if (focused) 22.dp else 0.dp, shape, ambientColor = Accent, spotColor = Accent)
                    .clip(shape),
            )
        }
        Spacer(Modifier.size(8.dp))
        Text(
            text = label,
            color = if (focused) Txt else Color.Transparent,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
            modifier = Modifier.wrapContentWidth(unbounded = true),
        )
    }
}

/** Bouton arrondi utilisable à la manette (A) comme au toucher. */
@Composable
private fun PillButton(label: String, primary: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(50)
    Text(
        text = label,
        color = if (primary) Bg else Txt,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && e.key == Key.ButtonA) { onClick(); true } else false
            }
            .clip(shape)
            .background(if (primary) Accent else PanelFocus)
            .border(if (focused) 2.dp else 0.dp, if (focused) Txt else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 9.dp),
    )
}

/**
 * Une ligne par console présente dans la bibliothèque : A change l'émulateur
 * (Auto, puis chaque émulateur installé pour cette console). Retour pour fermer.
 * `tick` ne sert qu'à redessiner la liste quand un choix change.
 */
@Composable
private fun EmulatorDialog(tick: Int, onDismiss: () -> Unit) {
    val systems = remember { HomeState.romSystemsPresent() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(20.dp))
                .background(Panel)
                .padding(18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Émulateur par console", color = Txt, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                "A : changer. « Auto » prend le premier émulateur installé. RetroArch apparaît s'il est " +
                    "installé et qu'il gère la console.",
                color = Muted,
                fontSize = 12.sp,
            )
            // Lire `tick` ici force le recalcul des textes quand un choix est modifié
            val labels = remember(tick) { systems.map { HomeState.emulatorLabel(it.key) } }
            systems.forEachIndexed { i, sys ->
                PillButton("${sys.label} : ${labels[i]}", false) { HomeState.cycleEmulator(sys.key) }
            }
            Spacer(Modifier.size(4.dp))
            PillButton("Fermer", true, onDismiss)
        }
    }
}

/** Adresse (https) d'un fichier JSON de thèmes : voir themes-catalog.json dans le projet. */
@Composable
private fun CatalogDialog(initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var url by remember { mutableStateOf(initial) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(20.dp))
                .background(Panel)
                .padding(18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Catalogue de thèmes en ligne", color = Txt, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                "Colle l'adresse https d'un fichier de thèmes (par exemple le lien « Raw » d'un fichier " +
                    "themes.json sur GitHub). Les thèmes téléchargés s'ajoutent à la boutique. " +
                    "Laisse vide pour retirer le catalogue.",
                color = Muted,
                fontSize = 12.sp,
            )
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("Adresse du catalogue (https://…)") },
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
            Spacer(Modifier.size(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("Annuler", false, onDismiss)
                PillButton("Télécharger", true) { onSave(url.trim()) }
            }
        }
    }
}

/** Saisie des identifiants ScreenScraper (clavier à l'écran, au toucher). */
@Composable
private fun ScraperDialog(
    initial: ScraperCreds,
    onSave: (ScraperCreds) -> Unit,
    onDismiss: () -> Unit,
) {
    var devId by remember { mutableStateOf(initial.devId) }
    var devPwd by remember { mutableStateOf(initial.devPassword) }
    var user by remember { mutableStateOf(initial.userId) }
    var userPwd by remember { mutableStateOf(initial.userPassword) }

    @Composable
    fun field(label: String, value: String, secret: Boolean, onChange: (String) -> Unit) {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(label) },
            singleLine = true,
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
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

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(20.dp))
                .background(Panel)
                .padding(18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Identifiants ScreenScraper", color = Txt, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                "Les identifiants développeur (devid / devpassword) se demandent à l'équipe de " +
                    "screenscraper.fr. Le compte utilisateur est facultatif mais relève les limites.",
                color = Muted,
                fontSize = 12.sp,
            )
            field("Développeur : devid", devId, false) { devId = it }
            field("Développeur : devpassword", devPwd, true) { devPwd = it }
            field("Compte : identifiant (facultatif)", user, false) { user = it }
            field("Compte : mot de passe (facultatif)", userPwd, true) { userPwd = it }
            Spacer(Modifier.size(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("Annuler", false, onDismiss)
                PillButton("Enregistrer", true) {
                    onSave(ScraperCreds(devId.trim(), devPwd.trim(), user.trim(), userPwd))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tile(
    label: String,
    glyph: String?,
    icon: ImageBitmap?,
    focusRequester: FocusRequester?,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    onX: (() -> Unit)?,
    aspect: Float = 0.92f,
    iconFraction: Float = 0.58f,
    photo: ImageBitmap? = null,
) {
    val view = LocalView.current
    val sounds by HomeState.sounds.collectAsStateWithLifecycle()
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.07f else 1f, label = "tileScale")
    val shape = RoundedCornerShape(LocalPalette.current.corner.dp)

    Column(
        modifier = Modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) {
                    onFocus()
                    if (sounds) view.playSoundEffect(SoundEffectConstants.NAVIGATION_DOWN)
                }
            }
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.ButtonA -> { onClick(); true }
                    Key.ButtonX -> if (onX != null) { onX(); true } else false
                    else -> false
                }
            }
            .scale(scale)
            .aspectRatio(aspect)
            .shadow(if (focused) 16.dp else 0.dp, shape, ambientColor = Accent, spotColor = Accent)
            .clip(shape)
            .background(
                if (focused) Brush.verticalGradient(listOf(PanelFocus, Panel))
                else Brush.verticalGradient(listOf(Panel, Panel))
            )
            .border(
                if (focused) 2.dp else 1.dp,
                if (focused) Accent else Txt.copy(alpha = 0.08f),
                shape,
            )
            .combinedClickable(
                onLongClick = onX,
                onClick = {
                    if (sounds) view.playSoundEffect(SoundEffectConstants.CLICK)
                    onClick()
                },
            )
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (photo != null) {
            Image(
                bitmap = photo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape((LocalPalette.current.corner - 4).coerceAtLeast(2).dp)),
            )
        } else if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth(iconFraction)
                    .aspectRatio(1f),
            )
        } else {
            Text(glyph.orEmpty(), fontSize = 38.sp)
        }
        Spacer(Modifier.size(6.dp))
        Text(
            text = label,
            color = Txt,
            fontSize = 12.sp,
            fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** Carte de la boutique : aperçu du thème avec ses propres couleurs. */
@Composable
private fun ThemeCard(
    p: Palette,
    active: Boolean,
    focusRequester: FocusRequester?,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    onX: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.05f else 1f, label = "cardScale")
    val shape = RoundedCornerShape(p.corner.coerceAtLeast(8).dp)

    Column(
        modifier = Modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocus()
            }
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.ButtonA -> { onClick(); true }
                    Key.ButtonX -> if (onX != null) { onX(); true } else false
                    else -> false
                }
            }
            .scale(scale)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(p.bg, p.bgDeep)))
            .border(
                if (focused) 3.dp else 1.dp,
                if (focused) Accent else p.muted.copy(alpha = 0.4f),
                shape,
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Mini-aperçu de la disposition : la forme des vignettes dépend du style
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(32.dp),
        ) {
            val count = if (p.layout == ListLayout.CHANNELS) 3 else 4
            repeat(count) { i ->
                val (w, h, r) = when (p.layout) {
                    ListLayout.SHELF -> Triple(if (i == 1) 30 else 20, if (i == 1) 30 else 20, 50)
                    ListLayout.CARDS -> Triple(24, 28, 4)
                    ListLayout.CHANNELS -> Triple(36, 24, 8)
                    ListLayout.GRID -> Triple(22, 22, (p.corner / 3).coerceAtLeast(3))
                }
                val previewShape = if (r == 50) RoundedCornerShape(percent = 50) else RoundedCornerShape(r.dp)
                val highlighted = i == (if (p.layout == ListLayout.SHELF) 1 else 0)
                Box(
                    Modifier
                        .size(w.dp, h.dp)
                        .clip(previewShape)
                        .background(if (highlighted) p.accent else p.panel)
                )
            }
        }
        Text(p.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(
            text = if (active) "✓ Actif" else p.desc.ifBlank { "A pour appliquer" },
            color = if (active) p.accent else p.muted,
            fontSize = 11.sp,
            maxLines = 2,
        )
    }
}
