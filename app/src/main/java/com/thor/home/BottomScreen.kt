package com.thor.home

import android.app.Activity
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
import androidx.compose.foundation.lazy.grid.GridItemSpan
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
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
    HOME("Accueil"),
    STORE("Boutique"),
    SETTINGS("Réglages"),
}

internal fun openSettings(ctx: Context, action: String) {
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
    var showSgdb by remember { mutableStateOf(false) }
    val source by HomeState.scrapeSource.collectAsStateWithLifecycle()
    val sgdbKey by HomeState.sgdbKey.collectAsStateWithLifecycle()
    var showEmus by remember { mutableStateOf(false) }
    val emuTick by HomeState.emuTick.collectAsStateWithLifecycle()
    val romItems by HomeState.romItems.collectAsStateWithLifecycle()
    val romFolders by HomeState.romFolders.collectAsStateWithLifecycle()
    val openFolder by HomeState.openFolder.collectAsStateWithLifecycle()
    val romFolder by HomeState.romFolder.collectAsStateWithLifecycle()
    val romMessage by HomeState.romMessage.collectAsStateWithLifecycle()
    val moving by HomeState.movingId.collectAsStateWithLifecycle()
    // Sélecteur de dossier Android (SAF) pour choisir où sont les ROMs
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) HomeState.setRomFolder(uri)
    }
    // Jeux Android et ROMs qui n'ont pas encore de jaquette
    val missingCovers = apps.count { it.isGame && it.system == null && it.cover == null } +
        romItems.count { it.coverKey == null }

    val palette = LocalPalette.current
    val myThemes by MyThemes.list.collectAsStateWithLifecycle()
    val allThemes = remember(remoteThemes, myThemes) { Themes.all() }
    val catalogUrl by HomeState.catalogUrl.collectAsStateWithLifecycle()
    val themeMessage by HomeState.themeMessage.collectAsStateWithLifecycle()
    val hasCatalog = catalogUrl.isNotBlank()
    var showCatalog by remember { mutableStateOf(false) }

    // Catégories de la boutique (L2 / R2)
    val themeCats = listOf("Tous", "Animés", "Consoles", "Clairs", "Sombres", "Mes thèmes", "Fonds")
    var themeCat by rememberSaveable { mutableIntStateOf(0) }
    val shownThemes = allThemes.filter { t ->
        when (themeCat) {
            1 -> t.backdrop.ordinal >= Backdrop.STARS.ordinal
            2 -> t.name.startsWith("Style ")
            3 -> t.bg.luminance() > 0.5f
            4 -> t.bg.luminance() <= 0.5f
            5 -> myThemes.any { it.name == t.name }
            6 -> t.image != null
            else -> true
        }
    }

    val tabs = Tab.entries
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(homeTick) {
        if (homeTick > 0) {
            tabIndex = 0 // Home ramène à l'accueil
        }
    }

    val status by produceState(readStatus(ctx)) {
        while (true) {
            delay(15_000)
            value = readStatus(ctx)
        }
    }

    // Tout ce que l'accueil sait afficher, retrouvé par identifiant
    val items = remember(apps, romItems, romFolders) {
        (apps + romItems + romFolders + allAppsFolder(apps.size) + imageToolItem() + searchToolItem() + randomToolItem()).associateBy { it.pkg }
    }
    val folderSort by HomeState.folderSort.collectAsStateWithLifecycle()
    val folderList = remember(openFolder, apps, romItems, folderSort) {
        openFolder?.let { key ->
            HomeState.sorted(key, if (key == "apps") apps else HomeState.folderContent(key, romItems))
        }
    }

    // Première utilisation, puis pose des nouvelles consoles
    LaunchedEffect(apps.isNotEmpty(), romFolders) {
        if (apps.isEmpty()) return@LaunchedEffect
        val wanted = listOf("com.android.chrome", "com.android.vending", "com.google.android.youtube", "com.discord",
            "com.google.android.documentsui", "com.android.documentsui", "com.android.settings")
        HomeLayout.fillFirstTime(
            games = apps.filter { it.inGames }.map { it.pkg },
            dockApps = wanted.filter { it in items },
        )
        HomeLayout.addNewConsoles(
            listOf(IMAGE_TOOL, SEARCH_TOOL, RANDOM_TOOL) +
                romFolders.map { it.pkg }.filter { it !in setOf("folder:fav", "folder:recent", "folder:top") }
        )
    }

    // Fenêtres : ajout, menu d'un élément, ROMs, widgets, éditeur de thème
    var addAt by rememberSaveable { mutableStateOf<String?>(null) } // "page,x,y"
    var optionsFor by rememberSaveable { mutableStateOf<String?>(null) }
    var newRom by rememberSaveable { mutableStateOf<String?>(null) }
    var newFolder by rememberSaveable { mutableStateOf<String?>(null) }
    var showFolders by rememberSaveable { mutableStateOf(false) }
    var pendingWidget by rememberSaveable { mutableStateOf("") } // "id,page,x,y"
    var showEditor by rememberSaveable { mutableStateOf(false) }
    var editorName by rememberSaveable { mutableStateOf<String?>(null) }
    var showAi by rememberSaveable { mutableStateOf(false) }
    var showImages by rememberSaveable { mutableStateOf(false) }
    var showFolderStyles by rememberSaveable { mutableStateOf(false) }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var showQuick by rememberSaveable { mutableStateOf(false) }
    var showWelcome by rememberSaveable { mutableStateOf(HomeState.needsWelcome()) }
    var showRandom by rememberSaveable { mutableStateOf(false) }
    val romPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val (name, system) = HomeState.describeRom(uri)
            if (system != null) HomeState.addManualRom(uri, name, system) else newRom = uri.toString()
        }
    }
    val romDirPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            val console = HomeState.guessConsole(uri)
            if (console != null) HomeState.addExtraFolder(uri, console) else newFolder = uri.toString()
        }
    }
    val widgetBinder = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val parts = pendingWidget.split(",").mapNotNull { it.toIntOrNull() }
        val activity = ctx as? Activity
        if (parts.size == 4 && activity != null) {
            if (result.resultCode == Activity.RESULT_OK) Widgets.place(activity, parts[0], parts[1], parts[2], parts[3])
            else Widgets.host(ctx).deleteAppWidgetId(parts[0])
        }
        pendingWidget = ""
    }
    val actions = HomeActions(
        open = { item ->
            when (item.pkg) {
                IMAGE_TOOL -> showImages = true
                SEARCH_TOOL -> showSearch = true
                RANDOM_TOOL -> showRandom = true
                else -> HomeState.launch(ctx, item)
            }
        },
        options = { id -> optionsFor = id },
        add = { p, x, y -> addAt = "$p,$x,$y" },
    )

    // Donne le focus à la première tuile quand on change d'onglet, et le rend s'il a été perdu
    val firstFocus = remember(tabIndex, openFolder) { FocusRequester() }
    val inputMode = LocalInputModeManager.current
    val focusManager = LocalFocusManager.current
    var hasFocus by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun focusFirst() {
        inputMode.requestInputMode(InputMode.Keyboard)
        runCatching { firstFocus.requestFocus() }
        if (!hasFocus) focusManager.moveFocus(FocusDirection.Next)
    }
    LaunchedEffect(tabIndex, openFolder) {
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

    var settingsPage by rememberSaveable { mutableStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    val settings = listOf(
        SettingCategory(
            "🎨", "Apparence",
            listOf(
                Setting("🖌️", "Thèmes", "Ouvrir la boutique : thèmes, fonds par IA, thème perso") {
                    tabIndex = tabs.indexOf(Tab.STORE)
                },
                Setting("🗂️", "Icônes des dossiers", "12 styles pour les dossiers de consoles") { showFolderStyles = true },
                Setting("🔲", "Taille des tuiles", "Plus petit = plus de colonnes", value = "$tileSize") {
                    HomeState.cycleTileSize()
                },
                Setting("✨", "Fonds animés", "Couper pour économiser la batterie", toggle = animationsOn) {
                    HomeState.setAnimations(!animationsOn)
                },
                Setting("🔈", "Sons", "Petits sons de navigation", toggle = soundsOn) { HomeState.setSounds(!soundsOn) },
                Setting(
                    "🌐", "Catalogue de thèmes", "Adresse où télécharger de nouveaux thèmes",
                    value = if (catalogUrl.isBlank()) "à saisir" else catalogUrl.removePrefix("https://").substringBefore('/'),
                ) { showCatalog = true },
            ),
        ),
        SettingCategory(
            "🎮", "Jeux",
            listOf(
                Setting(
                    "📁", "Dossier de ROMs", "Le dossier principal de tes jeux",
                    value = if (romFolder.isBlank()) "à choisir" else HomeState.romFolderName(romFolder),
                ) { folderPicker.launch(null) },
                Setting("➕", "Autres dossiers", "Ajouter des dossiers de consoles un par un") { showFolders = true },
                Setting("🛰️", "Chercher partout", "Mémoire de la console et carte SD") { HomeState.scanStorage() },
                Setting("🔄", "Scanner les ROMs", "Après avoir ajouté des jeux", value = "${romItems.size} jeux") {
                    HomeState.scanRoms()
                },
                Setting("🕹️", "Émulateur par console", "Choisir quelle appli lance chaque console") {
                    if (HomeState.romSystemsPresent().isEmpty()) HomeState.noteRomMessage("Scanne d'abord tes ROMs")
                    else showEmus = true
                },
                Setting("🔎", "Chercher un jeu", "Par son nom, parmi les ROMs et les applis") { showSearch = true },
                Setting("🎲", "Jeu au hasard", "Pour quand tu ne sais pas quoi lancer") { showRandom = true },
            ),
        ),
        SettingCategory(
            "🖼️", "Images",
            listOf(
                Setting("🔍", "Trouver les images", "Jeu par jeu : icônes, jaquettes, fonds, logos") { showImages = true },
                Setting(
                    "⚡", if (scrape.running) "Arrêter la recherche" else "Tout trouver",
                    "Jaquettes et descriptions, automatiquement",
                    value = if (scrape.running) "${scrape.done}/${scrape.total}" else "$missingCovers sans image",
                ) { HomeState.toggleScrape() },
                Setting("🧭", "Source automatique", "Utilisée par « Tout trouver »", value = source.label.substringBefore(" (")) {
                    HomeState.cycleScrapeSource()
                },
                Setting(
                    "🗝️", "Clé SteamGridDB", "Gratuite : beaucoup plus d'icônes et de fonds",
                    value = if (sgdbKey.isBlank()) "à saisir" else "OK",
                ) { showSgdb = true },
                Setting(
                    "🔑", "ScreenScraper", "Identifiants, seulement pour cette source",
                    value = if (creds.hasDev) "OK" else "non saisi",
                ) { showScraper = true },
                Setting(
                    "🗑️", "Supprimer les images en ligne", "Tes images personnelles ne sont pas touchées",
                    value = if (confirmClear) "A pour confirmer" else "",
                ) {
                    if (confirmClear) HomeState.clearCovers()
                    confirmClear = !confirmClear
                },
            ),
        ),
        SettingCategory(
            "🖥️", "Écrans",
            listOf(
                Setting("🎮", "Jeux sur l'autre écran", "Lancer les jeux sur l'écran du haut", toggle = gameOnTop) {
                    HomeState.setGameOnTop(!gameOnTop)
                },
                Setting("🔝", "Accueil recentre le haut", "Le bouton Home ramène aussi la vitrine", toggle = homeBringsTop) {
                    HomeState.setHomeBringsTop(!homeBringsTop)
                },
                Setting("🔃", "Inverser les écrans", "Si l'interface est sur le mauvais écran", toggle = swapOn) {
                    HomeState.setSwapScreens(!swapOn)
                },
                Setting("🩺", "Diagnostic des écrans", "Affiche ce que la console détecte") {
                    HomeState.noteRomMessage(Screens.report(ctx))
                },
            ),
        ),
        SettingCategory(
            "⚙️", "Système",
            listOf(
                Setting("🏠", "Launcher par défaut", "Faire de Thor Home l'écran d'accueil") {
                    openSettings(ctx, Settings.ACTION_HOME_SETTINGS)
                },
                Setting("👋", "Guide de démarrage", "Jeux, apparence et écran d'accueil") { showWelcome = true },
                Setting("📶", "Wi-Fi", "Réseaux sans fil") { openSettings(ctx, Settings.ACTION_WIFI_SETTINGS) },
                Setting("🎧", "Bluetooth", "Casques et manettes") { openSettings(ctx, Settings.ACTION_BLUETOOTH_SETTINGS) },
                Setting("🔊", "Volume", "Réglages du son Android") { openSettings(ctx, Settings.ACTION_SOUND_SETTINGS) },
                Setting("💡", "Affichage", "Luminosité et veille") { openSettings(ctx, Settings.ACTION_DISPLAY_SETTINGS) },
                Setting("🔋", "Batterie", "Économiseur d'énergie") { openSettings(ctx, Settings.ACTION_BATTERY_SAVER_SETTINGS) },
                Setting("🤖", "Android", "Tous les réglages") { openSettings(ctx, Settings.ACTION_SETTINGS) },
                Setting(
                    "🙈", "Applis masquées", "A : tout réafficher", value = "$hiddenCount",
                ) { HomeState.unhideAll() },
            ),
        ),
    )
    fun stepSettings(by: Int) {
        settingsPage = (settingsPage + by + settings.size) % settings.size
        scope.launch {
            delay(80)
            runCatching { firstFocus.requestFocus() }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .themedBackground()
            .onFocusChanged { hasFocus = it.hasFocus }
            .onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown) {
                    when (e.key) {
                        Key.ButtonStart -> { showQuick = true; true }
                        Key.ButtonL1 -> { tabIndex = (tabIndex + tabs.size - 1) % tabs.size; true }
                        Key.ButtonR1 -> { tabIndex = (tabIndex + 1) % tabs.size; true }
                        Key.ButtonB, Key.Back ->
                            if (tabs[tabIndex] == Tab.HOME && openFolder != null) {
                                HomeState.closeFolder(); true
                            } else false
                        Key.ButtonL2 ->
                            if (tabs[tabIndex] == Tab.STORE) {
                                themeCat = (themeCat + themeCats.size - 1) % themeCats.size; true
                            } else if (tabs[tabIndex] == Tab.HOME && openFolder != null) {
                                HomeState.stepFolder(-1); true
                            } else if (tabs[tabIndex] == Tab.SETTINGS) {
                                stepSettings(-1); true
                            } else false
                        Key.ButtonR2 ->
                            if (tabs[tabIndex] == Tab.STORE) {
                                themeCat = (themeCat + 1) % themeCats.size; true
                            } else if (tabs[tabIndex] == Tab.HOME && openFolder != null) {
                                HomeState.stepFolder(1); true
                            } else if (tabs[tabIndex] == Tab.SETTINGS) {
                                stepSettings(1); true
                            } else false
                        Key.ButtonY -> { HomeState.resumeLast(ctx); true }
                        Key.ButtonSelect ->
                            if (tabs[tabIndex] == Tab.HOME && openFolder?.let(HomeState::sortable) == true) {
                                HomeState.cycleSort(); true
                            } else false
                        else -> false
                    }
                } else false
            }
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        // ---- En-tête : titre, onglets et état sur une seule ligne, pour laisser la place au contenu
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(
                if (palette.tabs == TabStyle.PILLS) 6.dp else 10.dp,
            ),
        ) {
            Box(
                Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Accent)
            )
            Text("Thor", color = Txt, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Spacer(Modifier.weight(1f))
            tabs.forEachIndexed { i, t ->
                val active = i == tabIndex
                if (palette.tabs == TabStyle.PILLS) {
                    Text(
                        text = t.label,
                        color = if (active) Bg else Txt,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (active) Accent else Panel)
                            .clickable { tabIndex = i }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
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
            Spacer(Modifier.weight(1f))
            if (scrape.running) {
                Text("🖼️ ${scrape.done}/${scrape.total}", color = Accent, fontSize = 12.sp, maxLines = 1)
            }
            val battery = if (status.battery >= 0) "🔋 ${status.battery}%  " else ""
            Text("$battery${status.time}", color = Txt, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }

        Spacer(Modifier.size(8.dp))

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

        // ---- Dossier ouvert : bannière à la couleur de la console, voisines et tri
        if (tabs[tabIndex] == Tab.HOME && openFolder != null) {
            val folder = items["folder:$openFolder"]
            FolderBanner(
                folder = folder,
                sort = if (openFolder?.let(HomeState::sortable) == true) HomeState.sortNames[folderSort] else null,
                canStep = openFolder != "apps",
            )
            Spacer(Modifier.size(8.dp))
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
                Tab.SETTINGS -> SettingsPane(
                    categories = settings,
                    selected = settingsPage,
                    onSelect = {
                        if (it != settingsPage) confirmClear = false
                        settingsPage = it
                    },
                    firstFocus = firstFocus,
                    onFocus = { HomeState.select(null) },
                )

                Tab.STORE -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(140.dp),
                        // Marge pour que la carte sélectionnée, agrandie, ne soit pas coupée
                        contentPadding = PaddingValues(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Les actions tiennent sur une ligne : les thèmes restent visibles dessous
                        item(key = "actions", span = { GridItemSpan(maxLineSpan) }) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StoreAction("✨", "Fond par IA", Modifier.weight(1f), firstFocus) { showAi = true }
                                StoreAction("🎨", "Mon thème", Modifier.weight(1f)) { editorName = null; showEditor = true }
                                StoreAction("🗂️", "Dossiers", Modifier.weight(1f)) { showFolderStyles = true }
                                StoreAction(
                                    if (hasCatalog) "🔄" else "🌐", "Catalogue", Modifier.weight(1f),
                                    onX = { showCatalog = true },
                                ) { if (hasCatalog) HomeState.refreshThemes() else showCatalog = true }
                            }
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

                Tab.HOME -> {
                    val inside = folderList
                    if (inside != null) FolderGrid(inside, tileSize, actions, firstFocus)
                    else HomeGrid(items, actions, firstFocus, homeTick)
                }
            }
        }

        // Les messages disparaissent tout seuls (plus longtemps s'ils sont longs)
        LaunchedEffect(romMessage, moving) {
            if (romMessage.isNotBlank() && moving == null) {
                delay(if (romMessage.length > 90) 20_000L else 6_000L)
                HomeState.noteRomMessage("")
            }
        }
        var hiddenScrapeMessage by rememberSaveable { mutableStateOf("") }
        LaunchedEffect(scrape.message, scrape.running) {
            if (scrape.message.isNotBlank() && !scrape.running) {
                delay(8_000)
                hiddenScrapeMessage = scrape.message
            }
        }

        // ---- Résultat du scraper (le cas échéant)
        if (scrape.message.isNotBlank() && !scrape.running && scrape.message != hiddenScrapeMessage) {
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
        HintBar(
            when (tabs[tabIndex]) {
                Tab.STORE -> listOf("A" to "appliquer", "X" to "modifier", "L2" to "R2 catégorie", "L1" to "R1 onglets")
                Tab.SETTINGS -> listOf("A" to "changer", "L2" to "R2 catégorie", "L1" to "R1 onglets", "START" to "menu")
                Tab.HOME ->
                    if (openFolder == null) listOf("A" to "ouvrir", "X" to "options", "Y" to "reprendre", "START" to "menu")
                    else listOf("A" to "lancer", "X" to "options", "B" to "retour", "SELECT" to "tri", "START" to "menu")
            },
            Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }

    if (showSgdb) {
        TextDialog(
            title = "Clé SteamGridDB",
            initial = sgdbKey,
            singleLine = true,
            help = "Clé gratuite : compte sur steamgriddb.com, puis Préférences ▸ API.",
            onSave = {
                HomeState.setSgdbKey(it)
                showSgdb = false
            },
            onDismiss = { showSgdb = false },
        )
    }

    addAt?.let { at ->
        val (p, x, y) = at.split(",").map { it.toInt() }
        AddDialog(
            page = p, x = x, y = y,
            onRomFile = {
                addAt = null
                runCatching { romPicker.launch(arrayOf("*/*")) }
                    .onFailure { HomeState.noteRomMessage("Aucun sélecteur de fichiers sur cet appareil") }
            },
            onRomFolder = {
                addAt = null
                showFolders = true
            },
            onAndroidWidget = { info ->
                addAt = null
                val activity = ctx as? Activity
                if (activity != null) runCatching {
                    val id = Widgets.host(ctx).allocateAppWidgetId()
                    val ask = Widgets.bindIntent(id, ctx, info.provider)
                    if (ask == null) Widgets.place(activity, id, p, x, y)
                    else {
                        pendingWidget = "$id,$p,$x,$y"
                        widgetBinder.launch(ask)
                    }
                }.onFailure { HomeState.noteRomMessage("Impossible d'ajouter ce widget") }
            },
            onDismiss = { addAt = null },
        )
    }

    optionsFor?.let { id ->
        if (id.startsWith("widget:") || id.startsWith("tool:")) WidgetDialog(id) { optionsFor = null }
        else items[id]?.let { item -> ItemOptionsDialog(item = item, onDismiss = { optionsFor = null }) }
    }

    if (showFolders) {
        RomFoldersDialog(
            onAdd = {
                runCatching { romDirPicker.launch(null) }
                    .onFailure { HomeState.noteRomMessage("Aucun sélecteur de fichiers sur cet appareil") }
            },
            onDismiss = { showFolders = false },
        )
    }

    newFolder?.let { address ->
        ConsoleDialog(
            fileName = HomeState.romFolderName(address),
            autoLabel = "Automatique (un sous-dossier par console)",
            onPick = {
                HomeState.addExtraFolder(Uri.parse(address), it.ifEmpty { null })
                newFolder = null
            },
            onDismiss = { newFolder = null },
        )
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

    fun closeWelcome() {
        showWelcome = false
        HomeState.setWelcomed()
    }
    // Les fenêtres ouvertes depuis le guide passent devant lui ; il revient ensuite
    if (showWelcome && !showFolderStyles) {
        WelcomeDialog(
            onPickFolder = { folderPicker.launch(null) },
            onFolderStyles = { showFolderStyles = true },
            onThemes = {
                closeWelcome()
                tabIndex = tabs.indexOf(Tab.STORE)
            },
            onDismiss = { closeWelcome() },
        )
    }
    if (showImages) ImageToolDialog(onDismiss = { showImages = false })
    if (showQuick) QuickMenu(
        onSearch = { showSearch = true },
        onRandom = { showRandom = true },
        onImages = { showImages = true },
        onStore = { tabIndex = tabs.indexOf(Tab.STORE) },
        onSettings = { tabIndex = tabs.indexOf(Tab.SETTINGS) },
        onDismiss = { showQuick = false },
    )
    if (showSearch) SearchDialog(onDismiss = { showSearch = false })
    if (showRandom) RandomGameDialog(onDismiss = { showRandom = false })
    if (showFolderStyles) FolderStyleDialog(onDismiss = { showFolderStyles = false })

    if (showAi) {
        AiBackgroundDialog(
            onUse = { path, title ->
                // Le fond est gardé comme thème personnel, avec le style en cours
                val style = Themes.builtIn.firstOrNull { it.name == themeName }?.name ?: "Nuit"
                HomeState.setTheme(MyThemes.save(MyTheme(title, style, null, path, 0.25f), null))
                showAi = false
            },
            onDismiss = { showAi = false },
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
        GamepadWindow()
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
        GamepadWindow()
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
        GamepadWindow()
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

/** Petit bouton d'action en haut de la boutique. */
@Composable
private fun StoreAction(
    glyph: String,
    label: String,
    modifier: Modifier,
    focus: FocusRequester? = null,
    onX: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .then(if (focus != null) Modifier.focusRequester(focus) else Modifier)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) HomeState.select(null)
            }
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) false
                else if (e.key == Key.ButtonA) { onClick(); true }
                else if (e.key == Key.ButtonX && onX != null) { onX(); true }
                else false
            }
            .clip(shape)
            .background(if (focused) PanelFocus else Panel)
            .border(if (focused) 3.dp else 1.dp, if (focused) Accent else Txt.copy(alpha = 0.08f), shape)
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(glyph, fontSize = 20.sp)
        Text(label, color = Txt, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    val picture = rememberUserImage(p.image, 320)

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
            .drawBehind {
                val img = picture ?: return@drawBehind
                val k = maxOf(size.width / img.width, size.height / img.height)
                val w = (img.width * k).toInt()
                val h = (img.height * k).toInt()
                drawImage(
                    img,
                    dstOffset = IntOffset(((size.width - w) / 2).toInt(), ((size.height - h) / 2).toInt()),
                    dstSize = IntSize(w, h),
                )
                drawRect(p.bg.copy(alpha = 0.35f))
            }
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

@Composable
private fun FolderBanner(folder: AppItem?, sort: String?, canStep: Boolean) {
    val shape = RoundedCornerShape(18.dp)
    val tint = folder?.let { toolTint(it.pkg).takeIf { c -> c != Color.Unspecified } ?: tintOf(it.icon) } ?: Color.Unspecified

    @Composable
    fun chip(text: String, onClick: () -> Unit) = Text(
        text = text,
        color = Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier
            .padding(start = 6.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.28f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )

    Row(
        Modifier.fillMaxWidth().tileSurface(tint, shape, vivid = true).gloss()
            .clickable { HomeState.closeFolder() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (folder != null) {
            Image(folder.icon, null, contentScale = ContentScale.Fit, modifier = Modifier.size(52.dp))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                folder?.label ?: "", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            folder?.system?.let {
                Text(it, color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (sort != null) chip("⇅ $sort") { HomeState.cycleSort() }
        if (canStep) {
            chip("‹ L2") { HomeState.stepFolder(-1) }
            chip("R2 ›") { HomeState.stepFolder(1) }
        }
    }
}
