package com.shiva.vyomplus.launcher

/* Vyom+ wallpapers, drawn in code at any size. Each has a back layer and a foreground that a clock can sit behind. */

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader

val WALL_NAMES = listOf("Orbit", "Peaks", "Dunes", "Aurora", "Arch", "Globe")

private fun paint(color: Int = Color.WHITE) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

private fun sky(c: Canvas, w: Float, h: Float, vararg colors: Long) {
    val p = paint()
    p.shader = LinearGradient(0f, 0f, 0f, h, IntArray(colors.size) { colors[it].toInt() }, null, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w, h, p)
}

private fun glow(c: Canvas, x: Float, y: Float, r: Float, color: Long) {
    val p = paint()
    p.shader = RadialGradient(x, y, r, color.toInt(), color.toInt() and 0x00FFFFFF, Shader.TileMode.CLAMP)
    c.drawCircle(x, y, r, p)
}

private fun stars(c: Canvas, w: Float, h: Float, count: Int, seed: Int) {
    val random = java.util.Random(seed.toLong())
    repeat(count) {
        val p = paint(Color.argb(50 + random.nextInt(170), 255, 255, 255))
        c.drawCircle(random.nextFloat() * w, random.nextFloat() * h, w * (.0012f + random.nextFloat() * .0022f), p)
    }
}

/** A ridge line through the given points (fractions of the screen), filled down to the bottom. */
private fun ridge(c: Canvas, w: Float, h: Float, top: Long, bottom: Long, vararg points: Pair<Float, Float>) {
    val path = Path().apply {
        moveTo(0f, h)
        points.forEach { lineTo(it.first * w, it.second * h) }
        lineTo(w, h)
        close()
    }
    val p = paint()
    p.shader = LinearGradient(0f, points.minOf { it.second } * h, 0f, h, top.toInt(), bottom.toInt(), Shader.TileMode.CLAMP)
    c.drawPath(path, p)
}

private fun drawBack(id: Int, c: Canvas, w: Float, h: Float) {
    when (id) {
        0 -> {
            sky(c, w, h, 0xFF030305, 0xFF0B0A12, 0xFF1A1016)
            stars(c, w, h, 260, 7)
            glow(c, w * .5f, h * .66f, w * .9f, 0x66D27661)
        }
        1 -> {
            sky(c, w, h, 0xFF0A1530, 0xFF27406B, 0xFF8FA9C9)
            stars(c, w, h * .4f, 120, 3)
            glow(c, w * .78f, h * .14f, w * .25f, 0x99FFF2D6)
            c.drawCircle(w * .78f, h * .14f, w * .05f, paint(0xFFFFF4DE.toInt()))
        }
        2 -> {
            sky(c, w, h, 0xFF2B1B3D, 0xFFB4506A, 0xFFF2B176)
            glow(c, w * .5f, h * .33f, w * .6f, 0x99FFD9A0)
            c.drawCircle(w * .5f, h * .33f, w * .2f, paint(0xFFFFE2B0.toInt()))
        }
        3 -> {
            sky(c, w, h, 0xFF02060B, 0xFF071820, 0xFF02060B)
            stars(c, w, h, 150, 11)
            glow(c, w * .2f, h * .25f, w * .8f, 0x8827D6A5)
            glow(c, w * .85f, h * .42f, w * .75f, 0x777A5CFF)
            glow(c, w * .4f, h * .58f, w * .6f, 0x5538B6FF)
        }
        4 -> {
            sky(c, w, h, 0xFF151517, 0xFF0B0B0C)
            glow(c, w * .5f, h * .36f, w * .75f, 0x55E8DED2)
        }
        else -> {
            sky(c, w, h, 0xFF050608, 0xFF0C1118)
            stars(c, w, h, 90, 5)
            glow(c, w * .5f, h * .62f, w * .85f, 0x553A86C8)
        }
    }
}

private fun drawFront(id: Int, c: Canvas, w: Float, h: Float) {
    when (id) {
        0 -> {
            // A planet rising, with a lit rim and a ring.
            val r = w * 1.05f
            val cy = h * .34f + r
            val body = paint()
            body.shader = RadialGradient(w * .35f, cy - r * .85f, r * 1.3f, 0xFF3A2630.toInt(), 0xFF050406.toInt(), Shader.TileMode.CLAMP)
            c.drawCircle(w * .5f, cy, r, body)
            val rim = paint(0xFFE9A28C.toInt()).apply { style = Paint.Style.STROKE; strokeWidth = w * .006f }
            c.drawArc(w * .5f - r, cy - r, w * .5f + r, cy + r, 225f, 90f, false, rim)
            val ring = paint(0x55EDEDEA).apply { style = Paint.Style.STROKE; strokeWidth = w * .004f }
            c.drawArc(-w * .25f, h * .52f, w * 1.25f, h * .74f, 0f, 180f, false, ring)
        }
        1 -> {
            ridge(c, w, h, 0xFF6F86AD, 0xFF2A3A5C, 0f to .52f, .2f to .40f, .34f to .47f, .5f to .27f, .66f to .45f, .8f to .39f, 1f to .5f)
            ridge(c, w, h, 0xFF2C3D61, 0xFF121A2E, 0f to .66f, .22f to .53f, .42f to .66f, .72f to .48f, 1f to .63f)
            ridge(c, w, h, 0xFF111A2D, 0xFF05080F, 0f to .78f, .3f to .70f, .58f to .80f, .82f to .72f, 1f to .77f)
        }
        2 -> {
            ridge(c, w, h, 0xFF9A4258, 0xFF4A2038, 0f to .50f, .18f to .43f, .45f to .52f, .7f to .34f, 1f to .47f)
            ridge(c, w, h, 0xFF5E2740, 0xFF2A1024, 0f to .62f, .3f to .53f, .6f to .68f, .85f to .58f, 1f to .64f)
            ridge(c, w, h, 0xFF2E1128, 0xFF0D0510, 0f to .76f, .4f to .70f, .75f to .83f, 1f to .76f)
        }
        3 -> {
            ridge(c, w, h, 0xFF0B1C22, 0xFF02060A, 0f to .72f, .15f to .66f, .3f to .71f, .55f to .60f, .75f to .72f, 1f to .65f)
            ridge(c, w, h, 0xFF050D11, 0xFF000000, 0f to .84f, .35f to .77f, .65f to .85f, 1f to .79f)
        }
        4 -> {
            // A tall stone arch on a floor.
            val stone = paint()
            stone.shader = LinearGradient(w * .2f, h * .3f, w * .8f, h * .8f, 0xFFD9CFC2.toInt(), 0xFF5C554D.toInt(), Shader.TileMode.CLAMP)
            val arch = Path().apply {
                moveTo(w * .22f, h * .80f)
                lineTo(w * .22f, h * .44f)
                arcTo(w * .22f, h * .30f, w * .78f, h * .58f, 180f, 180f, false)
                lineTo(w * .78f, h * .80f)
                lineTo(w * .66f, h * .80f)
                lineTo(w * .66f, h * .46f)
                arcTo(w * .34f, h * .38f, w * .66f, h * .54f, 0f, -180f, false)
                lineTo(w * .34f, h * .80f)
                close()
            }
            c.drawPath(arch, stone)
            ridge(c, w, h, 0xFF2A2724, 0xFF080808, 0f to .80f, 1f to .80f)
        }
        else -> {
            // A globe made of dots: the Vyom+ dot style.
            val r = w * .62f
            val cx = w * .5f
            val cy = h * .64f
            c.drawCircle(cx, cy, r, paint(0xF0070A10.toInt()))
            var lat = -80
            while (lat <= 80) {
                val phi = Math.toRadians(lat.toDouble())
                val ringR = r * Math.cos(phi).toFloat()
                var lon = -84
                while (lon <= 84) {
                    val theta = Math.toRadians(lon.toDouble())
                    val x = cx + ringR * Math.sin(theta).toFloat()
                    val y = cy - r * Math.sin(phi).toFloat() * .98f
                    val depth = Math.cos(theta).toFloat()
                    c.drawCircle(x, y, w * .0035f + w * .004f * depth, paint(Color.argb((60 + 180 * depth).toInt(), 190, 215, 240)))
                    lon += 7
                }
                lat += 7
            }
        }
    }
}

/** layer: 0 the whole picture, 1 only what is behind the clock, 2 only the foreground (transparent elsewhere). */
fun renderWall(id: Int, width: Int, height: Int, layer: Int = 0): Bitmap {
    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val index = id.coerceIn(0, WALL_NAMES.lastIndex)
    if (layer != 2) drawBack(index, canvas, width.toFloat(), height.toFloat())
    if (layer != 1) drawFront(index, canvas, width.toFloat(), height.toFloat())
    return out
}
