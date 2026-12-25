package com.thor.home

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Un élément posé sur l'accueil : appli, ROM, dossier de console ou widget. */
data class Slot(val id: String, val page: Int, val x: Int, val y: Int, val w: Int = 1, val h: Int = 1) {
    fun covers(p: Int, cx: Int, cy: Int): Boolean = p == page && cx in x until x + w && cy in y until y + h
    fun overlaps(o: Slot): Boolean =
        page == o.page && x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h
}

/** Disposition de l'accueil (grille par pages) et barre du haut, gardées d'un démarrage à l'autre. */
object HomeLayout {
    const val COLS = 5
    const val ROWS = 3
    private const val MAX_PAGES = 30

    private lateinit var prefs: SharedPreferences
    private val _slots = MutableStateFlow<List<Slot>>(emptyList())
    val slots: StateFlow<List<Slot>> = _slots.asStateFlow()
    private val _dock = MutableStateFlow<List<String>>(emptyList())
    val dock: StateFlow<List<String>> = _dock.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("layout", Context.MODE_PRIVATE)
        _slots.value = load()
        _dock.value = prefs.getString("dock", "").orEmpty().split("\n").filter { it.isNotBlank() }
    }

    val isNew: Boolean get() = !prefs.getBoolean("filled", false)

    private fun defaultSize(id: String): Pair<Int, Int> = when {
        id.startsWith("widget:android:") -> 2 to 2
        id == "widget:last" -> 2 to 2
        id.startsWith("widget:") -> 2 to 1
        else -> 1 to 1
    }

    private fun fits(s: Slot, others: List<Slot>): Boolean =
        s.x >= 0 && s.y >= 0 && s.x + s.w <= COLS && s.y + s.h <= ROWS && others.none { it.overlaps(s) }

    /** Première place libre à partir de la case donnée. */
    private fun spot(id: String, w: Int, h: Int, page: Int, x: Int, y: Int, taken: List<Slot>): Slot? {
        val start = y.coerceAtLeast(0) * COLS + x.coerceAtLeast(0)
        for (p in page until MAX_PAGES) {
            for (i in (if (p == page) start else 0) until COLS * ROWS) {
                val s = Slot(id, p, i % COLS, i / COLS, w, h)
                if (fits(s, taken)) return s
            }
        }
        // Rien après la case de départ : on reprend depuis le début
        return if (page > 0 || start > 0) spot(id, w, h, 0, 0, 0, taken) else null
    }

    fun has(id: String): Boolean = _slots.value.any { it.id == id }

    fun add(id: String, page: Int = 0, x: Int = 0, y: Int = 0) {
        if (has(id)) return
        val (w, h) = defaultSize(id)
        val slot = spot(id, w, h, page, x, y, _slots.value) ?: return
        store(_slots.value + slot)
    }

    fun remove(id: String) {
        store(_slots.value.filter { it.id != id })
        setDock(_dock.value.filter { it != id })
    }

    fun removeFromHome(id: String) = store(_slots.value.filter { it.id != id })

    /** Déplace un élément ; s'il n'y en a qu'un à l'arrivée et de même taille, ils échangent. */
    fun move(id: String, page: Int, x: Int, y: Int): Boolean {
        val s = _slots.value.firstOrNull { it.id == id } ?: return false
        val target = s.copy(page = page, x = x.coerceIn(0, COLS - s.w), y = y.coerceIn(0, ROWS - s.h))
        val others = _slots.value.filter { it.id != id }
        val hit = others.filter { it.overlaps(target) }
        val next = when {
            hit.isEmpty() -> others + target
            hit.size == 1 && hit[0].w == s.w && hit[0].h == s.h ->
                others.filter { it.id != hit[0].id } +
                    s.copy(page = hit[0].page, x = hit[0].x, y = hit[0].y) +
                    hit[0].copy(page = s.page, x = s.x, y = s.y)
            else -> return false
        }
        store(next)
        return true
    }

    /** Échange deux éléments dans la vue en rangée. */
    fun swap(a: String, b: String) {
        val sa = _slots.value.firstOrNull { it.id == a } ?: return
        val sb = _slots.value.firstOrNull { it.id == b } ?: return
        store(_slots.value.map {
            when (it.id) {
                a -> sa.copy(page = sb.page, x = sb.x, y = sb.y, w = sb.w, h = sb.h)
                b -> sb.copy(page = sa.page, x = sa.x, y = sa.y, w = sa.w, h = sa.h)
                else -> it
            }
        })
    }

    /** Taille suivante qui rentre à cet endroit : 1×1, 2×2, 2×1. */
    fun resize(id: String): Boolean {
        val s = _slots.value.firstOrNull { it.id == id } ?: return false
        val sizes = listOf(1 to 1, 2 to 2, 2 to 1)
        val others = _slots.value.filter { it.id != id }
        val start = sizes.indexOf(s.w to s.h)
        for (k in 1 until sizes.size) {
            val (w, h) = sizes[(start + k) % sizes.size]
            val x = s.x.coerceAtMost(COLS - w)
            val y = s.y.coerceAtMost(ROWS - h)
            val next = s.copy(x = x, y = y, w = w, h = h)
            if (fits(next, others)) {
                store(others + next)
                return true
            }
        }
        return false
    }

    fun toggleDock(id: String) {
        val d = _dock.value
        setDock(if (id in d) d.filter { it != id } else (d + id).takeLast(8))
    }

    private fun setDock(list: List<String>) {
        _dock.value = list
        prefs.edit().putString("dock", list.joinToString("\n")).apply()
    }

    /** Premier démarrage : une horloge, le dossier de toutes les applis et les jeux déjà choisis. */
    fun fillFirstTime(games: List<String>, dockApps: List<String>) {
        if (!isNew) return
        prefs.edit().putBoolean("filled", true).apply()
        add("widget:clock")
        add("folder:apps")
        games.forEach { add(it) }
        setDock(dockApps.take(6))
    }

    /** Les consoles qui viennent d'apparaître sont posées une fois ; retirées, elles ne reviennent pas. */
    fun addNewConsoles(ids: List<String>) {
        val seen = prefs.getStringSet("seen", emptySet()).orEmpty()
        val fresh = ids.filter { it !in seen }
        if (fresh.isEmpty()) return
        prefs.edit().putStringSet("seen", seen + fresh).apply()
        fresh.forEach { add(it) }
    }

    private fun store(list: List<Slot>) {
        _slots.value = list
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("p", it.page).put("x", it.x).put("y", it.y)
                    .put("w", it.w).put("h", it.h)
            )
        }
        prefs.edit().putString("slots", arr.toString()).apply()
    }

    private fun load(): List<Slot> = runCatching {
        val arr = JSONArray(prefs.getString("slots", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Slot(o.getString("id"), o.getInt("p"), o.getInt("x"), o.getInt("y"), o.getInt("w"), o.getInt("h"))
        }
    }.getOrDefault(emptyList())
}
