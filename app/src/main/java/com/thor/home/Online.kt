package com.thor.home

import android.content.Context
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import android.graphics.Shader
import android.graphics.RectF
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Bitmap
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/** Ce qu'une source en ligne a trouvé pour un jeu (chaque champ peut manquer). */
class Found(
    val cover: ByteArray? = null,
    val hero: ByteArray? = null,
    val logo: ByteArray? = null,
) {
    val isEmpty: Boolean get() = cover == null && hero == null && logo == null

    /** Complète les champs manquants avec ceux d'une autre source. */
    operator fun plus(o: Found) = Found(cover ?: o.cover, hero ?: o.hero, logo ?: o.logo)
}

/** Une image proposée par une source en ligne. */
/** [preview] : version plus légère pour la vignette, quand la source en propose une. */
class Candidate(val url: String, val source: String, val preview: String = url)

/** Les propositions, et ce que chaque source a répondu (affiché pour comprendre un échec). */
class SearchResult(val images: List<Candidate>, val report: String, val done: Boolean = true)

/** Sources d'images proposées dans les réglages. */
enum class ScrapeSource(val label: String) {
    AUTO("Auto (toutes)"),
    LIBRETRO("Libretro (sans compte)"),
    STEAMGRID("SteamGridDB (clé gratuite)"),
    SCREENSCRAPER("ScreenScraper"),
}

/**
 * Sources en ligne autres que ScreenScraper. Les appels sont bloquants.
 *  - Libretro : jaquettes, captures et logos des consoles rétro, sans compte.
 *  - SteamGridDB : jaquettes, grandes images et logos, avec une clé personnelle gratuite.
 *  - Nintendo (boutique européenne) et GOG : visuels officiels, sans compte.
 *  - Steam et Apple : images des jeux PC et mobiles, sans compte.
 *  - Wikipédia : images et descriptions, sans compte.
 */
object Online {
    private const val LIBRETRO = "https://thumbnails.libretro.com/"
    private const val GITHUB_RAW = "https://raw.githubusercontent.com/libretro-thumbnails/"
    private const val SGDB = "https://www.steamgriddb.com/api/v2/"
    private const val STEAM_IMAGES = "https://cdn.cloudflare.steamstatic.com/steam/apps/"
    private const val MAX_IMAGE = 12 * 1024 * 1024
    private const val INDEX_LIFETIME_MS = 30L * 24 * 60 * 60 * 1000

    // Wikimedia refuse les programmes qui ne se présentent pas clairement
    private const val AGENT = "ThorHome/7 (https://github.com/xxcocoxxmanier-debug/ThorHome)"

    private val libretroSystems = mapOf(
        "nes" to "Nintendo - Nintendo Entertainment System",
        "snes" to "Nintendo - Super Nintendo Entertainment System",
        "n64" to "Nintendo - Nintendo 64",
        "gb" to "Nintendo - Game Boy",
        "gbc" to "Nintendo - Game Boy Color",
        "gba" to "Nintendo - Game Boy Advance",
        "nds" to "Nintendo - Nintendo DS",
        "n3ds" to "Nintendo - Nintendo 3DS",
        "gc" to "Nintendo - GameCube",
        "wii" to "Nintendo - Wii",
        "wiiu" to "Nintendo - Wii U",
        "ps1" to "Sony - PlayStation",
        "ps2" to "Sony - PlayStation 2",
        "ps3" to "Sony - PlayStation 3",
        "psp" to "Sony - PlayStation Portable",
        "vita" to "Sony - PlayStation Vita",
        "dc" to "Sega - Dreamcast",
        "saturn" to "Sega - Saturn",
        "md" to "Sega - Mega Drive - Genesis",
        "sms" to "Sega - Master System - Mark III",
        "gg" to "Sega - Game Gear",
        "pce" to "NEC - PC Engine - TurboGrafx 16",
        "a2600" to "Atari - 2600",
        "arcade" to "MAME",
    )

    private var indexDir: File? = null

    // Liste des fichiers d'une console : en mémoire, et gardée un mois sur la console
    private val indexes = ConcurrentHashMap<String, List<String>>()

    fun init(context: Context) {
        indexDir = File(context.filesDir, "thumb_index").apply { mkdirs() }
    }

    // ------------------------------------------------------------ comparaison des titres

    /** Proximité d'un titre avec la recherche : 0 = identique, plus grand = plus loin, null = sans rapport. */
    private fun closeness(query: String, title: String): Int? = Titles.closeness(query, title)

    /** Le titre seul, puis sans son sous-titre s'il en a un. */
    private fun variants(name: String): List<String> {
        val full = Titles.clean(name)
        val main = full.split(": ", " - ").first().trim()
        return if (main.length >= 4 && main != full) listOf(full, main) else listOf(full)
    }

    // ------------------------------------------------------------ réseau

    private fun open(url: String, key: String? = null): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 12_000
        c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", AGENT)
        if (key != null) c.setRequestProperty("Authorization", "Bearer $key")
        return c
    }

    private fun text(url: String, key: String? = null): String? {
        val c = open(url, key)
        try {
            return when (val code = c.responseCode) {
                200 -> c.inputStream.bufferedReader().use { it.readText() }
                404 -> null
                401, 403 ->
                    if (key != null) throw ScraperFatal("Clé SteamGridDB refusée ($code)")
                    else throw IOException("HTTP $code")
                429 -> throw ScraperFatal("Trop de requêtes, réessaie plus tard")
                else -> throw IOException("HTTP $code")
            }
        } finally {
            c.disconnect()
        }
    }

    /** Copie du même fichier Libretro sur GitHub, si le site principal ne répond pas. */
    private fun mirror(url: String): String? {
        if (!url.startsWith(LIBRETRO)) return null
        val parts = url.removePrefix(LIBRETRO).split('/')
        if (parts.size != 3) return null
        return GITHUB_RAW + Uri.decode(parts[0]).replace(' ', '_') + "/master/" + parts[1] + "/" + parts[2]
    }

    private fun fetchImage(url: String): ByteArray? {
        val c = open(url)
        try {
            if (c.responseCode != 200 || c.contentLength > MAX_IMAGE) return null
            val bytes = c.inputStream.use { it.readBytes() }
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            return if (o.outWidth > 0 && o.outHeight > 0) bytes else null
        } finally {
            c.disconnect()
        }
    }

    fun download(url: String): ByteArray? =
        if (url.startsWith(LOGO_ICON)) runCatching { logoIcon(url) }.getOrNull()
        else runCatching { fetchImage(url) }.getOrNull() ?: mirror(url)?.let { runCatching { fetchImage(it) }.getOrNull() }

    /** Vrai si l'adresse existe : évite de proposer des images vides. */
    private fun exists(url: String): Boolean {
        fun head(u: String) = runCatching {
            val c = open(u)
            c.requestMethod = "HEAD"
            try {
                c.responseCode == 200
            } finally {
                c.disconnect()
            }
        }.getOrDefault(false)
        return head(url) || mirror(url)?.let { head(it) } == true
    }

    /** Garde seulement les adresses qui répondent, en les vérifiant toutes en même temps. */
    private suspend fun existing(urls: List<String>): List<String> = coroutineScope {
        urls.chunked(16).flatMap { group ->
            group.map { u -> async(Dispatchers.IO) { u.takeIf { exists(it) } } }.awaitAll().filterNotNull()
        }
    }

    // ------------------------------------------------------------ libretro-thumbnails

    private fun libretroUrl(folder: String, dir: String, file: String) =
        LIBRETRO + Uri.encode(folder) + "/" + dir + "/" + Uri.encode(file)

    /** Noms des jaquettes d'une console : site Libretro, sinon sa copie sur GitHub. */
    private fun filesOf(folder: String): List<String> {
        indexes[folder]?.let { return it }
        val cache = indexDir?.let { File(it, "$folder.txt") }
        fun cached() = cache?.takeIf { it.exists() }?.readLines()?.filter { it.isNotBlank() }.orEmpty()
        if (cache != null && System.currentTimeMillis() - cache.lastModified() < INDEX_LIFETIME_MS) {
            val list = cached()
            if (list.isNotEmpty()) return list.also { indexes[folder] = it }
        }
        var error: Exception? = null
        var list = try {
            val html = text(LIBRETRO + Uri.encode(folder) + "/Named_Boxarts/")
            Regex("href=\"([^\"?/]+\\.png)\"").findAll(html.orEmpty()).map { Uri.decode(it.groupValues[1]) }.toList()
        } catch (e: Exception) {
            error = e
            emptyList()
        }
        if (list.isEmpty()) list = try {
            val repo = folder.replace(' ', '_')
            val json = text("https://api.github.com/repos/libretro-thumbnails/$repo/git/trees/master?recursive=1")
            val tree = json?.let { JSONObject(it).optJSONArray("tree") }
            (0 until (tree?.length() ?: 0)).mapNotNull { tree?.optJSONObject(it) }
                // 120000 : simple renvoi vers un autre fichier, pas une image
                .filter { it.optString("mode") != "120000" && it.optString("path").startsWith("Named_Boxarts/") }
                .map { it.optString("path").removePrefix("Named_Boxarts/") }
        } catch (e: Exception) {
            error = e
            emptyList()
        }
        if (list.isEmpty()) {
            val old = cached()
            if (old.isNotEmpty()) return old
            error?.let { throw it }
            return emptyList()
        }
        indexes[folder] = list
        runCatching { cache?.writeText(list.joinToString("\n")) }
        return list
    }

    private fun regionRank(file: String): Int {
        val region = listOf("(France", "(Europe", "(World", "(USA").indexOfFirst { it in file }
        val demo = if ("(Demo" in file || "(Beta" in file || "(Proto" in file) 100 else 0
        return (if (region < 0) 10 else region) + demo
    }

    private fun matches(folder: String, name: String): List<Pair<String, Int>> =
        filesOf(folder)
            .mapNotNull { f -> closeness(name, f.removeSuffix(".png"))?.let { f to it } }
            .sortedWith(compareBy({ it.second }, { regionRank(it.first) }, { it.first.length }))

    /** Remplissage automatique : titre identique, ou presque pour les titres longs. */
    fun libretro(system: String?, name: String): Found {
        val folder = libretroSystems[system] ?: return Found()
        val clean = Titles.clean(name)
        val limit = if (Titles.words(clean).size >= 3) 3 else 0
        val file = matches(folder, clean).firstOrNull { it.second <= limit }?.first ?: return Found()
        return Found(
            cover = download(libretroUrl(folder, "Named_Boxarts", file)),
            hero = download(libretroUrl(folder, "Named_Snaps", file)),
            logo = download(libretroUrl(folder, "Named_Logos", file)),
        )
    }

    // ------------------------------------------------------------ SteamGridDB

    private fun firstImage(path: String, key: String): ByteArray? {
        val json = text(SGDB + path, key) ?: return null
        val url = JSONObject(json).optJSONArray("data")?.optJSONObject(0)?.optString("url")
        return if (url.isNullOrBlank()) null else download(url)
    }

    private fun gridGame(name: String, key: String): Pair<Long, Int>? {
        val json = text(SGDB + "search/autocomplete/" + Uri.encode(name), key) ?: return null
        val games = JSONObject(json).optJSONArray("data") ?: return null
        return (0 until games.length()).mapNotNull { games.optJSONObject(it) }
            .mapNotNull { g -> closeness(name, g.optString("name"))?.let { g.optLong("id") to it } }
            .minByOrNull { it.second }
    }

    fun steamGrid(name: String, key: String): Found {
        if (key.isBlank()) return Found()
        // Seulement un nom qui correspond vraiment : mieux vaut rien qu'une mauvaise image
        val id = gridGame(Titles.clean(name), key)?.takeIf { it.second == 0 }?.first ?: return Found()
        return Found(
            cover = firstImage("grids/game/$id?dimensions=600x900", key),
            hero = firstImage("heroes/game/$id", key),
            logo = firstImage("logos/game/$id", key),
        )
    }

    // ------------------------------------------------------------ Steam (boutique publique, sans compte)

    /** Jeux Steam qui ressemblent au titre, du plus proche au moins proche. */
    private fun steamIds(name: String): List<Pair<Long, Int>> {
        val json = text(
            "https://store.steampowered.com/api/storesearch/?l=english&cc=FR&term=" +
                URLEncoder.encode(name, "UTF-8")
        ) ?: return emptyList()
        val items = JSONObject(json).optJSONArray("items") ?: return emptyList()
        return (0 until items.length()).mapNotNull { items.optJSONObject(it) }
            .mapNotNull { g -> closeness(name, g.optString("name"))?.let { g.optLong("id") to it } }
            .sortedBy { it.second }
    }

    /** Pour le remplissage automatique : uniquement un titre identique. */
    fun steam(name: String): Found {
        val id = steamIds(Titles.clean(name)).firstOrNull { it.second == 0 }?.first ?: return Found()
        return Found(
            cover = download("$STEAM_IMAGES$id/library_600x900.jpg"),
            hero = download("$STEAM_IMAGES$id/library_hero.jpg"),
            logo = download("$STEAM_IMAGES$id/logo.png"),
        )
    }

    // ------------------------------------------------------------ Nintendo (remplissage automatique)

    /** Jaquette et grande image officielles, uniquement pour un titre identique. */
    fun nintendo(system: String?, name: String): Found {
        if (system !in nintendoSystems) return Found()
        val clean = Titles.clean(name)
        val json = text(
            "https://searching.nintendo-europe.com/fr/select?fq=type%3AGAME&rows=20&wt=json&q=" +
                URLEncoder.encode(clean, "UTF-8")
        ) ?: return Found()
        val game = objects(JSONObject(json).optJSONObject("response")?.optJSONArray("docs"))
            .firstOrNull { closeness(clean, it.optString("title")) == 0 && onSystem(it, system) } ?: return Found()
        fun image(field: String): ByteArray? {
            val url = game.optString(field)
            if (url.isBlank()) return null
            return download(if (url.startsWith("//")) "https:$url" else url)
        }
        return Found(cover = image("image_url"), hero = image("image_url_h2x1_s"))
    }

    /** Évite de prendre la jaquette Switch d'un jeu 3DS qui porte le même nom. */
    private fun onSystem(game: JSONObject, system: String?): Boolean {
        val names = game.optJSONArray("system_names_txt")?.toString()?.lowercase() ?: return true
        val wanted = when (system) {
            "n3ds" -> "3ds"
            "nds" -> "nintendo ds"
            "wiiu" -> "wii u"
            "switch" -> "switch"
            "wii" -> "\"wii\""
            else -> return false
        }
        return wanted in names
    }

    // ------------------------------------------------------------ icônes

    /** Emplacement de recherche « icône » : l'image choisie va sur la tuile. */
    const val ICON = "icon"

    private const val LOGO_ICON = "logo-icon:"

    /** Fonds proposés sous un logo : teinte, saturation, clarté du haut. */
    private val iconBacks = listOf(
        Triple(220f, 0.65f, 0.45f), Triple(350f, 0.70f, 0.70f), Triple(0f, 0f, 0.12f), Triple(0f, 0f, 0.97f),
        Triple(150f, 0.65f, 0.55f), Triple(35f, 0.85f, 0.90f),
    )

    /** Dessine l'icône « logo-icon:<fond>:<adresse du logo> » : le logo centré sur un dégradé. */
    private fun logoIcon(spec: String): ByteArray? {
        val rest = spec.removePrefix(LOGO_ICON)
        val (hue, sat, value) = iconBacks[rest.substringBefore(':').toInt()]
        val bytes = download(rest.substringAfter(':')) ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 1000) sample *= 2
        val logo = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        val size = 512
        val icon = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(icon)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.shader = LinearGradient(
            0f, 0f, 0f, size.toFloat(),
            Color.HSVToColor(floatArrayOf(hue, sat, value)),
            Color.HSVToColor(floatArrayOf(hue, sat, value * 0.55f)),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
        paint.shader = null
        val scale = minOf(440f / logo.width, 360f / logo.height)
        val w = logo.width * scale
        val h = logo.height * scale
        // Ombre légère pour que le logo ressorte sur tous les fonds
        paint.setShadowLayer(14f, 0f, 6f, Color.argb(110, 0, 0, 0))
        canvas.drawBitmap(logo, null, RectF((size - w) / 2, (size - h) / 2, (size + w) / 2, (size + h) / 2), paint)
        val out = ByteArrayOutputStream()
        icon.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    /** Les meilleurs logos trouvés, chacun proposé sur plusieurs fonds. */
    private suspend fun logoIcons(system: String?, name: String, sgdbKey: String): List<Candidate> {
        val logos = ArrayList<String>()
        fun attempt(find: () -> List<String>) = runCatching { logos.addAll(find()) }
        libretroSystems[system]?.let { folder ->
            runCatching {
                logos.addAll(existing(matches(folder, name).take(6).map { libretroUrl(folder, "Named_Logos", it.first) }).take(2))
            }
        }
        if (sgdbKey.isNotBlank()) attempt { gridImages(name, UserImages.LOGO, sgdbKey).take(3).map { it.url } }
        runCatching { logos.addAll(existing(steamIds(name).take(3).map { "$STEAM_IMAGES${it.first}/logo.png" })) }
        attempt { gogImages(name, UserImages.LOGO).take(2).map { it.url } }
        // Le premier logo sur tous les fonds, les suivants sur deux
        return logos.distinct().take(6).flatMapIndexed { i, logo ->
            val backs = if (i == 0) iconBacks.indices.toList() else listOf((i * 2) % 6, (i * 2 + 1) % 6)
            backs.map { Candidate("$LOGO_ICON$it:$logo", "Logos en icône") }
        }
    }

    /** Icônes des applis et jeux mobiles, dans les boutiques française et américaine. */
    private fun appStoreIcons(name: String): List<Candidate> {
        val urls = listOf("fr", "us").flatMap { country ->
            val json = text(
                "https://itunes.apple.com/search?entity=software&limit=50&country=$country&term=" +
                    URLEncoder.encode(name, "UTF-8")
            ) ?: return@flatMap emptyList<String>()
            objects(JSONObject(json).optJSONArray("results"))
                .filter { closeness(name, it.optString("trackName").split(':', '-', '–').first()) != null }
                .take(15)
                .map { it.optString("artworkUrl512") }
        }
        return candidatesOf("App Store", urls.filter { it.isNotBlank() }.distinct())
    }

    private fun nintendoIcons(name: String): List<Candidate> {
        val urls = listOf("fr", "en").flatMap { lang ->
            val json = text(
                "https://searching.nintendo-europe.com/$lang/select?fq=type%3AGAME&rows=40&wt=json&q=" +
                    URLEncoder.encode(name, "UTF-8")
            ) ?: return@flatMap emptyList<String>()
            objects(JSONObject(json).optJSONObject("response")?.optJSONArray("docs"))
                .mapNotNull { d -> closeness(name, d.optString("title"))?.let { d to it } }
                .sortedBy { it.second }
                .take(20)
                .map { it.first.optString("image_url_sq_s") }
                .filter { it.isNotBlank() }
                .map { if (it.startsWith("//")) "https:$it" else it }
        }
        return candidatesOf("Nintendo", urls.distinct())
    }

    /** Icônes et jaquettes carrées faites par la communauté. */
    private fun gridIcons(name: String, key: String): List<Candidate> {
        val json = text(SGDB + "search/autocomplete/" + Uri.encode(name), key) ?: return emptyList()
        val games = objects(JSONObject(json).optJSONArray("data"))
            .mapNotNull { g -> closeness(name, g.optString("name"))?.let { g.optLong("id") to it } }
            .sortedBy { it.second }
            .take(3)
        return games.flatMap { (id, _) ->
            listOf("grids/game/$id?dimensions=512x512,1024x1024", "icons/game/$id").flatMap { path ->
                val answer = text(SGDB + path, key)
                objects(answer?.let { JSONObject(it).optJSONArray("data") }).take(30).mapNotNull { o ->
                    val url = o.optString("url")
                    if (url.isBlank()) null
                    else Candidate(url, "SteamGridDB", o.optString("thumb").ifBlank { url })
                }
            }
        }
    }

    // ------------------------------------------------------------ propositions au choix

    /** En dessous de ce nombre, on élargit la recherche (titre sans sous-titre, puis début du titre). */
    private const val ENOUGH = 40

    private val nintendoSystems = setOf("nes", "snes", "n64", "gb", "gbc", "gba", "nds", "n3ds", "gc", "wii", "wiiu", "switch")

    /**
     * Toutes les propositions gratuites pour un emplacement. Les sources cherchent en même temps et
     * [onUpdate] reçoit la liste à mesure qu'elle grandit : les images déjà affichées ne bougent pas.
     */
    suspend fun candidates(
        system: String?, name: String, slot: String, sgdbKey: String, onUpdate: (SearchResult) -> Unit,
    ) {
        val images = LinkedHashMap<String, Candidate>()
        val counts = LinkedHashMap<String, Int>()
        val errors = LinkedHashMap<String, String>()
        fun report() = counts.entries.joinToString(" · ") { (source, n) ->
            if (n == 0 && source in errors) "$source : ${errors[source]}" else "$source $n"
        }

        val titles = variants(name).toMutableList()
        val words = titles.last().split(' ').filter { it.isNotBlank() }
        val start = words.take(2).joinToString(" ")
        if (words.size > 2 && start.length >= 6) titles.add(start)

        for ((round, title) in titles.distinct().withIndex()) {
            // Le début du titre seul ramène d'autres jeux de la série : seulement s'il manque vraiment des images
            if (round > 0 && images.size >= (if (title == start) 12 else ENOUGH)) break
            search(system, title, slot, sgdbKey) { source, found, error ->
                synchronized(images) {
                    var added = 0
                    found.forEach { if (it.url !in images) { images[it.url] = it; added++ } }
                    counts[source] = (counts[source] ?: 0) + added
                    if (error != null) errors[source] = error
                    onUpdate(SearchResult(images.values.toList(), report(), done = false))
                }
            }
        }
        onUpdate(SearchResult(images.values.toList(), report()))
    }

    private suspend fun search(
        system: String?, name: String, slot: String, sgdbKey: String,
        onBatch: (source: String, found: List<Candidate>, error: String?) -> Unit,
    ) = coroutineScope {
        val sources = ArrayList<Pair<String, suspend () -> List<Candidate>>>()
        fun add(source: String, find: suspend () -> List<Candidate>) = sources.add(source to find)
        if (slot == ICON) {
            // Recherche d'icônes : des images carrées, puis des logos posés sur un fond
            add("App Store") { appStoreIcons(name) }
            if (system == null || system in nintendoSystems) add("Nintendo") { nintendoIcons(name) }
            if (sgdbKey.isNotBlank()) add("SteamGridDB") { gridIcons(name, sgdbKey) }
            add("Logos en icône") { logoIcons(system, name, sgdbKey) }
            if (system in libretroSystems) add("Jaquettes") { libretroImages(system, name, UserImages.TILE).take(9) }
            add("Steam") { steamImages(name, UserImages.TILE).take(6) }
            runSources(sources, onBatch)
            return@coroutineScope
        }
        if (system in libretroSystems) add("Libretro") { libretroImages(system, name, slot) }
        if (sgdbKey.isNotBlank()) add("SteamGridDB") { gridImages(name, slot, sgdbKey) }
        if (slot != UserImages.LOGO && (system == null || system in nintendoSystems))
            add("Nintendo") { nintendoImages(name, slot) }
        add("Steam") { steamImages(name, slot) }
        if (slot != UserImages.LOGO) add("Captures Steam") { steamScreenshots(name) }
        add("GOG") { gogImages(name, slot) }
        // L'App Store n'a que des applis mobiles : inutile pour une ROM de console
        if (slot != UserImages.LOGO && system == null) add("Apple") { appleImages(name, slot) }
        add("Wikipédia") { wikiImages(name, slot) }

        runSources(sources, onBatch)
    }

    private suspend fun runSources(
        sources: List<Pair<String, suspend () -> List<Candidate>>>,
        onBatch: (source: String, found: List<Candidate>, error: String?) -> Unit,
    ): Unit = coroutineScope {
        sources.map { (source, find) ->
            async(Dispatchers.IO) {
                var error: String? = null
                val found = try {
                    find()
                } catch (e: Exception) {
                    error = e.message ?: e.javaClass.simpleName
                    emptyList()
                }
                // Recherche remplacée ou fenêtre fermée : ne pas écraser les nouveaux résultats
                ensureActive()
                onBatch(source, found, error)
            }
        }.awaitAll()
    }

    private fun candidatesOf(source: String, urls: List<String>) = urls.map { Candidate(it, source) }

    private fun objects(array: org.json.JSONArray?): List<JSONObject> =
        (0 until (array?.length() ?: 0)).mapNotNull { array?.optJSONObject(it) }

    private suspend fun libretroImages(system: String?, name: String, slot: String): List<Candidate> {
        val folder = libretroSystems[system] ?: return emptyList()
        val files = matches(folder, name).map { it.first }
        if (files.isEmpty()) return emptyList()
        // Les jaquettes viennent de la liste : pas besoin de vérifier qu'elles existent
        val boxes = files.take(30).map { libretroUrl(folder, "Named_Boxarts", it) }
        fun urls(dir: String, count: Int) = files.take(count).map { libretroUrl(folder, dir, it) }
        val all = when (slot) {
            UserImages.LOGO -> existing(urls("Named_Logos", 20))
            UserImages.HERO -> existing(urls("Named_Snaps", 14) + urls("Named_Titles", 14)) + boxes.take(8)
            else -> boxes + existing(urls("Named_Titles", 6) + urls("Named_Snaps", 6))
        }
        return candidatesOf("Libretro", all)
    }

    private fun gridImages(name: String, slot: String, key: String): List<Candidate> {
        val json = text(SGDB + "search/autocomplete/" + Uri.encode(name), key) ?: return emptyList()
        val games = objects(JSONObject(json).optJSONArray("data"))
            .mapNotNull { g -> closeness(name, g.optString("name"))?.let { g.optLong("id") to it } }
            .sortedBy { it.second }
            .take(3)
        val kind = when (slot) {
            UserImages.HERO -> "heroes"
            UserImages.LOGO -> "logos"
            else -> "grids"
        }
        return games.flatMap { (id, _) ->
            val answer = text("$SGDB$kind/game/$id", key) ?: return@flatMap emptyList<Candidate>()
            objects(JSONObject(answer).optJSONArray("data")).take(40).mapNotNull { o ->
                val url = o.optString("url")
                if (url.isBlank()) null
                else Candidate(url, "SteamGridDB", o.optString("thumb").ifBlank { url })
            }
        }
    }

    private suspend fun steamImages(name: String, slot: String): List<Candidate> {
        val files = when (slot) {
            UserImages.HERO -> listOf("library_hero.jpg", "header.jpg", "capsule_616x353.jpg", "page_bg_generated_v6b.jpg")
            UserImages.LOGO -> listOf("logo.png")
            else -> listOf("library_600x900.jpg", "header.jpg", "capsule_616x353.jpg")
        }
        val urls = steamIds(name).take(10).flatMap { (id, _) -> files.map { "$STEAM_IMAGES$id/$it" } }
        return candidatesOf("Steam", existing(urls))
    }

    private fun steamScreenshots(name: String): List<Candidate> =
        steamIds(name).take(4).flatMap { (id, _) ->
            val json = text("https://store.steampowered.com/api/appdetails?filters=screenshots&appids=$id")
                ?: return@flatMap emptyList<Candidate>()
            val data = JSONObject(json).optJSONObject("$id")?.optJSONObject("data")
            objects(data?.optJSONArray("screenshots")).take(8).mapNotNull { s ->
                val url = s.optString("path_full")
                if (url.isBlank()) null
                else Candidate(url, "Captures Steam", s.optString("path_thumbnail").ifBlank { url })
            }
        }

    /** Catalogue de la boutique Nintendo européenne (titres français et anglais). */
    private fun nintendoImages(name: String, slot: String): List<Candidate> {
        val fields = if (slot == UserImages.HERO) listOf("image_url_h2x1_s")
        else listOf("image_url", "image_url_sq_s", "image_url_h2x1_s")
        val urls = listOf("fr", "en").flatMap { lang ->
            val json = text(
                "https://searching.nintendo-europe.com/$lang/select?fq=type%3AGAME&rows=40&wt=json&q=" +
                    URLEncoder.encode(name, "UTF-8")
            ) ?: return@flatMap emptyList<String>()
            objects(JSONObject(json).optJSONObject("response")?.optJSONArray("docs"))
                .mapNotNull { d -> closeness(name, d.optString("title"))?.let { d to it } }
                .sortedBy { it.second }
                .take(12)
                .flatMap { (d, _) -> fields.map { d.optString(it) }.filter { it.isNotBlank() } }
                .map { if (it.startsWith("//")) "https:$it" else it }
        }
        return candidatesOf("Nintendo", urls.distinct())
    }

    /** Catalogue public de GOG (jeux PC et anciens jeux de console réédités). */
    private fun gogImages(name: String, slot: String): List<Candidate> {
        val json = text(
            "https://catalog.gog.com/v1/catalog?limit=30&order=desc%3Ascore&query=like%3A" +
                URLEncoder.encode(name, "UTF-8")
        ) ?: return emptyList()
        val fields = when (slot) {
            UserImages.HERO -> listOf("galaxyBackgroundImage", "coverHorizontal")
            UserImages.LOGO -> listOf("logo")
            else -> listOf("coverVertical", "coverHorizontal")
        }
        val games = objects(JSONObject(json).optJSONArray("products"))
            .mapNotNull { p -> closeness(name, p.optString("title"))?.let { p to it } }
            .sortedBy { it.second }
            .take(10)
        val covers = games.flatMap { (p, _) -> fields.map { p.optString(it) } }
        // Les captures des meilleurs résultats, en taille d'origine
        val shots = if (slot == UserImages.LOGO) emptyList() else games.take(3).flatMap { (p, _) ->
            val list = p.optJSONArray("screenshots")
            (0 until minOf(list?.length() ?: 0, 6)).map { list?.optString(it).orEmpty().replace("_{formatter}", "") }
        }
        return candidatesOf("GOG", (covers + shots).filter { it.startsWith("https://") })
    }

    private fun appleImages(name: String, slot: String): List<Candidate> {
        val json = text(
            "https://itunes.apple.com/search?entity=software&limit=30&country=fr&term=" + URLEncoder.encode(name, "UTF-8")
        ) ?: return emptyList()
        // Seulement les applis dont le nom a un rapport : sinon la liste se remplit d'intrus
        val urls = objects(JSONObject(json).optJSONArray("results"))
            .filter { closeness(name, it.optString("trackName").split(':', '-', '–').first()) != null }
            .take(12)
            .flatMap { r ->
                val icon = listOf(r.optString("artworkUrl512"))
                val shots = listOf("screenshotUrls", "ipadScreenshotUrls").flatMap { field ->
                    val list = r.optJSONArray(field)
                    (0 until minOf(list?.length() ?: 0, 3)).map { list?.optString(it).orEmpty() }
                }
                if (slot == UserImages.HERO) shots else icon + shots.take(2)
            }
        return candidatesOf("Apple", urls.filter { it.isNotBlank() })
    }

    private fun wikiPages(json: String?): List<JSONObject> {
        val pages = json?.let { JSONObject(it).optJSONObject("query")?.optJSONObject("pages") } ?: return emptyList()
        return pages.keys().asSequence().mapNotNull { pages.optJSONObject(it) }.sortedBy { it.optInt("index") }.toList()
    }

    /** L'image principale des articles proches, puis toutes les images du meilleur article. */
    private fun wikiImages(name: String, slot: String): List<Candidate> {
        val suffix = if (slot == UserImages.LOGO) "logo" else "video game"
        val urls = listOf("en", "fr", "de", "es").flatMap { lang ->
            val api = "https://$lang.wikipedia.org/w/api.php?action=query&format=json"
            val pages = wikiPages(
                text(
                    "$api&generator=search&gsrlimit=8&prop=pageimages&piprop=thumbnail&pithumbsize=960&pilicense=any" +
                        "&gsrsearch=" + URLEncoder.encode("$name $suffix", "UTF-8")
                )
            ).filter { closeness(name, it.optString("title")) != null }
            val main = pages.mapNotNull { it.optJSONObject("thumbnail")?.optString("source") }
            val best = pages.minByOrNull { closeness(name, it.optString("title")) ?: 99 }?.optString("title")
            val others = if (best == null) emptyList() else wikiPages(
                text(
                    "$api&generator=images&gimlimit=40&prop=imageinfo&iiprop=url%7Csize%7Cmime&iiurlwidth=960" +
                        "&titles=" + URLEncoder.encode(best, "UTF-8")
                )
            ).mapNotNull { page ->
                val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: return@mapNotNull null
                val file = page.optString("title").lowercase()
                val photo = info.optString("mime") in setOf("image/jpeg", "image/png")
                val big = info.optInt("width") >= 240 && info.optInt("height") >= 200
                val logo = slot != UserImages.LOGO || "logo" in file
                if (photo && big && logo) info.optString("thumburl").ifBlank { info.optString("url") } else null
            }
            main + others
        }
        return candidatesOf("Wikipédia", urls.filter { it.isNotBlank() }.distinct())
    }

    // ------------------------------------------------------------ descriptions (Wikipédia)

    fun description(name: String): String? {
        val clean = Titles.clean(name)
        val url = "https://fr.wikipedia.org/w/api.php?action=query&format=json&generator=search" +
            "&gsrlimit=6&prop=extracts&exintro=1&explaintext=1&exlimit=6&gsrsearch=" +
            URLEncoder.encode("$clean jeu vidéo", "UTF-8")
        val json = text(url) ?: return null
        val pages = JSONObject(json).optJSONObject("query")?.optJSONObject("pages") ?: return null
        val extract = pages.keys().asSequence()
            .mapNotNull { pages.optJSONObject(it) }
            .sortedBy { it.optInt("index") }
            .firstOrNull { closeness(clean, it.optString("title")) == 0 && "jeu" in it.optString("extract").lowercase() }
            ?.optString("extract")
            ?.trim()
        if (extract.isNullOrEmpty()) return null
        if (extract.length <= 600) return extract
        val cut = extract.take(600)
        val end = cut.lastIndexOf(". ")
        return if (end > 200) cut.substring(0, end + 1) else "$cut…"
    }
}
