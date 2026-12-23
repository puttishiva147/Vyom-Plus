package com.shiva.vyomplus.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp

/* One icon family for folders, categories and controls: same line weight, caps and corners. */

val ICON_KEYS = listOf(
    "folder", "apps", "chat", "people", "work", "education", "play", "music", "finance", "shopping",
    "travel", "security", "system", "health", "food", "news", "media", "tools", "utilities", "games",
)

/** Folders saved by older versions used text symbols; anything unknown becomes the folder icon. */
fun vectorIconKey(saved: String) = if (saved in ICON_KEYS) saved else "folder"

@Composable
fun VIcon(key: String, tint: Color, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * .065f
        val style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun at(x: Float, y: Float) = Offset(x * w, y * h)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(tint, at(x1, y1), at(x2, y2), stroke, StrokeCap.Round)
        fun circle(x: Float, y: Float, r: Float) = drawCircle(tint, r * w, at(x, y), style = style)
        fun rect(l: Float, t: Float, r: Float, b: Float) =
            drawRoundRect(tint, at(l, t), Size((r - l) * w, (b - t) * h), CornerRadius(w * .09f), style = style)
        fun shape(vararg p: Pair<Float, Float>) = drawPath(Path().apply {
            moveTo(p[0].first * w, p[0].second * h)
            p.drop(1).forEach { lineTo(it.first * w, it.second * h) }
            close()
        }, tint, style = style)
        fun arc(l: Float, t: Float, width: Float, height: Float, start: Float = 180f, sweep: Float = 180f) =
            drawArc(tint, start, sweep, false, at(l, t), Size(width * w, height * h), style = style)

        when (vectorIconKey(key)) {
            "folder" -> shape(.1f to .24f, .38f to .24f, .47f to .34f, .9f to .34f, .9f to .8f, .1f to .8f)
            "apps" -> { rect(.14f, .14f, .42f, .42f); rect(.58f, .14f, .86f, .42f); rect(.14f, .58f, .42f, .86f); rect(.58f, .58f, .86f, .86f) }
            "chat" -> { shape(.12f to .18f, .88f to .18f, .88f to .68f, .42f to .68f, .22f to .86f, .24f to .68f, .12f to .68f); line(.3f, .36f, .7f, .36f); line(.3f, .5f, .56f, .5f) }
            "people" -> { circle(.38f, .32f, .15f); arc(.12f, .56f, .52f, .52f); circle(.72f, .38f, .1f); arc(.62f, .58f, .28f, .4f, 250f, 110f) }
            "work" -> { rect(.1f, .3f, .9f, .82f); shape(.36f to .3f, .36f to .17f, .64f to .17f, .64f to .3f); line(.1f, .53f, .9f, .53f) }
            "education" -> { shape(.06f to .36f, .5f to .17f, .94f to .36f, .5f to .55f); line(.24f, .45f, .24f, .72f); line(.76f, .45f, .76f, .72f); arc(.24f, .58f, .52f, .26f, 0f, 180f) }
            "play" -> { circle(.5f, .5f, .38f); shape(.42f to .34f, .66f to .5f, .42f to .66f) }
            "music" -> { line(.4f, .7f, .4f, .22f); line(.4f, .22f, .8f, .14f); line(.8f, .14f, .8f, .62f); circle(.29f, .72f, .11f); circle(.69f, .64f, .11f) }
            "finance" -> { rect(.1f, .24f, .9f, .78f); circle(.5f, .51f, .12f); line(.22f, .36f, .22f, .37f); line(.78f, .65f, .78f, .66f) }
            "shopping" -> { shape(.18f to .32f, .82f to .32f, .76f to .86f, .24f to .86f); arc(.34f, .14f, .32f, .36f) }
            "travel" -> { arc(.22f, .1f, .56f, .56f, 140f, 260f); line(.29f, .56f, .5f, .88f); line(.71f, .56f, .5f, .88f); circle(.5f, .37f, .1f) }
            "security" -> { shape(.5f to .1f, .84f to .24f, .78f to .64f, .5f to .9f, .22f to .64f, .16f to .24f); line(.36f, .49f, .46f, .6f); line(.46f, .6f, .65f, .4f) }
            "system" -> {
                circle(.5f, .5f, .2f)
                for (a in 0..7) {
                    val x = kotlin.math.cos(a * Math.PI / 4).toFloat()
                    val y = kotlin.math.sin(a * Math.PI / 4).toFloat()
                    line(.5f + x * .29f, .5f + y * .29f, .5f + x * .41f, .5f + y * .41f)
                }
            }
            "health" -> { line(.08f, .52f, .3f, .52f); line(.3f, .52f, .42f, .26f); line(.42f, .26f, .58f, .76f); line(.58f, .76f, .7f, .52f); line(.7f, .52f, .92f, .52f) }
            "food" -> { line(.28f, .14f, .28f, .86f); arc(.14f, .1f, .28f, .42f, 0f, 180f); line(.14f, .14f, .14f, .31f); line(.42f, .14f, .42f, .31f); line(.7f, .14f, .7f, .86f); arc(.56f, .14f, .28f, .5f, 180f, 180f) }
            "news" -> { rect(.16f, .12f, .84f, .88f); line(.3f, .3f, .7f, .3f); line(.3f, .46f, .7f, .46f); line(.3f, .62f, .54f, .62f) }
            "media" -> { rect(.1f, .16f, .9f, .84f); circle(.34f, .36f, .07f); line(.2f, .72f, .43f, .5f); line(.43f, .5f, .58f, .65f); line(.58f, .65f, .71f, .52f); line(.71f, .52f, .84f, .66f) }
            "tools" -> { arc(.46f, .1f, .44f, .44f, 340f, 290f); line(.55f, .46f, .2f, .81f) }
            "utilities" -> { line(.14f, .28f, .86f, .28f); line(.14f, .5f, .86f, .5f); line(.14f, .72f, .86f, .72f); circle(.34f, .28f, .075f); circle(.66f, .5f, .075f); circle(.42f, .72f, .075f) }
            "games" -> { rect(.08f, .28f, .92f, .74f); line(.3f, .39f, .3f, .63f); line(.18f, .51f, .42f, .51f); circle(.67f, .43f, .035f); circle(.77f, .6f, .035f) }
        }
    }
}
