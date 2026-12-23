package com.thor.home

import android.graphics.BitmapFactory
import android.net.Uri
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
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
class Candidate(val url: String, val source: String)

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
 *  - Wikipédia : descriptions en français, sans compte.
 */
object Online {
    private const val LIBRETRO = "https://thumbnails.libretro.com/"
    private const val SGDB = "https://www.steamgriddb.com/api/v2/"
    private const val MAX_IMAGE = 12 * 1024 * 1024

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

    // Liste des fichiers d'une console, téléchargée une seule fois par session
    private val indexes = ConcurrentHashMap<String, List<String>>()

    private fun filesOf(folder: String): List<String> = indexes[folder] ?: run {
        val html = text(LIBRETRO + Uri.encode(folder) + "/Named_Boxarts/") ?: return emptyList()
        Regex("href=\"([^\"?/]+\\.png)\"").findAll(html)
            .map { Uri.decode(it.groupValues[1]) }
            .toList()
            .also { if (it.isNotEmpty()) indexes[folder] = it }
    }

    /** Plusieurs propositions gratuites pour un emplacement : l'utilisateur choisit. */
    fun candidates(system: String?, name: String, slot: String, sgdbKey: String): List<Candidate> {
        val out = ArrayList<Candidate>()
        val target = norm(name)
        if (target.isEmpty()) return out

        // Libretro : consoles rétro
        runCatching {
            val folder = libretroSystems[system] ?: return@runCatching
            val base = LIBRETRO + Uri.encode(folder) + "/"
            val dirs = when (slot) {
                UserImages.HERO -> listOf("Named_Snaps", "Named_Titles")
                UserImages.LOGO -> listOf("Named_Logos")
                else -> listOf("Named_Boxarts")
            }
            val matches = filesOf(folder)
                .filter { val n = norm(it.removeSuffix(".png")); n == target || (target.length > 3 && target in n) }
                .sortedBy { norm(it.removeSuffix(".png")).length }
                .take(if (slot == UserImages.HERO) 4 else 8)
            for (f in matches) for (d in dirs) out.add(Candidate(base + d + "/" + Uri.encode(f), "Libretro"))
        }

        // SteamGridDB, si l'utilisateur a saisi sa clé
        if (sgdbKey.isNotBlank()) runCatching {
            val json = text(SGDB + "search/autocomplete/" + Uri.encode(name), sgdbKey) ?: return@runCatching
            val id = JSONObject(json).optJSONArray("data")?.optJSONObject(0)?.optLong("id") ?: return@runCatching
            val path = when (slot) {
                UserImages.HERO -> "heroes/game/$id"
                UserImages.LOGO -> "logos/game/$id"
                else -> "grids/game/$id"
            }
            val data = JSONObject(text(SGDB + path, sgdbKey) ?: return@runCatching).optJSONArray("data")
                ?: return@runCatching
            for (i in 0 until minOf(data.length(), 6)) {
                data.optJSONObject(i)?.optString("url")?.takeIf { it.isNotBlank() }
                    ?.let { out.add(Candidate(it, "SteamGridDB")) }
            }
        }

        // Apple (jeux et applis mobiles, sans compte)
        if (slot != UserImages.LOGO) runCatching {
            val json = text(
                "https://itunes.apple.com/search?entity=software&limit=5&country=fr&term=" +
                    URLEncoder.encode(name, "UTF-8")
            ) ?: return@runCatching
            val results = JSONObject(json).optJSONArray("results") ?: return@runCatching
            for (i in 0 until results.length()) {
                val r = results.optJSONObject(i) ?: continue
                if (slot == UserImages.HERO) {
                    r.optJSONArray("screenshotUrls")?.optString(0)?.takeIf { it.isNotBlank() }
                        ?.let { out.add(Candidate(it, "Apple")) }
                } else {
                    r.optString("artworkUrl512").takeIf { it.isNotBlank() }?.let { out.add(Candidate(it, "Apple")) }
                }
            }
        }

        // Wikipédia : image principale des articles (affiches, boîtes, logos)
        runCatching {
            val suffix = if (slot == UserImages.LOGO) "logo" else "video game"
            val json = text(
                "https://en.wikipedia.org/w/api.php?action=query&format=json&generator=search&gsrlimit=5" +
                    "&prop=pageimages&piprop=thumbnail&pithumbsize=800&pilicense=any&gsrsearch=" +
                    URLEncoder.encode("$name $suffix", "UTF-8")
            ) ?: return@runCatching
            val pages = JSONObject(json).optJSONObject("query")?.optJSONObject("pages") ?: return@runCatching
            pages.keys().asSequence().mapNotNull { pages.optJSONObject(it) }
                .sortedBy { it.optInt("index") }
                .mapNotNull { it.optJSONObject("thumbnail")?.optString("source") }
                .forEach { out.add(Candidate(it, "Wikipédia")) }
        }
        return out.distinctBy { it.url }.take(24)
    }

    private fun norm(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase()
            .replace(Regex("\\(.*?\\)|\\[.*?\\]"), "")
            .replace("&", "and")
            // "Legend of Zelda, The" (nom des fichiers) et "The Legend of Zelda" sont le même titre
            .replace(Regex("\\bthe\\b"), "")
            .replace(Regex("[^a-z0-9]+"), "")

    private fun open(url: String, key: String? = null): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "ThorHome/6.1 (launcher Android)")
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

    fun download(url: String): ByteArray? = image(url)

    private fun image(url: String): ByteArray? {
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

    // ------------------------------------------------------------ libretro-thumbnails

    fun libretro(system: String?, name: String): Found {
        val folder = libretroSystems[system] ?: return Found()
        val base = LIBRETRO + Uri.encode(folder) + "/"
        val files = indexes[folder] ?: run {
            val html = text(base + "Named_Boxarts/") ?: return Found()
            Regex("href=\"([^\"?/]+\\.png)\"").findAll(html)
                .map { Uri.decode(it.groupValues[1]) }
                .toList()
                .also { if (it.isNotEmpty()) indexes[folder] = it }
        }
        val target = norm(name)
        if (target.isEmpty()) return Found()
        fun score(f: String): Int {
            val region = listOf("(France", "(Europe", "(World", "(USA").indexOfFirst { it in f }
            val demo = if ("(Demo" in f || "(Beta" in f || "(Proto" in f) 100 else 0
            return (if (region < 0) 10 else region) + demo
        }
        val match = files.filter { norm(it.removeSuffix(".png")) == target }.minByOrNull { score(it) }
            ?: return Found()
        val file = Uri.encode(match)
        return Found(
            cover = image(base + "Named_Boxarts/" + file),
            hero = image(base + "Named_Snaps/" + file),
            logo = image(base + "Named_Logos/" + file),
        )
    }

    // ------------------------------------------------------------ SteamGridDB

    private fun firstImage(path: String, key: String): ByteArray? {
        val json = text(SGDB + path, key) ?: return null
        val url = JSONObject(json).optJSONArray("data")?.optJSONObject(0)?.optString("url")
        return if (url.isNullOrBlank()) null else image(url)
    }

    fun steamGrid(name: String, key: String): Found {
        if (key.isBlank()) return Found()
        val json = text(SGDB + "search/autocomplete/" + Uri.encode(name), key) ?: return Found()
        val games = JSONObject(json).optJSONArray("data") ?: return Found()
        val target = norm(name)
        // Seulement un nom qui correspond vraiment : mieux vaut rien qu'une mauvaise image
        val game = (0 until games.length()).mapNotNull { games.optJSONObject(it) }
            .firstOrNull { norm(it.optString("name")) == target } ?: return Found()
        val id = game.optLong("id")
        return Found(
            cover = firstImage("grids/game/$id?dimensions=600x900", key),
            hero = firstImage("heroes/game/$id", key),
            logo = firstImage("logos/game/$id", key),
        )
    }

    // ------------------------------------------------------------ descriptions (Wikipédia)

    fun description(name: String): String? {
        val target = norm(name)
        if (target.isEmpty()) return null
        val url = "https://fr.wikipedia.org/w/api.php?action=query&format=json&generator=search" +
            "&gsrlimit=6&prop=extracts&exintro=1&explaintext=1&exlimit=6&gsrsearch=" +
            URLEncoder.encode("$name jeu vidéo", "UTF-8")
        val json = text(url) ?: return null
        val pages = JSONObject(json).optJSONObject("query")?.optJSONObject("pages") ?: return null
        val extract = pages.keys().asSequence()
            .mapNotNull { pages.optJSONObject(it) }
            .sortedBy { it.optInt("index") }
            .firstOrNull { page ->
                val title = norm(page.optString("title"))
                val body = page.optString("extract")
                title == target && ("jeu" in body.lowercase())
            }
            ?.optString("extract")
            ?.trim()
        if (extract.isNullOrEmpty()) return null
        if (extract.length <= 600) return extract
        val cut = extract.take(600)
        val end = cut.lastIndexOf(". ")
        return if (end > 200) cut.substring(0, end + 1) else "$cut…"
    }
}
