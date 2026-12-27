package com.shiva.vyomplus.launcher

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
import kotlin.random.Random

class SignatureMatchTest {
    private fun curve(steps: Int = 120, f: (Float) -> Pair<Float, Float>) = (0..steps).map { f(it / steps.toFloat()) }
    private val mine = listOf(
        curve { t -> .1f + .7f * t to .25f + .12f * sin(t * 4 * PI.toFloat()) * (1 - t * .5f) },
        curve(40) { t -> .15f + .7f * t to .45f - .05f * t },
    )
    private fun shaky(seed: Int, scale: Float = 1f, dx: Float = 0f, noise: Float = .006f): List<List<Pair<Float, Float>>> {
        val r = Random(seed)
        return mine.map { s -> s.map { (x, y) -> x * scale + dx + (r.nextFloat() - .5f) * noise to y * scale + (r.nextFloat() - .5f) * noise } }
    }
    private val saved = (1..3).map { SignatureMatch.trace(shaky(it))!! }
    private fun ok(s: List<List<Pair<Float, Float>>>) = SignatureMatch.trace(s)?.let { SignatureMatch.matches(saved, it) } ?: false

    @Test fun acceptsTheSameSignature() {
        assertTrue(ok(shaky(9)))
        assertTrue("smaller and moved", ok(shaky(10, scale = .7f, dx = .15f)))
    }
    @Test fun rejectsOtherDrawings() {
        assertFalse("circle", ok(listOf(curve { t -> .5f + .3f * cos(t * 2 * PI.toFloat()) to .3f + .2f * sin(t * 2 * PI.toFloat()) })))
        assertFalse("zigzag", ok(listOf(curve { t -> .1f + .8f * t to .2f + .2f * abs((t * 8) % 2 - 1) }, mine[1])))
        assertFalse("drawn backwards", ok(mine.reversed().map { it.reversed() }))
        assertFalse("underline missing and first half only", ok(listOf(mine[0].take(60))))
        assertFalse("nothing", ok(emptyList()))
    }
    @Test fun aSimpleLineIsNotAPassword() {
        val line = SignatureMatch.trace(listOf(curve { t -> t to .3f }))!!
        assertFalse(SignatureMatch.strongEnough(line))
        assertNull(SignatureMatch.trace(listOf(listOf(.1f to .1f))))
    }
}
