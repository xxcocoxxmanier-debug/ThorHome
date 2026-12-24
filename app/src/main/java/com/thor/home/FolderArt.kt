package com.thor.home

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface

/** Un style d'icône pour les dossiers de consoles. [full] : l'image couvre toute la case. */
enum class FolderStyle(val label: String, val full: Boolean) {
    CLASSIC("Classique", false),
    COCOON("Cocon", true),
    NEON("Néon", true),
    CONSOLE("Console dessinée", true),
    MOSAIC("Mosaïque de jaquettes", true),
    CARTRIDGE("Cartouche", false),
    DISC("Disque", false),
    PIXEL("Pixel art", true),
    RETRO("Coucher de soleil", true),
    GLASS("Verre", false),
    MINIMAL("Uni", true),
    MONO("Noir et blanc", true),
}

/** Dessine les icônes de dossiers (256×256). */
object FolderArt {
    private const val SIZE = 256
    private const val F = 256f

    fun draw(
        style: FolderStyle,
        key: String,
        hue: Float,
        sigle: String,
        count: Int,
        badge: Bitmap?,
        covers: List<Bitmap>,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val games = if (count > 1) "$count jeux" else "$count jeu"
        when (style) {
            FolderStyle.CLASSIC -> classic(c, hue, sigle, games, count, badge, covers)
            FolderStyle.COCOON -> cocoon(c, hue, sigle, games, badge)
            FolderStyle.NEON -> neon(c, hue, sigle, games)
            FolderStyle.CONSOLE -> console(c, key, hue, sigle, badge)
            FolderStyle.MOSAIC -> mosaic(c, hue, sigle, covers)
            FolderStyle.CARTRIDGE -> cartridge(c, hue, sigle, games, covers)
            FolderStyle.DISC -> disc(c, hue, sigle, games)
            FolderStyle.PIXEL -> pixel(c, hue, sigle)
            FolderStyle.RETRO -> retro(c, hue, sigle, games)
            FolderStyle.GLASS -> glass(c, hue, sigle, games)
            FolderStyle.MINIMAL -> minimal(c, hue, sigle, games)
            FolderStyle.MONO -> mono(c, sigle, games)
        }
        return bmp
    }

    // ------------------------------------------------------------ outils

    private fun hsv(hue: Float, sat: Float, v: Float, alpha: Int = 255) =
        Color.HSVToColor(alpha, floatArrayOf((hue + 360f) % 360f, sat, v))

    private fun paint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun stroke(color: Int, width: Float) = paint(color).apply {
        style = Paint.Style.STROKE
        strokeWidth = width
    }

    private fun gradient(top: Int, bottom: Int, y0: Float = 0f, y1: Float = F) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, y0, 0f, y1, top, bottom, Shader.TileMode.CLAMP) }

    /** Texte centré, réduit s'il dépasse la largeur donnée. */
    private fun label(
        c: Canvas, text: String, cx: Float, y: Float, size: Float, maxWidth: Float,
        color: Int = Color.WHITE, shadow: Int = Color.argb(120, 0, 0, 0),
    ) {
        val p = paint(color).apply {
            textSize = size
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setShadowLayer(8f, 0f, 3f, shadow)
        }
        val w = p.measureText(text)
        if (w > maxWidth) p.textSize = size * maxWidth / w
        c.drawText(text, cx, y, p)
    }

    /** Image recadrée au centre pour remplir [dst]. */
    private fun cover(c: Canvas, image: Bitmap, dst: RectF) {
        val target = dst.width() / dst.height()
        val have = image.width.toFloat() / image.height
        val src = if (have > target) {
            val w = (image.height * target).toInt()
            Rect((image.width - w) / 2, 0, (image.width + w) / 2, image.height)
        } else {
            val h = (image.width / target).toInt()
            Rect(0, (image.height - h) / 2, image.width, (image.height + h) / 2)
        }
        c.drawBitmap(image, src, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }

    private fun drawBadge(c: Canvas, badge: Bitmap?, cx: Float, cy: Float, r: Float) {
        if (badge == null) return
        c.drawCircle(cx, cy, r, paint(Color.WHITE))
        val h = r * 0.72f
        c.drawBitmap(badge, null, RectF(cx - h, cy - h, cx + h, cy + h), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }

    // ------------------------------------------------------------ styles

    private fun classic(
        c: Canvas, hue: Float, sigle: String, games: String, count: Int, badge: Bitmap?, covers: List<Bitmap>,
    ) {
        val back = Path().apply {
            addRoundRect(RectF(14f, 64f, 242f, 236f), 28f, 28f, Path.Direction.CW)
            addRoundRect(RectF(14f, 40f, 118f, 92f), 20f, 20f, Path.Direction.CW)
        }
        c.drawPath(back, paint(hsv(hue, 0.78f, 0.48f)))

        // Cartes qui dépassent : de gauche à droite, celle du milieu au-dessus des autres
        val cards = minOf(3, maxOf(1, count))
        val w = 84f
        val h = 116f
        val slots = when (cards) {
            1 -> listOf(128f to 0f)
            2 -> listOf(92f to -8f, 164f to 8f)
            else -> listOf(62f to -11f, 194f to 11f, 128f to 0f)
        }
        slots.forEachIndexed { i, (cx, rot) ->
            val image = covers.getOrNull(if (cards == 3) (i + 1) % 3 else i)
            val rect = RectF(cx - w / 2, 150f - h, cx + w / 2, 150f)
            c.save()
            c.rotate(rot, cx, 150f)
            c.save()
            c.clipPath(Path().apply { addRoundRect(rect, 12f, 12f, Path.Direction.CW) })
            if (image != null) cover(c, image, rect)
            else {
                c.drawRect(rect, paint(Color.argb(235, 255, 255, 255)))
                c.drawRect(RectF(rect.left, rect.top, rect.right, rect.top + 30f), paint(hsv(hue, 0.35f, 0.95f)))
            }
            c.restore()
            c.drawRoundRect(rect, 12f, 12f, stroke(Color.argb(200, 255, 255, 255), 3f))
            c.restore()
        }

        val front = RectF(14f, 122f, 242f, 236f)
        c.drawRoundRect(front, 28f, 28f, gradient(hsv(hue, 0.42f, 0.98f), hsv(hue, 0.78f, 0.70f), front.top, front.bottom))
        c.drawRoundRect(RectF(18f, 126f, 238f, 232f), 25f, 25f, stroke(Color.argb(90, 255, 255, 255), 2.5f))
        label(c, sigle, 110f, 188f, 64f, 150f)
        label(c, games, 110f, 222f, 26f, 150f)
        drawBadge(c, badge, F - 52f, 140f, 36f)
    }

    private fun cocoon(c: Canvas, hue: Float, sigle: String, games: String, badge: Bitmap?) {
        c.drawRect(0f, 0f, F, F, gradient(hsv(hue, 0.70f, 0.55f), hsv(hue + 40f, 0.85f, 0.16f)))
        c.drawCircle(200f, 40f, 110f, paint(Color.argb(28, 255, 255, 255)))
        c.drawCircle(30f, 230f, 80f, paint(Color.argb(20, 255, 255, 255)))
        label(c, sigle, 128f, 132f, 96f, 200f, shadow = hsv(hue, 0.9f, 1f))
        c.drawRoundRect(RectF(72f, 152f, 184f, 160f), 4f, 4f, paint(hsv(hue + 40f, 0.55f, 1f)))
        label(c, games, 128f, 192f, 24f, 180f, Color.argb(220, 255, 255, 255))
        drawBadge(c, badge, 218f, 38f, 24f)
        c.drawRoundRect(RectF(24f, 12f, 232f, 244f), 30f, 30f, stroke(hsv(hue, 0.45f, 1f, 200), 6f))
    }

    private fun neon(c: Canvas, hue: Float, sigle: String, games: String) {
        c.drawColor(Color.rgb(8, 8, 18))
        val glow = hsv(hue, 0.85f, 1f)
        // Halo : plusieurs contours de plus en plus fins et opaques
        listOf(18f to 40, 11f to 80, 5f to 255).forEach { (w, a) ->
            c.drawRoundRect(RectF(26f, 26f, 230f, 230f), 36f, 36f, stroke(hsv(hue, 0.85f, 1f, a), w))
        }
        label(c, sigle, 128f, 140f, 84f, 170f, shadow = glow)
        label(c, sigle, 128f, 140f, 84f, 170f, shadow = glow)
        label(c, games, 128f, 188f, 24f, 160f, glow, glow)
    }

    private fun console(c: Canvas, key: String, hue: Float, sigle: String, badge: Bitmap?) {
        c.drawRect(0f, 0f, F, F, gradient(hsv(hue, 0.35f, 0.98f), hsv(hue, 0.75f, 0.55f)))
        val shell = paint(Color.rgb(245, 245, 250))
        val dark = paint(Color.rgb(40, 42, 54))
        val screen = paint(hsv(hue, 0.65f, 0.35f))
        fun pad(cx: Float, cy: Float) {
            c.drawRect(cx - 13f, cy - 4f, cx + 13f, cy + 4f, dark)
            c.drawRect(cx - 4f, cy - 13f, cx + 4f, cy + 13f, dark)
        }
        fun buttons(cx: Float, cy: Float) {
            listOf(0f to -10f, 10f to 0f, 0f to 10f, -10f to 0f).forEach { (dx, dy) ->
                c.drawCircle(cx + dx, cy + dy, 5f, dark)
            }
        }
        // La console est dessinée en plus petit : le nom de la case ne doit pas cacher le sigle
        c.save()
        c.scale(0.8f, 0.8f, 128f, 0f)
        when (key) {
            // Deux écrans
            "nds", "n3ds", "wiiu" -> {
                c.drawRoundRect(RectF(50f, 18f, 206f, 98f), 14f, 14f, shell)
                c.drawRoundRect(RectF(64f, 28f, 192f, 88f), 4f, 4f, screen)
                c.drawRoundRect(RectF(50f, 102f, 206f, 182f), 14f, 14f, shell)
                c.drawRoundRect(RectF(94f, 112f, 162f, 170f), 4f, 4f, screen)
                pad(73f, 136f)
                buttons(184f, 136f)
            }
            // Portables à l'italienne
            "gb", "gbc" -> {
                c.drawRoundRect(RectF(72f, 14f, 184f, 188f), 14f, 14f, shell)
                c.drawRoundRect(RectF(86f, 28f, 170f, 100f), 6f, 6f, screen)
                pad(102f, 140f)
                c.drawCircle(150f, 148f, 9f, dark)
                c.drawCircle(168f, 132f, 9f, dark)
            }
            // Portables horizontales
            "gba", "psp", "vita", "switch", "gg" -> {
                c.drawRoundRect(RectF(14f, 46f, 242f, 162f), 40f, 40f, shell)
                c.drawRoundRect(RectF(76f, 60f, 180f, 148f), 6f, 6f, screen)
                pad(46f, 92f)
                buttons(210f, 112f)
            }
            // Borne d'arcade
            "arcade" -> {
                c.drawRoundRect(RectF(66f, 14f, 190f, 188f), 12f, 12f, shell)
                c.drawRoundRect(RectF(80f, 36f, 176f, 108f), 6f, 6f, screen)
                c.drawRect(94f, 130f, 102f, 150f, dark)
                c.drawCircle(98f, 126f, 11f, paint(Color.rgb(220, 60, 60)))
                c.drawCircle(136f, 140f, 9f, dark)
                c.drawCircle(160f, 140f, 9f, dark)
            }
            // Console de salon : une manette
            else -> {
                c.drawRoundRect(RectF(34f, 56f, 222f, 138f), 40f, 40f, shell)
                c.drawCircle(62f, 140f, 36f, shell)
                c.drawCircle(194f, 140f, 36f, shell)
                pad(76f, 94f)
                buttons(180f, 94f)
                c.drawCircle(108f, 122f, 13f, dark)
                c.drawCircle(148f, 122f, 13f, dark)
            }
        }
        c.restore()
        label(c, sigle, 128f, 198f, 44f, 190f)
        drawBadge(c, badge, 222f, 34f, 24f)
    }

    private fun mosaic(c: Canvas, hue: Float, sigle: String, covers: List<Bitmap>) {
        c.drawRect(0f, 0f, F, F, gradient(hsv(hue, 0.60f, 0.70f), hsv(hue, 0.85f, 0.25f)))
        val cells = listOf(
            RectF(0f, 0f, 127f, 127f), RectF(129f, 0f, F, 127f),
            RectF(0f, 129f, 127f, F), RectF(129f, 129f, F, F),
        )
        if (covers.size == 1) cover(c, covers[0], RectF(0f, 0f, F, F))
        else cells.forEachIndexed { i, r -> covers.getOrNull(i)?.let { cover(c, it, r) } }
        c.drawRoundRect(RectF(52f, 90f, 204f, 166f), 22f, 22f, paint(hsv(hue, 0.75f, 0.45f, 230)))
        label(c, sigle, 128f, 149f, 56f, 134f)
    }

    private fun cartridge(c: Canvas, hue: Float, sigle: String, games: String, covers: List<Bitmap>) {
        val body = Path().apply {
            moveTo(40f, 20f); lineTo(196f, 20f); lineTo(218f, 42f); lineTo(218f, 236f); lineTo(40f, 236f); close()
        }
        c.drawPath(body, gradient(hsv(hue, 0.45f, 0.80f), hsv(hue, 0.70f, 0.40f)))
        c.drawPath(body, stroke(Color.argb(130, 255, 255, 255), 3f))
        for (i in 0..3) c.drawRect(70f, 30f + i * 9f, 186f, 34f + i * 9f, paint(Color.argb(60, 0, 0, 0)))
        val sticker = RectF(56f, 74f, 202f, 204f)
        c.save()
        c.clipPath(Path().apply { addRoundRect(sticker, 14f, 14f, Path.Direction.CW) })
        val first = covers.firstOrNull()
        if (first != null) cover(c, first, sticker) else c.drawRect(sticker, paint(Color.WHITE))
        c.drawRect(sticker.left, 158f, sticker.right, sticker.bottom, paint(hsv(hue, 0.80f, 0.30f, 235)))
        c.restore()
        label(c, sigle, 129f, 193f, 36f, 130f)
        label(c, games, 129f, 226f, 18f, 130f)
    }

    private fun disc(c: Canvas, hue: Float, sigle: String, games: String) {
        c.drawCircle(128f, 128f, 118f, gradient(hsv(hue, 0.25f, 1f), hsv(hue + 70f, 0.60f, 0.70f)))
        val arc = RectF(38f, 38f, 218f, 218f)
        c.drawArc(arc, 200f, 55f, false, stroke(Color.argb(110, 255, 255, 255), 34f))
        c.drawArc(arc, 20f, 55f, false, stroke(Color.argb(70, 255, 255, 255), 34f))
        c.drawCircle(128f, 128f, 116f, stroke(Color.argb(160, 255, 255, 255), 4f))
        c.drawCircle(128f, 128f, 30f, paint(Color.rgb(30, 32, 44)))
        c.drawCircle(128f, 128f, 40f, stroke(Color.argb(150, 255, 255, 255), 6f))
        label(c, sigle, 128f, 82f, 48f, 150f)
        label(c, games, 128f, 204f, 24f, 130f)
    }

    private fun pixel(c: Canvas, hue: Float, sigle: String) {
        // Dessiné en tout petit puis agrandi sans lissage : de vrais gros pixels
        val s = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
        val p = Canvas(s)
        fun box(l: Int, t: Int, r: Int, b: Int, color: Int) =
            p.drawRect(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat(), Paint().apply { this.color = color })
        box(0, 0, 48, 48, hsv(hue, 0.55f, 0.25f))
        box(6, 8, 20, 13, hsv(hue, 0.60f, 0.95f))
        box(6, 12, 42, 40, hsv(hue, 0.60f, 0.95f))
        box(6, 17, 42, 19, hsv(hue, 0.35f, 1f))
        box(8, 38, 42, 40, hsv(hue, 0.75f, 0.60f))
        box(40, 14, 42, 40, hsv(hue, 0.75f, 0.60f))
        val text = Paint().apply {
            color = Color.WHITE
            textSize = 13f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.MONOSPACE
            isFakeBoldText = true
            setShadowLayer(0.1f, 1f, 1f, Color.BLACK)
        }
        val w = text.measureText(sigle)
        if (w > 32f) text.textSize = 13f * 32f / w
        p.drawText(sigle, 24f, 33f, text)
        c.drawBitmap(s, null, RectF(0f, 0f, F, F), Paint().apply { isFilterBitmap = false })
    }

    private fun retro(c: Canvas, hue: Float, sigle: String, games: String) {
        c.drawRect(0f, 0f, F, F, gradient(hsv(hue + 220f, 0.75f, 0.25f), hsv(hue, 0.80f, 0.75f)))
        c.drawCircle(128f, 150f, 78f, gradient(Color.rgb(255, 230, 90), Color.rgb(255, 70, 130), 72f, 228f))
        val cut = paint(hsv(hue + 220f, 0.75f, 0.22f))
        for (i in 0..4) c.drawRect(40f, 150f + i * 15f, 216f, 153f + i * 16f, cut)
        c.drawRect(0f, 190f, F, F, paint(Color.rgb(18, 10, 34)))
        val grid = stroke(hsv(hue, 0.70f, 1f, 160), 2f)
        for (y in listOf(192f, 204f, 222f, 248f)) c.drawLine(0f, y, F, y, grid)
        for (i in -4..4) c.drawLine(128f + i * 14f, 190f, 128f + i * 48f, F, grid)
        label(c, sigle, 128f, 88f, 76f, 220f, shadow = Color.rgb(255, 40, 140))
        label(c, games, 128f, 118f, 22f, 160f)
    }

    private fun glass(c: Canvas, hue: Float, sigle: String, games: String) {
        c.drawCircle(84f, 86f, 66f, paint(hsv(hue, 0.70f, 1f, 230)))
        c.drawCircle(178f, 178f, 58f, paint(hsv(hue + 60f, 0.65f, 1f, 210)))
        val pane = RectF(30f, 48f, 226f, 212f)
        c.drawRoundRect(pane, 34f, 34f, gradient(Color.argb(150, 255, 255, 255), Color.argb(55, 255, 255, 255), 48f, 212f))
        c.drawRoundRect(pane, 34f, 34f, stroke(Color.argb(200, 255, 255, 255), 3f))
        label(c, sigle, 128f, 148f, 70f, 170f, shadow = Color.argb(170, 0, 0, 0))
        label(c, games, 128f, 188f, 24f, 160f)
    }

    private fun minimal(c: Canvas, hue: Float, sigle: String, games: String) {
        c.drawColor(hsv(hue, 0.55f, 0.72f))
        label(c, sigle, 128f, 146f, 88f, 210f, shadow = Color.TRANSPARENT)
        label(c, games, 128f, 190f, 24f, 180f, Color.argb(210, 255, 255, 255), Color.TRANSPARENT)
    }

    private fun mono(c: Canvas, sigle: String, games: String) {
        c.drawColor(Color.rgb(14, 14, 16))
        c.drawRoundRect(RectF(18f, 18f, 238f, 238f), 20f, 20f, stroke(Color.WHITE, 4f))
        label(c, sigle, 128f, 142f, 80f, 186f)
        c.drawRect(96f, 164f, 160f, 168f, paint(Color.WHITE))
        label(c, games, 128f, 204f, 22f, 160f, Color.rgb(170, 170, 175))
    }
}
