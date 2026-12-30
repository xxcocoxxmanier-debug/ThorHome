package com.thor.home

import android.app.Activity
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.border
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

/**
 * Chaque activité choisit son contenu selon l'écran où elle s'affiche :
 * le plus petit écran reçoit l'interface, le plus grand reçoit la vitrine.
 * Peu importe donc sur quel écran Android place le launcher au démarrage.
 */
@Composable
fun RoleScreen() {
    val ctx = LocalContext.current
    val swap by HomeState.swapScreens.collectAsStateWithLifecycle()
    val isInterface = remember(swap) { HomeState.isInterfaceDisplay(ctx) }
    LaunchedEffect(isInterface) {
        // Rôles inversés dans les réglages : la manette suit l'interface
        if (!isInterface) (ctx as? Activity)?.let { Screens.focusInterface(it) }
    }
    val launching by HomeState.launching.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize()) {
        if (isInterface) BottomScreen() else TopScreen()
        launching?.let { if (isInterface) LaunchCurtain(it) }
        // Un seul des deux écrans joue le son
        BootIntro(withSound = isInterface)
    }
}

/**
 * "Lancé 3 fois · il y a 2 h". Le second paramètre ne sert qu'à relancer le calcul quand
 * l'horloge avance (l'heure affichée change toutes les minutes).
 */
@Suppress("UNUSED_PARAMETER")
private fun playLine(stat: HomeState.PlayStat, clockTick: String): String {
    val times = if (stat.count == 1) "Lancé 1 fois" else "Lancé ${stat.count} fois"
    val minutes = ((System.currentTimeMillis() - stat.last) / 60_000).coerceAtLeast(0)
    val ago = when {
        minutes < 1 -> "à l'instant"
        minutes < 60 -> "il y a $minutes min"
        minutes < 60 * 24 -> "il y a ${minutes / 60} h"
        else -> "il y a ${minutes / (60 * 24)} j"
    }
    return "$times · $ago"
}

/** Vitrine (grand écran) : le jeu sélectionné en grand, l'heure et les récents. */
@Composable
fun TopScreen() {
    val ctx = LocalContext.current
    val selected by HomeState.selected.collectAsStateWithLifecycle()
    val recent by HomeState.recentItems.collectAsStateWithLifecycle()
    val stats by HomeState.stats.collectAsStateWithLifecycle()
    val apps by HomeState.apps.collectAsStateWithLifecycle()
    val roms by HomeState.romItems.collectAsStateWithLifecycle()
    val animations by HomeState.animations.collectAsStateWithLifecycle()
    val status by produceState(readStatus(ctx)) {
        while (true) {
            delay(15_000)
            value = readStatus(ctx)
        }
    }

    Box(Modifier.fillMaxSize().themedBackground()) {
        // Fondu d'un jeu à l'autre quand le curseur bouge
        Crossfade(
            targetState = selected,
            animationSpec = if (animations) tween(280) else snap(),
            label = "fond",
        ) { s -> ShowcaseBackdrop(s, animations) }

        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 18.dp)) {
            // Batterie, date et heure
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (status.battery >= 0) Chip("🔋 ${status.battery} %")
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text(status.time, color = Txt, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text(status.date, color = Muted, fontSize = 13.sp)
                }
            }

            Crossfade(
                targetState = selected,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                animationSpec = if (animations) tween(220) else snap(),
                label = "fiche",
            ) { s ->
                Box(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                    if (s == null) Welcome()
                    else {
                        // Contenu du dossier sélectionné, pour montrer quelques jaquettes
                        val content = if (!s.pkg.startsWith("folder:")) emptyList() else {
                            val key = s.pkg.removePrefix("folder:")
                            if (key == "apps") apps else HomeState.folderContent(key, roms)
                        }
                        Details(s, content, stats[s.pkg], status.time)
                    }
                }
            }

            if (recent.isNotEmpty()) Recents(recent.take(7))
        }
    }
}

/** La grande image du jeu, sinon sa jaquette agrandie et floutée. */
@Composable
private fun ShowcaseBackdrop(s: AppItem?, animations: Boolean) {
    Box(Modifier.fillMaxSize()) {
        if (s == null) return@Box
        val hero = rememberUserImage(s.hero, 1920)
        if (hero != null) {
            // Zoom très lent, pour que l'image vive un peu
            val zoom = if (!animations) 1f else rememberInfiniteTransition(label = "zoom").animateFloat(
                initialValue = 1f,
                targetValue = 1.07f,
                animationSpec = infiniteRepeatable(tween(18_000, easing = LinearEasing), RepeatMode.Reverse),
                label = "zoom",
            ).value
            Image(
                bitmap = hero,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = zoom
                    scaleY = zoom
                },
            )
            // Voile à gauche : le texte reste lisible sur n'importe quelle image
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(listOf(Bg.copy(alpha = 0.85f), Bg.copy(alpha = 0.35f), Color.Transparent))
                )
            )
        } else {
            Image(
                bitmap = s.tile ?: s.rememberCover() ?: s.icon,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.4f,
                modifier = Modifier.fillMaxSize().blur(70.dp),
            )
        }
        // Halo de la couleur de la sélection
        val tint = toolTint(s.pkg).takeIf { it != Color.Unspecified } ?: tintOf(s.tile ?: s.icon)
        if (tint != Color.Unspecified) {
            Box(
                Modifier.fillMaxSize().drawBehind {
                    val center = Offset(size.width * 0.3f, size.height * 0.5f)
                    drawRect(Brush.radialGradient(listOf(tint.copy(alpha = if (hero != null) 0.2f else 0.55f), Color.Transparent), center, size.width * 0.55f))
                },
            )
        }
        Box(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Bg.copy(alpha = 0.35f), Color.Transparent, Bg.copy(alpha = 0.85f))))
        )
    }
}

@Composable
private fun Details(s: AppItem, content: List<AppItem>, stat: HomeState.PlayStat?, clock: String) {
    val folder = s.pkg.startsWith("folder:")
    val corner = LocalPalette.current.corner.dp
    val cover = s.tile ?: s.rememberCover()
    val hasHero = s.hero != null
    val logo = rememberUserImage(s.logo, 900)

    Row(
        Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (hasHero) Arrangement.Start else Arrangement.spacedBy(36.dp, Alignment.CenterHorizontally),
    ) {
        // Avec une grande image, pas de vignette par-dessus
        if (!hasHero) {
            val animations by HomeState.animations.collectAsStateWithLifecycle()
            val float = if (!animations) 0f else rememberInfiniteTransition(label = "flotte").animateFloat(
                initialValue = -1f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(2_600), RepeatMode.Reverse),
                label = "flotte",
            ).value
            val art = cover ?: s.icon
            val shape = RoundedCornerShape(if (cover != null) 14.dp else corner + 22.dp)
            val ratio = (art.width.toFloat() / art.height).coerceIn(0.6f, 1.6f)
            // Les icônes dessinées des dossiers ont leur propre silhouette : ni découpe ni ombre
            val plain = folder && art === s.icon
            Image(
                bitmap = art,
                contentDescription = null,
                contentScale = if (cover != null) ContentScale.Crop else ContentScale.Fit,
                modifier = Modifier
                    .fillMaxHeight(0.86f)
                    .heightIn(max = 260.dp)
                    .graphicsLayer { translationY = float * 5.dp.toPx() }
                    .aspectRatio(ratio, matchHeightConstraintsFirst = true)
                    .then(
                        if (plain) Modifier
                        else Modifier.shadow(30.dp, shape, ambientColor = Accent, spotColor = Accent).clip(shape)
                    ),
            )
        }
        Column(
            Modifier.weight(1f, fill = false).widthIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (logo != null) {
                Image(
                    bitmap = logo,
                    contentDescription = s.label,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart,
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                )
            } else {
                Text(
                    s.label, color = Txt, fontSize = 36.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(s.system ?: if (s.isGame) "Jeu" else "Application", strong = true)
                if (s.fav) Chip("★ Favori")
            }
            if (s.desc.isNotEmpty()) {
                Text(
                    s.desc, color = Txt.copy(alpha = 0.9f), fontSize = 13.sp, lineHeight = 18.sp,
                    maxLines = 5, overflow = TextOverflow.Ellipsis,
                )
            }
            if (!folder) {
                Text(
                    if (stat == null) "Pas encore lancé" else playLine(stat, clock),
                    color = Muted, fontSize = 14.sp,
                )
            } else {
                // Quelques jeux du dossier : ceux qui ont une image d'abord
                val shown = content.sortedByDescending { it.tile != null || it.coverKey != null }.take(4)
                Row(Modifier.padding(top = 12.dp, start = 4.dp), horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                    shown.forEachIndexed { i, it ->
                        Image(
                            bitmap = it.rememberArt(),
                            contentDescription = it.label,
                            // Les jaquettes remplissent leur carte ; les icônes d'applis restent entières
                            contentScale = if (it.pkg.startsWith("rom:")) ContentScale.Crop else ContentScale.Fit,
                            modifier = Modifier
                                .graphicsLayer {
                                    val from = i - (shown.size - 1) / 2f
                                    rotationZ = from * 6f
                                    translationY = from * from * 3.dp.toPx()
                                }
                                .size(width = 84.dp, height = 112.dp)
                                .shadow(12.dp, RoundedCornerShape(12.dp))
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.5.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(12.dp)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Chip(text: String, strong: Boolean = false) {
    Text(
        text,
        color = if (strong) Accent else Txt,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Panel.copy(alpha = 0.75f))
            .padding(horizontal = 12.dp, vertical = 5.dp),
    )
}

@Composable
private fun Welcome() {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Thor Home", color = Txt, fontSize = 52.sp, fontWeight = FontWeight.Bold)
        Text("Choisis un jeu sur l'autre écran", color = Muted, fontSize = 20.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Recents(recent: List<AppItem>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Récents  ·  Y pour reprendre", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            recent.forEachIndexed { i, it ->
                Column(
                    Modifier.width(60.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    val shape = RoundedCornerShape(14.dp)
                    Image(
                        bitmap = it.rememberThumb(),
                        contentDescription = it.label,
                        contentScale = ContentScale.Crop,
                        // Le dernier lancé est entouré
                        modifier = Modifier.size(56.dp).clip(shape)
                            .border(if (i == 0) 2.dp else 0.dp, if (i == 0) Accent else Color.Transparent, shape),
                    )
                    Text(
                        it.label, color = Muted, fontSize = 10.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
