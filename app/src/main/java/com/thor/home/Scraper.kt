package com.thor.home

import android.graphics.BitmapFactory
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer

/** Identifiants ScreenScraper : développeur (obligatoires) + compte utilisateur (facultatif). */
data class ScraperCreds(
    val devId: String = "",
    val devPassword: String = "",
    val userId: String = "",
    val userPassword: String = "",
) {
    val hasDev: Boolean get() = devId.isNotBlank() && devPassword.isNotBlank()
}

data class ScrapeState(
    val running: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val found: Int = 0,
    val message: String = "",
)

/** Erreur qui doit arrêter tout le scraping (identifiants refusés, quota dépassé…). */
class ScraperFatal(message: String) : Exception(message)

/**
 * Client minimal de l'API ScreenScraper (https://www.screenscraper.fr).
 *
 * Pour chaque jeu : recherche par nom (jeuRecherche.php), choix d'un résultat dont le nom
 * correspond vraiment (on préfère ne pas mettre de jaquette plutôt qu'une mauvaise),
 * puis téléchargement de la meilleure image disponible.
 *
 * Les appels sont bloquants : à lancer hors du thread principal.
 */
object Scraper {
    private const val BASE = "https://api.screenscraper.fr/api2/"
    private const val SOFTNAME = "ThorHome"

    // Préférence de région (fr d'abord) et de type d'image
    private val regionOrder = listOf("fr", "eu", "wor", "us", "ss", "jp")
    private val mediaOrder = listOf("box-2D", "mixrbv2", "mixrbv1", "wheel", "ss")

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun authQuery(c: ScraperCreds): String = buildString {
        append("devid=").append(enc(c.devId))
        append("&devpassword=").append(enc(c.devPassword))
        append("&softname=").append(SOFTNAME)
        append("&output=json")
        if (c.userId.isNotBlank()) {
            append("&ssid=").append(enc(c.userId))
            append("&sspassword=").append(enc(c.userPassword))
        }
    }

    /**
     * GET : renvoie le corps de la réponse, ou null si le jeu n'existe pas.
     * Lève ScraperFatal pour les erreurs qui rendent la suite inutile.
     */
    private fun get(url: String): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 25_000
        c.setRequestProperty("User-Agent", "ThorHome/1.0")
        try {
            val code = c.responseCode
            if (code == 200) {
                val body = c.inputStream.bufferedReader().use { it.readText() }
                if (body.trimStart().startsWith("{")) return body
                // L'API répond parfois en texte brut, même avec un code 200
                if (body.contains("non trouv", ignoreCase = true)) return null
                throw ScraperFatal(body.trim().take(120).ifBlank { "Réponse inattendue du serveur" })
            }
            when (code) {
                404 -> return null
                401, 403 -> throw ScraperFatal("Identifiants refusés par ScreenScraper ($code)")
                423, 429, 430, 431 -> throw ScraperFatal("Limite ScreenScraper atteinte ($code), réessaie plus tard")
                else -> throw IOException("HTTP $code")
            }
        } finally {
            c.disconnect()
        }
    }

    /** Nom simplifié pour comparer : sans accents, sans (parenthèses), sans ponctuation. */
    private fun norm(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase()
            .replace(Regex("\\(.*?\\)|\\[.*?\\]"), "")
            .replace(Regex("[^a-z0-9]+"), "")

    private fun gamesFrom(json: String): List<JSONObject> {
        val resp = JSONObject(json).optJSONObject("response") ?: return emptyList()
        resp.optJSONArray("jeux")?.let { arr ->
            return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.filter { it.has("id") }
        }
        return resp.optJSONObject("jeu")?.let { listOf(it) } ?: emptyList()
    }

    private fun namesOf(g: JSONObject): List<String> {
        val a = g.optJSONArray("noms") ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("text") }.filter { it.isNotBlank() }
    }

    /** Meilleure image du jeu (URL), selon le type puis la région. */
    private fun pickMedia(g: JSONObject): String? {
        val a = g.optJSONArray("medias") ?: return null
        val medias = (0 until a.length()).mapNotNull { a.optJSONObject(it) }
        for (type in mediaOrder) {
            val ofType = medias.filter { it.optString("type") == type && it.optString("url").isNotBlank() }
            if (ofType.isEmpty()) continue
            val best = regionOrder.firstNotNullOfOrNull { r -> ofType.firstOrNull { it.optString("region") == r } }
                ?: ofType.first()
            return best.getString("url")
        }
        return null
    }

    private fun bestMatch(name: String, games: List<JSONObject>): JSONObject? {
        val target = norm(name)
        if (target.isEmpty()) return null

        // 1) nom identique (en préférant un résultat qui a une image)
        val exact = games.filter { g -> namesOf(g).any { norm(it) == target } }
        if (exact.isNotEmpty()) return exact.firstOrNull { pickMedia(it) != null } ?: exact.first()

        // 2) à défaut, un nom qui commence par le nôtre (ex. "Minecraft" -> "Minecraft: Pocket Edition")
        if (target.length < 5) return null
        return games
            .mapNotNull { g ->
                namesOf(g).map { norm(it) }.filter { it.startsWith(target) }.minByOrNull { it.length }
                    ?.let { g to it.length }
            }
            .minByOrNull { it.second }
            ?.first
    }

    private fun download(url: String): ByteArray? {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "ThorHome/1.0")
        try {
            if (c.responseCode != 200) return null
            val bytes = c.inputStream.use { it.readBytes() }
            // Vérifie que c'est bien une image (et pas un message d'erreur en texte)
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            return if (opts.outWidth > 0 && opts.outHeight > 0) bytes else null
        } finally {
            c.disconnect()
        }
    }

    /** Images proposées pour un emplacement (tuile, grand écran ou logo), sans les télécharger. */
    fun candidates(name: String, creds: ScraperCreds, slot: String): List<String> {
        val q = authQuery(creds)
        val search = get("${BASE}jeuRecherche.php?$q&recherche=${enc(name)}") ?: return emptyList()
        val game = bestMatch(name, gamesFrom(search)) ?: return emptyList()
        val types = when (slot) {
            UserImages.HERO -> listOf("fanart", "ss", "sstitle")
            UserImages.LOGO -> listOf("wheel-hd", "wheel")
            else -> listOf("box-2D", "box-3D", "mixrbv2", "mixrbv1")
        }
        fun urls(g: JSONObject): List<String> {
            val a = g.optJSONArray("medias") ?: return emptyList()
            val medias = (0 until a.length()).mapNotNull { a.optJSONObject(it) }
            return types.flatMap { type ->
                medias.filter { it.optString("type") == type && it.optString("url").isNotBlank() }
                    .sortedBy { m -> regionOrder.indexOf(m.optString("region")).let { if (it < 0) 99 else it } }
                    .take(2)
                    .map { it.optString("url") }
            }.take(6) // chaque vignette compte dans le quota du compte
        }
        val found = urls(game)
        if (found.isNotEmpty()) return found
        val info = get("${BASE}jeuInfos.php?$q&gameid=${enc(game.optString("id"))}") ?: return emptyList()
        return gamesFrom(info).firstOrNull()?.let { urls(it) } ?: emptyList()
    }

    /** Cherche et télécharge la jaquette d'un jeu. Renvoie les octets, ou null si rien de fiable. */
    fun fetchCover(name: String, creds: ScraperCreds): ByteArray? {
        val q = authQuery(creds)
        val search = get("${BASE}jeuRecherche.php?$q&recherche=${enc(name)}") ?: return null
        val game = bestMatch(name, gamesFrom(search)) ?: return null

        var url = pickMedia(game)
        if (url == null) {
            // Les résultats de recherche n'embarquent pas toujours les images : on demande la fiche complète
            val info = get("${BASE}jeuInfos.php?$q&gameid=${enc(game.optString("id"))}")
            url = info?.let { gamesFrom(it).firstOrNull() }?.let { pickMedia(it) }
        }
        return url?.let { download(it) }
    }
}
