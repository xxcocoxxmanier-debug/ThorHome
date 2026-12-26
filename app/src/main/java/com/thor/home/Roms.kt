package com.thor.home

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Une ROM trouvée dans le dossier choisi. `uri` est l'adresse Android (SAF) du fichier. */
data class RomItem(val id: String, val name: String, val uri: String, val system: String)

/** Une console : nom des dossiers qui la désignent et extensions de fichiers acceptées. */
class RomSystem(
    val key: String,
    val label: String,
    val short: String,
    val folders: List<String>,
    val exts: List<String>,
)

object RomSystems {
    val all: List<RomSystem> = listOf(
        RomSystem("nes", "NES", "NES", listOf("nes", "famicom", "fc"), listOf("nes", "unf", "unif", "zip", "7z")),
        RomSystem("snes", "Super Nintendo", "SNES", listOf("snes", "sfc", "superfamicom", "snesna"), listOf("sfc", "smc", "fig", "swc", "zip", "7z")),
        RomSystem("n64", "Nintendo 64", "N64", listOf("n64"), listOf("n64", "z64", "v64", "zip", "7z")),
        RomSystem("gb", "Game Boy", "GB", listOf("gb", "gameboy"), listOf("gb", "zip", "7z")),
        RomSystem("gbc", "Game Boy Color", "GBC", listOf("gbc"), listOf("gbc", "zip", "7z")),
        RomSystem("gba", "Game Boy Advance", "GBA", listOf("gba"), listOf("gba", "zip", "7z")),
        RomSystem("nds", "Nintendo DS", "DS", listOf("nds", "ds"), listOf("nds", "dsi")),
        RomSystem("n3ds", "Nintendo 3DS", "3DS", listOf("3ds", "n3ds"), listOf("3ds", "cci", "cxi", "cia")),
        RomSystem("gc", "GameCube", "GC", listOf("gc", "gamecube", "ngc"), listOf("iso", "gcm", "rvz", "gcz", "ciso")),
        RomSystem("wii", "Wii", "WII", listOf("wii"), listOf("iso", "wbfs", "rvz", "wad", "gcz", "ciso")),
        RomSystem("wiiu", "Wii U", "WIIU", listOf("wiiu"), listOf("wua", "wud", "wux", "rpx", "wup")),
        RomSystem("switch", "Switch", "NSW", listOf("switch", "nsw"), listOf("nsp", "xci", "nca")),
        RomSystem("ps1", "PlayStation", "PS1", listOf("psx", "ps1", "psone", "playstation"), listOf("cue", "chd", "pbp", "iso", "m3u")),
        RomSystem("ps2", "PlayStation 2", "PS2", listOf("ps2"), listOf("iso", "chd", "cso", "gz")),
        RomSystem("ps3", "PlayStation 3", "PS3", listOf("ps3"), listOf("iso")),
        RomSystem("psp", "PSP", "PSP", listOf("psp"), listOf("iso", "cso", "pbp", "chd")),
        RomSystem("vita", "PS Vita", "VITA", listOf("psvita", "vita"), listOf("vpk")),
        RomSystem("dc", "Dreamcast", "DC", listOf("dreamcast", "dc"), listOf("gdi", "cdi", "chd", "cue")),
        RomSystem("saturn", "Saturn", "SAT", listOf("saturn"), listOf("cue", "chd", "iso")),
        RomSystem("md", "Mega Drive", "MD", listOf("megadrive", "genesis", "md", "segagenesis"), listOf("md", "gen", "smd", "bin", "zip", "7z")),
        RomSystem("sms", "Master System", "SMS", listOf("mastersystem", "sms"), listOf("sms", "zip", "7z")),
        RomSystem("gg", "Game Gear", "GG", listOf("gamegear", "gg"), listOf("gg", "zip", "7z")),
        RomSystem("pce", "PC Engine", "PCE", listOf("pcengine", "tg16", "pce"), listOf("pce", "sgx", "zip", "7z")),
        RomSystem("a2600", "Atari 2600", "2600", listOf("atari2600"), listOf("a26", "bin", "zip", "7z")),
        RomSystem("arcade", "Arcade", "ARC", listOf("arcade", "mame", "fbneo", "fba", "neogeo", "cps1", "cps2", "cps3"), listOf("zip", "7z")),
    )

    val byKey: Map<String, RomSystem> = all.associateBy { it.key }

    private val byFolder: Map<String, RomSystem> = buildMap {
        for (s in all) for (f in s.folders) put(f, s)
    }

    // Extensions partagées entre consoles : on ne peut s'y fier que grâce au nom du dossier
    private val generic = setOf("zip", "7z", "iso", "chd", "cue", "bin", "gz", "cso", "pbp", "m3u", "img", "rvz", "gcz", "ciso")

    // Extensions qui ne correspondent qu'à une seule console (ex. .gba)
    private val uniqueExt: Map<String, RomSystem> = run {
        val byExt = all.flatMap { s -> s.exts.map { it to s } }.groupBy({ it.first }, { it.second })
        byExt.filter { (ext, list) -> list.size == 1 && ext !in generic }.mapValues { it.value.first() }
    }

    /**
     * Devine la console d'un fichier : d'abord par le nom d'un dossier parent (ex. "psp/"),
     * sinon par une extension sans ambiguïté. Renvoie null si le fichier n'est pas une ROM.
     */
    /** Console désignée par un nom de dossier ("psp", "gba"…), null si inconnu. */
    fun ofFolder(name: String): RomSystem? = byFolder[name.lowercase()]

    fun detect(path: List<String>, fileName: String): RomSystem? {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty()) return null
        for (seg in path.asReversed()) {
            val s = byFolder[seg.lowercase()] ?: continue
            return if (ext in s.exts) s else null
        }
        return uniqueExt[ext]
    }
}

object RomNames {
    private val tags = Regex("\\s*[\\(\\[][^\\)\\]]*[\\)\\]]")
    private val spaces = Regex("\\s+")

    /** "Super_Mario_Land (USA) (Rev 1).gb" -> "Super Mario Land" */
    fun clean(fileName: String): String {
        val base = fileName.substringBeforeLast('.')
        return base.replace('_', ' ').replace(tags, "").replace(spaces, " ").trim().ifEmpty { base }
    }
}

/** Parcourt le dossier de ROMs choisi (via le sélecteur Android), une requête par dossier. */
object RomScanner {
    private val skipDirs = setOf(
        "media", "images", "covers", "snaps", "screenshots", "manuals", "gamelists", "downloaded_media",
        "videos", "marquees", "miximages", "3dboxes", "fanart", "bios", "saves", "states", "savestates",
        "cheats", "config", "thumbnails",
    )
    private const val MAX_DEPTH = 4
    private const val MAX_ROMS = 6000

    /** Bloquant : à appeler hors du thread principal. */
    fun scan(ctx: Context, tree: Uri, onProgress: (Int) -> Unit): List<RomItem> {
        val out = ArrayList<RomItem>()
        val rootId = DocumentsContract.getTreeDocumentId(tree)
        // Si le dossier choisi est lui-même celui d'une console (ex. ".../psp"), son nom compte
        val rootName = rootId.substringAfterLast(':').substringAfterLast('/')
        val rootPath = if (rootName.isBlank()) emptyList() else listOf(rootName)
        walk(ctx, tree, rootId, rootPath, 0, out, onProgress)
        return uniqueIds(out)
    }

    /** Un dossier choisi pour une console précise : tous ses fichiers compatibles, sous-dossiers compris. */
    fun scanFolder(ctx: Context, tree: Uri, system: String?, onProgress: (Int) -> Unit): List<RomItem> {
        if (system == null) return scan(ctx, tree, onProgress)
        val out = ArrayList<RomItem>()
        walk(ctx, tree, DocumentsContract.getTreeDocumentId(tree), emptyList(), 0, out, onProgress, RomSystems.byKey[system])
        return uniqueIds(out)
    }

    /** Les identifiants servent de clés dans les listes : ils doivent être uniques (collisions de hash). */
    private fun uniqueIds(list: List<RomItem>): List<RomItem> {
        val seen = HashSet<String>()
        return groupDiscs(list).map { r ->
            var id = r.id
            while (!seen.add(id)) id += "x"
            if (id == r.id) r else r.copy(id = id)
        }
    }

    private val discTag = Regex("[\\(\\[]\\s*(?:disc|disk|cd)\\s*([0-9]+)[^\\)\\]]*[\\)\\]]", RegexOption.IGNORE_CASE)

    /**
     * Jeux en plusieurs disques : si une liste .m3u existe, elle seule est affichée ; sinon chaque
     * disque est gardé, avec son numéro dans le nom pour les distinguer.
     */
    private fun groupDiscs(list: List<RomItem>): List<RomItem> {
        fun path(r: RomItem) = Uri.decode(r.uri)
        fun key(r: RomItem) = "${r.system}|${path(r).substringBeforeLast('/')}|${r.name.lowercase()}"
        val playlists = list.filter { path(it).endsWith(".m3u", ignoreCase = true) }.map { key(it) }.toSet()
        return list.mapNotNull { r ->
            val p = path(r)
            val isList = p.endsWith(".m3u", ignoreCase = true)
            val disc = discTag.find(p.substringAfterLast('/'))?.groupValues?.get(1)
            when {
                isList -> r
                disc != null && key(r) in playlists -> null
                disc != null -> r.copy(name = "${r.name} (disque $disc)")
                else -> r
            }
        }
    }

    // ---- Recherche dans tout le stockage (nécessite « Accès à tous les fichiers »)

    // Dossiers à la racine du stockage qui ne contiennent pas de ROMs (et sont lourds ou interdits)
    private val rootSkip = setOf(
        "android", "dcim", "pictures", "music", "movies", "podcasts", "alarms", "notifications",
        "ringtones", "lost.dir", "recordings", "audiobooks",
    )
    private const val FILE_DEPTH = 6
    private const val MAX_DIRS = 30_000

    /** Racines à fouiller : la mémoire interne et chaque carte SD / disque USB monté. */
    fun storageRoots(): List<File> {
        val roots = ArrayList<File>()
        roots.add(Environment.getExternalStorageDirectory())
        File("/storage").listFiles()?.forEach {
            if (it.isDirectory && it.name != "emulated" && it.name != "self" && it.canRead()) roots.add(it)
        }
        return roots
    }

    /** Bloquant : à appeler hors du thread principal. */
    fun scanFiles(roots: List<File>, onProgress: (Int) -> Unit): List<RomItem> {
        val out = ArrayList<RomItem>()
        val dirCount = IntArray(1)
        for (root in roots) walkFiles(root, emptyList(), 0, out, dirCount, onProgress)
        return uniqueIds(out)
    }

    private fun walkFiles(
        dir: File,
        path: List<String>,
        depth: Int,
        out: MutableList<RomItem>,
        dirCount: IntArray,
        onProgress: (Int) -> Unit,
    ) {
        if (depth > FILE_DEPTH || out.size >= MAX_ROMS || dirCount[0] >= MAX_DIRS) return
        dirCount[0]++
        val children = dir.listFiles() ?: return
        val subdirs = ArrayList<File>()
        for (f in children) {
            val name = f.name
            if (name.startsWith(".")) continue
            if (f.isDirectory) {
                val low = name.lowercase()
                if (low in skipDirs || (depth == 0 && low in rootSkip)) continue
                subdirs.add(f)
            } else {
                val sys = RomSystems.detect(path, name) ?: continue
                val uri = Uri.fromFile(f).toString()
                out.add(RomItem(uri.hashCode().toUInt().toString(16), RomNames.clean(name), uri, sys.key))
                if (out.size % 25 == 0) onProgress(out.size)
            }
        }
        for (d in subdirs) walkFiles(d, path + d.name, depth + 1, out, dirCount, onProgress)
    }

    private fun walk(
        ctx: Context,
        tree: Uri,
        docId: String,
        path: List<String>,
        depth: Int,
        out: MutableList<RomItem>,
        onProgress: (Int) -> Unit,
        forced: RomSystem? = null,
    ) {
        if (depth > MAX_DEPTH || out.size >= MAX_ROMS) return
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        val dirs = ArrayList<Pair<String, String>>()
        ctx.contentResolver.query(children, projection, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: continue
                val mime = c.getString(2).orEmpty()
                if (name.startsWith(".")) continue
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    if (name.lowercase() !in skipDirs) dirs.add(id to name)
                } else {
                    val sys = if (forced == null) RomSystems.detect(path, name) ?: continue
                    else forced.takeIf { name.substringAfterLast('.', "").lowercase() in it.exts } ?: continue
                    val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id).toString()
                    out.add(RomItem(uri.hashCode().toUInt().toString(16), RomNames.clean(name), uri, sys.key))
                    if (out.size % 25 == 0) onProgress(out.size)
                }
            }
        }
        for ((id, name) in dirs) walk(ctx, tree, id, path + name, depth + 1, out, onProgress, forced)
    }
}

/** Jaquette d'un jeu : déjà en mémoire pour les apps, chargée à la demande pour les ROMs. */
@Composable
fun AppItem.rememberCover(): ImageBitmap? {
    val eager = cover
    val key = coverKey
    return when {
        eager != null -> eager
        key == null -> null
        else -> produceState<ImageBitmap?>(null, key) {
            value = withContext(Dispatchers.IO) { HomeState.loadRomCover(key) }
        }.value
    }
}

/** Image à afficher : la jaquette si on en a une, sinon l'icône. */
@Composable
fun AppItem.rememberArt(): ImageBitmap = tile ?: rememberCover() ?: icon

/** Vignette (barre du haut, récents) : la jaquette pour une ROM, l'icône pour une appli. */
@Composable
fun AppItem.rememberThumb(): ImageBitmap =
    if (pkg.startsWith("rom:")) rememberArt() else tile ?: icon
