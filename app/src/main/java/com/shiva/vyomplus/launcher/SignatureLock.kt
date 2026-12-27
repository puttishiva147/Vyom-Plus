package com.shiva.vyomplus.launcher

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiva.vyomplus.ui.*

private typealias Strokes = List<List<Pair<Float, Float>>>

/**
 * The signature used as a second way in, next to the PIN. It is kept apart from the My Space signature, which is
 * shown on screen. A drawing cannot be hashed like a PIN, so the samples stay as points in private storage.
 */
object SignatureVault {
    private const val KEY = "signature"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("vyomplus_security", Context.MODE_PRIVATE)
    /** A signature only counts while there is a PIN behind it. */
    fun configured(ctx: Context) = prefs(ctx).contains(KEY) && VyomPinVault.configured(ctx)
    fun remove(ctx: Context) { prefs(ctx).edit().remove(KEY).apply() }

    fun save(ctx: Context, samples: List<Strokes>) {
        val text = samples.joinToString("\n") { sample ->
            sample.joinToString("|") { stroke -> stroke.joinToString(" ") { "${it.first},${it.second}" } }
        }
        prefs(ctx).edit().putString(KEY, text).apply()
    }

    fun verify(ctx: Context, tried: SignatureMatch.Trace): Boolean {
        val saved = prefs(ctx).getString(KEY, null)?.split('\n').orEmpty().mapNotNull { sample ->
            SignatureMatch.trace(sample.split('|').map { line ->
                line.split(' ').mapNotNull { point ->
                    val x = point.substringBefore(',').toFloatOrNull()
                    val y = point.substringAfter(',', "").toFloatOrNull()
                    if (x != null && y != null) x to y else null
                }
            })
        }
        return SignatureMatch.matches(saved, tried)
    }
}

/** The box a finger signs in. [strokes] belongs to the caller, who clears it. */
@Composable
private fun SignatureBox(strokes: MutableList<List<Pair<Float, Float>>>, onStart: () -> Unit) {
    var current by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    val ink = Vx.Ivory
    val started by rememberUpdatedState(onStart)
    Canvas(
        Modifier.fillMaxWidth().aspectRatio(1.7f).clip(RoundedCornerShape(22.dp)).background(Vx.Panel)
            .semantics { contentDescription = "Signature area" }
            .pointerInput(Unit) {
                awaitEachGesture {
                    // Both directions are measured in pad widths, so the shape keeps its proportions.
                    fun at(p: Offset) = p.x.coerceIn(0f, size.width.toFloat()) / size.width to p.y.coerceIn(0f, size.height.toFloat()) / size.width
                    val down = awaitFirstDown()
                    down.consume()
                    started()
                    current = listOf(at(down.position))
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        change.consume()
                        current = current + at(change.position)
                    }
                    strokes.add(current)
                    current = emptyList()
                }
            },
    ) {
        (strokes + listOf(current)).forEach { s ->
            for (i in s.indices) {
                val a = s[i]
                val b = s.getOrElse(i + 1) { a }
                drawLine(ink, Offset(a.first * size.width, a.second * size.width), Offset(b.first * size.width, b.second * size.width), size.width * .012f, StrokeCap.Round)
            }
        }
    }
}

/** Draw and unlock. [onTry] gets the drawing; the pad is cleared straight after. */
@Composable
fun SignatureUnlock(title: String, error: String, onStart: () -> Unit, onTry: (SignatureMatch.Trace?) -> Unit) {
    val strokes = remember { mutableStateListOf<List<Pair<Float, Float>>>() }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, color = Vx.Ivory, fontSize = 18.sp, fontFamily = Vx.font, textAlign = TextAlign.Center)
        Text("Sign to unlock", color = Vx.Dim, fontSize = 12.sp, fontFamily = Vx.font)
        SignatureBox(strokes, onStart)
        Text(error, color = Vx.Ember, fontSize = 11.sp, fontFamily = Vx.font, textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            VxButton("Clear", Modifier.weight(1f)) { strokes.clear() }
            VxButton("Unlock", Modifier.weight(1f), accent = true) {
                if (strokes.isNotEmpty()) { onTry(SignatureMatch.trace(strokes.toList())); strokes.clear() }
            }
        }
    }
}

/** Sign three times to set the signature password. */
@Composable
fun SignatureSetup(onSaved: () -> Unit, onCancel: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val strokes = remember { mutableStateListOf<List<Pair<Float, Float>>>() }
    val samples = remember { mutableStateListOf<Strokes>() }
    var error by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Mono("Sign the same way each time: ${samples.size + 1} of ${SignatureMatch.SAMPLES}", Vx.Ivory, 12)
        SignatureBox(strokes) { error = "" }
        if (error.isNotEmpty()) Mono(error, Vx.Ember, 11)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            VxButton("Clear", Modifier.weight(1f)) { strokes.clear(); error = "" }
            VxButton(if (samples.size + 1 < SignatureMatch.SAMPLES) "Next" else "Save", Modifier.weight(1f), accent = true) {
                val drawn = strokes.toList()
                val trace = SignatureMatch.trace(drawn)
                if (trace == null || !SignatureMatch.strongEnough(trace)) error = "Too simple. Sign your full name."
                else if (samples.any { !SignatureMatch.alike(SignatureMatch.trace(it)!!, trace) }) error = "That looked different from before. Try again."
                else {
                    samples.add(drawn)
                    if (samples.size == SignatureMatch.SAMPLES) { SignatureVault.save(ctx, samples.toList()); onSaved() }
                }
                strokes.clear()
            }
        }
        VxButton("Cancel", Modifier.fillMaxWidth()) { onCancel() }
    }
}
