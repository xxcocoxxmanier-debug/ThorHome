package com.thor.home

import java.text.Normalizer

/** Comparaison de titres de jeux écrits de façons différentes. */
object Titles {
    private val romans = mapOf(
        "ii" to "2", "iii" to "3", "iv" to "4", "vi" to "6", "vii" to "7", "viii" to "8",
        "ix" to "9", "xi" to "11", "xii" to "12", "xiii" to "13",
    )

    // Mots ignorés : « & » est écrit « _ » par Libretro, et « Version » varie d'une base à l'autre
    private val ignored = setOf("the", "and", "version")

    // Les Pokémon sont rangés sous leur nom anglais : on traduit les noms français
    private val pokemon = mapOf(
        "soleil" to "sun", "lune" to "moon", "noir" to "black", "noire" to "black", "blanc" to "white",
        "blanche" to "white", "rubis" to "ruby", "saphir" to "sapphire", "emeraude" to "emerald",
        "diamant" to "diamond", "perle" to "pearl", "platine" to "platinum", "argent" to "silver",
        "or" to "gold", "jaune" to "yellow", "rouge" to "red", "bleu" to "blue", "bleue" to "blue",
        "feu" to "fire", "vert" to "green", "feuille" to "leaf", "donjon" to "dungeon", "mystere" to "mystery",
    )

    /** Mots d'un titre, sans accents, ponctuation, région ni article : « VII » et « 7 » sont égaux. */
    fun words(title: String): List<String> {
        val words = Normalizer.normalize(title, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase()
            .replace(Regex("\\(.*?\\)|\\[.*?\\]"), " ")
            .replace("'", "")
            .split(Regex("[^a-z0-9]+"))
            .filter { it.isNotEmpty() && it !in ignored }
            .map { romans[it] ?: it }
        return if ("pokemon" in words) words.map { pokemon[it] ?: it } else words
    }

    /** 0 = identique, plus grand = plus loin, null = sans rapport. */
    fun closeness(query: String, title: String): Int? {
        val q = words(query).toSet()
        val t = words(title).toSet()
        if (q.isEmpty() || t.isEmpty()) return null
        // « MarioKart » et « Mario Kart » sont le même titre
        if (q == t || words(query).joinToString("") == words(title).joinToString("")) return 0
        // Un numéro demandé doit être présent : « Mario Kart 7 » n'est pas « Mario Kart 8 »
        if (q.any { w -> w.all { it.isDigit() } && w !in t }) return null
        val common = q.count { it in t }
        if (common == q.size) return 1 + (t.size - common)
        return if (q.size >= 3 && common * 3 >= q.size * 2) 20 + (q.size - common) + (t.size - common) else null
    }

    /** Retire d'un nom de fichier ce qui n'est pas le titre (numéro de liste, région, version…). */
    fun clean(name: String): String =
        name.replace('_', ' ')
            .replace(Regex("\\(.*?\\)|\\[.*?\\]"), " ")
            .replace(Regex("(?i)\\.(3ds|cia|cci|cxi|iso|zip|7z|nds|gba)$"), "")
            .replace(Regex("^\\s*(\\d{4}|3DS\\d+)\\s*-\\s*"), "")
            .replace(Regex("(?i)\\b(v\\d+(\\.\\d+)*|rev ?\\d+|decrypted|trimmed|region free|multi ?\\d*)\\b"), " ")
            .replace(Regex("\\b(EUR|USA|JPN|JAP|FRA|ENG|CIA|3DS CIA)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '-', '.')
            .ifEmpty { name }
}
