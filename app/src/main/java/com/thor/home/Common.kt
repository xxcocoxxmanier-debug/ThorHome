package com.thor.home

import android.app.Activity
import android.content.Context
import android.os.BatteryManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.State
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

// ------------------------------------------------------------------ thèmes

/** Décor de fond. */
// Les décors à partir de STARS sont animés (sauf si les animations sont coupées dans les réglages)
enum class Backdrop { NONE, ORBS, WAVES, DOTS, STARS, BUBBLES, HORIZON, STRIPES, RINGS, HEXAGONS, CONFETTI, RAIN }

/** Disposition des jeux / apps. */
enum class ListLayout {
    GRID,      // grille classique
    SHELF,     // une rangée d'icônes, l'icône sélectionnée grossit (style XMB / PlayStation)
    CARDS,     // une rangée de grandes cartes carrées (style Switch / Steam Deck)
    CHANNELS,  // grille de grandes tuiles rectangulaires (style Wii)
}

/** Style des onglets. */
enum class TabStyle { PILLS, TEXT }

data class Palette(
    val name: String,
    val bg: Color,
    val bgDeep: Color,
    val panel: Color,
    val panelFocus: Color,
    val accent: Color,
    val muted: Color,
    val text: Color = Color.White,
    val backdrop: Backdrop = Backdrop.ORBS,
    val corner: Int = 18,                 // arrondi des tuiles en dp
    val layout: ListLayout = ListLayout.GRID,
    val tabs: TabStyle = TabStyle.PILLS,
    val desc: String = "",
    val image: String? = null,            // thème personnel : chemin de l'image de fond
    val dim: Float = 0.4f,                // assombrissement de cette image
)

private fun pal(
    name: String, bg: Long, deep: Long, panel: Long, focus: Long, accent: Long, muted: Long,
    text: Long = 0xFFFFFFFF,
    backdrop: Backdrop = Backdrop.ORBS,
    corner: Int = 18,
    layout: ListLayout = ListLayout.GRID,
    tabs: TabStyle = TabStyle.PILLS,
    desc: String = "",
) = Palette(
    name, Color(bg), Color(deep), Color(panel), Color(focus), Color(accent), Color(muted),
    Color(text), backdrop, corner, layout, tabs, desc,
)

private inline fun <reified E : Enum<E>> enumOf(s: String?, def: E): E =
    enumValues<E>().firstOrNull { it.name.equals(s, ignoreCase = true) } ?: def

/**
 * Boutique de thèmes : 80 thèmes inclus + catalogue en ligne optionnel.
 *
 * Les thèmes « Style … » s'inspirent de l'ambiance (couleurs, disposition) de consoles connues.
 * Ils n'utilisent aucun logo ni élément officiel.
 *
 * Pour un catalogue en ligne, héberge un fichier JSON (par ex. sur GitHub) et mets son adresse
 * dans CATALOG_URL. Voir themes-example.json pour le format.
 */
object Themes {
    const val CATALOG_URL = "" // adresse par défaut (vide) ; l'utilisateur peut en saisir une dans l'appli

    /** Adresse du catalogue en ligne (saisie dans Boutique ou Réglages, gardée dans les préférences). */
    @Volatile
    var catalogUrl: String = CATALOG_URL

    /** Seules les adresses https sont acceptées : on ne télécharge pas en clair. */
    fun isValidUrl(url: String): Boolean = url.startsWith("https://") && url.length > 12 && !url.contains(' ')

    val builtIn: List<Palette> = listOf(
        // ---- Thèmes de couleurs
        pal("Nuit", 0xFF0B1020, 0xFF1A1040, 0xFF1B2238, 0xFF2A3A66, 0xFF5CE1E6, 0xFF9AA3C0, desc = "Violet profond et cyan"),

        // ---- Thèmes à décor animé
        pal("Voie lactée", 0xFF05061A, 0xFF160F3D, 0xFF141238, 0xFF2A2470, 0xFF9FB4FF, 0xFF9095C8, backdrop = Backdrop.STARS, corner = 20, layout = ListLayout.GRID, tabs = TabStyle.PILLS, desc = "Étoiles scintillantes"),
        pal("Cosmos PS", 0xFF020412, 0xFF071A4A, 0xFF0A1840, 0xFF153075, 0xFF6FB8FF, 0xFF869CC8, backdrop = Backdrop.STARS, corner = 12, layout = ListLayout.SHELF, tabs = TabStyle.TEXT, desc = "Ciel étoilé, rangée d'icônes"),
        pal("Aquarium", 0xFF032033, 0xFF05485C, 0xFF0A3A4F, 0xFF116078, 0xFF7FF0E8, 0xFF93C2CC, backdrop = Backdrop.BUBBLES, corner = 30, layout = ListLayout.GRID, tabs = TabStyle.PILLS, desc = "Bulles qui montent"),
        pal("Soda", 0xFF2A0620, 0xFF63123F, 0xFF45102F, 0xFF73204E, 0xFFFF8AC6, 0xFFD6A6C0, backdrop = Backdrop.BUBBLES, corner = 40, layout = ListLayout.CHANNELS, tabs = TabStyle.PILLS, desc = "Bulles roses, grandes tuiles"),
        pal("Synthwave", 0xFF12032A, 0xFF3A0A52, 0xFF22083F, 0xFF40126B, 0xFFFF4FD8, 0xFFB995D6, backdrop = Backdrop.HORIZON, corner = 10, layout = ListLayout.CARDS, tabs = TabStyle.TEXT, desc = "Soleil rétro et grille qui défile"),
        pal("Outrun", 0xFF1A0510, 0xFF4A1020, 0xFF2E0A18, 0xFF55152C, 0xFFFFA83D, 0xFFD2A598, backdrop = Backdrop.HORIZON, corner = 4, layout = ListLayout.SHELF, tabs = TabStyle.TEXT, desc = "Route au couchant"),
        pal("Tron", 0xFF000A10, 0xFF021C2B, 0xFF031A28, 0xFF073550, 0xFF35E8FF, 0xFF6FA7B8, backdrop = Backdrop.HORIZON, corner = 2, layout = ListLayout.GRID, tabs = TabStyle.TEXT, desc = "Grille cyan"),
        pal("Vitesse", 0xFF0C0C0F, 0xFF201014, 0xFF1A1A20, 0xFF2E2E38, 0xFFFF3B30, 0xFFA0A0AA, backdrop = Backdrop.STRIPES, corner = 6, layout = ListLayout.CARDS, tabs = TabStyle.TEXT, desc = "Bandes rouges en mouvement"),
        pal("Bonbon", 0xFFFFF4F8, 0xFFFFE0EC, 0xFFFFFFFF, 0xFFFFE6F1, 0xFFFF5C9E, 0xFF9C7486, text = 0xFF44182D, backdrop = Backdrop.STRIPES, corner = 30, layout = ListLayout.CHANNELS, tabs = TabStyle.PILLS, desc = "Clair, rayures douces"),
        pal("Chantier", 0xFF17140A, 0xFF2B2410, 0xFF242014, 0xFF3D3520, 0xFFFFD21F, 0xFFB8AD88, backdrop = Backdrop.STRIPES, corner = 4, layout = ListLayout.GRID, tabs = TabStyle.TEXT, desc = "Jaune et noir"),
        pal("Sonar", 0xFF02140F, 0xFF063127, 0xFF08261F, 0xFF0F4535, 0xFF4DFFB0, 0xFF82B8A4, backdrop = Backdrop.RINGS, corner = 50, layout = ListLayout.GRID, tabs = TabStyle.PILLS, desc = "Ondes radar, tuiles rondes"),
        pal("Onde Xbox", 0xFF061006, 0xFF10290F, 0xFF0F200F, 0xFF1C4019, 0xFF8BE04E, 0xFF8FAE88, backdrop = Backdrop.RINGS, corner = 4, layout = ListLayout.SHELF, tabs = TabStyle.TEXT, desc = "Ondes vertes"),
        pal("Ruche", 0xFF140F02, 0xFF33240A, 0xFF261C08, 0xFF46330E, 0xFFFFC233, 0xFFBFA978, backdrop = Backdrop.HEXAGONS, corner = 14, layout = ListLayout.GRID, tabs = TabStyle.PILLS, desc = "Alvéoles dorées"),
        pal("Carbone", 0xFF08090B, 0xFF14171C, 0xFF14161A, 0xFF262A31, 0xFF6FE3FF, 0xFF8A909C, backdrop = Backdrop.HEXAGONS, corner = 8, layout = ListLayout.CARDS, tabs = TabStyle.TEXT, desc = "Alvéoles sobres"),
        pal("Fête", 0xFF160B2E, 0xFF2E1760, 0xFF24134A, 0xFF3E2378, 0xFFFFE066, 0xFFB8A8DC, backdrop = Backdrop.CONFETTI, corner = 24, layout = ListLayout.CHANNELS, tabs = TabStyle.PILLS, desc = "Confettis qui tombent"),
        pal("Fête blanche", 0xFFFBFBFF, 0xFFECEBFA, 0xFFFFFFFF, 0xFFEAE6FF, 0xFF6C4CF0, 0xFF7D7996, text = 0xFF221C44, backdrop = Backdrop.CONFETTI, corner = 22, layout = ListLayout.GRID, tabs = TabStyle.PILLS, desc = "Confettis sur fond clair"),
        pal("Pluie néon", 0xFF05010F, 0xFF14062C, 0xFF120826, 0xFF24104A, 0xFF00FFC8, 0xFF7FA6B0, backdrop = Backdrop.RAIN, corner = 8, layout = ListLayout.GRID, tabs = TabStyle.TEXT, desc = "Averse cyberpunk"),
        pal("Averse", 0xFF0A1018, 0xFF1C2A3A, 0xFF172230, 0xFF27394F, 0xFF8FC7FF, 0xFF93A6BA, backdrop = Backdrop.RAIN, corner = 16, layout = ListLayout.SHELF, tabs = TabStyle.TEXT, desc = "Pluie calme, rangée d'icônes"),
        pal("Matrice", 0xFF000800, 0xFF011803, 0xFF021F07, 0xFF054016, 0xFF39FF6A, 0xFF47A862, backdrop = Backdrop.RAIN, corner = 2, layout = ListLayout.CARDS, tabs = TabStyle.TEXT, desc = "Pluie de code vert"),

        pal("Océan", 0xFF061A2B, 0xFF0B3A52, 0xFF11304A, 0xFF1D5A7E, 0xFF4FD1C5, 0xFF8FB4C8, desc = "Bleus marins"),
        pal("Sakura", 0xFF1F0B1E, 0xFF3B1240, 0xFF331636, 0xFF5A2A63, 0xFFFF7EB6, 0xFFC4A3C8, desc = "Rose cerisier"),
        pal("Forêt", 0xFF0A1A12, 0xFF123524, 0xFF173325, 0xFF245A3E, 0xFF8EF0A0, 0xFF9DBBA8, desc = "Verts profonds"),
        pal("Sunset", 0xFF1A0A1F, 0xFF4A1942, 0xFF3A1633, 0xFF6A2A55, 0xFFFF9A57, 0xFFD2A5B8, desc = "Coucher de soleil"),
        pal("Néon", 0xFF05050A, 0xFF150A2A, 0xFF141024, 0xFF2A1A4A, 0xFF00F0FF, 0xFF8E8EC0, corner = 10, desc = "Cyber néon"),
        pal("Console", 0xFF202228, 0xFF2E3038, 0xFF2A2C33, 0xFF40434D, 0xFF7AA2FF, 0xFFA5A9B5, backdrop = Backdrop.NONE, corner = 6, desc = "Gris sobre"),
        pal("Lave", 0xFF1A0606, 0xFF3A0F0A, 0xFF2E1210, 0xFF5A2218, 0xFFFF5A3C, 0xFFCBA39B, desc = "Rouge volcan"),
        pal("Mono", 0xFF000000, 0xFF0A0A0A, 0xFF141414, 0xFF262626, 0xFFFFFFFF, 0xFF8A8A8A, backdrop = Backdrop.NONE, corner = 14, desc = "Noir et blanc"),
        pal("Aurore", 0xFF06141C, 0xFF1B1050, 0xFF102A36, 0xFF1D4A5C, 0xFF7CFFB2, 0xFF8EB8C0, desc = "Aurore boréale"),
        pal("Or", 0xFF0C0A06, 0xFF2A200C, 0xFF201A0E, 0xFF3C2F14, 0xFFFFC857, 0xFFBFAE86, desc = "Noir et or"),
        pal("Papier", 0xFFF4F1EA, 0xFFE3DDD0, 0xFFFFFFFF, 0xFFDCE6FF, 0xFF2F5BFF, 0xFF6B7080, text = 0xFF1B1E2B, backdrop = Backdrop.NONE, corner = 20, desc = "Thème clair"),

        // ---- Styles inspirés de consoles
        pal(
            "Style PS5", 0xFF030B24, 0xFF0A2A6B, 0xFF0E1E45, 0xFF1B3A80, 0xFF7CC4FF, 0xFF8FA8D6,
            backdrop = Backdrop.WAVES, corner = 14, layout = ListLayout.SHELF, tabs = TabStyle.TEXT,
            desc = "Rangée d'icônes, vagues bleues",
        ),
        pal(
            "Style XMB", 0xFF05070F, 0xFF0F4C5C, 0xFF0B2530, 0xFF16505F, 0xFF9FF0E0, 0xFF8FB8B5,
            backdrop = Backdrop.WAVES, corner = 10, layout = ListLayout.SHELF, tabs = TabStyle.TEXT,
            desc = "Barre horizontale à la PSP / PS3",
        ),
        pal(
            "Style Wii", 0xFFF2F6F9, 0xFFDDE7EE, 0xFFFFFFFF, 0xFFE3F4FC, 0xFF2BB3E6, 0xFF7C8A95,
            text = 0xFF3A4650, backdrop = Backdrop.NONE, corner = 26, layout = ListLayout.CHANNELS,
            tabs = TabStyle.PILLS, desc = "Chaînes blanches arrondies",
        ),
        pal(
            "Style Wii U", 0xFFE9F5FA, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFD6EFFA, 0xFF00A5DB, 0xFF6F8794,
            text = 0xFF22343E, backdrop = Backdrop.DOTS, corner = 10, layout = ListLayout.GRID,
            tabs = TabStyle.TEXT, desc = "Blanc et cyan, grille d'icônes",
        ),
        pal(
            "Style Switch", 0xFF2B2B2E, 0xFF1D1D20, 0xFF3A3A3F, 0xFF4A4A52, 0xFFFF4554, 0xFFA8A8B0,
            backdrop = Backdrop.NONE, corner = 6, layout = ListLayout.CARDS, tabs = TabStyle.TEXT,
            desc = "Cartes carrées, accent rouge",
        ),
        pal(
            "Style Switch clair", 0xFFEDEDED, 0xFFE0E0E0, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF00C3E3, 0xFF7A7A80,
            text = 0xFF2D2D30, backdrop = Backdrop.NONE, corner = 6, layout = ListLayout.CARDS,
            tabs = TabStyle.TEXT, desc = "Version claire, accent bleu",
        ),
        pal(
            "Style Xbox", 0xFF0A110A, 0xFF16301A, 0xFF152015, 0xFF234A27, 0xFF6BCB4B, 0xFF8FA98C,
            backdrop = Backdrop.WAVES, corner = 4, layout = ListLayout.GRID, tabs = TabStyle.TEXT,
            desc = "Noir et vert, tuiles nettes",
        ),
        pal(
            "Style 3DS", 0xFFD8D8DC, 0xFFEFEFF2, 0xFFFFFFFF, 0xFFE6F4FB, 0xFF00A0DC, 0xFF777783,
            text = 0xFF2A2A33, backdrop = Backdrop.DOTS, corner = 8, layout = ListLayout.GRID,
            tabs = TabStyle.PILLS, desc = "Gris clair à points",
        ),
        pal(
            "Style GameCube", 0xFF12082B, 0xFF3A237A, 0xFF241548, 0xFF4A2F9A, 0xFFA58BFF, 0xFFB5A6E0,
            backdrop = Backdrop.ORBS, corner = 16, layout = ListLayout.CARDS, tabs = TabStyle.PILLS,
            desc = "Indigo profond, cartes",
        ),
        pal(
            "Style Dreamcast", 0xFFFAFAFA, 0xFFECECEC, 0xFFFFFFFF, 0xFFFFE9D9, 0xFFFF6A13, 0xFF8A8A8A,
            text = 0xFF1E1E1E, backdrop = Backdrop.WAVES, corner = 18, layout = ListLayout.CHANNELS,
            tabs = TabStyle.PILLS, desc = "Blanc et orange",
        ),
        pal(
            "Style Steam Deck", 0xFF0E141B, 0xFF1B2838, 0xFF1F2D3F, 0xFF2F4A6B, 0xFF1A9FFF, 0xFF8FA3B8,
            backdrop = Backdrop.NONE, corner = 8, layout = ListLayout.CARDS, tabs = TabStyle.TEXT,
            desc = "Bleu acier, cartes",
        ),
        pal(
            "Style Game Boy", 0xFF0F380F, 0xFF0F380F, 0xFF306230, 0xFF8BAC0F, 0xFF9BBC0F, 0xFF8BAC0F,
            text = 0xFFE0F8D0, backdrop = Backdrop.DOTS, corner = 2, layout = ListLayout.GRID,
            tabs = TabStyle.TEXT, desc = "Quatre verts rétro",
        ),

        // ---- Plus de thèmes de couleurs
        pal("Cyberpunk", 0xFF0D0221, 0xFF261447, 0xFF1D0B3A, 0xFF3A1A6B, 0xFFFF2A6D, 0xFFB19CD9, corner = 8, desc = "Magenta et violet électrique"),
        pal("Menthe", 0xFF08201C, 0xFF0F3D35, 0xFF10312B, 0xFF1B5A4E, 0xFF5CF2C8, 0xFF92BDB3, desc = "Vert menthe glacé"),
        pal("Lavande", 0xFF16112B, 0xFF2B2056, 0xFF221A44, 0xFF3B2D70, 0xFFB69CFF, 0xFFAEA6D0, corner = 22, desc = "Violets doux"),
        pal("Café", 0xFF1B120D, 0xFF3A2619, 0xFF2B1D14, 0xFF4A3322, 0xFFE0A96D, 0xFFB9A08A, backdrop = Backdrop.NONE, corner = 14, desc = "Bruns chauds"),
        pal("Glace", 0xFFEAF4FB, 0xFFD4E8F5, 0xFFFFFFFF, 0xFFD9ECFA, 0xFF1E88E5, 0xFF6B8294, text = 0xFF16303F, backdrop = Backdrop.WAVES, corner = 20, desc = "Clair, bleu glacier"),
        pal("Rubis", 0xFF1A0510, 0xFF42091F, 0xFF2E0A19, 0xFF5C1230, 0xFFFF3B6B, 0xFFC9A0AE, desc = "Rouge profond"),
        pal("Cuivre", 0xFF140C08, 0xFF35190E, 0xFF261710, 0xFF4A2A1A, 0xFFE2784A, 0xFFC0A08E, backdrop = Backdrop.WAVES, desc = "Métal cuivré"),
        pal("Minuit", 0xFF02030A, 0xFF0A0F2E, 0xFF0B1030, 0xFF18225A, 0xFF6C8CFF, 0xFF8089B8, backdrop = Backdrop.DOTS, desc = "Bleu nuit étoilé"),
        pal("Bubblegum", 0xFFFFF0F7, 0xFFFFD9EC, 0xFFFFFFFF, 0xFFFFE1F0, 0xFFFF4FA3, 0xFFA6738F, text = 0xFF4A1633, corner = 28, desc = "Clair, rose bonbon"),
        pal("Matrix", 0xFF000A00, 0xFF021A04, 0xFF03200A, 0xFF06401A, 0xFF00FF41, 0xFF3FAA5A, backdrop = Backdrop.DOTS, corner = 2, desc = "Vert terminal"),
        pal("Crépuscule", 0xFF120B24, 0xFF3A1A5E, 0xFF241540, 0xFF4B2A7A, 0xFFFF8A65, 0xFFBBA3D6, desc = "Violet et orange"),
        pal("Corail", 0xFF1B0D0D, 0xFF3F1B1A, 0xFF2D1514, 0xFF542523, 0xFFFF7F6E, 0xFFC9A39E, desc = "Corail sur brun"),
        pal("Désert", 0xFF1E140A, 0xFF4A3118, 0xFF30210F, 0xFF59401F, 0xFFF2B35E, 0xFFC9B08A, backdrop = Backdrop.NONE, desc = "Sable et ambre"),
        pal("Galaxie", 0xFF04030F, 0xFF1B0B3D, 0xFF120A2A, 0xFF2A1560, 0xFFC77DFF, 0xFF9B8BC9, backdrop = Backdrop.DOTS, desc = "Espace violet"),
        pal("Citron", 0xFF14160A, 0xFF2C3310, 0xFF1F240E, 0xFF39421A, 0xFFE6F542, 0xFFB5BC8A, corner = 12, desc = "Jaune acide"),
        pal("Charbon", 0xFF121212, 0xFF1E1E1E, 0xFF1C1C1C, 0xFF2E2E2E, 0xFFFF9800, 0xFF9E9E9E, backdrop = Backdrop.NONE, corner = 10, desc = "Gris foncé et orange"),

        // ---- Plus de styles inspirés de consoles
        pal(
            "Style NES", 0xFF1C1C1C, 0xFF2B2B2B, 0xFF3A3A3A, 0xFF505050, 0xFFE60012, 0xFFB0B0B0,
            backdrop = Backdrop.NONE, corner = 2, layout = ListLayout.GRID, tabs = TabStyle.TEXT,
            desc = "Gris et rouge, grille nette",
        ),
        pal(
            "Style Famicom", 0xFFF2E6CF, 0xFFE4D3B3, 0xFFFFF8EA, 0xFFFFE3B8, 0xFFB0121B, 0xFF8C6B55,
            text = 0xFF3A1A12, backdrop = Backdrop.NONE, corner = 6, layout = ListLayout.CARDS,
            tabs = TabStyle.TEXT, desc = "Crème et rouge foncé",
        ),
        pal(
            "Style SNES", 0xFFD9D6E3, 0xFFC4BFD6, 0xFFF2F0F8, 0xFFE3DEF5, 0xFF6A4FC4, 0xFF7C7A8E,
            text = 0xFF2A2740, backdrop = Backdrop.DOTS, corner = 10, layout = ListLayout.GRID,
            tabs = TabStyle.PILLS, desc = "Gris lavande, boutons violets",
        ),
        pal(
            "Style Mega Drive", 0xFF050505, 0xFF14141A, 0xFF15151B, 0xFF2A2A36, 0xFFE5233B, 0xFF9A9AAA,
            backdrop = Backdrop.NONE, corner = 4, layout = ListLayout.CARDS, tabs = TabStyle.TEXT,
            desc = "Noir profond, accent rouge",
        ),
        pal(
            "Style N64", 0xFF0D1330, 0xFF1B2A6B, 0xFF141C45, 0xFF263B96, 0xFFFFD21F, 0xFF8E9ACB,
            backdrop = Backdrop.ORBS, corner = 20, layout = ListLayout.GRID, tabs = TabStyle.PILLS,
            desc = "Bleu royal et jaune",
        ),
        pal(
            "Style PS1", 0xFF0A0A12, 0xFF1F1F2E, 0xFF1A1A26, 0xFF2E2E44, 0xFFC8C8D8, 0xFF8A8A9E,
            backdrop = Backdrop.NONE, corner = 4, layout = ListLayout.GRID, tabs = TabStyle.TEXT,
            desc = "Gris argent sur noir",
        ),
        pal(
            "Style PS2", 0xFF000814, 0xFF001D4A, 0xFF03122E, 0xFF0A2E6B, 0xFF3D8BFF, 0xFF6F8FBF,
            backdrop = Backdrop.DOTS, corner = 8, layout = ListLayout.SHELF, tabs = TabStyle.TEXT,
            desc = "Bleu abyssal, rangée d'icônes",
        ),
        pal(
            "Style PS4", 0xFF06101F, 0xFF123C69, 0xFF0C2340, 0xFF1F5A99, 0xFF3FA9FF, 0xFF8CA7C7,
            backdrop = Backdrop.WAVES, corner = 4, layout = ListLayout.CARDS, tabs = TabStyle.TEXT,
            desc = "Bleu profond, cartes carrées",
        ),
        pal(
            "Style PSP", 0xFF0E0E10, 0xFF2C2C34, 0xFF1B1B20, 0xFF35353F, 0xFFE6E6F0, 0xFF8E8E9A,
            backdrop = Backdrop.WAVES, corner = 12, layout = ListLayout.SHELF, tabs = TabStyle.TEXT,
            desc = "Gris piano, vagues discrètes",
        ),
        pal(
            "Style Vita", 0xFF0A1A2B, 0xFF1D5A8A, 0xFF0F2E4A, 0xFF1F5F96, 0xFF7FE0FF, 0xFF8FB0CC,
            backdrop = Backdrop.DOTS, corner = 50, layout = ListLayout.GRID, tabs = TabStyle.PILLS,
            desc = "Bulles rondes bleues",
        ),
        pal(
            "Style Saturn", 0xFF121018, 0xFF2E1A3A, 0xFF1E1826, 0xFF3A2A4D, 0xFFFF5252, 0xFFA89BB5,
            backdrop = Backdrop.ORBS, corner = 6, layout = ListLayout.CARDS, tabs = TabStyle.PILLS,
            desc = "Gris sombre, violet et rouge",
        ),
        pal(
            "Style Neo Geo", 0xFF0A0A0A, 0xFF1A1A1A, 0xFF181818, 0xFF2D2D2D, 0xFFFFD400, 0xFF9A9A9A,
            backdrop = Backdrop.NONE, corner = 2, layout = ListLayout.GRID, tabs = TabStyle.TEXT,
            desc = "Noir et jaune arcade",
        ),
        pal(
            "Style Atari", 0xFF1A0F08, 0xFF3A2112, 0xFF2A1A0F, 0xFF4D3019, 0xFFE8A33D, 0xFFB89B7C,
            backdrop = Backdrop.NONE, corner = 4, layout = ListLayout.GRID, tabs = TabStyle.TEXT,
            desc = "Bois sombre et orange, années 80",
        ),
        pal(
            "Style Virtual Boy", 0xFF000000, 0xFF1A0000, 0xFF140000, 0xFF330000, 0xFFFF1A1A, 0xFFAA4444,
            text = 0xFFFF6A6A, backdrop = Backdrop.DOTS, corner = 0, layout = ListLayout.GRID,
            tabs = TabStyle.TEXT, desc = "Rouge sur noir",
        ),
        pal(
            "Style GBA", 0xFF1B1038, 0xFF3B2A7A, 0xFF2A1B5A, 0xFF4B3A9A, 0xFFB9A5FF, 0xFFAFA2DB,
            backdrop = Backdrop.ORBS, corner = 14, layout = ListLayout.GRID, tabs = TabStyle.PILLS,
            desc = "Indigo translucide",
        ),
        pal(
            "Style DS", 0xFFE6E8EE, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFE0ECFF, 0xFF3B82F6, 0xFF7A8294,
            text = 0xFF1F2937, backdrop = Backdrop.NONE, corner = 12, layout = ListLayout.CHANNELS,
            tabs = TabStyle.PILLS, desc = "Blanc, grandes tuiles tactiles",
        ),
        pal(
            "Style PC Engine", 0xFFF3F1EC, 0xFFE2DED4, 0xFFFFFFFF, 0xFFFFE1DC, 0xFFD7261E, 0xFF7D7A72,
            text = 0xFF22201C, backdrop = Backdrop.NONE, corner = 6, layout = ListLayout.CARDS,
            tabs = TabStyle.TEXT, desc = "Blanc cassé et rouge",
        ),
        pal(
            "Style Xbox 360", 0xFFF1F1F1, 0xFFDADADA, 0xFFFFFFFF, 0xFFE4F5D6, 0xFF7DC242, 0xFF7A7A7A,
            text = 0xFF2A2A2A, backdrop = Backdrop.WAVES, corner = 6, layout = ListLayout.CHANNELS,
            tabs = TabStyle.TEXT, desc = "Blanc et vert, grandes tuiles",
        ),
        pal(
            "Style Arcade", 0xFF08001A, 0xFF2A0A4D, 0xFF160033, 0xFF3A1070, 0xFFFFE600, 0xFFB38AFF,
            backdrop = Backdrop.DOTS, corner = 4, layout = ListLayout.CARDS, tabs = TabStyle.TEXT,
            desc = "Borne d'arcade néon",
        ),
        pal(
            "Style Wii nuit", 0xFF0E1A24, 0xFF16303F, 0xFF152633, 0xFF1F4256, 0xFF4FC3F7, 0xFF8FB0C2,
            backdrop = Backdrop.NONE, corner = 26, layout = ListLayout.CHANNELS, tabs = TabStyle.PILLS,
            desc = "Chaînes Wii en version sombre",
        ),
        pal(
            "Style Switch sombre", 0xFF000000, 0xFF0C0C10, 0xFF16161B, 0xFF26262E, 0xFFFF3C28, 0xFF8E8E98,
            backdrop = Backdrop.NONE, corner = 8, layout = ListLayout.CARDS, tabs = TabStyle.TEXT,
            desc = "Noir pur, accent rouge vif",
        ),
    )

    private val _remote = MutableStateFlow<List<Palette>>(emptyList())
    val remote: StateFlow<List<Palette>> = _remote.asStateFlow()

    fun setRemote(list: List<Palette>) {
        _remote.value = list
    }

    // Noms uniques obligatoires : ils servent de clés dans la grille de la boutique
    fun all(): List<Palette> =
        (MyThemes.palettes() + Wallpapers.themes + builtIn + _remote.value.filter { r -> builtIn.none { it.name == r.name } })
            .distinctBy { it.name }

    fun byName(name: String): Palette = all().firstOrNull { it.name == name } ?: builtIn[0]

    private const val MAX_CATALOG_CHARS = 1_000_000

    /** Télécharge le catalogue (null si adresse invalide, erreur réseau ou fichier démesuré). */
    fun download(): String? = runCatching {
        val url = catalogUrl
        if (!isValidUrl(url)) return null
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.inputStream.bufferedReader().use { r ->
            val sb = StringBuilder()
            val buf = CharArray(8192)
            while (true) {
                val n = r.read(buf)
                if (n < 0) break
                sb.append(buf, 0, n)
                if (sb.length > MAX_CATALOG_CHARS) return null
            }
            sb.toString()
        }
    }.getOrNull()

    fun parse(json: String): List<Palette> = runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).mapNotNull { i ->
            runCatching {
                val o = arr.getJSONObject(i)
                fun c(key: String, def: String) =
                    Color(android.graphics.Color.parseColor(o.optString(key, def)))
                val backdrop = when {
                    o.has("backdrop") -> enumOf(o.optString("backdrop"), Backdrop.ORBS)
                    o.optBoolean("orbs", true) -> Backdrop.ORBS
                    else -> Backdrop.NONE
                }
                Palette(
                    name = o.getString("name"),
                    bg = c("bg", "#0B1020"),
                    bgDeep = c("bgDeep", "#1A1040"),
                    panel = c("panel", "#1B2238"),
                    panelFocus = c("panelFocus", "#2A3A66"),
                    accent = c("accent", "#5CE1E6"),
                    muted = c("muted", "#9AA3C0"),
                    text = c("text", "#FFFFFF"),
                    backdrop = backdrop,
                    corner = o.optInt("corner", 18),
                    layout = enumOf(o.optString("layout"), ListLayout.GRID),
                    tabs = enumOf(o.optString("tabs"), TabStyle.PILLS),
                    desc = o.optString("desc", ""),
                )
            }.getOrNull()
        }
    }.getOrDefault(emptyList())
}

val LocalPalette = staticCompositionLocalOf { Themes.builtIn[0] }

// Accès pratique aux couleurs du thème actif (utilisables dans n'importe quel @Composable)
val Bg: Color @Composable get() = LocalPalette.current.bg
val BgDeep: Color @Composable get() = LocalPalette.current.bgDeep
val Panel: Color @Composable get() = LocalPalette.current.panel
val PanelFocus: Color @Composable get() = LocalPalette.current.panelFocus
val Accent: Color @Composable get() = LocalPalette.current.accent
val Muted: Color @Composable get() = LocalPalette.current.muted
val Txt: Color @Composable get() = LocalPalette.current.text

@Composable
fun ThorTheme(content: @Composable () -> Unit) {
    val name by HomeState.themeName.collectAsStateWithLifecycle()
    val remote by Themes.remote.collectAsStateWithLifecycle()
    val mine by MyThemes.list.collectAsStateWithLifecycle()
    val palette = remember(name, remote, mine) { Themes.byName(name) }
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = palette.accent,
                background = palette.bg,
                surface = palette.panel,
                onSurface = palette.text,
            ),
            content = content,
        )
    }
}

/**
 * Fond du thème : dégradé vertical + décor. `t` va de 0 à 1 en boucle : chaque mouvement fait un
 * nombre entier de cycles pour que la boucle ne se voie pas. Seul le dessin est refait à chaque image.
 */
@Composable
fun Modifier.themedBackground(): Modifier {
    val p = LocalPalette.current
    val enabled by HomeState.animations.collectAsStateWithLifecycle()
    val animated = enabled && p.backdrop.ordinal >= Backdrop.STARS.ordinal
    val time: State<Float>? = if (animated) {
        rememberInfiniteTransition(label = "backdrop").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart),
            label = "time",
        )
    } else null
    val picture = rememberUserImage(p.image, 1920)
    return this.drawBehind {
        val t = time?.value ?: 0.2f
        drawRect(Brush.verticalGradient(listOf(p.bg, p.bgDeep)))
        if (picture != null) {
            // Image recadrée pour remplir l'écran, sans la déformer
            val k = maxOf(size.width / picture.width, size.height / picture.height)
            val w = (picture.width * k).toInt()
            val h = (picture.height * k).toInt()
            clipRect {
                drawImage(
                    picture,
                    dstOffset = IntOffset(((size.width - w) / 2).toInt(), ((size.height - h) / 2).toInt()),
                    dstSize = IntSize(w, h),
                )
            }
            drawRect(Color.Black.copy(alpha = p.dim))
        }
        when (p.backdrop) {
            Backdrop.NONE -> Unit
            Backdrop.ORBS -> drawOrbs(p.accent)
            Backdrop.WAVES -> drawWaves(p.accent)
            Backdrop.DOTS -> drawDots(p.accent)
            Backdrop.STARS -> drawStars(p.accent, t)
            Backdrop.BUBBLES -> drawBubbles(p.accent, t)
            Backdrop.HORIZON -> drawHorizon(p.accent, t)
            Backdrop.STRIPES -> drawStripes(p.accent, t)
            Backdrop.RINGS -> drawRings(p.accent, t)
            Backdrop.HEXAGONS -> drawHexagons(p.accent, t)
            Backdrop.CONFETTI -> drawConfetti(p.accent, t)
            Backdrop.RAIN -> drawRain(p.accent, t)
        }
    }
}

/** Nombre pseudo-aléatoire stable entre 0 et 1 : le même élément reste à la même place. */
private fun noise(i: Int, salt: Int): Float {
    val v = sin(i * 12.9898f + salt * 78.233f) * 43758.547f
    return v - floor(v)
}

private const val TAU = (2.0 * PI).toFloat()

private fun DrawScope.drawStars(accent: Color, t: Float) {
    for (i in 0 until 90) {
        val x = noise(i, 1) * size.width
        val y = noise(i, 2) * size.height
        val twinkle = 0.5f + 0.5f * sin(TAU * (t * (3 + i % 5) + noise(i, 3)))
        val color = if (i % 4 == 0) accent else Color.White
        drawCircle(color.copy(alpha = 0.10f + 0.45f * twinkle), 1.2f + noise(i, 4) * 2.2f, Offset(x, y))
    }
}

private fun DrawScope.drawBubbles(accent: Color, t: Float) {
    for (i in 0 until 22) {
        val r = 8f + noise(i, 1) * 34f
        val rise = (noise(i, 2) + t * (1 + i % 3)) % 1f
        val y = size.height + r - rise * (size.height + 2 * r)
        val x = noise(i, 3) * size.width + 14f * sin(TAU * (t * 4 + noise(i, 4)))
        drawCircle(accent.copy(alpha = 0.07f), r, Offset(x, y))
        drawCircle(accent.copy(alpha = 0.22f), r, Offset(x, y), style = Stroke(1.5f))
    }
}

private fun DrawScope.drawHorizon(accent: Color, t: Float) {
    val horizon = size.height * 0.62f
    val sun = size.minDimension * 0.24f
    val center = Offset(size.width / 2, horizon - sun * 0.35f)
    drawCircle(Brush.verticalGradient(listOf(accent.copy(alpha = 0.55f), accent.copy(alpha = 0.05f)),
        startY = center.y - sun, endY = center.y + sun), sun, center)
    val line = accent.copy(alpha = 0.30f)
    for (i in -10..10) {
        drawLine(line, Offset(size.width / 2 + i * size.width * 0.04f, horizon),
            Offset(size.width / 2 + i * size.width * 0.2f, size.height), 1.5f)
    }
    for (i in 0 until 9) {
        val d = (i + (t * 16f) % 1f) / 9f
        val y = horizon + (size.height - horizon) * d * d
        drawLine(line, Offset(0f, y), Offset(size.width, y), 1.5f)
    }
}

private fun DrawScope.drawStripes(accent: Color, t: Float) {
    val gap = 90f
    var x = -size.height + (t * 6f % 1f) * gap
    while (x < size.width) {
        drawLine(accent.copy(alpha = 0.08f), Offset(x, size.height), Offset(x + size.height, 0f), 34f)
        x += gap
    }
}

private fun DrawScope.drawRings(accent: Color, t: Float) {
    val center = Offset(size.width * 0.82f, size.height * 0.2f)
    val max = size.maxDimension
    for (i in 0 until 7) {
        val d = (i / 7f + t * 2f) % 1f
        drawCircle(accent.copy(alpha = 0.28f * (1f - d)), max * d, center, style = Stroke(3f))
    }
}

private fun DrawScope.drawHexagons(accent: Color, t: Float) {
    val r = 34f
    val w = r * 1.732f
    var row = 0
    var y = 0f
    while (y < size.height + r) {
        var x = if (row % 2 == 0) 0f else w / 2
        var col = 0
        while (x < size.width + w) {
            val glow = 0.5f + 0.5f * sin(TAU * (t * 3 + noise(row * 40 + col, 5)))
            val path = Path()
            for (k in 0 until 6) {
                val a = TAU * k / 6f + TAU / 12f
                val px = x + (r - 3f) * cos(a)
                val py = y + (r - 3f) * sin(a)
                if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            drawPath(path, accent.copy(alpha = 0.04f + 0.10f * glow * glow), style = Stroke(2f))
            x += w
            col++
        }
        y += r * 1.5f
        row++
    }
}

private fun DrawScope.drawConfetti(accent: Color, t: Float) {
    val colors = listOf(accent, Color(0xFFFF6B9D), Color(0xFFFFC857), Color(0xFF5CE1E6), Color(0xFF8EF0A0))
    for (i in 0 until 46) {
        val fall = (noise(i, 1) + t * (1 + i % 3)) % 1f
        val x = noise(i, 2) * size.width + 18f * sin(TAU * (t * 5 + noise(i, 3)))
        val y = fall * (size.height + 20f) - 10f
        val a = TAU * (t * (4 + i % 4) + noise(i, 4))
        val dx = 7f * cos(a)
        val dy = 7f * sin(a)
        drawLine(colors[i % colors.size].copy(alpha = 0.45f), Offset(x - dx, y - dy), Offset(x + dx, y + dy), 5f)
    }
}

private fun DrawScope.drawRain(accent: Color, t: Float) {
    for (i in 0 until 60) {
        val fall = (noise(i, 1) + t * (8 + i % 6)) % 1f
        val len = 20f + noise(i, 2) * 50f
        val x = noise(i, 3) * size.width
        val y = fall * (size.height + len) - len
        drawLine(accent.copy(alpha = 0.10f + 0.20f * noise(i, 4)), Offset(x, y), Offset(x, y + len), 2f)
    }
}

private fun DrawScope.drawOrbs(accent: Color) {
    val r = size.minDimension * 0.75f
    val c1 = Offset(size.width * 0.88f, size.height * 0.08f)
    val c2 = Offset(size.width * 0.08f, size.height * 0.98f)
    drawCircle(
        brush = Brush.radialGradient(listOf(accent.copy(alpha = 0.22f), Color.Transparent), center = c1, radius = r),
        radius = r,
        center = c1,
    )
    drawCircle(
        brush = Brush.radialGradient(listOf(accent.copy(alpha = 0.12f), Color.Transparent), center = c2, radius = r),
        radius = r,
        center = c2,
    )
}

private fun DrawScope.drawWaves(accent: Color) {
    val w = size.width
    val h = size.height
    val layers = listOf(
        Triple(0.58f, 0.06f, 0.12f),
        Triple(0.72f, 0.05f, 0.09f),
        Triple(0.86f, 0.04f, 0.08f),
    )
    layers.forEachIndexed { idx, (base, amp, alpha) ->
        val path = Path()
        val phase = idx * 1.7f
        val freq = 1.3f + idx * 0.4f
        val step = w / 48f
        path.moveTo(0f, h)
        var x = 0f
        while (x <= w + step) {
            val y = h * base + h * amp * sin(x / w * 2f * PI.toFloat() * freq + phase)
            path.lineTo(x, y)
            x += step
        }
        path.lineTo(w, h)
        path.close()
        drawPath(path, accent.copy(alpha = alpha))
    }
}

private fun DrawScope.drawDots(accent: Color) {
    val gap = 34f
    val color = accent.copy(alpha = 0.12f)
    var y = gap / 2
    var row = 0
    while (y < size.height) {
        var x = if (row % 2 == 0) gap / 2 else gap
        while (x < size.width) {
            drawCircle(color, 2.4f, Offset(x, y))
            x += gap
        }
        y += gap * 0.85f
        row++
    }
}

// ------------------------------------------------------------------ divers

/** Mode immersif : cache barre d'état et de navigation. */
fun Activity.hideSystemBars() {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    WindowInsetsControllerCompat(window, window.decorView).apply {
        hide(WindowInsetsCompat.Type.systemBars())
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
}

data class Status(val time: String, val battery: Int, val date: String)

fun readStatus(ctx: Context): Status {
    val time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
    val date = LocalDate.now()
        .format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH))
        .replaceFirstChar { it.uppercase() }
    val bm = ctx.getSystemService(BatteryManager::class.java)
    val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
    return Status(time, level, date)
}
