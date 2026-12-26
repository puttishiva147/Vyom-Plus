package com.shiva.vyomplus.launcher

import kotlin.math.abs

/* Small rules with no Android imports, so they are unit-tested. */

enum class Swipe { UP, DOWN, LEFT, RIGHT }

/** The direction of a finger movement, or null if it is too short or too diagonal to be sure. */
fun classifySwipe(dx: Float, dy: Float, threshold: Float): Swipe? = when {
    abs(dy) >= threshold && abs(dy) > abs(dx) * 1.5f -> if (dy < 0) Swipe.UP else Swipe.DOWN
    abs(dx) >= threshold && abs(dx) > abs(dy) * 1.5f -> if (dx < 0) Swipe.LEFT else Swipe.RIGHT
    else -> null
}

/** How far a finger must travel for a swipe, in dp, at sensitivity 1 (least) to 5 (most). */
fun swipeDistanceDp(sensitivity: Int) = 112 - 16 * sensitivity.coerceIn(1, 5)

/** A control centre tile: which control, and whether it is double width. */
data class TileSpec(val id: String, val wide: Boolean)

fun encodeTiles(tiles: List<TileSpec>) = tiles.joinToString(",") { "${it.id}:${if (it.wide) 2 else 1}" }.ifEmpty { "-" }

/** Empty text means "never customised"; "-" means the user removed every tile. */
fun decodeTiles(text: String, known: Set<String>, defaults: List<TileSpec>): List<TileSpec> {
    if (text.isEmpty()) return defaults
    return text.split(',').mapNotNull {
        val id = it.substringBefore(':')
        if (id in known) TileSpec(id, it.substringAfter(':', "1") == "2") else null
    }.distinctBy { it.id }
}

/** Packs tiles into rows of [columns] units, keeping their order. */
fun tileRows(tiles: List<TileSpec>, columns: Int): List<List<TileSpec>> {
    val rows = mutableListOf<MutableList<TileSpec>>()
    var used = columns
    for (t in tiles) {
        val size = if (t.wide) 2 else 1
        if (used + size > columns) { rows += mutableListOf<TileSpec>(); used = 0 }
        rows.last() += t
        used += size
    }
    return rows
}

private val ONES = listOf("twelve", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven",
    "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen")
private val TENS = listOf("", "", "twenty", "thirty", "forty", "fifty")

/** "quarter to five" style wording needs special cases; plain "four forty five" never misreads. */
fun timeInWords(hour24: Int, minute: Int): Pair<String, String> {
    val hour = ONES[hour24 % 12]
    val min = when {
        minute == 0 -> "o'clock"
        minute < 10 -> "oh " + ONES[minute]
        minute < 20 -> ONES[minute]
        else -> TENS[minute / 10] + if (minute % 10 == 0) "" else " " + ONES[minute % 10]
    }
    return hour to min
}

/** Search used everywhere: spaces and case do not matter, and initials work ("yt" finds YouTube). */
fun matchesQuery(label: String, query: String): Boolean {
    val q = query.lowercase().filterNot { it.isWhitespace() }
    if (q.isEmpty()) return true
    if (label.lowercase().filterNot { it.isWhitespace() }.contains(q)) return true
    val initials = label.split(Regex("[\\s\\-_.]+|(?<=[a-z])(?=[A-Z])")).mapNotNull { it.firstOrNull()?.lowercaseChar() }.joinToString("")
    return q.length > 1 && initials.startsWith(q)
}

/** The pause after [wrong] PINs in a row: none for the first four, then longer for every further five. */
fun pinPauseMs(wrong: Int): Long = when {
    wrong <= 0 || wrong % 5 != 0 -> 0L
    wrong == 5 -> 30_000L
    wrong == 10 -> 60_000L
    else -> 300_000L
}
