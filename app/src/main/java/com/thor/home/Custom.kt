package com.thor.home

import android.content.Context
import android.content.res.AssetManager
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// ------------------------------------------------------------------ images choisies par l'utilisateur

/**
 * Images personnelles (tuile, grand écran, logo, fond de thème). Elles sont copiées dans un dossier
 * à part de celui des jaquettes, pour que « Supprimer les jaquettes » ne les efface pas.
 */
object UserImages {
    const val TILE = "tile"
    const val HERO = "hero"
    const val LOGO = "logo"

    private const val MAX_BYTES = 30L * 1024 * 1024
    private lateinit var dir: File
    private lateinit var assets: AssetManager

    // Cache mémoire limité en taille (en Ko)
    private val cache = object : LruCache<String, ImageBitmap>(48 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4 / 1024
    }

    fun init(context: Context) {
        dir = File(context.filesDir, "custom").apply { mkdirs() }
        assets = context.applicationContext.assets
    }

    private fun base(id: String): String =
        id.replace(Regex("[^A-Za-z0-9_-]"), "_").take(60) + "_" + Integer.toHexString(id.hashCode())

    /** Toutes les images enregistrées : "élément.emplacement" -> chemin. */
    fun index(): Map<String, String> =
        dir.listFiles().orEmpty()
            .filter { it.name.endsWith(".img") }
            .sortedBy { it.name }
            .associate { it.name.split('.').take(2).joinToString(".") to it.path }

    fun path(index: Map<String, String>, id: String, slot: String): String? = index["${base(id)}.$slot"]

    /** Copie l'image choisie. Renvoie son chemin, ou null si ce n'est pas une image lisible. */
    fun save(context: Context, uri: Uri, id: String, slot: String): String? = runCatching {
        val prefix = "${base(id)}.$slot."
        val tmp = File(dir, "import.tmp")
        context.contentResolver.openInputStream(uri)!!.use { input ->
            tmp.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    check(total <= MAX_BYTES) { "Image trop lourde" }
                    out.write(buffer, 0, n)
                }
            }
        }
        if (decodeFile(tmp.path, 64) == null) {
            tmp.delete()
            return@runCatching null
        }
        // La date dans le nom force l'affichage à se rafraîchir quand l'image change
        val target = File(dir, "$prefix${System.currentTimeMillis()}.img")
        check(tmp.renameTo(target))
        dir.listFiles().orEmpty()
            .filter { it.name.startsWith(prefix) && it.name != target.name }
            .forEach { it.delete() }
        target.path
    }.getOrNull()

    /** Même chose pour une image téléchargée. */
    fun saveBytes(context: Context, bytes: ByteArray, id: String, slot: String): String? {
        val tmp = File(context.cacheDir, "download.img")
        return try {
            tmp.writeBytes(bytes)
            save(context, Uri.fromFile(tmp), id, slot)
        } finally {
            tmp.delete()
        }
    }

    /** Efface les images d'un élément : toutes, ou seulement un emplacement. */
    fun clear(id: String, slot: String? = null) {
        val prefix = base(id) + "." + (slot?.let { "$it." } ?: "")
        dir.listFiles().orEmpty().filter { it.name.startsWith(prefix) }.forEach { it.delete() }
    }

    private fun decodeFile(path: String, maxSide: Int): ImageBitmap? = runCatching {
        // "asset:…" : image livrée avec l'application
        val source = if (path.startsWith("asset:")) ImageDecoder.createSource(assets, path.removePrefix("asset:"))
        else ImageDecoder.createSource(File(path))
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val side = maxOf(info.size.width, info.size.height)
            if (side > maxSide) {
                val k = maxSide.toFloat() / side
                decoder.setTargetSize(
                    (info.size.width * k).toInt().coerceAtLeast(1),
                    (info.size.height * k).toInt().coerceAtLeast(1),
                )
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }.asImageBitmap()
    }.getOrNull()

    fun load(path: String, maxSide: Int): ImageBitmap? {
        val key = "$path@$maxSide@${File(path).lastModified()}"
        cache.get(key)?.let { return it }
        return decodeFile(path, maxSide)?.also { cache.put(key, it) }
    }
}

@Composable
fun rememberUserImage(path: String?, maxSide: Int): ImageBitmap? {
    val image by produceState<ImageBitmap?>(null, path, maxSide) {
        value = path?.let { withContext(Dispatchers.IO) { UserImages.load(it, maxSide) } }
    }
    return image
}

// ------------------------------------------------------------------ thèmes créés par l'utilisateur

/** Un thème personnel : une image de fond + le style (disposition, couleurs) d'un thème existant. */
data class MyTheme(
    val name: String,
    val base: String,
    val accent: Int?,   // null : la couleur du style choisi
    val image: String?, // chemin de l'image de fond
    val dim: Float,     // assombrissement du fond (0 = image brute)
)

object MyThemes {
    private lateinit var file: File

    private val _list = MutableStateFlow<List<MyTheme>>(emptyList())
    val list: StateFlow<List<MyTheme>> = _list.asStateFlow()

    fun init(context: Context) {
        file = File(context.filesDir, "my_themes.json")
        _list.value = load()
    }

    fun palettes(): List<Palette> = _list.value.map { toPalette(it) }

    fun find(name: String): MyTheme? = _list.value.firstOrNull { it.name == name }

    fun toPalette(t: MyTheme): Palette {
        val base = Themes.builtIn.firstOrNull { it.name == t.base } ?: Themes.builtIn[0]
        val accent = t.accent?.let { Color(it) } ?: base.accent
        // Avec une image derrière, les tuiles deviennent un peu transparentes et le décor est retiré
        val withImage = t.image != null
        return base.copy(
            name = t.name,
            accent = accent,
            panel = if (withImage) base.panel.copy(alpha = 0.78f) else base.panel,
            panelFocus = if (withImage) base.panelFocus.copy(alpha = 0.92f) else base.panelFocus,
            backdrop = if (withImage) Backdrop.NONE else base.backdrop,
            desc = "Mon thème · ${base.name}",
            image = t.image,
            dim = t.dim,
        )
    }

    /** Ajoute ou remplace (`previous` = ancien nom). Renvoie le nom réellement enregistré. */
    fun save(theme: MyTheme, previous: String?): String {
        val others = _list.value.filter { it.name != previous }
        val taken = others.map { it.name }.toSet() + Themes.builtIn.map { it.name } +
            Themes.remote.value.map { it.name } + Wallpapers.themes.map { it.name }
        val wanted = theme.name.trim().take(30).ifEmpty { "Mon thème" }
        var name = wanted
        var n = 2
        while (name in taken) name = "$wanted ${n++}"
        val saved = theme.copy(name = name)
        val index = _list.value.indexOfFirst { it.name == previous }
        _list.value = if (index < 0) others + saved
        else _list.value.toMutableList().also { it[index] = saved }
        store()
        return name
    }

    fun delete(name: String) {
        val gone = find(name) ?: return
        _list.value = _list.value.filter { it.name != name }
        gone.image?.let { img -> if (_list.value.none { it.image == img }) File(img).delete() }
        store()
    }

    private fun store() {
        val arr = JSONArray()
        _list.value.forEach {
            val o = JSONObject().put("name", it.name).put("base", it.base).put("dim", it.dim.toDouble())
            it.accent?.let { a -> o.put("accent", a) }
            it.image?.let { i -> o.put("image", i) }
            arr.put(o)
        }
        runCatching { file.writeText(arr.toString()) }
    }

    private fun load(): List<MyTheme> = runCatching {
        if (!file.exists()) return emptyList()
        val arr = JSONArray(file.readText())
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            MyTheme(
                name = o.getString("name"),
                base = o.getString("base"),
                accent = if (o.has("accent")) o.getInt("accent") else null,
                image = o.optString("image").ifEmpty { null },
                dim = o.optDouble("dim", 0.4).toFloat(),
            )
        }
    }.getOrDefault(emptyList())

    /** Couleurs proposées dans l'éditeur. */
    val accents: List<Int> = listOf(
        0xFF5CE1E6, 0xFF6FB8FF, 0xFFB08CFF, 0xFFFF6FCF, 0xFFFF5A5F,
        0xFFFFA83D, 0xFFFFE156, 0xFF7CFF8A, 0xFFFFFFFF,
    ).map { Color(it).toArgb() }
}
