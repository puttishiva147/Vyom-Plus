package com.shiva.vyomplus.launcher

/* The Vyom+ folder design: one dark tile with a dot sky, an orbit and the folder's own line icon. */

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shiva.vyomplus.ui.*

@Composable
fun VyomFolderSurface(tint: Color, modifier: Modifier, shape: Shape, alpha: Float = 1f, content: @Composable BoxScope.() -> Unit) {
    val base = Vx.Panel
    val dots = Vx.Ivory.copy(alpha = .07f)
    Box(
        modifier.clip(shape)
            .background(base.copy(alpha = alpha))
            .background(Brush.linearGradient(listOf(tint.copy(alpha = .30f * alpha), Color.Transparent)))
            .drawBehind {
                val step = 9.dp.toPx()
                var y = step / 2
                while (y < size.height) {
                    var x = step / 2
                    while (x < size.width) { drawCircle(dots, 1.dp.toPx(), Offset(x, y)); x += step }
                    y += step
                }
            }
            .border(1.dp, tint.copy(alpha = .45f * alpha), shape),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
fun VyomFolderArt(icon: String, tint: Color, size: Dp, shape: Shape, alpha: Float = 1f) {
    val ink = Vx.Ivory
    VyomFolderSurface(tint, Modifier.size(size), shape, alpha) {
        Canvas(Modifier.size(size)) {
            val inset = this.size.width * .14f
            val box = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val stroke = Stroke(this.size.width * .028f, cap = StrokeCap.Round)
            // Two arcs of an orbit and one satellite dot: the Vyom+ signature.
            drawArc(tint, 285f, 70f, false, Offset(inset, inset), box, style = stroke)
            drawArc(tint.copy(alpha = .5f), 105f, 70f, false, Offset(inset, inset), box, style = stroke)
            drawCircle(tint, this.size.width * .045f, Offset(this.size.width * .79f, this.size.height * .24f))
        }
        VIcon(icon, ink, size * .46f)
    }
}
