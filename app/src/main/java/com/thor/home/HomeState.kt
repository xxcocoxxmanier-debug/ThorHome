package com.thor.home

import android.app.Activity
import android.app.ActivityOptions
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.LruCache
import android.view.Display
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AppItem(
    val label: String,
    val pkg: String,
    val icon: ImageBitmap,
    val isGame: Boolean,
    val system: String? = null, // ex. "Émulateur Switch", null si non reconnu
    val fav: Boolean = false, // favori : affiché en premier
    val cover: ImageBitmap? = null, // jaquette téléchargée par le scraper (apps : chargée d'avance)
    val coverKey: String? = null,   // ROMs : nom du fichier de jaquette, chargée à la demande
    val inGames: Boolean = false,   // choisi par l'utilisateur pour l'onglet Jeux
    val tile: ImageBitmap? = null,  // image personnelle de la tuile
    val hero: String? = null,       // chemin : image personnelle en grand sur l'autre écran
    val logo: String? = null,       // chemin : logo personnel sur l'autre écran
    val desc: String = "",          // description affichée sur l'autre écran
) {
    /** Image à afficher : la jaquette si on en a une, sinon l'icône de l'appli. */
    val art: ImageBitmap get() = cover ?: icon
}

/**
 * État partagé entre l'écran du bas (MainActivity) et l'écran du haut (TopActivity).
 * Les deux activités tournent dans le même processus, donc un simple singleton suffit.
 */
object HomeState {

    private lateinit var app: Context
    private lateinit var prefs: SharedPreferences
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _apps = MutableStateFlow<List<AppItem>>(emptyList())
    val apps: StateFlow<List<AppItem>> = _apps.asStateFlow()

    private val _selected = MutableStateFlow<AppItem?>(null)
    val selected: StateFlow<AppItem?> = _selected.asStateFlow()

    private val _recent = MutableStateFlow<List<String>>(emptyList())
    /** Nombre de lancements et date de la dernière partie, par application ou ROM. */
    class PlayStat(val count: Int, val last: Long)

    private val _stats = MutableStateFlow<Map<String, PlayStat>>(emptyMap())
    val stats: StateFlow<Map<String, PlayStat>> = _stats.asStateFlow()

    private val _gameOnTop = MutableStateFlow(true)
    val gameOnTop: StateFlow<Boolean> = _gameOnTop.asStateFlow()

    private val _homeBringsTop = MutableStateFlow(true)
    val homeBringsTop: StateFlow<Boolean> = _homeBringsTop.asStateFlow()

    private val _homeTick = MutableStateFlow(0)
    val homeTick: StateFlow<Int> = _homeTick.asStateFlow()

    // Inverse les rôles des écrans (si la détection automatique ne convient pas)
    private val _swapScreens = MutableStateFlow(false)
    val swapScreens: StateFlow<Boolean> = _swapScreens.asStateFlow()

    fun setSwapScreens(value: Boolean) {
        _swapScreens.value = value
        prefs.edit().putBoolean("swap_screens", value).apply()
    }

    // ---------------------------------------------------------------- scraper de jaquettes

    private val coversDir: File get() = File(app.filesDir, "covers")
    private val coverCache = ConcurrentHashMap<String, Pair<Long, ImageBitmap>>()

    private val _creds = MutableStateFlow(ScraperCreds())
    val scraperCreds: StateFlow<ScraperCreds> = _creds.asStateFlow()

    private val _scrape = MutableStateFlow(ScrapeState())
    val scrape: StateFlow<ScrapeState> = _scrape.asStateFlow()
    private var scrapeJob: Job? = null

    fun setScraperCreds(c: ScraperCreds) {
        _creds.value = c
        prefs.edit()
            .putString("ss_devid", c.devId)
            .putString("ss_devpwd", c.devPassword)
            .putString("ss_user", c.userId)
            .putString("ss_userpwd", c.userPassword)
            .remove("scrape_miss") // de nouveaux identifiants : on réessaie les jeux introuvables
            .apply()
    }

    /** Décode une image en la réduisant (hauteur max) pour économiser la mémoire. */
    private fun decodeScaled(f: File, maxHeight: Int): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (bounds.outHeight / sample > maxHeight) sample *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?.asImageBitmap()
    }

    /** Charge la jaquette d'une app (réduite pour économiser la mémoire), null s'il n'en a pas. */
    private fun loadCover(pkg: String): ImageBitmap? {
        val f = File(coversDir, "$pkg.img")
        if (!f.exists()) {
            coverCache.remove(pkg)
            return null
        }
        coverCache[pkg]?.let { if (it.first == f.lastModified()) return it.second }
        val bmp = decodeScaled(f, 600) ?: return null
        coverCache[pkg] = f.lastModified() to bmp
        return bmp
    }

    // Les ROMs peuvent être des centaines : leurs jaquettes sont chargées à la demande, plus petites,
    // et seules les 40 dernières utilisées restent en mémoire.
    private val romCovers = LruCache<String, ImageBitmap>(40)

    fun loadRomCover(key: String): ImageBitmap? {
        romCovers.get(key)?.let { return it }
        val f = File(coversDir, "$key.img")
        if (!f.exists()) return null
        val bmp = decodeScaled(f, 360) ?: return null
        romCovers.put(key, bmp)
        return bmp
    }

    // ---------------------------------------------------------------- bibliothèque de ROMs

    private val _romList = MutableStateFlow<List<RomItem>>(emptyList())
    private val _romItems = MutableStateFlow<List<AppItem>>(emptyList())
    /** Les ROMs sous forme d'éléments d'affichage (mêmes tuiles que les jeux). */
    val romItems: StateFlow<List<AppItem>> = _romItems.asStateFlow()

    // ROMs ajoutées une par une : gardées à part pour qu'un nouveau scan ne les efface pas
    private val _manualRoms = MutableStateFlow<List<RomItem>>(emptyList())
    private val manualFile: File get() = File(app.filesDir, "manual_roms.json")

    private fun allRoms(): List<RomItem> =
        (_romList.value + _folderRoms.value + _manualRoms.value)
            .distinctBy { RomLaunchers.realPath(Uri.parse(it.uri)) ?: it.uri }
            .distinctBy { it.id }

    // Dossiers de ROMs choisis un par un (en plus du dossier principal)
    class RomFolderRef(val tree: String, val system: String?)

    private val _folderRoms = MutableStateFlow<List<RomItem>>(emptyList())
    private val folderRomsFile: File get() = File(app.filesDir, "folder_roms.json")
    private val _extraFolders = MutableStateFlow<List<RomFolderRef>>(emptyList())
    val extraFolders: StateFlow<List<RomFolderRef>> = _extraFolders.asStateFlow()

    private fun loadExtraFolders(): List<RomFolderRef> =
        prefs.getString("rom_folders", "").orEmpty().split("\n").filter { it.isNotBlank() }.map {
            RomFolderRef(it.substringBefore('\t'), it.substringAfter('\t', "").ifEmpty { null })
        }

    private fun saveExtraFolders(list: List<RomFolderRef>) {
        _extraFolders.value = list
        prefs.edit().putString("rom_folders", list.joinToString("\n") { "${it.tree}\t${it.system.orEmpty()}" }).apply()
    }

    /** Console devinée d'après le nom du dossier choisi. */
    fun guessConsole(tree: Uri): String? =
        RomSystems.ofFolder(romFolderName(tree.toString()).substringAfterLast('/'))?.key

    /** `system` null : la console est reconnue d'après les sous-dossiers. */
    fun addExtraFolder(uri: Uri, system: String?) {
        runCatching {
            app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        saveExtraFolders(_extraFolders.value.filter { it.tree != uri.toString() } + RomFolderRef(uri.toString(), system))
        rescanExtraFolders(announce = true)
    }

    fun removeExtraFolder(tree: String) {
        saveExtraFolders(_extraFolders.value.filter { it.tree != tree })
        rescanExtraFolders(announce = false)
    }

    private var folderJob: Job? = null

    private fun rescanExtraFolders(announce: Boolean) {
        folderJob?.cancel()
        folderJob = scope.launch {
            if (announce) _romMessage.value = "Lecture du dossier…"
            var failed = false
            val found = withContext(Dispatchers.IO) {
                _extraFolders.value.flatMap { f ->
                    runCatching { RomScanner.scanFolder(app, Uri.parse(f.tree), f.system) {} }
                        .getOrElse { failed = true; emptyList() }
                }
            }
            ensureActive()
            _folderRoms.value = found
            saveRoms(found, folderRomsFile)
            publishRoms()
            if (announce) _romMessage.value = when {
                failed -> "Un dossier est illisible"
                found.isEmpty() -> "Aucune ROM compatible dans ce dossier"
                else -> "${found.size} ROM(s) dans tes dossiers"
            }
        }
    }

    /** Console d'un élément (null pour une application). */
    fun systemOf(id: String): String? =
        if (id.startsWith("rom:")) allRoms().firstOrNull { "rom:${it.id}" == id }?.system else null

    // Case de l'accueil en cours de déplacement
    private val _movingId = MutableStateFlow<String?>(null)
    val movingId: StateFlow<String?> = _movingId.asStateFlow()

    fun startMoving(id: String) {
        _movingId.value = id
        _romMessage.value = "Déplace avec la croix, puis A (ou touche une case). B annule."
    }

    fun stopMoving() {
        _movingId.value = null
        _romMessage.value = ""
    }

    fun isManualRom(item: AppItem): Boolean = _manualRoms.value.any { "rom:${it.id}" == item.pkg }

    /** Nom du fichier choisi et console devinée (null s'il faut la demander). */
    fun describeRom(uri: Uri): Pair<String, String?> {
        val name = runCatching {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "rom"
        val folders = RomLaunchers.realPath(uri)?.split('/')?.dropLast(1).orEmpty()
        return name to RomSystems.detect(folders, name)?.key
    }

    fun addManualRom(uri: Uri, fileName: String, system: String) {
        runCatching {
            app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (allRoms().any { it.uri == uri.toString() }) {
            _romMessage.value = "Cette ROM est déjà dans la liste"
            return
        }
        val name = RomNames.clean(fileName)
        val rom = RomItem("m" + Integer.toHexString(uri.toString().hashCode()), name, uri.toString(), system)
        _manualRoms.value = _manualRoms.value + rom
        saveRoms(_manualRoms.value, manualFile)
        _romMessage.value = "« $name » ajoutée (${RomSystems.byKey[system]?.label ?: system})"
        scope.launch { publishRoms() }
    }

    fun removeManualRom(item: AppItem) {
        _manualRoms.value = _manualRoms.value.filter { "rom:${it.id}" != item.pkg }
        saveRoms(_manualRoms.value, manualFile)
        UserImages.clear(item.pkg)
        scope.launch { publishRoms() }
    }

    // ---------------------------------------------------------------- nom, description, sources

    private val meta: SharedPreferences get() = app.getSharedPreferences("meta", Context.MODE_PRIVATE)

    private fun customName(id: String): String? = meta.getString("name_$id", null)?.takeIf { it.isNotBlank() }

    /** La description écrite par l'utilisateur passe avant celle trouvée en ligne. */
    private fun descriptionOf(id: String): String =
        meta.getString("desc_$id", null)?.takeIf { it.isNotBlank() } ?: meta.getString("web_$id", "").orEmpty()

    /** Image trouvée en ligne ("hero" ou "logo"), rangée avec les jaquettes. */
    private fun scraped(coverKey: String, slot: String): String? =
        File(coversDir, "$coverKey.$slot.img").takeIf { it.exists() }?.path

    private fun coverKeyOf(id: String): String =
        if (id.startsWith("rom:")) "rom_" + id.removePrefix("rom:") else id

    /** Nom affiché dans l'application (le fichier n'est pas renommé). Vide : nom d'origine. */
    fun rename(id: String, name: String) {
        meta.edit().putString("name_$id", name.trim().take(80)).apply()
        reload()
    }

    fun setDescription(id: String, text: String) {
        meta.edit().putString("desc_$id", text.trim().take(1500)).apply()
        reload()
    }

    private val _source = MutableStateFlow(ScrapeSource.AUTO)
    val scrapeSource: StateFlow<ScrapeSource> = _source.asStateFlow()

    private val _sgdbKey = MutableStateFlow("")
    val sgdbKey: StateFlow<String> = _sgdbKey.asStateFlow()

    fun cycleScrapeSource() {
        val next = ScrapeSource.entries[(_source.value.ordinal + 1) % ScrapeSource.entries.size]
        _source.value = next
        prefs.edit().putString("scrape_source", next.name).remove("scrape_miss").apply()
    }

    fun setSgdbKey(key: String) {
        _sgdbKey.value = key.trim()
        prefs.edit().putString("sgdb_key", key.trim()).remove("scrape_miss").apply()
    }

    /** Cherche images et description pour un jeu et les enregistre. Vrai si quelque chose a été trouvé. */
    private suspend fun scrapeOne(id: String, name: String): Boolean {
        val source = _source.value
        val creds = _creds.value
        val system = if (id.startsWith("rom:")) {
            allRoms().firstOrNull { "rom:${it.id}" == id }?.system
        } else null
        var failure: Exception? = null
        // Une source en panne n'empêche pas d'essayer les suivantes
        fun attempt(block: () -> Found): Found = try {
            block()
        } catch (e: ScraperFatal) {
            if (source != ScrapeSource.AUTO) throw e
            failure = e
            Found()
        } catch (e: Exception) {
            failure = e
            Found()
        }
        return withContext(Dispatchers.IO) {
            var found = Found()
            fun wants(s: ScrapeSource) = source == s || source == ScrapeSource.AUTO
            if (wants(ScrapeSource.LIBRETRO)) found += attempt { Online.libretro(system, name) }
            // Consoles Nintendo : complète avec les visuels de la boutique officielle
            if (source == ScrapeSource.AUTO && (found.cover == null || found.hero == null)) {
                found += attempt { Online.nintendo(system, name) }
            }
            // Applis et jeux Android : la boutique Steam, sans compte
            if (source == ScrapeSource.AUTO && system == null) found += attempt { Online.steam(name) }
            if (wants(ScrapeSource.STEAMGRID) && (found.cover == null || found.hero == null || found.logo == null)) {
                found += attempt { Online.steamGrid(name, _sgdbKey.value) }
            }
            if (wants(ScrapeSource.SCREENSCRAPER) && found.cover == null && creds.hasDev) {
                found += attempt { Found(cover = Scraper.fetchCover(name, creds)) }
            }
            val text = try {
                Online.description(name)
            } catch (e: Exception) {
                failure = e
                null
            }
            coversDir.mkdirs()
            val key = coverKeyOf(id)
            found.cover?.let { File(coversDir, "$key.img").writeBytes(it) }
            found.hero?.let { File(coversDir, "$key.hero.img").writeBytes(it) }
            found.logo?.let { File(coversDir, "$key.logo.img").writeBytes(it) }
            if (text != null) meta.edit().putString("web_$id", text).apply()
            val ok = !found.isEmpty || text != null
            if (!ok) failure?.let { throw it }
            romCovers.remove(key)
            coverCache.remove(key)
            ok
        }
    }

    /** Bouton « Tout trouver » : repasse aussi sur les jeux restés sans résultat la dernière fois. */
    fun searchAllImages() {
        if (scrapeJob?.isActive != true) prefs.edit().remove("scrape_miss").apply()
        toggleScrape()
    }

    /** « Chercher sur internet » depuis le menu d'un seul jeu. */
    fun scrapeItem(item: AppItem) {
        if (scrapeJob?.isActive == true) return
        scrapeJob = scope.launch {
            _scrape.value = ScrapeState(running = true, total = 1)
            val message = try {
                if (scrapeOne(item.pkg, item.label)) "« ${item.label} » : mis à jour"
                else "Rien trouvé pour « ${item.label} ». Essaie de le renommer avec le titre exact."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "Recherche impossible : ${e.message ?: "réseau indisponible"}"
            }
            folderIcons.clear()
            reload()
            _scrape.value = ScrapeState(message = message)
        }
    }

    /** Une image personnelle a été ajoutée ou retirée : on reconstruit les listes. */
    fun imagesChanged() {
        folderIcons.clear()
        reload()
    }

    /**
     * Retire les images d'un élément, qu'elles aient été choisies ou trouvées en ligne.
     * [slot] nul : toutes. Il reprend alors l'icône d'origine.
     */
    fun removeImages(id: String, slot: String? = null) {
        UserImages.clear(id, slot)
        // Images trouvées automatiquement, rangées avec les jaquettes
        val key = coverKeyOf(id)
        if (slot == null || slot == UserImages.TILE) File(coversDir, "$key.img").delete()
        if (slot == null || slot == UserImages.HERO) File(coversDir, "$key.hero.img").delete()
        if (slot == null || slot == UserImages.LOGO) File(coversDir, "$key.logo.img").delete()
        coverCache.remove(key)
        romCovers.remove(key)
        imagesChanged()
    }

    /** Posé par l'interface : remet le curseur manette sur une tuile. */
    @Volatile
    var restoreFocus: (() -> Unit)? = null

    /** Derniers lancements, applications et ROMs confondues (déclaré ici car il lit `_romItems`). */
    val recentItems: StateFlow<List<AppItem>> =
        combine(_apps, _romItems, _recent) { apps, roms, recent ->
            val all = apps + roms
            recent.mapNotNull { p -> all.firstOrNull { it.pkg == p } }
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    // Valeur de "rom_tree" quand on cherche dans tout le stockage au lieu d'un dossier choisi
    private const val ALL_STORAGE = "all"

    private val _romFolder = MutableStateFlow("")
    /** Adresse du dossier de ROMs choisi (vide si aucun). */
    val romFolder: StateFlow<String> = _romFolder.asStateFlow()

    private val _romMessage = MutableStateFlow("")
    val romMessage: StateFlow<String> = _romMessage.asStateFlow()
    private var scanJob: Job? = null

    private val placeholders = ConcurrentHashMap<String, ImageBitmap>()

    // Teinte (0-360) propre à chaque console : une couleur reconnaissable, sans logo officiel
    private val systemHues = mapOf(
        "nes" to 0, "snes" to 265, "n64" to 150, "gb" to 90, "gbc" to 300, "gba" to 250,
        "nds" to 210, "n3ds" to 185, "gc" to 275, "wii" to 195, "wiiu" to 200, "switch" to 355,
        "ps1" to 220, "ps2" to 232, "ps3" to 212, "psp" to 245, "vita" to 192,
        "dc" to 25, "saturn" to 340, "md" to 325, "sms" to 8, "gg" to 205, "pce" to 15,
        "a2600" to 35, "arcade" to 50,
    )

    /**
     * Icône d'une ROM sans jaquette : carré dégradé aux couleurs de la console, avec son sigle
     * (« PSP », « GBA »…) et, en badge, l'icône de l'émulateur qui l'ouvrira (`emu` = paquet).
     */
    private fun placeholder(sys: RomSystem?, emu: String?): ImageBitmap =
        placeholders.getOrPut("${sys?.key ?: "?"}|${emu.orEmpty()}") {
            val size = 256
            val f = size.toFloat()
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val hue = (systemHues[sys?.key] ?: (((sys?.key?.hashCode() ?: 0) and 0x7fffffff) % 360)).toFloat()
            val top = Color.HSVToColor(floatArrayOf(hue, 0.55f, 0.88f))
            val bottom = Color.HSVToColor(floatArrayOf(hue, 0.75f, 0.42f))
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, 0f, f, top, bottom, Shader.TileMode.CLAMP)
            }
            canvas.drawRoundRect(RectF(0f, 0f, f, f), 52f, 52f, bg)

            // Cercles clairs en décor
            val deco = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(38, 255, 255, 255) }
            canvas.save()
            // Découpés comme le fond : sinon ils dépassent des coins arrondis
            canvas.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, f, f), 52f, 52f, Path.Direction.CW) })
            canvas.drawCircle(f * 0.88f, f * 0.10f, f * 0.36f, deco)
            canvas.drawCircle(f * 0.06f, f * 0.96f, f * 0.28f, deco)
            canvas.restore()

            // Sigle de la console
            val short = sys?.short ?: "?"
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = when {
                    short.length <= 2 -> 120f
                    short.length == 3 -> 98f
                    short.length == 4 -> 78f
                    else -> 64f
                }
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
                setShadowLayer(8f, 0f, 4f, Color.argb(90, 0, 0, 0))
            }
            canvas.drawText(short, f / 2f, f / 2f + text.textSize * 0.32f - 14f, text)

            // Badge : icône de l'émulateur
            val badge = emu?.let {
                runCatching { app.packageManager.getApplicationIcon(it).toBitmap(72, 72) }.getOrNull()
            }
            if (badge != null) {
                val r = 46f
                val cx = f - r - 12f
                val cy = r + 12f // en haut : le bas est réservé au nom du jeu
                canvas.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
                canvas.drawBitmap(badge, cx - 36f, cy - 36f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            }
            bmp.asImageBitmap()
        }

    // ---- Dossiers de consoles (façon Cocoon) : un dossier par console, qui s'ouvre sur ses jeux

    private val _romFolders = MutableStateFlow<List<AppItem>>(emptyList())
    /** Dossiers affichés dans l'onglet ROMs : Favoris, puis une console par dossier. pkg = "folder:<clé>". */
    val romFolders: StateFlow<List<AppItem>> = _romFolders.asStateFlow()

    private val _openFolder = MutableStateFlow<String?>(null)
    /** Clé du dossier ouvert ("fav" ou clé de console), null à la racine. */
    val openFolder: StateFlow<String?> = _openFolder.asStateFlow()

    /** Jeux contenus dans un dossier : favoris, récents, plus joués, ou ceux d'une console. */
    fun folderContent(key: String, roms: List<AppItem>): List<AppItem> {
        val played = _stats.value
        return when (key) {
            "fav" -> roms.filter { it.fav }
            "recent" -> roms.filter { it.pkg in played }.sortedByDescending { played[it.pkg]?.last ?: 0L }.take(20)
            // « Plus joués » : au moins deux lancements, sinon ce dossier doublerait « Récents »
            "top" -> roms.filter { (played[it.pkg]?.count ?: 0) >= 2 }
                .sortedByDescending { played[it.pkg]?.count ?: 0 }.take(20)
            else -> {
                val label = RomSystems.byKey[key]?.label
                roms.filter { it.system == label }
            }
        }
    }

    // Tri des jeux dans un dossier : 0 = par nom, 1 = derniers joués, 2 = plus joués
    val sortNames = listOf("Nom", "Récents", "Plus joués")
    private val _folderSort = MutableStateFlow(0)
    val folderSort: StateFlow<Int> = _folderSort.asStateFlow()

    fun cycleSort() {
        _folderSort.value = (_folderSort.value + 1) % sortNames.size
    }

    /** « Récents » et « Plus joués » ont déjà leur ordre : on ne les retrie pas. */
    fun sortable(key: String): Boolean = key != "recent" && key != "top"

    fun sorted(key: String, list: List<AppItem>): List<AppItem> {
        if (!sortable(key)) return list
        val played = _stats.value
        return when (_folderSort.value) {
            1 -> list.sortedByDescending { played[it.pkg]?.last ?: 0L }
            2 -> list.sortedByDescending { played[it.pkg]?.count ?: 0 }
            else -> list
        }
    }

    /** Guide de bienvenue : montré une fois. */
    fun needsWelcome(): Boolean = !prefs.getBoolean("welcomed", false)

    fun setWelcomed() {
        prefs.edit().putBoolean("welcomed", true).apply()
    }

    fun closeFolder() {
        if (_openFolder.value != null) Sounds.play(Sounds.Fx.BACK)
        _openFolder.value = null
    }

    /** Passe au dossier suivant (+1) ou précédent (-1) quand un dossier est ouvert. */
    fun stepFolder(dir: Int) {
        val keys = _romFolders.value.map { it.pkg.removePrefix("folder:") }
        val cur = _openFolder.value ?: return
        if (keys.isEmpty()) return
        val i = keys.indexOf(cur).coerceAtLeast(0)
        _openFolder.value = keys[(i + dir + keys.size) % keys.size]
    }

    private val folderIcons = ConcurrentHashMap<String, ImageBitmap>()

    private fun decodeSmall(f: File, maxHeight: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (bounds.outHeight / sample > maxHeight) sample *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

    /** Icône d'un dossier dans le style choisi, avec l'icône de l'émulateur en badge. */
    private fun folderIcon(style: FolderStyle, key: String, hue: Float, sigle: String, count: Int, emu: String?, covers: List<Bitmap>): ImageBitmap {
        val badge = emu?.let {
            runCatching { app.packageManager.getApplicationIcon(it).toBitmap(52, 52) }.getOrNull()
        }
        return FolderArt.draw(style, key, hue, sigle, count, badge, covers).asImageBitmap()
    }

    private val _folderStyle = MutableStateFlow(FolderStyle.CLASSIC)
    val folderStyle: StateFlow<FolderStyle> = _folderStyle.asStateFlow()

    fun setFolderStyle(style: FolderStyle) {
        _folderStyle.value = style
        prefs.edit().putString("folder_style", style.name).apply()
        imagesChanged()
    }

    /** Couleur d'une console. */
    fun hueOf(key: String): Float =
        (systemHues[key] ?: ((key.hashCode() and 0x7fffffff) % 360)).toFloat()

    /** Quelques jaquettes déjà en place, pour les aperçus des styles. */
    fun sampleCovers(): List<Bitmap> = _romItems.value.asSequence()
        .mapNotNull { it.coverKey }
        .map { File(coversDir, "$it.img") }
        .filter { it.exists() }
        .take(4)
        .mapNotNull { decodeSmall(it, 220) }
        .toList()

    /** Reconstruit les dossiers à partir des ROMs publiées (appelé par publishRoms). */
    private fun publishFolders(items: List<AppItem>) {
        val out = ArrayList<AppItem>()

        fun add(key: String, title: String, sigle: String, hue: Float, list: List<AppItem>, emu: String?) {
            if (list.isEmpty()) return
            val coverFiles = list.asSequence()
                .mapNotNull { it.coverKey }
                .map { File(coversDir, "$it.img") }
                .filter { it.exists() }
                .take(4)
                .toList()
            val style = _folderStyle.value
            val cacheKey = "$style|$key|${list.size}|${emu.orEmpty()}|" + coverFiles.joinToString(",") { "${it.name}:${it.lastModified()}" }
            val icon = folderIcons.getOrPut(cacheKey) {
                val covers = coverFiles.mapNotNull { decodeSmall(it, 220) }
                folderIcon(style, key, hue, sigle, list.size, emu, covers)
            }
            val sub = "${list.size} jeu${if (list.size > 1) "x" else ""}" + (emu?.let { " · " + appLabel(it) } ?: "")
            val images = UserImages.index()
            val id = "folder:$key"
            out.add(
                AppItem(
                    label = title, pkg = id, icon = icon, isGame = true, system = sub,
                    tile = UserImages.path(images, id, UserImages.TILE)?.let { UserImages.load(it, 320) }
                        ?: icon.takeIf { style.full },
                    hero = UserImages.path(images, id, UserImages.HERO),
                    logo = UserImages.path(images, id, UserImages.LOGO),
                )
            )
        }

        add("fav", "Favoris", "★", 45f, folderContent("fav", items), null)
        add("recent", "Récents", "↺", 165f, folderContent("recent", items), null)
        add("top", "Les plus joués", "TOP", 18f, folderContent("top", items), null)
        for (sys in RomSystems.all) {
            val list = items.filter { it.system == sys.label }
            val hue = hueOf(sys.key)
            add(sys.key, sys.label, sys.short, hue, list, if (list.isEmpty()) null else emulatorFor(sys.key))
        }
        if (folderIcons.size > 80) folderIcons.clear() // évite de garder d'anciennes versions en mémoire

        _romFolders.value = out
        // Dossier ouvert qui n'existe plus (plus aucune ROM) : retour à la racine
        _openFolder.value?.let { k -> if (k != "apps" && out.none { it.pkg == "folder:$k" }) _openFolder.value = null }
        // Le dossier sélectionné doit refléter la nouvelle icône
        _selected.value = _selected.value?.let { sel ->
            if (sel.pkg.startsWith("folder:") && sel.pkg != "folder:apps") out.firstOrNull { it.pkg == sel.pkg } else sel
        }
    }

    /** Émulateur qui ouvrira les ROMs de cette console : le choix de l'utilisateur, sinon le premier installé. */
    private fun emulatorFor(system: String): String? {
        val c = emulatorChoice(system)
        if (c.isNotEmpty() && c in installed) return c
        return RomLaunchers.options(system, installed).firstOrNull()
    }

    private fun publishRoms() {
        val favs = prefs.getStringSet("fav", emptySet()).orEmpty()
        val emus = HashMap<String, String?>()
        val games = prefs.getStringSet("force_game", emptySet()).orEmpty()
        val images = UserImages.index()
        _romItems.value = allRoms()
            .map { r ->
                val sys = RomSystems.byKey[r.system]
                val key = "rom_${r.id}"
                val emu = emus.getOrPut(r.system) { emulatorFor(r.system) }
                AppItem(
                    label = customName("rom:${r.id}") ?: r.name,
                    desc = descriptionOf("rom:${r.id}"),
                    pkg = "rom:${r.id}",
                    icon = placeholder(sys, emu),
                    isGame = true,
                    system = sys?.label,
                    fav = "rom:${r.id}" in favs,
                    inGames = "rom:${r.id}" in games,
                    tile = UserImages.path(images, "rom:${r.id}", UserImages.TILE)?.let { UserImages.load(it, 320) },
                    hero = UserImages.path(images, "rom:${r.id}", UserImages.HERO) ?: scraped(key, "hero"),
                    logo = UserImages.path(images, "rom:${r.id}", UserImages.LOGO) ?: scraped(key, "logo"),
                    coverKey = key.takeIf { File(coversDir, "$it.img").exists() },
                )
            }
            .sortedWith(
                compareByDescending<AppItem> { it.fav }
                    .thenBy { it.system.orEmpty() }
                    .thenBy { it.label.lowercase() }
            )
        // Met à jour la ROM sélectionnée (nouvelle jaquette, favori…) ou l'efface si elle a disparu
        _selected.value = _selected.value?.let { s ->
            if (s.pkg.startsWith("rom:")) _romItems.value.firstOrNull { it.pkg == s.pkg } else s
        }
        publishFolders(_romItems.value)
    }

    // Paquets des applications installées (y compris celles masquées) : sert à trouver l'émulateur
    @Volatile
    private var installed: Set<String> = emptySet()

    private val romsFile: File get() = File(app.filesDir, "roms.json")

    private fun saveRoms(list: List<RomItem>, file: File = romsFile) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("name", it.name).put("uri", it.uri).put("sys", it.system))
        }
        runCatching { file.writeText(arr.toString()) }
    }

    private fun loadRoms(file: File = romsFile): List<RomItem> = runCatching {
        if (!file.exists()) return emptyList()
        val arr = JSONArray(file.readText())
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            RomItem(o.getString("id"), o.getString("name"), o.getString("uri"), o.getString("sys"))
        }
    }.getOrDefault(emptyList())

    // ---- Choix de l'émulateur par console (vide = automatique)

    private val _emuTick = MutableStateFlow(0)
    /** Change à chaque modification d'un choix, pour rafraîchir l'écran de réglage. */
    val emuTick: StateFlow<Int> = _emuTick.asStateFlow()

    fun emulatorChoice(system: String): String = prefs.getString("emu_$system", "").orEmpty()

    /** Consoles qui ont au moins une ROM dans la bibliothèque, dans l'ordre habituel. */
    fun romSystemsPresent(): List<RomSystem> {
        val present = allRoms().map { it.system }.toSet()
        return RomSystems.all.filter { it.key in present }
    }

    private fun appLabel(pkg: String): String = runCatching {
        val pm = app.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    /** Affiche un message sous l'onglet ROMs. */
    fun noteRomMessage(text: String) {
        _romMessage.value = text
    }

    /** Texte affiché pour une console : « Auto » ou le nom de l'émulateur choisi. */
    fun emulatorLabel(system: String): String {
        val c = emulatorChoice(system)
        if (c.isEmpty()) return "Auto"
        return if (c in installed) appLabel(c) else "Auto (${appLabel(c)} absent)"
    }

    /** Passe au choix suivant : Auto, puis chaque émulateur installé pour cette console, puis Auto. */
    fun cycleEmulator(system: String) {
        val options = RomLaunchers.options(system, installed)
        val cur = emulatorChoice(system)
        val next = when {
            options.isEmpty() -> ""
            cur.isEmpty() || cur !in options -> options.first()
            else -> options.getOrNull(options.indexOf(cur) + 1).orEmpty()
        }
        prefs.edit().putString("emu_$system", next).apply()
        _emuTick.value++
        scope.launch { publishRoms() }
        if (options.isEmpty()) {
            _romMessage.value = "Aucun émulateur installé pour ${RomSystems.byKey[system]?.label ?: system}"
        }
    }

    /** Mémorise le dossier choisi dans le sélecteur Android et lance un premier scan. */
    fun setRomFolder(uri: Uri) {
        runCatching {
            app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        prefs.edit().putString("rom_tree", uri.toString()).apply()
        _romFolder.value = uri.toString()
        scanRoms()
    }

    /** Nom lisible du dossier de ROMs (ex. "ROMs"). */
    fun romFolderName(tree: String): String {
        if (tree == ALL_STORAGE) return "tout le stockage"
        return runCatching {
            DocumentsContract.getTreeDocumentId(Uri.parse(tree)).substringAfter(':').ifBlank { "stockage" }
        }.getOrDefault("?")
    }

    /**
     * Cherche les ROMs dans toute la mémoire interne et sur les cartes SD, sans choisir de dossier.
     * Demande d'abord à Android l'« accès à tous les fichiers » ; une fois accordé, il faut
     * relancer la recherche.
     */
    fun scanStorage() {
        if (!Environment.isExternalStorageManager()) {
            _romMessage.value = "Autorise « Accès à tous les fichiers » pour Thor Home, puis reviens et relance la recherche"
            val pkgUri = Uri.parse("package:${app.packageName}")
            val intents = listOf(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkgUri),
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
            )
            for (i in intents) {
                if (runCatching { app.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) break
            }
            return
        }
        prefs.edit().putString("rom_tree", ALL_STORAGE).apply()
        _romFolder.value = ALL_STORAGE
        scanRoms()
    }

    /**
     * Copie les jaquettes déjà présentes sur la console pour les ROMs qui n'en ont pas.
     * Demande l'« accès à tous les fichiers » ; sans lui, on ne fait rien.
     */
    private fun importLocalCovers(roms: List<RomItem>) {
        if (!Environment.isExternalStorageManager()) return
        val local = LocalCovers(RomScanner.storageRoots())
        coversDir.mkdirs()
        for (r in roms) {
            val target = File(coversDir, "rom_${r.id}.img")
            if (target.exists()) continue
            val path = RomLaunchers.realPath(Uri.parse(r.uri)) ?: continue
            val image = local.find(path, RomSystems.byKey[r.system]) ?: continue
            runCatching { image.copyTo(target, overwrite = true) }.onFailure { target.delete() }
        }
    }

    private var lastAutoScan = 0L

    /**
     * Détection automatique : au démarrage et quand on revient à l'accueil (au plus toutes les
     * 10 minutes), on relance le scan du dossier déjà choisi. Si aucun dossier n'a été choisi mais
     * que l'« accès à tous les fichiers » est déjà accordé, on cherche dans tout le stockage.
     */
    fun autoScanRoms() {
        if (!::app.isInitialized) return
        val now = System.currentTimeMillis()
        if (now - lastAutoScan < 10 * 60_000L) return
        var tree = prefs.getString("rom_tree", "").orEmpty()
        if (tree.isBlank()) {
            if (!Environment.isExternalStorageManager()) return
            tree = ALL_STORAGE
            prefs.edit().putString("rom_tree", tree).apply()
            _romFolder.value = tree
        }
        lastAutoScan = now
        scanRoms(auto = true)
    }

    /** `auto` : scan lancé tout seul, donc silencieux (aucune fenêtre, messages réduits). */
    fun scanRoms(auto: Boolean = false) {
        if (_extraFolders.value.isNotEmpty()) rescanExtraFolders(announce = false)
        val tree = prefs.getString("rom_tree", null)
        if (tree.isNullOrBlank()) {
            if (!auto) _romMessage.value = "Choisis d'abord un dossier de ROMs, ou lance la recherche partout"
            return
        }
        if (tree == ALL_STORAGE && !Environment.isExternalStorageManager()) {
            if (!auto) scanStorage() // l'accès a été retiré : on le redemande (jamais en silence)
            return
        }
        if (scanJob?.isActive == true) return
        scanJob = scope.launch {
            if (!auto) _romMessage.value = "Scan en cours…"
            val list = try {
                withContext(Dispatchers.IO) {
                    val progress = { n: Int -> if (!auto) { _romMessage.value = "Scan : $n ROM(s)…" } }
                    val found = if (tree == ALL_STORAGE) RomScanner.scanFiles(RomScanner.storageRoots(), progress)
                    else RomScanner.scan(app, Uri.parse(tree), progress)
                    importLocalCovers(found)
                    found
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!auto) _romMessage.value = "Scan impossible : ${e.message ?: "dossier inaccessible"}"
                return@launch
            }
            val before = _romList.value.size
            _romList.value = list
            saveRoms(list)
            publishRoms()
            _romMessage.value = when {
                // Scan automatique : on ne parle que s'il y a du nouveau
                auto && list.size == before -> ""
                list.isEmpty() ->
                    "Aucune ROM trouvée. Range-les dans des dossiers nommés d'après la console (psp, gba, switch…)"
                auto -> if (list.size > before) "${list.size - before} nouveau(x) jeu(x) trouvé(s)" else "Bibliothèque mise à jour : ${list.size} jeu(x)"
                else -> "${list.size} ROM(s) trouvée(s)"
            }
        }
    }

    private fun launchRom(ctx: Context, item: AppItem) {
        val id = item.pkg.removePrefix("rom:")
        val rom = allRoms().firstOrNull { it.id == id } ?: return
        // Revenir sur le dernier jeu lancé ne redémarre pas l'émulateur
        val resume = _recent.value.firstOrNull { it.startsWith("rom:") } == item.pkg
        val plan = RomLaunchers.plan(rom, installed, emulatorChoice(rom.system), restart = !resume)
        if (plan.intents.isEmpty()) {
            _romMessage.value = plan.message.orEmpty()
            return
        }
        val options = ActivityOptions.makeBasic()
        if (_gameOnTop.value) {
            otherDisplay(ctx, currentDisplayId(ctx))?.let { options.setLaunchDisplayId(it.displayId) }
        }
        var error: Exception? = null
        for (intent in plan.intents) {
            try {
                ctx.startActivity(intent, options.toBundle())
                _romMessage.value = ""
                pushRecent(item.pkg)
                return
            } catch (e: Exception) {
                error = e // activité absente dans cette version : on essaie la suivante
            }
        }
        val name = plan.intents.first().component?.packageName?.let(::appLabel) ?: "l'émulateur"
        _romMessage.value = "Impossible d'ouvrir « ${rom.name} » avec $name (${error?.javaClass?.simpleName}). " +
            "Choisis un autre émulateur dans Réglages › Jeux."
    }

    /**
     * Lance le scraping des jaquettes (ou l'arrête s'il est en cours).
     * Ne concerne que les jeux sans jaquette qui ne sont pas des émulateurs : une jaquette de
     * jeu sur l'icône d'un émulateur n'aurait pas de sens.
     */
    fun toggleScrape() {
        if (scrapeJob?.isActive == true) {
            scrapeJob?.cancel()
            return
        }
        if (_source.value == ScrapeSource.STEAMGRID && _sgdbKey.value.isBlank()) {
            _scrape.value = ScrapeState(message = "Saisis d'abord ta clé SteamGridDB (Réglages)")
            return
        }
        if (_source.value == ScrapeSource.SCREENSCRAPER && !_creds.value.hasDev) {
            _scrape.value = ScrapeState(message = "Saisis d'abord les identifiants ScreenScraper")
            return
        }
        scrapeJob = scope.launch {
            val done = prefs.getStringSet("scrape_miss", emptySet()).orEmpty().toMutableSet()
            // Jeux et ROMs à qui il manque la jaquette ou la description, pas encore traités
            val todo = (_apps.value.filter { it.isGame && it.system == null } + _romItems.value)
                .filter { it.pkg !in done }
                .filter { (it.cover == null && it.coverKey == null) || it.desc.isEmpty() }
            if (todo.isEmpty()) {
                _scrape.value = ScrapeState(message = "Rien de nouveau à chercher")
                return@launch
            }
            var found = 0
            var failures = 0
            var count = 0
            _scrape.value = ScrapeState(running = true, total = todo.size)
            try {
                for (item in todo) {
                    ensureActive()
                    try {
                        if (scrapeOne(item.pkg, item.label)) found++
                        done.add(item.pkg)
                        failures = 0
                    } catch (e: ScraperFatal) {
                        throw e
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failures++
                        if (failures >= 3) throw ScraperFatal("Réseau indisponible ?")
                    }
                    count++
                    _scrape.value = ScrapeState(running = true, done = count, total = todo.size, found = found)
                    delay(1200) // on ménage les serveurs
                }
                _scrape.value = ScrapeState(done = count, total = todo.size, found = found,
                    message = "Terminé : $found jeu(x) complété(s) sur ${todo.size}")
            } catch (e: ScraperFatal) {
                _scrape.value = ScrapeState(done = count, total = todo.size, found = found,
                    message = "Arrêté : ${e.message}")
            } catch (e: CancellationException) {
                _scrape.value = ScrapeState(done = count, total = todo.size, found = found, message = "Recherche interrompue")
                throw e
            } finally {
                prefs.edit().putStringSet("scrape_miss", done).apply()
                folderIcons.clear()
                reload()
            }
        }
    }


    /** Supprime toutes les jaquettes téléchargées. */
    fun clearCovers() {
        scrapeJob?.cancel()
        coverCache.clear()
        romCovers.evictAll()
        prefs.edit().remove("scrape_miss").apply()
        meta.edit().apply { meta.all.keys.filter { it.startsWith("web_") }.forEach { remove(it) } }.apply()
        _scrape.value = ScrapeState(message = "Images et descriptions trouvées en ligne supprimées")
        scope.launch {
            coversDir.listFiles()?.forEach { it.delete() }
            reload()
            publishRoms()
        }
    }

    // Apps masquées (Start sur une tuile)
    private val _hiddenCount = MutableStateFlow(0)
    val hiddenCount: StateFlow<Int> = _hiddenCount.asStateFlow()

    fun hide(item: AppItem) {
        if (item.pkg.startsWith("rom:") || item.pkg.startsWith("folder:")) return // on ne masque que des applications
        val hidden = prefs.getStringSet("hidden", emptySet()).orEmpty().toMutableSet()
        hidden.add(item.pkg)
        prefs.edit().putStringSet("hidden", hidden).apply()
        _hiddenCount.value = hidden.size
        reload()
    }

    fun unhideAll() {
        prefs.edit().remove("hidden").apply()
        _hiddenCount.value = 0
        reload()
    }

    private val _sounds = MutableStateFlow(true)
    val sounds: StateFlow<Boolean> = _sounds.asStateFlow()

    fun setSounds(value: Boolean) {
        _sounds.value = value
        prefs.edit().putBoolean("sounds", value).apply()
    }

    private val _themeName = MutableStateFlow("Fond Aurore")
    val themeName: StateFlow<String> = _themeName.asStateFlow()

    /** Largeur minimale d'une tuile en dp : plus petit = plus de colonnes. */
    private val tileSizes = listOf(96, 120, 150)
    private val _tileSize = MutableStateFlow(120)
    val tileSize: StateFlow<Int> = _tileSize.asStateFlow()

    private val _animations = MutableStateFlow(true)
    /** Fonds animés des thèmes (à couper pour économiser la batterie). */
    val animations: StateFlow<Boolean> = _animations.asStateFlow()

    fun setAnimations(value: Boolean) {
        _animations.value = value
        prefs.edit().putBoolean("animations", value).apply()
    }

    fun setTheme(name: String) {
        _themeName.value = name
        prefs.edit().putString("theme_name", name).apply()
    }

    private val _catalogUrl = MutableStateFlow("")
    val catalogUrl: StateFlow<String> = _catalogUrl.asStateFlow()

    private val _themeMessage = MutableStateFlow("")
    val themeMessage: StateFlow<String> = _themeMessage.asStateFlow()

    /** Mémorise l'adresse du catalogue et le télécharge tout de suite. Une adresse vide l'efface. */
    fun setCatalogUrl(url: String) {
        val u = url.trim()
        if (u.isNotEmpty() && !Themes.isValidUrl(u)) {
            _themeMessage.value = "L'adresse doit commencer par https://"
            return
        }
        Themes.catalogUrl = u
        _catalogUrl.value = u
        prefs.edit().putString("catalog_url", u).apply()
        if (u.isEmpty()) {
            Themes.setRemote(emptyList())
            prefs.edit().remove("themes_cache").apply()
            _themeMessage.value = "Catalogue en ligne retiré"
        } else {
            refreshThemes()
        }
    }

    /** Télécharge le catalogue de thèmes en ligne et l'ajoute à la boutique. */
    fun refreshThemes() {
        if (!Themes.isValidUrl(Themes.catalogUrl)) {
            _themeMessage.value = "Ajoute d'abord l'adresse (https://…) d'un catalogue de thèmes"
            return
        }
        scope.launch {
            _themeMessage.value = "Téléchargement du catalogue…"
            val text = Themes.download()
            if (text == null) {
                _themeMessage.value = "Téléchargement impossible : vérifie l'adresse et la connexion"
                return@launch
            }
            val list = Themes.parse(text)
            if (list.isEmpty()) {
                _themeMessage.value = "Catalogue vide ou illisible (format JSON attendu)"
                return@launch
            }
            prefs.edit().putString("themes_cache", text).apply()
            Themes.setRemote(list)
            val extra = Themes.all().size - Themes.builtIn.size
            _themeMessage.value = "$extra thème(s) en ligne disponible(s)"
        }
    }

    fun cycleTileSize() {
        val next = tileSizes[(tileSizes.indexOf(_tileSize.value) + 1) % tileSizes.size]
        _tileSize.value = next
        prefs.edit().putInt("tile_size", next).apply()
    }

    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        UserImages.init(app)
        Online.init(app)
        HomeLayout.init(app)
        MyThemes.init(app)
        prefs = app.getSharedPreferences("home", Context.MODE_PRIVATE)
        Sounds.init(app)
        _gameOnTop.value = prefs.getBoolean("game_on_top", true)
        _homeBringsTop.value = prefs.getBoolean("home_brings_top", true)
        _sounds.value = prefs.getBoolean("sounds", true)
        _folderStyle.value = FolderStyle.entries.firstOrNull { it.name == prefs.getString("folder_style", null) }
            ?: FolderStyle.CLASSIC
        _animations.value = prefs.getBoolean("animations", true)
        _swapScreens.value = prefs.getBoolean("swap_screens", false)
        _creds.value = ScraperCreds(
            devId = prefs.getString("ss_devid", "").orEmpty(),
            devPassword = prefs.getString("ss_devpwd", "").orEmpty(),
            userId = prefs.getString("ss_user", "").orEmpty(),
            userPassword = prefs.getString("ss_userpwd", "").orEmpty(),
        )
        _sgdbKey.value = prefs.getString("sgdb_key", "").orEmpty()
        _source.value = ScrapeSource.entries.firstOrNull { it.name == prefs.getString("scrape_source", null) }
            ?: ScrapeSource.AUTO
        _hiddenCount.value = prefs.getStringSet("hidden", emptySet()).orEmpty().size
        prefs.getString("themes_cache", null)?.let { Themes.setRemote(Themes.parse(it)) }
        _themeName.value = prefs.getString("theme_name", "Fond Aurore") ?: "Fond Aurore"
        Themes.catalogUrl = prefs.getString("catalog_url", Themes.CATALOG_URL).orEmpty()
        _catalogUrl.value = Themes.catalogUrl
        if (Themes.catalogUrl.isNotBlank()) refreshThemes()
        _tileSize.value = prefs.getInt("tile_size", 120).takeIf { it in tileSizes } ?: 120
        _recent.value = prefs.getString("recent", "").orEmpty().split(",").filter { it.isNotBlank() }
        _stats.value = loadStats()
        _romFolder.value = prefs.getString("rom_tree", "").orEmpty()
        scope.launch {
            _romList.value = loadRoms()
            _manualRoms.value = loadRoms(manualFile)
            _folderRoms.value = loadRoms(folderRomsFile)
            _extraFolders.value = loadExtraFolders()
            publishRoms()
            autoScanRoms()
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(
            app,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = reload()
            },
            filter,
            ContextCompat.RECEIVER_EXPORTED,
        )
        reload()
    }

    // ---------------------------------------------------------------- applications

    fun reload() {
        scope.launch {
            val pm = app.packageManager
            val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val forceGame = prefs.getStringSet("force_game", emptySet()).orEmpty()
            val forceApp = prefs.getStringSet("force_app", emptySet()).orEmpty()
            val images = UserImages.index()
            val favs = prefs.getStringSet("fav", emptySet()).orEmpty()
            val hidden = prefs.getStringSet("hidden", emptySet()).orEmpty()

            val all = pm.queryIntentActivities(query, 0)
            installed = all.map { it.activityInfo.packageName }.toSet()

            val list = all
                .asSequence()
                .filter { it.activityInfo.packageName != app.packageName }
                .filter { it.activityInfo.packageName !in hidden }
                .distinctBy { it.activityInfo.packageName }
                .map { ri ->
                    val label = ri.loadLabel(pm).toString()
                    val pkg = ri.activityInfo.packageName
                    val system = Emulators.detect(pkg, label)
                    AppItem(
                        label = customName(pkg) ?: label,
                        desc = descriptionOf(pkg),
                        pkg = pkg,
                        icon = ri.loadIcon(pm).toBitmap(160, 160).asImageBitmap(),
                        isGame = isGame(ri.activityInfo.applicationInfo, system, forceGame, forceApp),
                        system = system,
                        fav = pkg in favs,
                        cover = loadCover(pkg),
                        inGames = pkg in forceGame,
                        tile = UserImages.path(images, pkg, UserImages.TILE)?.let { UserImages.load(it, 320) },
                        hero = UserImages.path(images, pkg, UserImages.HERO) ?: scraped(pkg, "hero"),
                        logo = UserImages.path(images, pkg, UserImages.LOGO) ?: scraped(pkg, "logo"),
                    )
                }
                .sortedWith(compareByDescending<AppItem> { it.fav }.thenBy { it.label.lowercase() })
                .toList()

            _apps.value = list
            // Rafraîchit la sélection (ou l'efface si l'appli a été désinstallée)
            // (une ROM sélectionnée n'est pas dans cette liste : on la garde telle quelle)
            _selected.value = _selected.value?.let { s ->
                if (s.pkg.startsWith("rom:") || s.pkg.startsWith("folder:")) s else list.firstOrNull { it.pkg == s.pkg }
            }
            // Les badges d'émulateur des ROMs dépendent des applications installées
            publishRoms()
        }
    }

    @Suppress("DEPRECATION")
    private fun isGame(
        info: ApplicationInfo,
        system: String?,
        forceGame: Set<String>,
        forceApp: Set<String>,
    ): Boolean {
        val p = info.packageName
        if (p in forceGame) return true
        if (p in forceApp) return false
        return system != null ||
            info.category == ApplicationInfo.CATEGORY_GAME ||
            (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
    }

    /** Ajoute / retire une application ou une ROM de l'onglet "Jeux". */
    fun toggleGame(item: AppItem) {
        if (item.pkg.startsWith("folder:")) return
        val games = prefs.getStringSet("force_game", emptySet()).orEmpty().toMutableSet()
        val off = prefs.getStringSet("force_app", emptySet()).orEmpty().toMutableSet()
        if (!games.add(item.pkg)) games.remove(item.pkg)
        off.remove(item.pkg)
        prefs.edit().putStringSet("force_game", games).putStringSet("force_app", off).apply()
        if (item.pkg.startsWith("rom:")) scope.launch { publishRoms() } else reload()
    }

    /** Ajoute / retire un favori (les favoris passent en tête de liste). */
    fun toggleFav(item: AppItem) {
        if (item.pkg.startsWith("folder:")) return
        val favs = prefs.getStringSet("fav", emptySet()).orEmpty().toMutableSet()
        if (!favs.add(item.pkg)) favs.remove(item.pkg)
        prefs.edit().putStringSet("fav", favs).apply()
        if (item.pkg.startsWith("rom:")) scope.launch { publishRoms() } else reload()
    }

    fun select(item: AppItem?) {
        _selected.value = item
    }

    // ---------------------------------------------------------------- réglages du launcher

    fun setGameOnTop(value: Boolean) {
        _gameOnTop.value = value
        prefs.edit().putBoolean("game_on_top", value).apply()
    }

    fun setHomeBringsTop(value: Boolean) {
        _homeBringsTop.value = value
        prefs.edit().putBoolean("home_brings_top", value).apply()
    }

    fun goHome() {
        _openFolder.value = null
        _movingId.value = null
        _homeTick.value = _homeTick.value + 1
        autoScanRoms()
    }

    // ---------------------------------------------------------------- écrans

    private fun currentDisplayId(ctx: Context): Int =
        runCatching { ctx.display?.displayId }.getOrNull() ?: Display.DEFAULT_DISPLAY

    /** L'autre écran (le plus grand, non privé) — sur la Thor : l'écran du haut. */
    private fun otherDisplay(ctx: Context, currentId: Int): Display? {
        val dm = ctx.getSystemService(DisplayManager::class.java) ?: return null
        return dm.displays
            .filter { it.displayId != currentId && (it.flags and Display.FLAG_PRIVATE) == 0 }
            .maxByOrNull { it.mode.physicalWidth.toLong() * it.mode.physicalHeight }
    }

    /**
     * Vrai si l'écran de ce contexte est le plus petit des écrans (il reçoit alors l'interface).
     * Avec un seul écran, l'interface s'y affiche.
     */
    fun isInterfaceDisplay(ctx: Context): Boolean {
        val dm = ctx.getSystemService(DisplayManager::class.java) ?: return true
        val all = dm.displays.filter { (it.flags and Display.FLAG_PRIVATE) == 0 }
        if (all.size < 2) return true
        val smallest = all.minByOrNull { it.mode.physicalWidth.toLong() * it.mode.physicalHeight } ?: return true
        // Par défaut : le plus petit écran reçoit l'interface ; l'option "inverser" échange les rôles
        return (smallest.displayId == currentDisplayId(ctx)) != _swapScreens.value
    }

    /** Affiche l'activité compagnon (TopActivity) sur l'autre écran. */
    fun startTopScreen(activity: Activity) {
        val top = otherDisplay(activity, currentDisplayId(activity)) ?: return
        val intent = Intent(activity, TopActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        val options = ActivityOptions.makeCustomAnimation(activity, 0, 0).setLaunchDisplayId(top.displayId)
        runCatching { activity.startActivity(intent, options.toBundle()) }
    }

    // ---------------------------------------------------------------- lancement

    /** Lance une application : les jeux partent sur l'écran du haut (si le réglage est actif). */
    fun launch(ctx: Context, item: AppItem) {
        if (item.pkg.startsWith("folder:")) {
            Sounds.play(Sounds.Fx.OK)
            _openFolder.value = item.pkg.removePrefix("folder:")
            return
        }
        if (!item.isGame) {
            Sounds.play(Sounds.Fx.OK)
            startItem(ctx, item)
            return
        }
        // Un jeu : on laisse voir sa jaquette s'avancer avant de passer la main à l'émulateur
        if (_launching.value != null) return
        Sounds.play(Sounds.Fx.LAUNCH)
        if (!_animations.value) {
            startItem(ctx, item)
            return
        }
        _launching.value = item
        scope.launch(Dispatchers.Main) {
            try {
                delay(550)
                startItem(ctx, item)
                delay(700)
            } finally {
                _launching.value = null
            }
        }
    }

    private val _launching = MutableStateFlow<AppItem?>(null)
    /** Le jeu en train de démarrer, pour l'animation de lancement. */
    val launching: StateFlow<AppItem?> = _launching.asStateFlow()

    private fun startItem(ctx: Context, item: AppItem) {
        if (item.pkg.startsWith("rom:")) {
            launchRom(ctx, item)
            return
        }
        val intent = ctx.packageManager.getLaunchIntentForPackage(item.pkg) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)

        val options = ActivityOptions.makeBasic()
        if (item.isGame && _gameOnTop.value) {
            otherDisplay(ctx, currentDisplayId(ctx))?.let { options.setLaunchDisplayId(it.displayId) }
        }
        runCatching { ctx.startActivity(intent, options.toBundle()) }
        pushRecent(item.pkg)
    }

    /** Relance le dernier jeu lancé (ou, à défaut, la dernière appli). */
    fun resumeLast(ctx: Context) {
        val recent = recentItems.value
        (recent.firstOrNull { it.isGame } ?: recent.firstOrNull())?.let { launch(ctx, it) }
    }

    /** Mémorise un lancement : liste des récents + compteur et date de dernière partie. */
    private fun pushRecent(pkg: String) {
        val list = (listOf(pkg) + _recent.value.filter { it != pkg }).take(8)
        _recent.value = list

        val old = _stats.value[pkg]
        val stats = _stats.value + (pkg to PlayStat((old?.count ?: 0) + 1, System.currentTimeMillis()))
        _stats.value = stats
        // Format : "id|nombre|date;id|nombre|date" (les identifiants ne contiennent ni | ni ;)
        val packed = stats.entries.joinToString(";") { "${it.key}|${it.value.count}|${it.value.last}" }
        prefs.edit().putString("recent", list.joinToString(",")).putString("stats", packed).apply()
        if (pkg.startsWith("rom:")) scope.launch { publishRoms() }
    }

    private fun loadStats(): Map<String, PlayStat> =
        prefs.getString("stats", "").orEmpty().split(";").mapNotNull { e ->
            val p = e.split("|")
            val count = p.getOrNull(1)?.toIntOrNull()
            val last = p.getOrNull(2)?.toLongOrNull()
            if (p.size != 3 || p[0].isEmpty() || count == null || last == null) null
            else p[0] to PlayStat(count, last)
        }.toMap()
}
