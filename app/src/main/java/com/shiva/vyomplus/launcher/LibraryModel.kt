package com.shiva.vyomplus.launcher

import java.net.URLDecoder
import java.net.URLEncoder

/* The App Library's own organisation. It knows nothing about home screen folders. Pure Kotlin, unit-tested. */

/** A tile in the App Library: a built-in category, or a folder the user made ([folder] = true). */
data class LibGroup(val id: String, val name: String, val icon: String, val color: Int = 0, val folder: Boolean = false)

data class LibState(
    val groups: List<LibGroup> = emptyList(),          // display order
    val placed: Map<String, String> = emptyMap(),      // app -> group, only where the user moved it
    val order: Map<String, List<String>> = emptyMap(), // group -> app order, only where the user arranged it
    val removed: Set<String> = emptySet(),             // apps taken out of the library (still installed)
) {
    fun group(id: String) = groups.firstOrNull { it.id == id }

    /** Adds any built-in category this state has not seen yet, keeping the user's order and edits. */
    fun withCategories(categories: List<LibGroup>): LibState {
        val missing = categories.filter { c -> groups.none { it.id == c.id } }
        return if (missing.isEmpty()) this else copy(groups = groups + missing)
    }

    fun groupOf(app: String, auto: String): String = placed[app]?.takeIf { group(it) != null } ?: auto

    /** [apps] maps each installed app to the category it would fall into by itself; its order is the default order. */
    fun members(groupId: String, apps: Map<String, String>): List<String> {
        val mine = apps.keys.filter { it !in removed && groupOf(it, apps.getValue(it)) == groupId }
        val saved = order[groupId] ?: return mine
        val rank = saved.withIndex().associate { it.value to it.index }
        return mine.sortedBy { rank[it] ?: Int.MAX_VALUE }
    }

    fun create(id: String, name: String, icon: String = "folder", color: Int = 0, apps: List<String> = emptyList()): LibState {
        var next = copy(groups = listOf(LibGroup(id, name.trim().ifEmpty { "New folder" }.take(30), icon, color, true)) + groups)
        apps.forEach { next = next.move(it, id) }
        return next
    }

    fun edit(id: String, change: (LibGroup) -> LibGroup) = copy(groups = groups.map { if (it.id == id) change(it).copy(id = it.id, folder = it.folder) else it })

    /** Only folders can be deleted. Their apps go back to their own categories; nothing is uninstalled. */
    fun delete(id: String): LibState = if (group(id)?.folder != true) this else copy(
        groups = groups.filterNot { it.id == id },
        placed = placed.filterValues { it != id },
        order = order - id,
    )

    fun move(app: String, groupId: String): LibState = if (group(groupId) == null) this else copy(
        placed = placed + (app to groupId),
        order = order.mapValues { it.value - app },
        removed = removed - app,
    )

    /** Back to the category the app belongs to by itself. */
    fun unplace(app: String) = copy(placed = placed - app, order = order.mapValues { it.value - app })

    fun remove(app: String) = copy(removed = removed + app)
    fun restore(app: String) = copy(removed = removed - app)

    fun arrange(groupId: String, shown: List<String>, from: Int, to: Int): LibState {
        if (from !in shown.indices || to !in shown.indices || from == to) return this
        val next = shown.toMutableList().apply { add(to, removeAt(from)) }
        return copy(order = order + (groupId to next))
    }

    /** Moves [id] to where [target] is now. */
    fun moveGroup(id: String, target: String): LibState {
        val from = groups.indexOfFirst { it.id == id }
        val to = groups.indexOfFirst { it.id == target }
        if (from < 0 || to < 0 || from == to) return this
        return copy(groups = groups.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun encode(): String = buildString {
        fun line(vararg parts: String) { appendLine(parts.joinToString("\t") { URLEncoder.encode(it, "UTF-8") }) }
        groups.forEach { line("G", it.id, it.name, it.icon, it.color.toString(), if (it.folder) "1" else "0") }
        placed.forEach { line("P", it.key, it.value) }
        order.forEach { (group, apps) -> line("O", group, *apps.toTypedArray()) }
        removed.forEach { line("R", it) }
    }

    companion object {
        /** Unreadable lines are skipped, so one bad entry never loses the whole library. */
        fun decode(text: String): LibState {
            val groups = mutableListOf<LibGroup>()
            val placed = mutableMapOf<String, String>()
            val order = mutableMapOf<String, List<String>>()
            val removed = mutableSetOf<String>()
            text.lineSequence().forEach { raw ->
                val f = try { raw.split('\t').map { URLDecoder.decode(it, "UTF-8") } } catch (_: IllegalArgumentException) { return@forEach }
                when {
                    f[0] == "G" && f.size == 6 -> if (groups.none { it.id == f[1] }) groups += LibGroup(f[1], f[2], f[3], f[4].toIntOrNull() ?: 0, f[5] == "1")
                    f[0] == "P" && f.size == 3 -> placed[f[1]] = f[2]
                    f[0] == "O" && f.size >= 2 -> order[f[1]] = f.drop(2)
                    f[0] == "R" && f.size == 2 -> removed += f[1]
                }
            }
            return LibState(groups, placed, order, removed)
        }
    }
}
