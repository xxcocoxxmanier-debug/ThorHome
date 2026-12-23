package com.thor.home

import java.io.File

/**
 * Jaquettes déjà présentes sur la console : à côté des ROMs (`covers/`, `images/`, `media/covers/`…)
 * ou dans le dossier d'ES-DE (`ES-DE/downloaded_media/<console>/covers/`). L'image doit porter
 * le même nom que la ROM. Chaque dossier n'est lu qu'une fois.
 */
class LocalCovers(private val storageRoots: List<File>) {
    private val cache = HashMap<String, Map<String, File>>()

    fun find(romPath: String, system: RomSystem?): File? {
        val rom = File(romPath)
        val dir = rom.parentFile ?: return null
        val base = rom.nameWithoutExtension.lowercase()

        val dirs = ArrayList<File>()
        for (sub in LOCAL_DIRS) dirs.add(File(dir, sub))
        val names = (listOf(dir.name) + system?.folders.orEmpty()).distinct()
        for (root in storageRoots) {
            for (n in names) dirs.add(File(root, "ES-DE/downloaded_media/$n/covers"))
        }
        // Une image posée juste à côté de la ROM est aussi acceptée
        dirs.add(dir)

        for (d in dirs) {
            val images = imagesIn(d)
            for (suffix in SUFFIXES) images[base + suffix]?.let { return it }
        }
        return null
    }

    /** Images d'un dossier, indexées par nom sans extension (en minuscules). */
    private fun imagesIn(dir: File): Map<String, File> = cache.getOrPut(dir.path) {
        dir.listFiles().orEmpty()
            .filter { it.isFile && it.extension.lowercase() in EXTS && it.length() in 1..MAX_BYTES }
            .associateBy { it.nameWithoutExtension.lowercase() }
    }

    private companion object {
        val LOCAL_DIRS = listOf("covers", "media/covers", "boxart", "media/box2dfront", "images", "downloaded_images")
        val SUFFIXES = listOf("", "-thumb", "-image")
        val EXTS = setOf("png", "jpg", "jpeg", "webp")
        const val MAX_BYTES = 8L * 1024 * 1024
    }
}
