package com.shiva.vyomplus.launcher

/*
 * The home screen grid. Plain Kotlin with no Android imports, so every placement rule is unit-tested.
 * All operations return a new layout; the ones that can fail return null and change nothing.
 */

enum class ItemType { APP, WIDGET, FOLDER }

/** [ref] is a package name (APP), an appWidgetId (WIDGET) or a folder id (FOLDER). */
data class Item(
    val id: Long, val type: ItemType, val ref: String,
    val page: Int, val x: Int, val y: Int, val w: Int = 1, val h: Int = 1,
)

data class Layout(
    val cols: Int, val rows: Int,
    val pages: Int = 1, val home: Int = 0,
    val items: List<Item> = emptyList(),
) {
    fun item(id: Long) = items.firstOrNull { it.id == id }
    fun onPage(page: Int) = items.filter { it.page == page }
    private fun nextId() = (items.maxOfOrNull { it.id } ?: 0L) + 1

    fun itemAt(page: Int, x: Int, y: Int): Item? =
        items.firstOrNull { it.page == page && x >= it.x && x < it.x + it.w && y >= it.y && y < it.y + it.h }

    private fun overlapping(page: Int, x: Int, y: Int, w: Int, h: Int, ignore: Long?) =
        items.filter { it.id != ignore && it.page == page && it.x < x + w && x < it.x + it.w && it.y < y + h && y < it.y + it.h }

    fun inBounds(x: Int, y: Int, w: Int, h: Int) = x >= 0 && y >= 0 && w >= 1 && h >= 1 && x + w <= cols && y + h <= rows

    fun fits(page: Int, x: Int, y: Int, w: Int, h: Int, ignore: Long? = null) =
        page >= 0 && inBounds(x, y, w, h) && overlapping(page, x, y, w, h, ignore).isEmpty()

    private fun freeOnPage(page: Int, w: Int, h: Int, ignore: Long? = null): Pair<Int, Int>? {
        for (y in 0..rows - h) for (x in 0..cols - w) if (fits(page, x, y, w, h, ignore)) return x to y
        return null
    }

    /** Moves whatever sits on [cells] of [page] (the clock is drawn there) to the first other free space. */
    fun clear(page: Int, cells: Set<Pair<Int, Int>>): Layout {
        fun covers(i: Item) = i.page == page && cells.any { (x, y) -> x >= i.x && x < i.x + i.w && y >= i.y && y < i.y + i.h }
        val moved = items.filter(::covers)
        if (moved.isEmpty()) return this
        var result = copy(items = items.filterNot(::covers))
        for (item in moved.sortedByDescending { it.w * it.h }) {
            var target: Item? = null
            var p = page
            while (target == null && p < result.pages) {
                for (y in 0..result.rows - item.h) for (x in 0..result.cols - item.w) {
                    val onClock = p == page && cells.any { (cx, cy) -> cx >= x && cx < x + item.w && cy >= y && cy < y + item.h }
                    if (target == null && !onClock && result.fits(p, x, y, item.w, item.h)) target = item.copy(page = p, x = x, y = y)
                }
                p++
            }
            if (target == null) { target = item.copy(page = result.pages, x = 0, y = 0); result = result.copy(pages = result.pages + 1) }
            result = result.copy(items = result.items + target!!)
        }
        return result
    }

    /** Places a new item in the first free space at or after [from], adding a page when nothing fits. */
    fun add(type: ItemType, ref: String, w: Int = 1, h: Int = 1, from: Int = home): Layout {
        val sw = w.coerceIn(1, cols)
        val sh = h.coerceIn(1, rows)
        val order = (from.coerceIn(0, pages - 1) until pages)
        for (p in order) {
            val cell = freeOnPage(p, sw, sh) ?: continue
            return copy(items = items + Item(nextId(), type, ref, p, cell.first, cell.second, sw, sh))
        }
        return copy(pages = pages + 1, items = items + Item(nextId(), type, ref, pages, 0, 0, sw, sh))
    }

    /**
     * Moves an item. Items in the way are pushed to free cells on the same page; if they cannot all be
     * rehomed the move is refused. [page] may equal [pages], which creates a new page.
     */
    fun move(id: Long, page: Int, x: Int, y: Int): Layout? {
        val moving = item(id) ?: return null
        if (page < 0 || page > pages || !inBounds(x, y, moving.w, moving.h)) return null
        val target = moving.copy(page = page, x = x, y = y)
        val displaced = overlapping(page, x, y, moving.w, moving.h, id)
        var result = copy(
            pages = maxOf(pages, page + 1),
            items = items.filter { it.id != id && it !in displaced } + target,
        )
        // Largest first, so a big item is not blocked by small ones placed before it.
        for (d in displaced.sortedByDescending { it.w * it.h }) {
            val sameSpot = moving.page == page && result.fits(page, moving.x, moving.y, d.w, d.h)
            val cell = if (sameSpot) moving.x to moving.y else result.freeOnPage(page, d.w, d.h) ?: return null
            result = result.copy(items = result.items + d.copy(x = cell.first, y = cell.second))
        }
        return result
    }

    /** Adds a new item at an exact cell, pushing others aside as [move] does. */
    fun insert(type: ItemType, ref: String, page: Int, x: Int, y: Int): Layout? {
        val temp = Item(nextId(), type, ref, -1, 0, 0)
        return copy(items = items + temp).move(temp.id, page, x, y)
    }

    fun resize(id: Long, x: Int, y: Int, w: Int, h: Int): Layout? {
        val it = item(id) ?: return null
        if (!fits(it.page, x, y, w, h, id)) return null
        return replace(it.copy(x = x, y = y, w = w, h = h))
    }

    private fun replace(item: Item) = copy(items = items.map { if (it.id == item.id) item else it })

    fun remove(id: Long) = copy(items = items.filterNot { it.id == id })
    fun removeRef(type: ItemType, ref: String) = copy(items = items.filterNot { it.type == type && it.ref == ref })
    fun contains(type: ItemType, ref: String) = items.any { it.type == type && it.ref == ref }

    /** Turns the item into a folder that keeps the same cell. */
    fun toFolder(id: Long, folderId: String): Layout {
        val it = item(id) ?: return this
        return replace(it.copy(type = ItemType.FOLDER, ref = folderId, w = 1, h = 1))
    }

    fun addPage() = copy(pages = pages + 1)

    /** Deletes a page. Its items are rehomed on other pages, never discarded. */
    fun removePage(page: Int): Layout {
        if (pages <= 1 || page !in 0 until pages) return this
        val orphans = onPage(page)
        var result = copy(
            pages = pages - 1,
            home = (if (home > page) home - 1 else home).coerceIn(0, pages - 2),
            items = items.filter { it.page != page }.map { if (it.page > page) it.copy(page = it.page - 1) else it },
        )
        for (o in orphans.sortedByDescending { it.w * it.h }) {
            result = result.add(o.type, o.ref, o.w, o.h, 0).let { added ->
                // keep the original id so widget views and open menus stay attached
                val placed = added.items.last()
                added.copy(items = added.items.dropLast(1) + placed.copy(id = o.id))
            }
        }
        return result
    }

    fun movePage(from: Int, to: Int): Layout {
        if (from !in 0 until pages || to !in 0 until pages || from == to) return this
        val order = (0 until pages).toMutableList()
        order.add(to, order.removeAt(from))
        val newIndex = IntArray(pages).also { map -> order.forEachIndexed { new, old -> map[old] = new } }
        return copy(home = newIndex[home], items = items.map { it.copy(page = newIndex[it.page]) })
    }

    fun setHome(page: Int) = copy(home = page.coerceIn(0, pages - 1))

    /** Changes the grid size. Items keep their cell when they still fit and are re-placed when they don't. */
    fun regrid(newCols: Int, newRows: Int): Layout {
        if (newCols == cols && newRows == rows) return this
        val ordered = items.sortedWith(compareBy({ it.page }, { it.y }, { it.x }))
        var result = Layout(newCols, newRows, pages, home)
        val pending = mutableListOf<Item>()
        for (it in ordered) {
            val w = it.w.coerceAtMost(newCols)
            val h = it.h.coerceAtMost(newRows)
            if (result.fits(it.page, it.x, it.y, w, h)) result = result.copy(items = result.items + it.copy(w = w, h = h))
            else pending += it.copy(w = w, h = h)
        }
        for (it in pending) {
            val added = result.add(it.type, it.ref, it.w, it.h, it.page)
            val placed = added.items.last()
            result = added.copy(items = added.items.dropLast(1) + placed.copy(id = it.id))
        }
        return result
    }

    fun encode(): String = buildString {
        append("V1;$cols;$rows;$pages;$home")
        items.forEach { append("\n${it.id};${it.type};${it.page};${it.x};${it.y};${it.w};${it.h};${it.ref}") }
    }

    companion object {
        /** Returns null for unreadable data. Bad or overlapping entries are dropped. */
        fun decode(text: String): Layout? {
            val lines = text.split('\n')
            val head = lines[0].split(';')
            if (head.size != 5 || head[0] != "V1") return null
            val cols = head[1].toIntOrNull()?.takeIf { it in 1..12 } ?: return null
            val rows = head[2].toIntOrNull()?.takeIf { it in 1..12 } ?: return null
            val pages = head[3].toIntOrNull()?.takeIf { it in 1..100 } ?: return null
            var result = Layout(cols, rows, pages, (head[4].toIntOrNull() ?: 0).coerceIn(0, pages - 1))
            for (line in lines.drop(1)) {
                val f = line.split(';', limit = 8)
                if (f.size != 8) continue
                val type = ItemType.values().firstOrNull { it.name == f[1] } ?: continue
                val n = listOf(f[0], f[2], f[3], f[4], f[5], f[6]).map { it.toLongOrNull() ?: -1L }
                if (n.any { it < 0 }) continue
                val item = Item(n[0], type, f[7], n[1].toInt(), n[2].toInt(), n[3].toInt(), n[4].toInt(), n[5].toInt())
                if (item.page < pages && result.item(item.id) == null && result.fits(item.page, item.x, item.y, item.w, item.h))
                    result = result.copy(items = result.items + item)
            }
            return result
        }
    }
}
