package com.shiva.vyomplus.launcher

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shiva.vyomplus.ui.Mono
import com.shiva.vyomplus.ui.Vx
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal val DOT_FONT = mapOf(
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
    val cols = text.map { (DOT_FONT[it]?.get(0)?.length ?: 0) + 1 }.sum() - 1
    Canvas(Modifier.width(pitch * cols).height(pitch * 7)) {
        val p = pitch.toPx()
        var x = 0
        for (ch in text) {
            val g = DOT_FONT[ch] ?: continue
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

val CLOCK_STYLES = listOf("Dot matrix", "Large", "Small", "Off", "Stacked", "Analog", "Thin", "Words", "Futuristic", "Minimal", "Ring")
val CLOCK_COLORS = listOf(Color.White, Color(0xFFFFD36E), Color(0xFFB9D7FF), Color(0xFFB8F2D2), Color(0xFFFFB6C1))
val CLOCK_FONTS = listOf("Theme", "Mono", "Sans", "Serif", "Script", "Narrow")
val DATE_FORMATS = listOf("EEE d MMM", "EEEE, d MMMM", "dd/MM/yyyy", "MMMM d", "EEEE")

@Composable
fun clockColor(): Color = when {
    LP.cClock != 0 -> Color(LP.cClock)
    LP.clockColor == 0 -> Vx.Ivory
    LP.clockColor == 1 -> LocalAccent.current
    else -> CLOCK_COLORS[LP.clockColor - 2]
}

private fun clockFamily(): FontFamily = when (LP.clockFont) {
    1 -> FontFamily.Monospace
    2 -> FontFamily.SansSerif
    3 -> FontFamily.Serif
    4 -> FontFamily.Cursive
    5 -> FontFamily(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL))
    else -> Vx.font
}

/** The home clock. Also used as the live preview in Settings. */
@Composable
fun ClockHeader(fill: Boolean = true, onTv: () -> Unit) {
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
    fun format(pattern: String) = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(now))
    val time = format(if (LP.h24) "HH:mm" else "h:mm")
    val ampm = if (LP.h24) "" else format("a").uppercase()
    val colon = !LP.anim || (now / 1000) % 2 == 0L
    val color = clockColor()
    val scale = LP.clockScale / 100f
    val family = clockFamily()
    val weight = FontWeight(LP.clockWeight * 100)
    val align = when (LP.clockAlign) { 1 -> Alignment.CenterHorizontally; 2 -> Alignment.End; else -> Alignment.Start }
    fun openClock() = open(ctx, Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS))

    @Composable
    fun text(value: String, size: Int, bold: FontWeight = weight) = Text(
        value, maxLines = 1, softWrap = false,
        style = TextStyle(
            color = color, fontSize = (size * scale).sp, lineHeight = (size * scale * 1.1f).sp, fontFamily = family,
            fontWeight = bold, letterSpacing = LP.clockSpacing.sp,
            shadow = when (LP.clockEffect) {
                1 -> Shadow(Color.Black.copy(alpha = .7f), Offset(3f, 5f), 10f)
                2 -> Shadow(accent, Offset.Zero, 34f)
                else -> null
            },
        ).let { if (LP.clockEffect == 3) it.copy(brush = Brush.verticalGradient(listOf(color, accent))) else it },
    )

    @Composable
    fun dateLine() {
        if (LP.clockDate || LP.clockBattery) Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (LP.clockDate) Mono(format(DATE_FORMATS[LP.dateFormat]).uppercase(), Vx.Dim, 11, 1.5f, maxLines = 1)
            if (LP.clockDate && LP.clockBattery && battery >= 0) Mono("  ·  ", Vx.Dim, 11)
            if (LP.clockBattery && battery >= 0) Mono("$battery%", if (battery <= 15) accent else Vx.Dim, 11, 1f)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.clickable(onClick = onTv).padding(2.dp)) { Mono("TV", accent, 11, 2f) }
        }
    }

    val backdrop = RoundedCornerShape(Vx.corner.dp)
    Column(Modifier.then(if (fill) Modifier.fillMaxWidth() else Modifier).padding(horizontal = 12.dp, vertical = 4.dp), horizontalAlignment = align) {
        Column(
            Modifier.then(
                when (LP.clockBackdrop) {
                    1 -> Modifier.clip(backdrop).background(Vx.Panel.copy(alpha = .75f))
                    2 -> Modifier.border(1.5.dp, color.copy(alpha = .6f), backdrop)
                    else -> Modifier
                }
            ).padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalAlignment = align,
        ) {
            if (LP.datePlace == 1) dateLine()
            Box(Modifier.clickable { openClock() }) {
                when (LP.clockStyle) {
                    0 -> Row(verticalAlignment = Alignment.Bottom) {
                        DotText(time, 7.dp * scale, color, accent, colon)
                        if (ampm.isNotEmpty()) { Spacer(Modifier.width(8.dp)); Mono(ampm, Vx.Dim, 12, 2f) }
                    }
                    1 -> text("$time $ampm".trim(), 52)
                    2 -> text("$time $ampm".trim(), 22)
                    4 -> Column(horizontalAlignment = align) {
                        text(time.substringBefore(':').padStart(2, '0'), 64)
                        text(time.substringAfter(':'), 64, FontWeight.Light)
                    }
                    5 -> AnalogClock(now, 120.dp * scale, color, accent)
                    6 -> text(time, 72, FontWeight.Thin)
                    7 -> Column(horizontalAlignment = align) {
                        val c = java.util.Calendar.getInstance().apply { timeInMillis = now }
                        val (hour, minute) = timeInWords(c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE))
                        text(hour, 40, FontWeight.Bold)
                        text(minute, 30, FontWeight.Light)
                    }
                    8 -> SegmentText(time, 62.dp * scale, color, accent)
                    9 -> Column(horizontalAlignment = align) {
                        text(time, 34, FontWeight.Light)
                        Box(Modifier.width((40 * scale).dp).height(3.dp).background(accent))
                    }
                    10 -> Box(Modifier.size(150.dp * scale), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val stroke = Stroke(5.dp.toPx() * scale, cap = StrokeCap.Round)
                            val inset = stroke.width
                            val box = Size(size.width - inset * 2, size.height - inset * 2)
                            drawArc(color.copy(alpha = .15f), 0f, 360f, false, Offset(inset, inset), box, style = stroke)
                            drawArc(accent, -90f, ((now / 1000) % 60) * 6f, false, Offset(inset, inset), box, style = stroke)
                        }
                        text(time, 34)
                    }
                }
            }
            if (LP.datePlace == 0) dateLine()
        }
    }
}

/** Seven-segment digits drawn as slanted bars. */
@Composable
private fun SegmentText(value: String, height: Dp, color: Color, accent: Color) {
    // segments: top, upper right, lower right, bottom, lower left, upper left, middle
    val digits = listOf("1111110", "0110000", "1101101", "1111001", "0110011", "1011011", "1011111", "1110000", "1111111", "1111011")
    Canvas(Modifier.size(height * (value.length * .52f), height)) {
        val h = size.height
        val w = h * .4f
        val t = h * .075f
        var x = h * .08f
        for (ch in value) {
            if (ch == ':') {
                drawCircle(accent, t * .7f, Offset(x + t, h * .33f)); drawCircle(accent, t * .7f, Offset(x + t, h * .67f))
                x += t * 4
                continue
            }
            val on = digits.getOrNull(ch - '0') ?: continue
            fun p(dx: Float, dy: Float) = Offset(x + dx + (h - dy) * .08f - h * .08f, dy)
            val s = listOf(
                p(0f, t) to p(w, t), p(w, t) to p(w, h / 2), p(w, h / 2) to p(w, h - t), p(0f, h - t) to p(w, h - t),
                p(0f, h / 2) to p(0f, h - t), p(0f, t) to p(0f, h / 2), p(0f, h / 2) to p(w, h / 2),
            )
            s.forEachIndexed { i, (a, b) ->
                drawLine(if (on[i] == '1') color else color.copy(alpha = .08f), a, b, t, StrokeCap.Round)
            }
            x += w + t * 2.6f
        }
    }
}

@Composable
private fun AnalogClock(now: Long, size: Dp, color: Color, accent: Color) {
    val c = java.util.Calendar.getInstance().apply { timeInMillis = now }
    val minute = c.get(java.util.Calendar.MINUTE)
    val hour = c.get(java.util.Calendar.HOUR) + minute / 60f
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2
        val center = Offset(r, r)
        fun point(turns: Float, length: Float): Offset {
            val a = turns * 2 * Math.PI - Math.PI / 2
            return Offset(r + (kotlin.math.cos(a) * r * length).toFloat(), r + (kotlin.math.sin(a) * r * length).toFloat())
        }
        repeat(12) { drawCircle(Vx.Dim, r * if (it % 3 == 0) .035f else .018f, point(it / 12f, .9f)) }
        drawLine(color, center, point(hour / 12f, .5f), r * .07f, StrokeCap.Round)
        drawLine(color, center, point(minute / 60f, .75f), r * .045f, StrokeCap.Round)
        drawCircle(accent, r * .06f, center)
    }
}
