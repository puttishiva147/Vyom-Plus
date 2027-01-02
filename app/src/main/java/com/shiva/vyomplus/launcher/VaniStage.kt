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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.drawscope.clipPath
import kotlin.math.cos
import kotlin.math.sin

enum class VaniMood { IDLE, LISTENING, THINKING, SPEAKING, DOING }

/** Vani's light: cool glass with one warm note. */
val VANI_COLOURS = listOf(Color(0xFF5B8CFF), Color(0xFF7C7CF8), Color(0xFF9D8CFF), Color(0xFF6FA8FF), Color(0xFF4F6BE8))

/** One colour from the ring of colours, [at] going round once from 0 to 1. */
private fun hue(at: Float): Color {
    val x = ((at % 1f) + 1f) % 1f * VANI_COLOURS.size
    val i = x.toInt() % VANI_COLOURS.size
    return androidx.compose.ui.graphics.lerp(VANI_COLOURS[i], VANI_COLOURS[(i + 1) % VANI_COLOURS.size], x - x.toInt())
}

@Composable
private fun clock(): Long {
    var time by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { var first = 0L; while (true) withFrameMillis { if (first == 0L) first = it; time = it - first } }
    return time
}

/** Light running round the edge of the screen. It sweeps in, then swells with the voice. */
@Composable
fun VaniAurora(level: Float, modifier: Modifier) {
    val time = clock()
    val loud by androidx.compose.animation.core.animateFloatAsState(level, androidx.compose.animation.core.spring(.7f, 260f), label = "edge")
    Canvas(modifier) {
        val t = time / 1000f
        val arrive = 1f - (1f - (t / .9f).coerceAtMost(1f)).let { it * it * it }
        val sweep = Brush.sweepGradient((0..24).map { hue(it / 24f + t * .16f) }, center)
        val corner = androidx.compose.ui.geometry.CornerRadius(34.dp.toPx())
        val breath = (sin(t * 1.7f) + 1f) / 2f
        val swell = 1f + loud * 1.6f + breath * .15f + (1f - arrive) * 2.5f
        // Wide faint strokes under a fine bright one make the glow.
        for ((wide, strength) in listOf(46f to .05f, 30f to .08f, 18f to .13f, 9f to .24f, 2.5f to .95f)) {
            val w = wide.dp.toPx() * if (wide > 3f) swell else 1f
            drawRoundRect(sweep, Offset.Zero, size, corner, alpha = strength * arrive, style = Stroke(w))
        }
    }
}

/** A drop of liquid light in a glass ball. It stirs when spoken to, gathers while thinking, and rings when done. */
@Composable
fun VaniOrb(mood: VaniMood, level: Float, accent: Color, modifier: Modifier) {
    val time = clock()
    val loud by androidx.compose.animation.core.animateFloatAsState(level, androidx.compose.animation.core.spring(.6f, 300f), label = "loud")
    // The pace changes smoothly from mood to mood, so nothing ever jumps.
    val pace by androidx.compose.animation.core.animateFloatAsState(
        when (mood) { VaniMood.THINKING -> 3.4f; VaniMood.LISTENING -> 1.5f; VaniMood.SPEAKING -> 2.1f; VaniMood.DOING -> 1.8f; else -> .7f },
        androidx.compose.animation.core.tween(500), label = "pace",
    )
    val turn = remember { floatArrayOf(0f, 0f) }
    var done by remember { mutableLongStateOf(0L) }
    LaunchedEffect(mood) { done = 0L; if (mood == VaniMood.DOING) { var first = 0L; while (done < 900) withFrameMillis { if (first == 0L) first = it; done = it - first } } }
    Canvas(modifier) {
        val now = time / 1000f
        turn[0] += (now - turn[1]).coerceIn(0f, .05f) * pace
        turn[1] = now
        val t = turn[0]
        val r = size.minDimension / 2
        val breath = (sin(now * 1.8f) + 1f) / 2f
        val energy = when (mood) {
            VaniMood.LISTENING -> .15f + loud * .85f
            VaniMood.SPEAKING -> .3f + .3f * kotlin.math.abs(sin(now * 8f) * sin(now * 3.1f))
            VaniMood.THINKING -> .25f
            else -> breath * .12f
        }
        val ball = r * (.58f + energy * .1f + breath * .012f - if (mood == VaniMood.THINKING) .07f else 0f)
        // Soft halo.
        drawCircle(Brush.radialGradient(listOf(hue(t * .09f).copy(alpha = .42f + energy * .3f), hue(t * .09f + .4f).copy(alpha = .14f), Color.Transparent), center, r), r)
        val glass = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, ball)) }
        clipPath(glass) {
            drawCircle(Color(0xFF0B0B18), ball, center)
            for (i in 0 until 5) {
                val a = t * (.55f + i * .13f) * (if (i % 2 == 0) 1f else -1f) + i * 1.26f
                val far = ball * (.34f + .22f * sin(t * .8f + i * 2f) + energy * .18f)
                val p = center + Offset(cos(a) * far, sin(a * 1.15f) * far)
                val blob = ball * (.82f + .18f * sin(t * 1.3f + i) + energy * .2f)
                drawCircle(Brush.radialGradient(listOf(VANI_COLOURS[i].copy(alpha = .92f), VANI_COLOURS[i].copy(alpha = .35f), Color.Transparent), p, blob), blob, p, blendMode = androidx.compose.ui.graphics.BlendMode.Plus)
            }
            // A bright heart, and the shine of glass on top.
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .75f + energy * .25f), Color.Transparent), center, ball * (.42f + energy * .3f)), ball * (.42f + energy * .3f))
            val shine = center + Offset(-ball * .32f, -ball * .45f)
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .55f), Color.Transparent), shine, ball * .55f), ball * .55f, shine)
        }
        drawCircle(Brush.linearGradient(listOf(Color.White.copy(alpha = .85f), Color.White.copy(alpha = .08f), Color.White.copy(alpha = .45f)), center - Offset(ball, ball), center + Offset(ball, ball)), ball, style = Stroke(1.2.dp.toPx()))
        if (mood == VaniMood.THINKING) {
            val d = ball * 1.18f
            drawArc(Brush.sweepGradient(listOf(Color.Transparent, Color.White), center), t * 150f, 300f, false, center - Offset(d, d), Size(d * 2, d * 2), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }
        if (mood == VaniMood.DOING) {
            val u = (done / 900f).coerceAtMost(1f)
            drawCircle(Color.White.copy(alpha = (1f - u) * .8f), ball + (r - ball) * u, style = Stroke(2.5.dp.toPx() * (1f - u) + .5f))
            val k = (done / 380f).coerceAtMost(1f)
            val a = center + Offset(-ball * .26f, ball * .01f)
            val b = center + Offset(-ball * .07f, ball * .2f)
            val c = center + Offset(ball * .3f, -ball * .18f)
            drawLine(Color.White, a, a + (b - a) * (k * 2).coerceAtMost(1f), ball * .075f, StrokeCap.Round)
            if (k > .5f) drawLine(Color.White, b, b + (c - b) * ((k - .5f) * 2), ball * .075f, StrokeCap.Round)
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
