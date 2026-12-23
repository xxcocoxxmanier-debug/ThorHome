package com.thor.home

import android.app.Activity
import androidx.compose.foundation.Image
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
        (ctx as? Activity)?.setShowcaseWindow(!isInterface)
    }
    if (isInterface) BottomScreen() else TopScreen()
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

/** Vitrine (grand écran) : fond flouté du jeu sélectionné, grande icône, récents. */
@Composable
fun TopScreen() {
    val ctx = LocalContext.current
    val selected by HomeState.selected.collectAsStateWithLifecycle()
    val recent by HomeState.recentItems.collectAsStateWithLifecycle()
    val stats by HomeState.stats.collectAsStateWithLifecycle()
    val status by produceState(readStatus(ctx)) {
        while (true) {
            delay(15_000)
            value = readStatus(ctx)
        }
    }
    val corner = LocalPalette.current.corner.dp

    Box(Modifier.fillMaxSize().themedBackground()) {
        val s = selected
        // Jaquette : déjà chargée pour une app, chargée à la demande pour une ROM
        val sCover = s?.tile ?: s?.rememberCover()
        // Images personnelles : grande image et logo
        val hero = rememberUserImage(s?.hero, 1920)
        val logo = rememberUserImage(s?.logo, 900)
        if (hero != null) {
            Image(
                bitmap = hero,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (s != null) {
            // Fond : la jaquette (ou l'icône) du jeu, énorme et floutée
            Image(
                bitmap = sCover ?: s.icon,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.35f,
                modifier = Modifier.fillMaxSize().blur(70.dp),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Bg.copy(alpha = 0.8f))))
        )

        // Heure + date
        Column(
            modifier = Modifier.align(Alignment.TopEnd).padding(28.dp),
            horizontalAlignment = Alignment.End,
        ) {
            Text(status.time, color = Txt, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Text(status.date, color = Muted, fontSize = 15.sp)
        }

        // Jeu sélectionné
        Row(
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(44.dp),
        ) {
            if (s != null) {
                val cover = sCover
                if (hero != null) {
                    // La grande image suffit : pas de vignette par-dessus
                } else if (cover != null) {
                    // Jaquette : on garde ses proportions (portrait en général)
                    val coverShape = RoundedCornerShape(14.dp)
                    Image(
                        bitmap = cover,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .height(260.dp)
                            .aspectRatio(cover.width.toFloat() / cover.height.toFloat())
                            .shadow(30.dp, coverShape, ambientColor = Accent, spotColor = Accent)
                            .clip(coverShape),
                    )
                } else if (s.pkg.startsWith("folder:")) {
                    // Icône de dossier : sa silhouette n'est pas carrée, donc ni découpe ni ombre rectangulaire
                    Image(
                        bitmap = s.icon,
                        contentDescription = null,
                        modifier = Modifier.size(240.dp),
                    )
                } else {
                    val shape = RoundedCornerShape(corner + 22.dp)
                    Image(
                        bitmap = s.icon,
                        contentDescription = null,
                        modifier = Modifier
                            .size(210.dp)
                            .shadow(30.dp, shape, ambientColor = Accent, spotColor = Accent)
                            .clip(shape),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (logo != null) {
                        Image(
                            bitmap = logo,
                            contentDescription = s.label,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.width(340.dp).height(150.dp),
                        )
                    } else {
                        Text(
                            text = (if (s.fav) "★ " else "") + s.label,
                            color = Txt,
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = s.system ?: if (s.isGame) "Jeu" else "Application",
                        color = Accent,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    if (s.desc.isNotEmpty()) {
                        Text(
                            text = s.desc,
                            color = Txt.copy(alpha = 0.9f),
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(420.dp),
                        )
                    }
                    val stat = stats[s.pkg]
                    if (!s.pkg.startsWith("folder:")) {
                        Text(
                            text = if (stat == null) "Pas encore lancé" else playLine(stat, status.time),
                            color = Muted,
                            fontSize = 16.sp,
                        )
                    }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Thor Home", color = Txt, fontSize = 52.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Choisis un jeu sur l'autre écran",
                        color = Muted,
                        fontSize = 20.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        // Récents
        if (recent.isNotEmpty()) {
            Column(
                modifier = Modifier.align(Alignment.BottomStart).padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Récents", color = Muted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    recent.take(7).forEach {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Image(
                                bitmap = it.tile ?: it.icon,
                                contentDescription = it.label,
                                modifier = Modifier.size(60.dp).clip(RoundedCornerShape(16.dp)),
                            )
                            Text(
                                it.label,
                                color = Muted,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.size(width = 64.dp, height = 14.dp),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}
