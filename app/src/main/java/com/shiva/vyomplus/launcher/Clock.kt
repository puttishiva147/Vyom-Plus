package com.shiva.vyomplus.launcher

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shiva.vyomplus.ui.Mono
import com.shiva.vyomplus.ui.Vx
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val FONT = mapOf(
    '0' to listOf("01110", "10001", "10011", "10101", "11001", "10001", "01110"),
    '1' to listOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
    '2' to listOf("01110", "10001", "00001", "00010", "00100", "01000", "11111"),
    '3' to listOf("11110", "00001", "00001", "01110", "00001", "00001", "11110"),
    '4' to listOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
    '5' to listOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
    '6' to listOf("00110", "01000", "10000", "11110", "10001", "10001", "01110"),
    '7' to listOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
    '8' to listOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
    '9' to listOf("01110", "10001", "10001", "01111", "00001", "00010", "01100"),
    ':' to listOf("0", "0", "1", "0", "1", "0", "0"),
)

/** Dot-matrix text in the VYOM style. Supports digits and ':'. */
@Composable
fun DotText(text: String, pitch: Dp, on: Color, accent: Color, colonOn: Boolean) {
    val cols = text.map { (FONT[it]?.get(0)?.length ?: 0) + 1 }.sum() - 1
    Canvas(Modifier.width(pitch * cols).height(pitch * 7)) {
        val p = pitch.toPx()
        var x = 0
        for (ch in text) {
            val g = FONT[ch] ?: continue
            val w = g[0].length
            for (r in 0 until 7) for (c in 0 until w) {
                val lit = g[r][c] == '1'
                val col = if (!lit) Vx.Ghost else if (ch == ':') (if (colonOn) accent else Vx.Ghost) else on
                drawCircle(col, p * 0.36f, Offset((x + c + 0.5f) * p, (r + 0.5f) * p))
            }
            x += w + 1
        }
    }
}

fun batteryPct(ctx: Context): Int {
    val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return -1
    val l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val s = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
    return if (l < 0) -1 else l * 100 / s
}

@Composable
fun ClockHeader(tvConnected: Boolean, onTv: () -> Unit) {
    val ctx = LocalContext.current
    val accent = LocalAccent.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var battery by remember { mutableIntStateOf(-1) }
    LaunchedEffect(LP.anim) {
        while (true) {
            now = System.currentTimeMillis()
            battery = batteryPct(ctx)
            delay(if (LP.anim) 1000L else 60_000L - now % 60_000L + 50L)
        }
    }
    val time = SimpleDateFormat(if (LP.h24) "HH:mm" else "h:mm", Locale.getDefault()).format(Date(now))
    val ampm = if (LP.h24) "" else SimpleDateFormat("a", Locale.getDefault()).format(Date(now)).uppercase()
    val date = SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(now)).uppercase()
    val colon = !LP.anim || (now / 1000) % 2 == 0L

    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp)) {
        when (LP.clockStyle) {
            0 -> Row(verticalAlignment = Alignment.Bottom) {
                DotText(time, 7.dp, Vx.Ivory, accent, colon)
                if (ampm.isNotEmpty()) { Spacer(Modifier.width(8.dp)); Mono(ampm, Vx.Dim, 12, 2f) }
            }
            1 -> Mono(time + (if (ampm.isEmpty()) "" else " $ampm"), Vx.Ivory, 54, -1f)
            2 -> Mono(time + (if (ampm.isEmpty()) "" else " $ampm"), Vx.Ivory, 22, 1f)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Mono(date, Vx.Dim, 11, 1.5f, Modifier.weight(1f), maxLines = 1)
            if (battery >= 0) {
                Box(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(9.dp))
                    .background(Vx.Panel).border(1.dp, Vx.Edge, androidx.compose.foundation.shape.RoundedCornerShape(9.dp))
                    .padding(horizontal = 9.dp, vertical = 4.dp)) {
                    Mono("$battery% BATTERY", if (battery <= 15) accent else Vx.Dim, 9, .5f, maxLines = 1)
                }
            }
        }
    }
}
