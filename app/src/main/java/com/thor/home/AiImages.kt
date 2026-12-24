package com.thor.home

import android.graphics.BitmapFactory
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Images créées par une IA à partir d'une description, sans compte. Deux services gratuits :
 * Pollinations (rapide) puis, s'il refuse, AI Horde (ordinateurs prêtés par des bénévoles, plus
 * lent, avec une file d'attente). Seule la description est envoyée. Appels bloquants.
 */
object AiImages {
    private const val HORDE = "https://aihorde.net/api/v2/generate/"
    private const val HORDE_WAIT_MS = 4 * 60_000L

    /** `stopped` permet d'abandonner quand la fenêtre est fermée. */
    fun generate(description: String, status: (String) -> Unit, stopped: () -> Boolean): ByteArray? {
        val prompt = "$description, video game console wallpaper, wide landscape, highly detailed, no text"
        status("L'IA dessine… (jusqu'à une minute)")
        val quick = runCatching {
            val seed = (System.currentTimeMillis() % 1_000_000).toInt()
            image(
                "https://image.pollinations.ai/prompt/" + URLEncoder.encode(prompt, "UTF-8").replace("+", "%20") +
                    "?width=1920&height=1080&nologo=true&safe=true&seed=$seed",
                90_000,
            )
        }.getOrNull()
        if (quick != null || stopped()) return quick

        status("Premier service indisponible, essai d'un autre…")
        val request = JSONObject()
            .put("prompt", prompt)
            .put("nsfw", false)
            .put("censor_nsfw", true)
            .put("r2", true)
            .put("params", JSONObject().put("width", 768).put("height", 448).put("steps", 20).put("n", 1))
        val id = JSONObject(json(HORDE + "async", request.toString())).getString("id")
        val end = System.currentTimeMillis() + HORDE_WAIT_MS
        while (System.currentTimeMillis() < end && !stopped()) {
            Thread.sleep(4_000)
            val check = JSONObject(json(HORDE + "check/$id"))
            if (check.optBoolean("faulted") || !check.optBoolean("is_possible", true)) break
            if (check.optBoolean("done")) {
                val url = JSONObject(json(HORDE + "status/$id")).optJSONArray("generations")
                    ?.optJSONObject(0)?.optString("img")
                return if (url.isNullOrBlank()) null else image(url, 60_000)
            }
            status("Dans la file d'attente (place ${check.optInt("queue_position")}, environ ${check.optInt("wait_time")} s)")
        }
        return null
    }

    private fun json(url: String, body: String? = null): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.setRequestProperty("apikey", "0000000000") // accès anonyme prévu par le service
        c.setRequestProperty("Client-Agent", "ThorHome:7:github.com")
        try {
            if (body != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun image(url: String, timeout: Int): ByteArray? {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = timeout
        c.setRequestProperty("User-Agent", "ThorHome/7 (launcher Android)")
        try {
            if (c.responseCode != 200) return null
            val bytes = c.inputStream.use { it.readBytes() }
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            return if (o.outWidth > 0) bytes else null
        } finally {
            c.disconnect()
        }
    }
}
