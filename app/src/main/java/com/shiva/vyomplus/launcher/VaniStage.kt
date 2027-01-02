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

/** Vani's voice line: still at rest, moving with yours, a running bead while thinking, a tick when it acts. */
@Composable
fun VaniWave(mood: VaniMood, level: Float, colour: Color, modifier: Modifier) {
    var time by remember { mutableLongStateOf(0L) }
    var since by remember { mutableLongStateOf(0L) }
    LaunchedEffect(mood) { var first = 0L; since = 0L; while (true) withFrameMillis { if (first == 0L) first = it; since = it - first; time = it } }
    val loud by androidx.compose.animation.core.animateFloatAsState(level, androidx.compose.animation.core.spring(.6f, 300f), label = "loud")
    Canvas(modifier) {
        val t = time / 1000f
        val w = size.width
        val mid = size.height / 2
        val line = 2.5f * density
        if (mood == VaniMood.DOING) {
            val k = (since / 420f).coerceAtMost(1f)
            val a = Offset(w / 2 - mid * .7f, mid)
            val b = Offset(w / 2 - mid * .15f, mid + mid * .5f)
            val c = Offset(w / 2 + mid * .8f, mid - mid * .5f)
            drawLine(colour, a, a + (b - a) * (k * 2).coerceAtMost(1f), line * 1.6f, StrokeCap.Round)
            if (k > .5f) drawLine(colour, b, b + (c - b) * ((k - .5f) * 2), line * 1.6f, StrokeCap.Round)
            return@Canvas
        }
        val bars = 43
        val step = w / bars
        for (i in 0 until bars) {
            val at = i / (bars - 1f)
            val shape = sin(at * PI.toFloat())
            val wave = when (mood) {
                VaniMood.LISTENING -> (.12f + loud * .88f) * kotlin.math.abs(sin(t * 7f + i * .55f) * sin(t * 2.3f + i * .21f))
                VaniMood.SPEAKING -> .65f * kotlin.math.abs(sin(t * 9f - kotlin.math.abs(i - bars / 2) * .5f))
                VaniMood.THINKING -> { val d = (at - ((t * .9f) % 1.4f - .2f)) * 7f; .7f * kotlin.math.exp(-d * d) }
                else -> .05f * (1f + sin(t * 2f + i * .4f))
            }
            val half = line / 2 + wave * shape * (mid - line)
            val x = step * i + step / 2
            drawLine(colour.copy(alpha = .35f + .65f * shape), Offset(x, mid - half), Offset(x, mid + half), line, StrokeCap.Round)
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
