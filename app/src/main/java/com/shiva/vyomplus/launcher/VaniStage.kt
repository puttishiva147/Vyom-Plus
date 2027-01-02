package com.shiva.vyomplus.launcher

/* How Vyom Vani looks and sounds while it listens, thinks, talks and works. */

import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.drawscope.clipPath
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class VaniMood { IDLE, LISTENING, THINKING, SPEAKING, DOING }

/** Vani's own two colours; the live cursor wears exactly the same ones. */
val VANI_ORANGE = Color(0xFFFF7A3D)
val VANI_PEACH = Color(0xFFFFC2A1)

/** Her mark: two slanted strokes. */
fun DrawScope.vaniMark(centre: Offset, size: Float, colour: Color, first: Float = 1f, second: Float = 1f) {
    val w = size * .19f
    val a = Offset(centre.x - size * .13f, centre.y - size * .03f)
    val b = Offset(centre.x + size * .17f, centre.y + size * .09f)
    val up = Offset(size * .14f, -size * .22f)
    drawLine(colour, a - up * first, a + up * first, w, StrokeCap.Round)
    drawLine(colour, b - up * (.72f * second), b + up * (.72f * second), w, StrokeCap.Round)
}

/**
 * A soft square of light around her mark. It drifts at rest, swells with your voice, turns while thinking and
 * her mark moves while she speaks.
 */
@Composable
fun VaniCore(mood: VaniMood, level: Float, modifier: Modifier) {
    var time by remember { mutableLongStateOf(0L) }
    val phase = remember { floatArrayOf(0f, .7f) }
    val voiced = remember { floatArrayOf(0f) }
    val current by rememberUpdatedState(mood)
    val heard by rememberUpdatedState(level)
    LaunchedEffect(Unit) {
        var born = 0L
        var last = 0L
        while (true) withFrameMillis {
            if (born == 0L) born = it
            val dt = if (last == 0L) 0f else (it - last).coerceAtMost(50) / 1000f
            last = it
            // Speed and loudness ease in, so nothing ever jumps.
            val pace = when (current) { VaniMood.THINKING -> 3.2f; VaniMood.LISTENING -> 1.5f; VaniMood.SPEAKING -> 2f; else -> .6f }
            phase[1] += (pace - phase[1]) * (1f - kotlin.math.exp(-dt * 4f))
            phase[0] += dt * phase[1]
            voiced[0] += (heard - voiced[0]) * (1f - kotlin.math.exp(-dt * if (heard > voiced[0]) 14f else 4f))
            time = it - born
        }
    }
    val path = remember { Path() }
    Canvas(modifier) {
        val ms = time
        val t = phase[0]
        val loud = voiced[0]
        val middle = center
        val base = size.minDimension * .36f * (1f + loud * .16f + .025f * sin(ms / 700f))
        if (base <= 1f) return@Canvas
        val d = density
        drawCircle(
            Brush.radialGradient(listOf(Color.Transparent, VANI_ORANGE.copy(alpha = .16f + loud * .2f), Color.Transparent), middle, base * 1.4f),
            base * 1.4f, middle,
        )
        for (layer in 0..4) {
            path.reset()
            val turn = PI.toFloat() / 4f + .16f * sin(t * .8f + layer * .9f) + (layer - 2) * .045f
            for (i in 0..72) {
                val a = i / 72f * 2f * PI.toFloat()
                // Between a circle and a square: the square's corners, well rounded.
                val c = cos(a); val s = sin(a)
                val square = 1f / kotlin.math.sqrt(kotlin.math.sqrt(c * c * c * c + s * s * s * s))
                val wave = sin(2 * a + t * 1.7f + layer * 1.4f) + .6f * sin(3 * a - t * 2.2f + layer)
                val r = base * .93f * (1f + (square - 1f) * .8f) * (1f + (.022f + loud * .07f) * wave)
                val x = middle.x + r * cos(a + turn); val y = middle.y + r * sin(a + turn)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            val sweep = t * .9f + layer
            drawPath(
                path,
                Brush.linearGradient(
                    listOf(VANI_ORANGE.copy(alpha = .85f - layer * .11f), VANI_PEACH.copy(alpha = .35f), VANI_ORANGE.copy(alpha = .25f)),
                    Offset(middle.x + base * cos(sweep), middle.y + base * sin(sweep)), Offset(middle.x - base * cos(sweep), middle.y - base * sin(sweep)),
                ),
                style = Stroke((4.2f - layer * .6f) * d),
            )
        }
        val talking = mood == VaniMood.SPEAKING
        vaniMark(
            middle, base * .95f, VANI_PEACH,
            if (talking) 1f + .3f * sin(ms / 90f) else 1f + loud * .25f,
            if (talking) 1f + .3f * sin(ms / 90f + 2f) else 1f + loud * .25f,
        )
    }
}

/** Ink let into the screen from where she stands: soft clouds that spread and drift, with dust rising through them. */
@Composable
fun InkSpread(mood: VaniMood, modifier: Modifier) {
    var time by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { var born = 0L; while (true) withFrameMillis { if (born == 0L) born = it; time = it - born } }
    Canvas(modifier) {
        val ms = time
        val t = ms / 1000f
        val w = size.width
        val h = size.height
        val d = density
        fun seed(i: Int, k: Float) = (i * k) % 1f
        val spread = 1f - (1f - (ms / 1100f).coerceIn(0f, 1f)).let { it * it * it }
        // Deepest at the foot, where the words are; gone long before the top, and no edge anywhere.
        drawRect(Brush.verticalGradient(0f to Color.Transparent, .28f to Color.Transparent, .55f to Color(0x99070405), .78f to Color(0xE6070405), 1f to Color(0xF7070405)))
        val from = Offset(w / 2, h * .74f)
        for (i in 0 until 16) {
            val x = seed(i + 1, .6180339f)
            val y = seed(i + 1, .4142135f)
            val late = (spread * 1.35f - seed(i + 1, .7320508f) * .35f).coerceIn(0f, 1f)
            val to = Offset(w * (x * 1.2f - .1f), h * (.52f + y * .52f))
            val at = from + (to - from) * late + Offset(sin(t * .45f + i) * w * .045f, cos(t * .37f + i * 1.7f) * h * .018f)
            val r = w * (.22f + seed(i + 1, .2360679f) * .34f) * late * (1f + .07f * sin(t * .8f + i * 2f))
            if (r <= 1f) continue
            val warm = i % 4 == 0
            val colour = if (warm) VANI_ORANGE.copy(alpha = if (mood == VaniMood.IDLE) .10f else .17f) else Color(0x73090405)
            drawCircle(Brush.radialGradient(listOf(colour, colour.copy(alpha = colour.alpha * .45f), Color.Transparent), at, r), r, at)
        }
        val pace = if (mood == VaniMood.THINKING) 2.6f else 1f
        for (i in 0 until 90) {
            val x = seed(i + 1, .6180339f)
            val rise = (seed(i + 1, .7548776f) + t * pace * (.012f + seed(i + 1, .5698402f) * .03f)) % 1f
            val y = h * (1.02f - rise * .72f)
            val glow = (1f - rise) * (.45f + .55f * kotlin.math.abs(sin(t * 1.6f + i))) * spread
            drawCircle(
                (if (i % 3 == 0) VANI_PEACH else VANI_ORANGE).copy(alpha = glow.coerceIn(0f, 1f)),
                (.7f + seed(i + 1, .3183098f) * 1.9f) * d, Offset(w * x + sin(t * .9f + i) * 9f * d, y),
            )
        }
    }
}

/** Her voice line: fine bars, tallest in the middle. */
@Composable
fun VaniWave(mood: VaniMood, level: Float, modifier: Modifier) {
    var time by remember { mutableLongStateOf(0L) }
    val voiced = remember { floatArrayOf(0f) }
    val heard by rememberUpdatedState(level)
    LaunchedEffect(Unit) { while (true) withFrameMillis { voiced[0] += (heard - voiced[0]) * .22f; time = it } }
    Canvas(modifier) {
        val t = (time % 100000L) / 1000f
        val bars = 37
        val step = size.width / bars
        val mid = size.height / 2
        val line = 2.6f * density
        for (i in 0 until bars) {
            val at = i / (bars - 1f)
            val shape = sin(at * PI.toFloat()).let { it * it * it }
            val wave = when (mood) {
                VaniMood.LISTENING -> (.22f + voiced[0] * .78f) * kotlin.math.abs(sin(t * 6f + i * .8f) * .7f + sin(t * 2.6f + i * .33f) * .3f)
                VaniMood.SPEAKING -> .7f * kotlin.math.abs(sin(t * 8f - kotlin.math.abs(i - bars / 2) * .6f))
                VaniMood.THINKING -> { val x = (at - ((t * .8f) % 1.4f - .2f)) * 7f; .8f * kotlin.math.exp(-x * x) }
                else -> .08f
            }
            val half = line / 2 + wave * shape * (mid - line)
            val x = step * i + step / 2
            drawLine(VANI_ORANGE.copy(alpha = .25f + .75f * shape), Offset(x, mid - half), Offset(x, mid + half), line, StrokeCap.Round)
        }
    }
}

/** Short spoken answers. */
object VaniVoice {
    private var engine: TextToSpeech? = null
    private var ready = false

    fun say(ctx: Context, words: String) {
        if (!LP.vaniSpeak) return
        val now = engine
        if (now != null) { if (ready) now.speak(words, TextToSpeech.QUEUE_FLUSH, null, "vani"); return }
        engine = TextToSpeech(ctx.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) engine?.speak(words, TextToSpeech.QUEUE_FLUSH, null, "vani")
        }
    }
}
