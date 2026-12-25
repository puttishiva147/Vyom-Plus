package com.shiva.vyomplus.launcher

/* Solid icons for the lock screen and status row, drawn on a 24 x 24 grid. */

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp

/** Filled outline to stroked outline. */
private fun paths(key: String): Pair<String, String> = when (key) {
    "torch" -> "M7 2h10a1 1 0 0 1 1 1v3l-2.2 3.3V21a1 1 0 0 1-1 1H9.2a1 1 0 0 1-1-1V9.3L6 6V3a1 1 0 0 1 1-1zM6 5.2h12v1.1H6zM12 11.2a1.4 1.4 0 0 1 1.4 1.4v2.2a1.4 1.4 0 0 1-2.8 0v-2.2a1.4 1.4 0 0 1 1.4-1.4z" to ""
    "camera" -> "M9.2 3h5.6L16.6 5.5H20a2.5 2.5 0 0 1 2.5 2.5v10a2.5 2.5 0 0 1-2.5 2.5H4a2.5 2.5 0 0 1-2.5-2.5V8A2.5 2.5 0 0 1 4 5.5h3.4zM7.2 13a4.8 4.8 0 1 0 9.6 0a4.8 4.8 0 1 0 -9.6 0zM9.4 13a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0z" to ""
    "wifi" -> "M10 19a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z" to "M2.5 9C8 4 16 4 21.5 9M6 12.8c3.5-3 8.5-3 12 0M9.3 16c1.6-1.3 3.8-1.3 5.4 0"
    "bluetooth" -> "" to "M6.5 7.5l11 9-5.5 5V2.5l5.5 5-11 9"
    "alarm" -> "M4 13.5a8 8 0 1 0 16 0a8 8 0 1 0 -16 0zM11 9h2v4.1l3.1 1.9-1 1.7-4.1-2.5z" to "M3 6.5L6.8 3.2M21 6.5L17.2 3.2"
    "phone" -> "M6.6 10.8c1.4 2.8 3.8 5.1 6.6 6.6l2.2-2.2c.3-.3.7-.4 1-.2 1.1.4 2.3.6 3.6.6.5 0 1 .5 1 1V20c0 .5-.5 1-1 1C10.6 21 3 13.4 3 4c0-.5.5-1 1-1h3.5c.5 0 1 .5 1 1 0 1.3.2 2.5.6 3.6.1.3 0 .7-.2 1z" to ""
    "settings" -> "M19.65 9.66L22.44 10.16L22.44 13.84L19.65 14.34L19.06 15.76L20.68 18.08L18.08 20.68L15.76 19.06L14.34 19.65L13.84 22.44L10.16 22.44L9.66 19.65L8.24 19.06L5.92 20.68L3.32 18.08L4.94 15.76L4.35 14.34L1.56 13.84L1.56 10.16L4.35 9.66L4.94 8.24L3.32 5.92L5.92 3.32L8.24 4.94L9.66 4.35L10.16 1.56L13.84 1.56L14.34 4.35L15.76 4.94L18.08 3.32L20.68 5.92L19.06 8.24zM8.4 12a3.6 3.6 0 1 0 7.2 0a3.6 3.6 0 1 0 -7.2 0z" to ""
    "airplane" -> "M21 16v-2l-8-5V3.5a1.5 1.5 0 0 0-3 0V9l-8 5v2l8-2.5V19l-2 1.5V22l3.5-1 3.5 1v-1.5L13 19v-5.5z" to ""
    "silent" -> "M12 3a6 6 0 0 1 6 6v5l2 3H4l2-3V9a6 6 0 0 1 6-6zM9.8 19h4.4a2.2 2.2 0 0 1-4.4 0z" to "M3 3l18 18"
    "vibrate" -> "M9 4h6a1.5 1.5 0 0 1 1.5 1.5v13A1.5 1.5 0 0 1 15 20H9a1.5 1.5 0 0 1-1.5-1.5v-13A1.5 1.5 0 0 1 9 4z" to "M4 8v8M20 8v8M1.5 10v4M22.5 10v4"
    "bolt" -> "M13.5 1L4 14h6.5L10 23l10-13h-6.8z" to ""
    else -> "" to ""
}

@Composable
fun LockIcon(key: String, ink: Color, size: Dp) {
    val (fill, line) = remember(key) {
        val (f, l) = paths(key)
        PathParser().parsePathString(f).toPath().apply { fillType = PathFillType.EvenOdd } to PathParser().parsePathString(l).toPath()
    }
    Canvas(Modifier.size(size)) {
        scale(this.size.width / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(fill, ink)
            drawPath(line, ink, style = Stroke(2.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
