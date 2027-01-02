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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class VaniMood { IDLE, LISTENING, THINKING, SPEAKING, DOING }

/** Vani's own two colours; the live cursor wears exactly the same ones. */
val VANI_BLUE = Color(0xFF63D4FF)
val VANI_INDIGO = Color(0xFF8C7CFF)

/**
 * Vani herself: a ring of living light with dust around it. It breathes at rest, swells with your voice, whirls
 * while thinking, sends out rings while speaking and draws a tick when it acts.
 */
@Composable
fun VaniCore(mood: VaniMood, level: Float, modifier: Modifier) {
    var time by remember { mutableLongStateOf(0L) }
    var since by remember { mutableLongStateOf(0L) }
    val born = remember { longArrayOf(0L) }
    val phase = remember { floatArrayOf(0f, .7f) }
    val voiced = remember { floatArrayOf(0f) }
    val heard by rememberUpdatedState(level)
    val current by rememberUpdatedState(mood)
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameMillis {
            if (born[0] == 0L) born[0] = it
            val dt = if (last == 0L) 0f else (it - last).coerceAtMost(50) / 1000f
            last = it
            // Speed is added up, so a change of mood never makes it jump.
            val pace = when (current) { VaniMood.THINKING -> 3.4f; VaniMood.LISTENING -> 1.7f; VaniMood.SPEAKING -> 2.2f; else -> .7f }
            phase[1] += (pace - phase[1]) * (1f - kotlin.math.exp(-dt * 4f))
            phase[0] += dt * phase[1]
            voiced[0] += (heard - voiced[0]) * (1f - kotlin.math.exp(-dt * if (heard > voiced[0]) 14f else 4f))
            time = it - born[0]
        }
    }
    LaunchedEffect(mood) { since = 0L; var first = 0L; while (true) withFrameMillis { if (first == 0L) first = it; since = it - first } }
    val wild by androidx.compose.animation.core.animateFloatAsState(
        when (mood) { VaniMood.LISTENING -> .07f; VaniMood.THINKING -> .035f; VaniMood.SPEAKING -> .09f; else -> .04f },
        androidx.compose.animation.core.tween(500), label = "wild",
    )
    val path = remember { Path() }
    Canvas(modifier) {
        val t = phase[0]
        val loud = voiced[0]
        val middle = center
        val enter = (time / 650f).coerceIn(0f, 1f) - 1f
        val pop = 1f + enter * enter * (2.7f * enter + 1.7f)
        val breath = 1f + .035f * sin(time / 700f)
        val base = size.minDimension * .27f * pop * breath * (1f + loud * .22f)
        if (base <= 1f) return@Canvas
        val d = density
        drawCircle(
            Brush.radialGradient(listOf(VANI_BLUE.copy(alpha = .34f + loud * .25f), VANI_INDIGO.copy(alpha = .14f), Color.Transparent), middle, base * 1.85f),
            base * 1.85f, middle,
        )
        if (mood == VaniMood.SPEAKING) for (i in 0..2) {
            val k = (time / 900f + i / 3f) % 1f
            drawCircle(VANI_BLUE.copy(alpha = .45f * (1 - k)), base * (1f + k * .85f), middle, style = Stroke(1.5f * d))
        }
        // Three skins of light that slide over each other.
        for (layer in 0..2) {
            path.reset()
            val amp = wild + loud * (.16f - layer * .03f)
            for (i in 0..96) {
                val a = i / 96f * 2f * PI.toFloat()
                val wave = sin(3 * a + t * (1.3f + layer * .4f) + layer * 2.1f) + .6f * sin(5 * a - t * (1.9f - layer * .3f) + layer)
                val r = base * (1f - layer * .06f) * (1f + amp * wave / 1.6f)
                val x = middle.x + r * cos(a); val y = middle.y + r * sin(a)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            val turn = t * .6f + layer * 2.1f
            val from = Offset(middle.x + base * cos(turn), middle.y + base * sin(turn))
            val to = Offset(middle.x - base * cos(turn), middle.y - base * sin(turn))
            val first = if (layer == 1) VANI_INDIGO else VANI_BLUE
            val second = if (layer == 1) VANI_BLUE else VANI_INDIGO
            drawPath(path, Brush.linearGradient(listOf(first.copy(alpha = .20f), second.copy(alpha = .10f)), from, to))
            drawPath(path, Brush.linearGradient(listOf(first, second.copy(alpha = .35f)), from, to), style = Stroke((3.2f - layer * .8f) * d))
        }
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .85f), VANI_BLUE.copy(alpha = .3f), Color.Transparent), middle, base * .62f), base * .62f, middle)
        // Dust in orbit; it is pulled inwards while she is acting.
        val gather = if (mood == VaniMood.DOING) (since / 500f).coerceAtMost(1f) else 0f
        for (i in 0 until 54) {
            val seed = (i * 0.6180339f) % 1f
            val a = seed * 2f * PI.toFloat() + t * (.25f + (i % 5) * .09f) * (if (i % 2 == 0) 1f else -1f)
            val r = base * (1.18f + (i % 7) * .09f + .06f * sin(t * 2f + i) + loud * .35f * seed) * (1f - gather * .75f)
            val twinkle = .35f + .65f * kotlin.math.abs(sin(time / 420f + i))
            drawCircle(
                (if (i % 9 == 0) Color.White else if (i % 2 == 0) VANI_BLUE else VANI_INDIGO).copy(alpha = twinkle * pop.coerceIn(0f, 1f)),
                (.9f + (i % 3) * .7f) * d, Offset(middle.x + r * cos(a), middle.y + r * sin(a)),
            )
        }
        if (mood == VaniMood.THINKING) for (i in 0..1) drawArc(
            Color.White.copy(alpha = .8f), t * 110f + i * 180f, 55f, false,
            Offset(middle.x - base * 1.16f, middle.y - base * 1.16f), Size(base * 2.32f, base * 2.32f), style = Stroke(2.4f * d, cap = StrokeCap.Round),
        )
        if (mood == VaniMood.DOING) {
            val k = (since / 420f).coerceAtMost(1f)
            val s = base * .55f
            val a = Offset(middle.x - s * .7f, middle.y)
            val b = Offset(middle.x - s * .18f, middle.y + s * .46f)
            val c = Offset(middle.x + s * .75f, middle.y - s * .45f)
            val ink = Color(0xFF14163A)
            drawLine(ink, a, a + (b - a) * (k * 2).coerceAtMost(1f), 5f * d, StrokeCap.Round)
            if (k > .5f) drawLine(ink, b, b + (c - b) * ((k - .5f) * 2), 5f * d, StrokeCap.Round)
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
