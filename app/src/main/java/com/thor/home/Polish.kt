package com.thor.home

import android.graphics.Color as AColor
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.WeakHashMap

/* Habillage des tuiles : couleurs tirées des images, relief, curseur lumineux et apparition. */

private val tints = WeakHashMap<ImageBitmap, Color>()

/** Couleur dominante d'une image (les pixels vifs comptent davantage). Grise : [Color.Unspecified]. */
fun tintOf(image: ImageBitmap): Color = tints.getOrPut(image) {
    runCatching {
        val bmp = image.asAndroidBitmap()
        var r = 0f
        var g = 0f
        var b = 0f
        var total = 0f
        val hsv = FloatArray(3)
        for (i in 0 until 20) for (j in 0 until 20) {
            val p = bmp.getPixel(i * (bmp.width - 1) / 19, j * (bmp.height - 1) / 19)
            if (AColor.alpha(p) < 128) continue
            AColor.colorToHSV(p, hsv)
            val w = hsv[1] * hsv[1] * hsv[2]
            r += AColor.red(p) * w
            g += AColor.green(p) * w
            b += AColor.blue(p) * w
            total += w
        }
        if (total < 4f) return@runCatching Color.Unspecified
        AColor.colorToHSV(AColor.rgb((r / total).toInt(), (g / total).toInt(), (b / total).toInt()), hsv)
        if (hsv[1] < 0.2f) Color.Unspecified
        else Color(AColor.HSVToColor(floatArrayOf(hsv[0], hsv[1].coerceIn(0.55f, 0.85f), hsv[2].coerceIn(0.65f, 0.92f))))
    }.getOrDefault(Color.Unspecified)
}

/** Couleurs fixes des outils de l'accueil. */
fun toolTint(pkg: String): Color = when (pkg) {
    "folder:apps" -> Color(0xFF7C5CFF)
    IMAGE_TOOL -> Color(0xFFFF5C8A)
    SEARCH_TOOL -> Color(0xFF2E9BFF)
    RANDOM_TOOL -> Color(0xFF22C58B)
    else -> Color.Unspecified
}

/** Tuile en relief : ombre, dégradé de couleur et liseré clair. `vivid` : couleur franche. */
@Composable
fun Modifier.tileSurface(tint: Color, shape: Shape, vivid: Boolean): Modifier {
    val base = Panel.copy(alpha = 1f)
    val top: Color
    val bottom: Color
    when {
        tint == Color.Unspecified -> {
            top = lerp(base, Color.White, 0.10f)
            bottom = base
        }
        vivid -> {
            top = lerp(tint, Color.White, 0.12f)
            bottom = lerp(tint, Color.Black, 0.38f)
        }
        else -> {
            top = lerp(base, tint, 0.42f)
            bottom = lerp(base, tint, 0.14f)
        }
    }
    return this
        .shadow(8.dp, shape)
        .clip(shape)
        .background(Brush.verticalGradient(listOf(top, bottom)))
        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.5f), Color.White.copy(alpha = 0.08f))), shape)
}

/** Reflet brillant sur la moitié haute. */
fun Modifier.gloss(): Modifier = drawWithContent {
    drawContent()
    drawRect(
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent), endY = size.height * 0.45f),
        size = Size(size.width, size.height * 0.45f),
    )
}

/** Le curseur : un contour blanc entouré d'un halo de la couleur du thème. */
fun Modifier.cursorRing(color: Color, radius: Dp): Modifier = drawWithContent {
    drawContent()
    val inset = 2.dp.toPx()
    val r = CornerRadius(radius.toPx() + 3.dp.toPx())
    val at = Offset(inset, inset)
    val box = Size(size.width - inset * 2, size.height - inset * 2)
    for ((width, alpha) in listOf(12f to 0.14f, 8f to 0.28f, 5f to 0.9f)) {
        drawRoundRect(color.copy(alpha = alpha), at, box, r, style = Stroke(width.dp.toPx()))
    }
    drawRoundRect(Color.White, at, box, r, style = Stroke(2.dp.toPx()))
}

/** Les tuiles arrivent l'une après l'autre quand on change de page ou de dossier. */
@Composable
fun Modifier.popIn(key: Any, order: Int): Modifier {
    val animations by HomeState.animations.collectAsStateWithLifecycle()
    val t = remember(key) { Animatable(if (animations) 0f else 1f) }
    LaunchedEffect(key) {
        t.animateTo(1f, tween(260, delayMillis = order.coerceAtMost(14) * 28, easing = FastOutSlowInEasing))
    }
    return graphicsLayer {
        alpha = t.value
        translationY = (1f - t.value) * 18.dp.toPx()
        val k = 0.86f + 0.14f * t.value
        scaleX = k
        scaleY = k
    }
}
