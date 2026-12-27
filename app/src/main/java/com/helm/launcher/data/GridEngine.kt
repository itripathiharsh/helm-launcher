package com.helm.launcher.data

/**
 * Pure layout rules for the dashboard grid. A page that comes out of here never has a tile
 * out of bounds, below its minimum size, or on top of another tile.
 */
object GridEngine {

    fun isValid(page: Page, form: FormFactor): Boolean =
        page.tiles.all { it.fits(form) && it.w >= it.type.minW && it.h >= it.type.minH } &&
            page.tiles.indices.none { a -> (a + 1 until page.tiles.size).any { b -> page.tiles[a].overlaps(page.tiles[b]) } }

    /**
     * Puts [moved] where the user dropped it and re-homes anything underneath.
     * Returns null when the others cannot be re-homed, so the caller can snap back.
     */
    fun place(page: Page, moved: Tile, form: FormFactor): Page? {
        val target = clamp(moved, form)
        val before = page.tiles.firstOrNull { it.id == target.id }
        val others = page.tiles.filter { it.id != target.id }
        val (hit, clear) = others.partition { it.overlaps(target) }
        if (hit.isEmpty()) return Page(clear + target).ordered()

        // A straight swap feels most natural when one tile lands on another.
        if (hit.size == 1 && before != null) {
            val swapped = clamp(hit[0].copy(x = before.x, y = before.y), form)
            if (!swapped.overlaps(target) && clear.none { it.overlaps(swapped) }) {
                return Page(clear + swapped + target).ordered()
            }
        }
        val placed = (clear + target).toMutableList()
        for (tile in hit.sortedByDescending { it.w * it.h }) {
            placed += nearestFit(tile, placed, form) ?: return null
        }
        return Page(placed).ordered()
    }

    /** Resizes without disturbing neighbours: growth stops at the first obstacle. */
    fun resize(page: Page, id: Int, w: Int, h: Int, form: FormFactor): Page {
        val tile = page.tiles.firstOrNull { it.id == id } ?: return page
        val others = page.tiles.filter { it.id != id }
        val wantW = w.coerceIn(tile.type.minW, form.cols - tile.x)
        val wantH = h.coerceIn(tile.type.minH, form.rows - tile.y)
        var best = tile
        for (cw in tile.type.minW..wantW) for (ch in tile.type.minH..wantH) {
            val c = tile.copy(w = cw, h = ch)
            if (others.any { it.overlaps(c) }) continue
            if (distance(c, wantW, wantH) < distance(best, wantW, wantH)) best = c
        }
        return Page(others + best).ordered()
    }

    /** Adds a widget at its default size, shrinking towards the minimum if the page is crowded. */
    fun add(page: Page, type: WidgetType, form: FormFactor, app: String? = null, appWidgetId: Int? = null): Page? {
        val id = (page.tiles.maxOfOrNull { it.id } ?: 0) + 1
        val want = Tile(id, type, 0, 0, minOf(type.defW, form.cols), minOf(type.defH, form.rows), app, appWidgetId)
        val spot = nearestFit(want, page.tiles, form) ?: return null
        return Page(page.tiles + spot).ordered()
    }

    fun remove(page: Page, id: Int): Page = Page(page.tiles.filter { it.id != id })

    /** Repairs a page from an older version or a hand-edited backup instead of rejecting it. */
    fun sanitise(page: Page, form: FormFactor): Page {
        val placed = mutableListOf<Tile>()
        val seen = mutableSetOf<Int>()
        for (raw in page.tiles) {
            var t = raw
            if (!seen.add(t.id)) {
                t = t.copy(id = (page.tiles.maxOf { it.id } + 1).let { m -> generateSequence(m) { it + 1 }.first { it !in seen } })
                seen += t.id
            }
            t = clamp(t, form)
            val ok = if (placed.none { it.overlaps(t) }) t else nearestFit(t, placed, form)
            if (ok != null) placed += ok
        }
        return Page(placed).ordered()
    }

    /** Mirrors a page left-to-right so the important tiles sit next to the driver. */
    fun mirror(page: Page, form: FormFactor): Page =
        Page(page.tiles.map { it.copy(x = form.cols - it.x - it.w) }).ordered()

    private fun clamp(t: Tile, form: FormFactor): Tile {
        val w = t.w.coerceIn(minOf(t.type.minW, form.cols), form.cols)
        val h = t.h.coerceIn(minOf(t.type.minH, form.rows), form.rows)
        return t.copy(w = w, h = h, x = t.x.coerceIn(0, form.cols - w), y = t.y.coerceIn(0, form.rows - h))
    }

    /** Largest size that fits anywhere, then the free spot closest to where the tile already was. */
    private fun nearestFit(t: Tile, placed: List<Tile>, form: FormFactor): Tile? {
        val sizes = buildList {
            for (w in t.type.minW..maxOf(t.w, t.type.minW)) for (h in t.type.minH..maxOf(t.h, t.type.minH)) add(w to h)
        }.sortedByDescending { (w, h) -> w * h }
        for ((w, h) in sizes) {
            var best: Tile? = null
            var bestD = Int.MAX_VALUE
            for (y in 0..form.rows - h) for (x in 0..form.cols - w) {
                val c = t.copy(x = x, y = y, w = w, h = h)
                if (placed.any { it.overlaps(c) }) continue
                val d = (x - t.x) * (x - t.x) + (y - t.y) * (y - t.y)
                if (d < bestD) { bestD = d; best = c }
            }
            if (best != null) return best
        }
        return null
    }

    private fun distance(t: Tile, w: Int, h: Int) = kotlin.math.abs(t.w - w) + kotlin.math.abs(t.h - h)

    private fun Page.ordered() = Page(tiles.sortedWith(compareBy({ it.y }, { it.x })))
}
