package com.thor.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** L'animation d'ouverture ne se joue qu'une fois par démarrage de l'application. */
private var introDone = false

private val night = Brush.verticalGradient(listOf(Color(0xFF0B0820), Color(0xFF241252), Color(0xFF0B0820)))

/** Ouverture façon console : le nom apparaît dans des anneaux de lumière, puis tout s'efface. */
@Composable
fun BootIntro(withSound: Boolean) {
    var visible by remember { mutableStateOf(!introDone && HomeState.animations.value) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        val first = !introDone
        introDone = true
        if (first && withSound) Sounds.play(Sounds.Fx.BOOT)
        if (visible) {
            // Au démarrage l'accueil se construit et des images sautent : on avance image par
            // image, d'un pas limité, pour que l'animation soit vue en entier
            withFrameNanos { }
            var last = withFrameNanos { it }
            while (progress.value < 1f) {
                val now = withFrameNanos { it }
                val step = ((now - last) / 1_000_000f).coerceAtMost(50f)
                last = now
                progress.snapTo((progress.value + step / 1_700f).coerceAtMost(1f))
            }
            visible = false
        }
    }
    if (!visible) return
    Box(
        Modifier
            .fillMaxSize()
            // Lecture de l'avancement au dessin seulement : pas de recomposition à chaque image
            .graphicsLayer { alpha = ((1f - progress.value) / 0.2f).coerceIn(0f, 1f) }
            .background(night)
            .drawBehind {
                val p = progress.value
                for (i in 0..2) {
                    val t = ((p - i * 0.12f) / 0.7f).coerceIn(0f, 1f)
                    if (t > 0f) drawCircle(
                        color = Color(0xFF8F6BFF).copy(alpha = (1f - t) * 0.8f),
                        radius = size.minDimension * (0.1f + t * 0.8f),
                        style = Stroke(width = 3.dp.toPx()),
                    )
                }
            }
            // Toucher l'écran passe l'animation
            .pointerInput(Unit) { detectTapGestures { visible = false } },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "Thor Home",
            color = Color.White,
            fontSize = 46.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.graphicsLayer {
                val t = FastOutSlowInEasing.transform((progress.value / 0.45f).coerceIn(0f, 1f))
                alpha = t
                scaleX = 0.8f + 0.2f * t
                scaleY = 0.8f + 0.2f * t
            },
        )
    }
}

/** Pendant qu'un jeu démarre : sa jaquette s'avance en grand. */
@Composable
fun LaunchCurtain(item: AppItem) {
    val progress = remember(item.pkg) { Animatable(0f) }
    LaunchedEffect(item.pkg) { progress.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
    val art = item.tile ?: item.rememberCover() ?: item.icon
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = (progress.value * 2.5f).coerceAtMost(1f) }
            .background(night)
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val shape = RoundedCornerShape(18.dp)
            Image(
                bitmap = art,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(190.dp)
                    .graphicsLayer {
                        scaleX = 0.7f + 0.3f * progress.value
                        scaleY = 0.7f + 0.3f * progress.value
                    }
                    .shadow(24.dp, shape, spotColor = Color(0xFF8F6BFF))
                    .clip(shape),
            )
            Box(Modifier.height(2.dp))
            Text(
                item.label, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text("Lancement…", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
        }
    }
}
