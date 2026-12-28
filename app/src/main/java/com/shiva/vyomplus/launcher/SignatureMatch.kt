package com.shiva.vyomplus.launcher

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/**
 * Compares two drawn signatures by shape and by the order they were drawn in. Size and place on the pad do not
 * matter. Points are in pad widths for both directions, so the shape is not stretched.
 */
object SignatureMatch {
    private const val N = 96
    private const val BAND = 10
    const val SAMPLES = 3

    /** A signature reduced to what is compared: evenly spaced points and the number of strokes. */
    class Trace(val xs: FloatArray, val ys: FloatArray, val strokes: Int, val complexity: Float)

    /** Null when there is too little drawn to be a signature. */
    fun trace(strokes: List<List<Pair<Float, Float>>>): Trace? {
        val drawn = strokes.filter { it.isNotEmpty() }
        val all = drawn.flatten()
        if (all.size < 8) return null
        val minX = all.minOf { it.first }; val maxX = all.maxOf { it.first }
        val minY = all.minOf { it.second }; val maxY = all.maxOf { it.second }
        val size = maxOf(maxX - minX, maxY - minY)
        if (size < .12f) return null
        // Only what the finger drew is measured, never the jump between strokes.
        val segments = drawn.flatMap { it.zipWithNext() }
        val lengths = segments.map { (a, b) -> hypot(b.first - a.first, b.second - a.second) }
        val total = lengths.sum()
        if (total <= 0f) return null
        val xs = FloatArray(N); val ys = FloatArray(N)
        var segment = 0
        var before = 0f
        for (i in 0 until N) {
            val at = total * i / (N - 1)
            while (segment < segments.lastIndex && before + lengths[segment] < at) before += lengths[segment++]
            val (a, b) = segments[segment]
            val part = if (lengths[segment] > 0f) ((at - before) / lengths[segment]).coerceIn(0f, 1f) else 0f
            xs[i] = (a.first + (b.first - a.first) * part - (minX + maxX) / 2) / size
            ys[i] = (a.second + (b.second - a.second) * part - (minY + maxY) / 2) / size
        }
        return Trace(xs, ys, drawn.size, total / size)
    }

    /** A line, a tick or a circle is too easy to copy to be a password. */
    fun strongEnough(t: Trace) = t.complexity >= 3.5f

    /** Average distance between the two, letting one run a little ahead of the other. 0 is identical. */
    fun distance(a: Trace, b: Trace): Float {
        var previous = FloatArray(N) { Float.MAX_VALUE }
        var row = FloatArray(N)
        for (i in 0 until N) {
            row.fill(Float.MAX_VALUE)
            for (j in maxOf(0, i - BAND)..min(N - 1, i + BAND)) {
                val cost = hypot(a.xs[i] - b.xs[j], a.ys[i] - b.ys[j])
                val best = if (i == 0 && j == 0) 0f else minOf(
                    previous[j],
                    if (j > 0) previous[j - 1] else Float.MAX_VALUE,
                    if (j > 0) row[j - 1] else Float.MAX_VALUE,
                )
                row[j] = cost + best
            }
            val swap = previous; previous = row; row = swap
        }
        return previous[N - 1] / N
    }

    /** True when two tries at setting up are close enough to be the same signature. */
    fun alike(a: Trace, b: Trace) = abs(a.strokes - b.strokes) <= 1 && distance(a, b) <= .075f

    /** The stretch of the drawing that differs most, so one changed part is not hidden by the rest matching. */
    fun worstPart(a: Trace, b: Trace): Float {
        fun nearest(from: Trace, to: Trace) = FloatArray(N) { i ->
            var best = Float.MAX_VALUE
            for (j in maxOf(0, i - BAND)..min(N - 1, i + BAND)) best = min(best, hypot(from.xs[i] - to.xs[j], from.ys[i] - to.ys[j]))
            best
        }
        fun worst(near: FloatArray): Float {
            var most = 0f
            for (start in 0..N - 12) {
                var sum = 0f
                for (i in start until start + 12) sum += near[i]
                most = maxOf(most, sum / 12)
            }
            return most
        }
        return maxOf(worst(nearest(a, b)), worst(nearest(b, a)))
    }

    /** Small differences in size, slant and speed pass; a changed part, more or less ink or a scribble does not. */
    fun matches(saved: List<Trace>, tried: Trace): Boolean {
        if (saved.isEmpty()) return false
        var spread = 0f
        for (i in saved.indices) for (j in i + 1 until saved.size) spread = maxOf(spread, distance(saved[i], saved[j]))
        val limit = (spread * 1.3f).coerceIn(.045f, .062f)
        return saved.any {
            abs(it.strokes - tried.strokes) <= 1 && tried.complexity / it.complexity in .88f..1.14f &&
                distance(it, tried) <= limit && worstPart(it, tried) <= .075f
        }
    }
}
