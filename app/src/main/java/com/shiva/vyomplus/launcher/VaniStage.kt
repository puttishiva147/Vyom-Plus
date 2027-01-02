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
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class VaniMood { IDLE, LISTENING, THINKING, SPEAKING, DOING }

/** Vani's own bright colours, whatever the theme of the launcher is. */
val VANI_COLOURS = listOf(Color(0xFF00E5FF), Color(0xFFFF2D9A), Color(0xFF8B5CFF), Color(0xFFFFB020), Color(0xFF2BFF9E))

/** Northern lights: big soft colours drifting behind Vani, rising higher with the voice. */
@Composable
fun VaniAurora(level: Float, modifier: Modifier) {
    var time by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) withFrameMillis { time = it } }
    val loud by androidx.compose.animation.core.animateFloatAsState(level, label = "aurora")
    Canvas(modifier) {
        val t = time / 1000f
        VANI_COLOURS.forEachIndexed { i, colour ->
            val x = size.width * (.5f + .48f * sin(t * (.35f + i * .07f) + i * 1.9f))
            val y = size.height * (.72f + .2f * cos(t * (.5f + i * .05f) + i * 2.6f) - loud * .12f)
            val r = size.width * (.52f + .12f * sin(t * .9f + i) + loud * .18f)
            drawCircle(Brush.radialGradient(listOf(colour.copy(alpha = .55f), colour.copy(alpha = .18f), Color.Transparent), Offset(x, y), r), r, Offset(x, y))
        }
    }
}

/** A living orb: it breathes, ripples with your voice, spins while thinking, talks in waves and bursts when it acts. */
@Composable
fun VaniOrb(mood: VaniMood, level: Float, accent: Color, modifier: Modifier) {
    var time by remember { mutableLongStateOf(0L) }
    var since by remember { mutableLongStateOf(0L) }
    LaunchedEffect(mood) { since = 0L; var first = 0L; while (true) withFrameMillis { if (first == 0L) first = it; since = it - first; time = it } }
    val loud by androidx.compose.animation.core.animateFloatAsState(level, label = "loud")
    Canvas(modifier) {
        val t = time / 1000f
        val r = size.minDimension / 2
        val breathe = (sin(t * 2f) + 1f) / 2f
        val energy = when (mood) { VaniMood.LISTENING -> .25f + loud; VaniMood.SPEAKING -> .35f + .35f * sin(t * 11f) * sin(t * 5f); VaniMood.THINKING -> .15f; VaniMood.DOING -> .5f; else -> .08f + breathe * .06f }
        drawCircle(Brush.radialGradient(listOf(VANI_COLOURS[2].copy(alpha = .55f + energy * .3f), VANI_COLOURS[0].copy(alpha = .22f), Color.Transparent), center, r), r)
        // Three liquid rings, each wobbling at its own pace; the voice makes them wilder.
        val colours = VANI_COLOURS.take(3)
        colours.forEachIndexed { k, colour ->
            val path = Path()
            val base = r * (.46f + k * .045f)
            for (i in 0..90) {
                val a = i / 90f * 2f * PI.toFloat()
                val wave = sin(a * (3 + k) + t * (2.4f + k)) * .6f + sin(a * (5 - k) - t * (3.1f - k * .5f)) * .4f
                val rr = base + wave * r * (.015f + energy * .11f)
                val p = center + Offset(cos(a) * rr, sin(a) * rr)
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            path.close()
            drawPath(path, colour.copy(alpha = .22f))
            drawPath(path, colour.copy(alpha = .35f), style = Stroke(r * .07f))
            drawPath(path, colour, style = Stroke(r * .026f))
        }
        val core = r * (.30f + energy * .06f)
        drawCircle(Brush.radialGradient(listOf(Color.White, VANI_COLOURS[0], VANI_COLOURS[2], VANI_COLOURS[1]), center + Offset(cos(t) * core * .25f, sin(t * 1.3f) * core * .25f), core * 1.35f), core)
        when (mood) {
            VaniMood.THINKING -> for (k in 0..2) drawArc(
                colours[k], t * (220f + k * 70f) + k * 120f, 70f, false, center - Offset(r * (.66f + k * .08f), r * (.66f + k * .08f)),
                Size(r * (.66f + k * .08f) * 2, r * (.66f + k * .08f) * 2), style = Stroke(r * .03f, cap = StrokeCap.Round),
            )
            VaniMood.SPEAKING -> for (i in -4..4) {
                val h = r * (.04f + .13f * kotlin.math.abs(sin(t * 9f + i * .9f))) * (1f - kotlin.math.abs(i) / 6f)
                val x = center.x + i * r * .055f
                drawLine(Color(0xFF101014), Offset(x, center.y - h), Offset(x, center.y + h), r * .028f, StrokeCap.Round)
            }
            VaniMood.DOING -> {
                for (i in 0 until 28) {
                    val u = ((since / 900f) + (i % 5) * .07f) % 1f
                    val a = i / 28f * 2f * PI.toFloat() + i
                    val from = r * (.4f + u * .55f)
                    drawLine(colours[i % 3].copy(alpha = 1f - u), center + Offset(cos(a) * from, sin(a) * from), center + Offset(cos(a) * (from + r * .08f), sin(a) * (from + r * .08f)), r * .025f, StrokeCap.Round)
                }
                val k = (since / 350f).coerceAtMost(1f)
                val a = center + Offset(-r * .12f, 0f)
                val b = center + Offset(-r * .03f, r * .09f)
                val c = center + Offset(r * .14f, -r * .1f)
                drawLine(Color(0xFF101014), a, a + (b - a) * (k * 2).coerceAtMost(1f), r * .045f, StrokeCap.Round)
                if (k > .5f) drawLine(Color(0xFF101014), b, b + (c - b) * ((k - .5f) * 2), r * .045f, StrokeCap.Round)
            }
            else -> {}
        }
        // Dust circling slowly around everything.
        for (i in 0 until 22) {
            val a = t * (.25f + (i % 4) * .08f) + i * 2.39f
            val d = r * (.7f + (i % 7) * .04f + energy * .05f)
            drawCircle((if (i % 3 == 0) Color.White else VANI_COLOURS[i % 5]).copy(alpha = .55f + .45f * ((sin(t * 2 + i) + 1) / 2)), r * .018f, center + Offset(cos(a) * d, sin(a) * d))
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
