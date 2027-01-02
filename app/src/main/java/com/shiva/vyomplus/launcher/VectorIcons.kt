package com.shiva.vyomplus.launcher

import androidx.compose.ui.graphics.drawscope.rotate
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

/** Glyphs used by controls. They are drawn by the same pen but are not offered as folder icons. */
private val CONTROL_KEYS = setOf(
    "vani", "settings", "wifi", "bluetooth", "data", "airplane", "torch", "rotation", "dnd", "ringer", "location", "saver",
    "theme", "display", "sound", "screenshot", "lock", "recents", "power", "shade", "hotspot", "cast", "nfc", "tv",
    "edit", "search", "camera", "close", "cursor", "keyboard", "mic", "sliders", "send", "prev", "next", "playSolid", "pause", "sun", "bell", "alarm",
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

        fun dot(x: Float, y: Float, r: Float) = drawCircle(tint, r * w, at(x, y))
        fun solid(vararg p: Pair<Float, Float>) = drawPath(Path().apply {
            moveTo(p[0].first * w, p[0].second * h)
            p.drop(1).forEach { lineTo(it.first * w, it.second * h) }
            close()
        }, tint)

        when (if (key in CONTROL_KEYS) key else vectorIconKey(key)) {
            "vani" -> vaniMark(center, w * 1.25f, tint)
            "cursor" -> solid(.2f to .1f, .84f to .52f, .54f to .58f, .69f to .84f, .55f to .91f, .41f to .64f, .2f to .84f)
            "keyboard" -> {
                rect(.08f, .22f, .92f, .78f)
                for (x in listOf(.23f, .41f, .59f, .77f)) dot(x, .39f, .045f)
                for (x in listOf(.23f, .41f, .59f, .77f)) dot(x, .53f, .045f)
                line(.3f, .66f, .7f, .66f)
            }
            "mic" -> { rect(.37f, .1f, .63f, .58f); arc(.23f, .22f, .54f, .52f, 0f, 180f); line(.5f, .74f, .5f, .9f); line(.34f, .9f, .66f, .9f) }
            "sliders" -> { line(.12f, .32f, .88f, .32f); line(.12f, .68f, .88f, .68f); dot(.64f, .32f, .11f); dot(.36f, .68f, .11f) }
            "send" -> { shape(.1f to .16f, .92f to .5f, .1f to .84f, .24f to .5f); line(.24f, .5f, .56f, .5f) }
            "settings" -> {
                // An eight-tooth gear with a hub.
                val gear = Path()
                for (tooth in 0..7) {
                    val base = tooth * 45f
                    listOf(-16f to .31f, -9f to .42f, 9f to .42f, 16f to .31f).forEachIndexed { i, (offset, radius) ->
                        val angle = Math.toRadians((base + offset).toDouble())
                        val x = (.5f + radius * kotlin.math.cos(angle).toFloat()) * w
                        val y = (.5f + radius * kotlin.math.sin(angle).toFloat()) * h
                        if (tooth == 0 && i == 0) gear.moveTo(x, y) else gear.lineTo(x, y)
                    }
                }
                gear.close()
                drawPath(gear, tint, style = style)
                circle(.5f, .5f, .13f)
            }
            "wifi" -> { arc(.08f, .22f, .84f, .84f, 225f, 90f); arc(.23f, .37f, .54f, .54f, 225f, 90f); arc(.37f, .51f, .26f, .26f, 225f, 90f); dot(.5f, .76f, .06f) }
            "bluetooth" -> { line(.27f, .31f, .73f, .69f); line(.73f, .69f, .5f, .9f); line(.5f, .9f, .5f, .1f); line(.5f, .1f, .73f, .31f); line(.73f, .31f, .27f, .69f) }
            "data" -> { line(.34f, .82f, .34f, .2f); line(.34f, .2f, .17f, .37f); line(.34f, .2f, .51f, .37f); line(.66f, .18f, .66f, .8f); line(.66f, .8f, .49f, .63f); line(.66f, .8f, .83f, .63f) }
            "airplane" -> solid(.5f to .08f, .57f to .16f, .57f to .38f, .92f to .58f, .92f to .66f, .57f to .55f, .57f to .76f, .68f to .85f, .68f to .91f, .5f to .86f, .32f to .91f, .32f to .85f, .43f to .76f, .43f to .55f, .08f to .66f, .08f to .58f, .43f to .38f, .43f to .16f)
            "torch" -> { shape(.3f to .12f, .7f to .12f, .7f to .28f, .61f to .42f, .61f to .88f, .39f to .88f, .39f to .42f, .3f to .28f); line(.3f, .28f, .7f, .28f); dot(.5f, .56f, .05f) }
            "rotation" -> { arc(.16f, .16f, .68f, .68f, 300f, 150f); arc(.16f, .16f, .68f, .68f, 120f, 150f); line(.67f, .2f, .66f, .08f); line(.67f, .2f, .79f, .2f); line(.33f, .8f, .34f, .92f); line(.33f, .8f, .21f, .8f) }
            "dnd" -> { circle(.5f, .5f, .38f); line(.3f, .5f, .7f, .5f) }
            "ringer" -> { rect(.34f, .18f, .66f, .82f); line(.19f, .34f, .19f, .66f); line(.81f, .34f, .81f, .66f); line(.07f, .43f, .07f, .57f); line(.93f, .43f, .93f, .57f) }
            "location" -> { circle(.5f, .5f, .27f); dot(.5f, .5f, .08f); line(.5f, .07f, .5f, .23f); line(.5f, .77f, .5f, .93f); line(.07f, .5f, .23f, .5f); line(.77f, .5f, .93f, .5f) }
            "saver" -> { rect(.28f, .18f, .72f, .9f); line(.42f, .09f, .58f, .09f); line(.5f, .38f, .5f, .7f); line(.36f, .54f, .64f, .54f) }
            "theme" -> { circle(.5f, .5f, .38f); drawArc(tint, 90f, 180f, true, at(.12f, .12f), Size(.76f * w, .76f * h)) }
            "display" -> { rect(.08f, .18f, .92f, .7f); line(.5f, .7f, .5f, .85f); line(.3f, .86f, .7f, .86f) }
            "sound", "bell" -> { arc(.24f, .16f, .52f, .56f, 180f, 180f); line(.24f, .44f, .2f, .72f); line(.76f, .44f, .8f, .72f); line(.14f, .72f, .86f, .72f); arc(.41f, .72f, .18f, .18f, 0f, 180f) }
            "screenshot" -> { line(.12f, .32f, .12f, .12f); line(.12f, .12f, .32f, .12f); line(.68f, .12f, .88f, .12f); line(.88f, .12f, .88f, .32f); line(.88f, .68f, .88f, .88f); line(.88f, .88f, .68f, .88f); line(.32f, .88f, .12f, .88f); line(.12f, .88f, .12f, .68f); circle(.5f, .5f, .15f) }
            "lock" -> { rect(.2f, .44f, .8f, .88f); arc(.32f, .12f, .36f, .42f, 180f, 180f); line(.32f, .33f, .32f, .44f); line(.68f, .33f, .68f, .44f); dot(.5f, .66f, .055f) }
            "recents" -> { rect(.12f, .26f, .68f, .88f); shape(.32f to .26f, .32f to .12f, .88f to .12f, .88f to .74f, .68f to .74f) }
            "power" -> { arc(.14f, .18f, .72f, .72f, 305f, 290f); line(.5f, .08f, .5f, .46f) }
            "shade" -> { rect(.1f, .12f, .9f, .88f); line(.1f, .36f, .9f, .36f); line(.38f, .56f, .5f, .68f); line(.5f, .68f, .62f, .56f) }
            "hotspot" -> { dot(.5f, .5f, .08f); arc(.28f, .28f, .44f, .44f, 135f, 90f); arc(.28f, .28f, .44f, .44f, 315f, 90f); arc(.1f, .1f, .8f, .8f, 135f, 90f); arc(.1f, .1f, .8f, .8f, 315f, 90f) }
            "cast" -> { shape(.1f to .34f, .1f to .18f, .9f to .18f, .9f to .82f, .58f to .82f); arc(-.14f, .58f, .48f, .48f, 270f, 90f); arc(-.32f, .4f, .84f, .84f, 280f, 75f); dot(.13f, .82f, .05f) }
            "nfc" -> { line(.2f, .76f, .2f, .24f); line(.2f, .24f, .56f, .7f); line(.56f, .7f, .56f, .3f); arc(.42f, .2f, .46f, .6f, 320f, 80f) }
            "tv" -> { rect(.08f, .24f, .92f, .8f); line(.34f, .08f, .5f, .24f); line(.66f, .08f, .5f, .24f); line(.3f, .92f, .7f, .92f) }
            "edit" -> { shape(.16f to .84f, .2f to .64f, .68f to .16f, .84f to .32f, .36f to .8f); line(.58f, .26f, .74f, .42f) }
            "search" -> { circle(.44f, .44f, .27f); line(.64f, .64f, .84f, .84f) }
            "camera" -> { shape(.08f to .28f, .3f to .28f, .38f to .16f, .62f to .16f, .7f to .28f, .92f to .28f, .92f to .82f, .08f to .82f); circle(.5f, .54f, .17f) }
            "close" -> { line(.24f, .24f, .76f, .76f); line(.76f, .24f, .24f, .76f) }
            "prev" -> { solid(.8f to .2f, .8f to .8f, .36f to .5f); line(.24f, .22f, .24f, .78f) }
            "next" -> { solid(.2f to .2f, .2f to .8f, .64f to .5f); line(.76f, .22f, .76f, .78f) }
            "playSolid" -> solid(.26f to .14f, .26f to .86f, .84f to .5f)
            "pause" -> { drawRoundRect(tint, at(.26f, .18f), Size(.16f * w, .64f * h), CornerRadius(w * .04f)); drawRoundRect(tint, at(.58f, .18f), Size(.16f * w, .64f * h), CornerRadius(w * .04f)) }
            "sun" -> {
                circle(.5f, .5f, .18f)
                for (a in 0..7) {
                    val x = kotlin.math.cos(a * Math.PI / 4).toFloat()
                    val y = kotlin.math.sin(a * Math.PI / 4).toFloat()
                    line(.5f + x * .31f, .5f + y * .31f, .5f + x * .43f, .5f + y * .43f)
                }
            }
            "alarm" -> { circle(.5f, .55f, .32f); line(.5f, .38f, .5f, .56f); line(.5f, .56f, .63f, .63f); line(.12f, .24f, .28f, .12f); line(.88f, .24f, .72f, .12f) }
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
