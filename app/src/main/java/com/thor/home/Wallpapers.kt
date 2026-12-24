package com.thor.home

import androidx.compose.ui.graphics.Color

/** Fonds d'écran livrés avec l'application (images originales), proposés comme thèmes. */
object Wallpapers {
    private fun wall(
        name: String, file: String, base: Long, accent: Long, desc: String,
        light: Boolean = false, dim: Float = 0.15f,
    ): Palette {
        val panel = if (light) Color.White else Color(base)
        return Palette(
            name = name,
            bg = Color(base),
            bgDeep = Color(base),
            panel = panel.copy(alpha = 0.66f),
            panelFocus = panel.copy(alpha = 0.92f),
            accent = Color(accent),
            muted = Color(if (light) 0xFF6E4A5E else 0xFFC4C8DA),
            text = if (light) Color(0xFF3A1E2E) else Color.White,
            backdrop = Backdrop.NONE,
            corner = 18,
            desc = desc,
            image = "asset:fonds/$file.jpg",
            dim = dim,
        )
    }

    val themes: List<Palette> = listOf(
        wall("Fond Aurore", "aurore", 0xFF0A1A2E, 0xFF4DF0B0, "Aurore boréale", dim = 0.08f),
        wall("Fond Rétro 80", "synthwave", 0xFF1C0734, 0xFFFF5FD2, "Soleil et grille néon", dim = 0.2f),
        wall("Fond Crépuscule", "montagnes", 0xFF2C1E46, 0xFFFFC08A, "Montagnes au soleil couchant", dim = 0.2f),
        wall("Fond Nébuleuse", "nebuleuse", 0xFF120A26, 0xFFB98CFF, "Espace profond", dim = 0.05f),
        wall("Fond Océan", "ocean", 0xFF04233C, 0xFF7FF0E8, "Sous la surface", dim = 0.2f),
        wall("Fond Lucioles", "lucioles", 0xFF0A252B, 0xFFD8FF70, "Forêt de nuit"),
        wall("Fond Ville néon", "ville", 0xFF160E34, 0xFF5CE1FF, "Gratte-ciel et reflets", dim = 0.12f),
        wall("Fond Lune", "lune", 0xFF121530, 0xFF8FB8FF, "La Terre vue de la Lune", dim = 0.05f),
        wall("Fond Sakura", "sakura", 0xFFF4C9D2, 0xFFD6467A, "Cerisiers en fleurs", light = true, dim = 0f),
        wall("Fond Volcan", "lave", 0xFF260A0E, 0xFFFF8A2A, "Lave en fusion", dim = 0.1f),
    )
}
