package com.thor.home

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Icône du dossier « Toutes les applis » : neuf petits carrés. */
private val appsIcon: ImageBitmap by lazy {
    val bmp = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val colors = intArrayOf(0xFF5CE1E6.toInt(), 0xFFFF6FCF.toInt(), 0xFFFFE156.toInt(), 0xFF7CFF8A.toInt())
    for (i in 0 until 9) {
        paint.color = colors[i % colors.size]
        val x = 24f + (i % 3) * 52f
        val y = 24f + (i / 3) * 52f
        canvas.drawRoundRect(x, y, x + 40f, y + 40f, 11f, 11f, paint)
    }
    bmp.asImageBitmap()
}

fun allAppsFolder(count: Int) = AppItem(
    label = "Applis", pkg = "folder:apps", icon = appsIcon, isGame = false, system = "$count applications",
)

/** Ce que l'accueil demande à l'écran principal. */
class HomeActions(
    val open: (AppItem) -> Unit,
    val options: (String) -> Unit,
    val add: (page: Int, x: Int, y: Int) -> Unit,
)

private fun selectId(id: String?, items: Map<String, AppItem>) = HomeState.select(id?.let { items[it] })

private fun Modifier.touch(key: Any, onTap: () -> Unit, onHold: () -> Unit): Modifier =
    pointerInput(key) { detectTapGestures(onTap = { onTap() }, onLongPress = { onHold() }) }

/** Contenu d'une case : appli, jeu, dossier ou widget. */
@Composable
private fun SlotContent(slot: Slot, item: AppItem?, roms: Boolean = false) {
    val corner = LocalPalette.current.corner.dp
    val shape = RoundedCornerShape(corner)
    val widget = slot.id.startsWith("widget:")
    val folder = item?.pkg?.startsWith("folder:") == true
    val tool = if (widget || item == null) Color.Unspecified else toolTint(item.pkg)
    val tint = when {
        widget || item == null -> Color.Unspecified
        tool != Color.Unspecified -> tool
        else -> tintOf(item.tile ?: item.icon)
    }
    // Dossiers et outils en couleurs franches, applis et jeux plus doux
    val vivid = folder || tool != Color.Unspecified
    Box(
        Modifier
            .fillMaxSize()
            .tileSurface(tint, shape, vivid)
            .gloss(),
        contentAlignment = Alignment.Center,
    ) {
        when {
            slot.id.startsWith("widget:android:") -> AndroidWidget(slot)
            slot.id.startsWith("widget:") -> ThorWidget(slot.id)
            item != null -> {
                val cover = item.tile ?: item.rememberCover()
                val folder = item.pkg.startsWith("folder:")
                // Jeu sans jaquette : son nom en grand, sinon tous ceux d'une console se ressemblent
                if (cover == null && item.pkg.startsWith("rom:")) {
                    Image(item.icon, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Text(
                        text = (if (item.fav) "★ " else "") + item.label,
                        color = Color.White,
                        fontSize = if (slot.w > 1) 18.sp else 12.sp,
                        lineHeight = if (slot.w > 1) 22.sp else 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        // En bas, sur un voile : les couleurs et le sigle de la console restent visibles
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
                            .padding(horizontal = 5.dp, vertical = 4.dp),
                    )
                    return@Box
                }
                if (cover != null) {
                    Image(cover, item.label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Image(
                        item.icon, item.label, contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 20.dp),
                    )
                }
                Text(
                    text = (if (item.fav) "★ " else "") + item.label,
                    color = if (cover != null || vivid) Color.White else Txt,
                    // Les noms longs (« Game Boy Advance ») tiennent en entier
                    fontSize = if (slot.w > 1) 14.sp else if (item.label.length > 14) 9.5.sp else 11.sp,
                    fontWeight = if (folder) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            if (cover != null) Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))
                            else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)),
                        )
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun ThorWidget(id: String) {
    val ctx = LocalContext.current
    val recent by HomeState.recentItems.collectAsStateWithLifecycle()
    val now by produceState(LocalTime.now()) {
        while (true) {
            delay(5_000)
            value = LocalTime.now()
        }
    }
    if (id == "widget:last") {
        LastPlayed(recent.firstOrNull { it.isGame } ?: recent.firstOrNull())
        return
    }
    Column(
        Modifier.fillMaxSize().padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        when (id) {
            "widget:clock" -> {
                Text(now.format(DateTimeFormatter.ofPattern("HH:mm")), color = Txt, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Text(
                    LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRANCE)),
                    color = Muted, fontSize = 12.sp,
                )
            }
            "widget:battery" -> {
                val level = remember(now) { readStatus(ctx).battery }
                Text(if (level >= 0) "🔋 $level %" else "🔋 ?", color = Txt, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Box(Modifier.padding(top = 8.dp).fillMaxWidth(0.8f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Txt.copy(alpha = 0.15f))) {
                    Box(Modifier.fillMaxWidth(level.coerceIn(0, 100) / 100f).height(8.dp).background(Accent))
                }
            }
            "widget:recent" -> {
                Text("Derniers lancés", color = Muted, fontSize = 11.sp)
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    recent.take(4).forEach { item ->
                        Image(
                            item.rememberThumb(), item.label, contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f, fill = false).size(42.dp).clip(RoundedCornerShape(10.dp))
                                .touch(item.pkg, { HomeState.launch(ctx, item) }, {}),
                        )
                    }
                }
            }
        }
    }
}

/** Grand widget « Reprendre » : la jaquette du dernier jeu lancé. */
@Composable
private fun LastPlayed(item: AppItem?) {
    val ctx = LocalContext.current
    if (item == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Lance un jeu pour le retrouver ici", color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
        return
    }
    Box(Modifier.fillMaxSize().touch(item.pkg, { HomeState.launch(ctx, item) }, {})) {
        Image(item.rememberArt(), item.label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                .padding(10.dp),
        ) {
            Text("▶ REPRENDRE", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(
                item.label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AndroidWidget(slot: Slot) {
    val id = slot.id.removePrefix("widget:android:").toIntOrNull() ?: return
    val ctx = LocalContext.current
    val info = remember(id) { Widgets.manager(ctx).getAppWidgetInfo(id) }
    if (info == null) {
        Text("Widget indisponible", color = Muted, fontSize = 11.sp)
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth.value.toInt()
        val h = maxHeight.value.toInt()
        AndroidView(
            factory = { Widgets.host(it).createView(it, id, info) },
            update = {
                @Suppress("DEPRECATION")
                it.updateAppWidgetSize(null, w, h, w, h)
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** Accueil : cases libres par pages, ou rangée (« volet ») avec les styles type PlayStation / Switch. */
@Composable
fun HomeGrid(items: Map<String, AppItem>, actions: HomeActions, focus: FocusRequester, homeTick: Int) {
    val slots by HomeLayout.slots.collectAsStateWithLifecycle()
    val dock by HomeLayout.dock.collectAsStateWithLifecycle()
    val moving by HomeState.movingId.collectAsStateWithLifecycle()
    val view = LocalView.current
    val layout = LocalPalette.current.layout
    val row = layout == ListLayout.SHELF || layout == ListLayout.CARDS

    var page by rememberSaveable { mutableIntStateOf(0) }
    var cx by rememberSaveable { mutableIntStateOf(0) }
    var cy by rememberSaveable { mutableIntStateOf(0) } // -1 : barre du haut
    var index by rememberSaveable { mutableIntStateOf(0) } // vue en rangée
    LaunchedEffect(homeTick) { if (homeTick > 0) { page = 0; cx = 0; cy = 0; index = 0 } }

    val visible = slots.filter { it.id.startsWith("widget:") || it.id in items }
    val ordered = visible.sortedWith(compareBy<Slot>({ it.page }, { it.y }, { it.x }))
    val dockShown = dock.filter { it in items }
    val pages = maxOf((visible.maxOfOrNull { it.page } ?: 0) + 1, page + 1)
    val under = visible.firstOrNull { it.covers(page, cx, cy) }
    val currentId: String? = when {
        cy < 0 -> dockShown.getOrNull(cx)
        row -> ordered.getOrNull(index)?.id
        else -> under?.id
    }
    LaunchedEffect(currentId, items[currentId]) { selectId(currentId, items) }

    fun click() { Sounds.play(Sounds.Fx.OK) }
    fun tick() { Sounds.play(Sounds.Fx.MOVE) }

    fun activate(id: String?) {
        // Ouvrir un jeu, un dossier ou une appli a son propre son
        if (id == null || id !in items) click()
        if (id == null) actions.add(page, cx, cy.coerceAtLeast(0))
        else if (id == "widget:last") HomeState.resumeLast(view.context)
        else items[id]?.let { actions.open(it) }
    }

    fun move(dx: Int, dy: Int) {
        tick()
        if (row && cy >= 0) {
            when {
                dy < 0 && dockShown.isNotEmpty() -> { cy = -1; cx = 0 }
                dx != 0 -> {
                    val next = (index + dx).coerceIn(0, ordered.size) // ordered.size : la tuile « + »
                    val m = moving
                    if (m != null && next < ordered.size && ordered.getOrNull(index)?.id == m) {
                        HomeLayout.swap(m, ordered[next].id)
                    }
                    index = next
                }
            }
            return
        }
        if (cy < 0) {
            when {
                dy > 0 -> { cy = 0; cx = 0 }
                dx != 0 -> cx = (cx + dx).coerceIn(0, maxOf(dockShown.size - 1, 0))
            }
            return
        }
        // Une grande case compte comme une seule : on saute par-dessus
        val box = if (moving == null) under else null
        if (dy < 0) {
            val y = (box?.y ?: cy) - 1
            if (y >= 0) cy = y else if (dockShown.isNotEmpty() && moving == null) { cy = -1; cx = cx.coerceAtMost(dockShown.size - 1) }
        } else if (dy > 0) {
            val y = if (box != null) box.y + box.h else cy + 1
            if (y < HomeLayout.ROWS) cy = y
        } else if (dx > 0) {
            val x = if (box != null) box.x + box.w else cx + 1
            if (x < HomeLayout.COLS) cx = x else if (page < pages) { page++; cx = 0 }
        } else if (dx < 0) {
            val x = (box?.x ?: cx) - 1
            if (x >= 0) cx = x else if (page > 0) { page--; cx = HomeLayout.COLS - 1 }
        }
    }

    fun drop() {
        val m = moving ?: return
        click()
        if (row || HomeLayout.move(m, page, cx, cy.coerceAtLeast(0))) HomeState.stopMoving()
        else HomeState.noteRomMessage("Pas assez de place ici")
    }

    val keys = Modifier
        .focusRequester(focus)
        .onKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
            when (e.key) {
                Key.DirectionLeft -> move(-1, 0)
                Key.DirectionRight -> move(1, 0)
                Key.DirectionUp -> move(0, -1)
                Key.DirectionDown -> move(0, 1)
                Key.ButtonA, Key.DirectionCenter, Key.Enter -> if (moving != null) drop() else activate(currentId)
                Key.ButtonX, Key.ButtonStart, Key.ButtonSelect ->
                    if (currentId != null) actions.options(currentId) else actions.add(page, cx, cy.coerceAtLeast(0))
                Key.ButtonB, Key.Back -> if (moving != null) HomeState.stopMoving() else return@onKeyEvent false
                Key.ButtonL2 -> if (page > 0) { page--; tick() }
                Key.ButtonR2 -> if (page < pages - 1) { page++; tick() }
                else -> return@onKeyEvent false
            }
            true
        }
        .focusable()

    // Les gestes gardent toujours les valeurs à jour (page, case en déplacement…)
    val onCell by rememberUpdatedState<(Int, Int, Boolean) -> Unit>({ x, y, long ->
        val hit = visible.firstOrNull { it.covers(page, x, y) }
        cx = x
        cy = y
        val m = moving
        when {
            m != null -> drop()
            long -> if (hit != null) actions.options(hit.id) else actions.add(page, x, y)
            else -> activate(hit?.id)
        }
    })

    Column(Modifier.fillMaxSize().then(keys)) {
        // ---- Barre du haut : raccourcis
        if (dockShown.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            ) {
                dockShown.forEachIndexed { i, id ->
                    val item = items.getValue(id)
                    val here = cy < 0 && cx == i
                    val open by rememberUpdatedState<() -> Unit>({ cy = -1; cx = i; activate(id) })
                    val hold by rememberUpdatedState<() -> Unit>({ cy = -1; cx = i; actions.options(id) })
                    Box(
                        Modifier.size(46.dp).then(if (here) Modifier.cursorRing(Accent, LocalPalette.current.corner.dp) else Modifier)
                            .padding(5.dp).touch(id, { open() }, { hold() }),
                    ) {
                        Image(
                            item.rememberThumb(), item.label, contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(9.dp)),
                        )
                    }
                }
            }
        }

        if (row) {
            val state = rememberLazyListState()
            LaunchedEffect(index, ordered.size) {
                if (index > ordered.size) index = ordered.size
                state.animateScrollToItem(maxOf(index - 1, 0))
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                LazyRow(state = state, verticalAlignment = Alignment.CenterVertically) {
                    itemsIndexed(ordered, key = { _, s -> s.id }) { i, s ->
                        val here = cy >= 0 && i == index
                        val side by animateDpAsState(if (here) 190.dp else 118.dp, label = "row")
                        val open by rememberUpdatedState<() -> Unit>({
                            cy = 0; index = i
                            if (moving != null) drop() else activate(s.id)
                        })
                        val hold by rememberUpdatedState<() -> Unit>({ cy = 0; index = i; actions.options(s.id) })
                        Box(
                            Modifier
                                .size(if (s.w > s.h) side * 1.5f else side, side)
                                .then(if (here) Modifier.cursorRing(Accent, LocalPalette.current.corner.dp) else Modifier)
                                .padding(6.dp)
                                .alpha(if (moving == s.id) 0.6f else 1f)
                                .touch(s.id, { open() }, { hold() }),
                        ) { SlotContent(s, items[s.id]) }
                    }
                    item(key = "plus") {
                        val here = cy >= 0 && index == ordered.size
                        val add by rememberUpdatedState<() -> Unit>({ cy = 0; index = ordered.size; actions.add(page, 0, 0) })
                        Box(
                            Modifier.size(118.dp).then(if (here) Modifier.cursorRing(Accent, LocalPalette.current.corner.dp) else Modifier)
                                .padding(6.dp).clip(RoundedCornerShape(16.dp)).background(Panel)
                                .touch("plus", { add() }, { add() }),
                            contentAlignment = Alignment.Center,
                        ) { Text("＋", color = Txt, fontSize = 34.sp) }
                    }
                }
            }
        } else {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val cell: Dp = min(maxWidth / HomeLayout.COLS, maxHeight / HomeLayout.ROWS)
                val dot = Muted.copy(alpha = 0.35f)
                Box(
                    Modifier
                        .size(cell * HomeLayout.COLS, cell * HomeLayout.ROWS)
                        .drawBehind {
                            val step = size.width / (HomeLayout.COLS * 4)
                            var y = 0f
                            while (y <= size.height) {
                                var x = 0f
                                while (x <= size.width) {
                                    drawCircle(dot, 1.2f, Offset(x, y))
                                    x += step
                                }
                                y += step
                            }
                        }
                        // Glisser le doigt change de page
                        .pointerInput(pages) {
                            var total = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { total = 0f },
                                onDragEnd = {
                                    if (total < -80 && page < pages - 1) page++
                                    if (total > 80 && page > 0) page--
                                },
                            ) { _, amount -> total += amount }
                        },
                ) {
                    for (y in 0 until HomeLayout.ROWS) for (x in 0 until HomeLayout.COLS) {
                        Box(
                            Modifier.offset(cell * x, cell * y).size(cell)
                                .touch("$x,$y", { onCell(x, y, false) }, { onCell(x, y, true) }),
                        )
                    }
                    visible.filter { it.page == page && it.id != moving }.forEach { s -> key(s.id) {
                        val zoomed = cy >= 0 && moving == null && s.id == currentId
                        val zoom by animateFloatAsState(if (zoomed) 1.07f else 1f, label = "zoom")
                        Box(
                            Modifier
                                .offset(cell * s.x, cell * s.y)
                                .size(cell * s.w, cell * s.h)
                                .zIndex(if (zoomed) 1f else 0f)
                                .graphicsLayer {
                                    scaleX = zoom
                                    scaleY = zoom
                                }
                                .padding(5.dp)
                                .touch(s, { onCell(s.x, s.y, false) }, { onCell(s.x, s.y, true) })
                                .popIn(page, s.y * HomeLayout.COLS + s.x),
                        ) { SlotContent(s, items[s.id]) }
                    } }
                    val held = visible.firstOrNull { it.id == moving }
                    if (held != null && cy >= 0) {
                        Box(
                            Modifier
                                .offset(cell * cx.coerceAtMost(HomeLayout.COLS - held.w), cell * cy.coerceAtMost(HomeLayout.ROWS - held.h))
                                .size(cell * held.w, cell * held.h)
                                .alpha(0.75f),
                        ) { SlotContent(held, items[held.id]) }
                    }
                    if (cy >= 0) {
                        val box = if (held != null) Slot(held.id, page, cx.coerceAtMost(HomeLayout.COLS - held.w), cy.coerceAtMost(HomeLayout.ROWS - held.h), held.w, held.h)
                        else under ?: Slot("", page, cx, cy)
                        val px by animateDpAsState(cell * box.x, label = "cx")
                        val py by animateDpAsState(cell * box.y, label = "cy")
                        Box(Modifier.offset(px, py).size(cell * box.w, cell * box.h).zIndex(2f).cursorRing(Accent, LocalPalette.current.corner.dp))
                    }
                }
            }
            // Points de pages
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            ) {
                repeat(pages) { p ->
                    Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(if (p == page) Accent else Muted.copy(alpha = 0.4f)))
                }
            }
        }
    }
}

/** Intérieur d'un dossier : tous ses jeux (ou toutes les applis), à la manette ou au doigt. */
@Composable
fun FolderGrid(list: List<AppItem>, tileSize: Int, actions: HomeActions, focus: FocusRequester) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    val state = rememberLazyGridState()
    val current = list.getOrNull(index.coerceIn(0, maxOf(list.size - 1, 0)))
    LaunchedEffect(current) { HomeState.select(current) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = maxOf((maxWidth.value / (tileSize * 1.2f)).toInt(), 2)
        LaunchedEffect(index, list.size) {
            if (index >= list.size) index = maxOf(list.size - 1, 0)
            val shown = state.layoutInfo.visibleItemsInfo
            val full = shown.filter { it.offset.y >= 0 && it.offset.y + it.size.height <= state.layoutInfo.viewportSize.height }
            if (full.none { it.index == index }) state.animateScrollToItem(maxOf(index - columns, 0))
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = state,
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(focus)
                .onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                    fun go(to: Int) { if (to in list.indices) index = to }
                    when (e.key) {
                        Key.DirectionLeft -> go(index - 1)
                        Key.DirectionRight -> go(index + 1)
                        Key.DirectionUp -> go(index - columns)
                        Key.DirectionDown -> go(minOf(index + columns, list.size - 1))
                        Key.ButtonA, Key.DirectionCenter, Key.Enter -> current?.let { actions.open(it) }
                        Key.ButtonX, Key.ButtonStart, Key.ButtonSelect -> current?.let { actions.options(it.pkg) }
                        else -> return@onKeyEvent false
                    }
                    true
                }
                .focusable(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(list, key = { _, a -> a.pkg }) { i, item ->
                val open by rememberUpdatedState<() -> Unit>({ index = i; actions.open(item) })
                val hold by rememberUpdatedState<() -> Unit>({ index = i; actions.options(item.pkg) })
                Box(
                    Modifier
                        .aspectRatio(1f)
                        .then(if (i == index) Modifier.cursorRing(Accent, LocalPalette.current.corner.dp) else Modifier)
                        .zIndex(if (i == index) 1f else 0f)
                        .padding(6.dp)
                        .touch(item.pkg, { open() }, { hold() })
                        .popIn(Unit, i),
                ) { SlotContent(Slot(item.pkg, 0, 0, 0), item) }
            }
        }
        if (list.isEmpty()) {
            Text("Ce dossier est vide.", color = Muted, fontSize = 15.sp, modifier = Modifier.align(Alignment.Center))
        }
    }
}
