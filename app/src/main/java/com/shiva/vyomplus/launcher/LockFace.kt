package com.shiva.vyomplus.launcher

/* One drawing of the lock screen, used on the phone, in Settings and in the editor. */

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * Centres the content on a point given as fractions of the parent. Anything too big is shrunk to fit and
 * kept below the status row, so a large clock is never cut off.
 */
private fun Modifier.at(x: Float, y: Float) = layout { measurable, constraints ->
    val placed = measurable.measure(Constraints())
    val width = constraints.maxWidth
    val height = constraints.maxHeight
    val top = height * .065f
    val fit = minOf(1f, width * .94f / placed.width.coerceAtLeast(1), (height - top) / placed.height.coerceAtLeast(1))
    val halfW = placed.width * fit / 2f
    val halfH = placed.height * fit / 2f
    val cx = (x * width).coerceIn(halfW, (width - halfW).coerceAtLeast(halfW))
    val cy = (y * height).coerceIn(top + halfH, (height - halfH).coerceAtLeast(top + halfH))
    layout(width, height) {
        // Scaling happens around the centre of the unscaled content, so that is what is positioned.
        placed.placeWithLayer((cx - placed.width / 2f).toInt(), (cy - placed.height / 2f).toInt()) { scaleX = fit; scaleY = fit }
    }
}

/**
 * @param selected item outlined in the editor
 * @param onBounds where each item ended up, so the editor can tell what a finger is on
 */
@Composable
fun LockFace(
    config: LockConfig, back: ImageBitmap, front: ImageBitmap?,
    torchOn: Boolean = false, preview: Boolean = false, selected: Int? = null,
    onBounds: ((Int, Rect) -> Unit)? = null, onShortcut: (String) -> Unit = {},
    live: @Composable BoxScope.() -> Unit = {},
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    BoxWithConstraints(Modifier.fillMaxSize().clip(androidx.compose.ui.graphics.RectangleShape).background(Color.Black)) {
        val width = maxWidth
        val picture = Modifier.fillMaxSize().graphicsLayer {
            scaleX = config.zoom; scaleY = config.zoom
            translationX = config.panX * size.width; translationY = config.panY * size.height
        }
        @Composable
        fun item(it: LockItem) = key(it.id) {
            Box(
                Modifier.at(it.x, it.y)
                    .then(if (onBounds != null) Modifier.onGloballyPositioned { c -> onBounds(it.id, c.boundsInParent()) } else Modifier)
                    .then(if (selected == it.id) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(10.dp)) else Modifier)
                    .padding(4.dp),
            ) { Piece(it, Date(now), width * it.scale, width, torchOn, preview, onShortcut) }
        }
        Image(back, null, picture, contentScale = ContentScale.Crop)
        config.items.filter { it.behind }.forEach { item(it) }
        // The foreground is drawn over those items: that is the depth effect.
        if (front != null) Image(front, null, picture, contentScale = ContentScale.Crop)
        if (config.dim > 0) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = config.dim / 100f)))
        config.items.filter { !it.behind }.forEach { item(it) }
        if (LockStore.option(LocalContext.current, "header", 1) == 1) LockHeader(Modifier.align(Alignment.TopCenter).padding(top = maxHeight * .012f))
        live()
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                for (i in 0..4) Box(Modifier.size(if (i == 2) 7.dp else 4.dp).clip(CircleShape).background(if (i == 2) LP.accentColor else Color.White.copy(alpha = .7f)))
            }
        }
    }
}

@Composable
private fun fontOf(size: Dp) = with(LocalDensity.current) { size.toSp() }

@Composable
private fun Piece(item: LockItem, time: Date, unit: Dp, screen: Dp, torchOn: Boolean, preview: Boolean, onShortcut: (String) -> Unit) {
    val ctx = LocalContext.current
    val ink = if (item.color == 0) Color.White else Color(item.color)
    val shadow = TextStyle(shadow = Shadow(Color(0x80000000), Offset(0f, 2f), 8f))
    fun format(pattern: String) = SimpleDateFormat(pattern, Locale.getDefault()).format(time)
    when (item.type) {
        "clock" -> ClockFace(item.style, time, unit, ink, item.font)
        "date" -> Text(
            format(listOf("EEEE, d MMMM", "EEE d MMM", "d MMMM yyyy", "EEEE", "dd / MM").getOrElse(item.style) { "EEEE, d MMMM" }),
            color = ink, fontSize = fontOf(unit * .048f), fontWeight = FontWeight.Medium, style = shadow,
        )
        "battery" -> {
            val level = remember(time.time / 30000) { batteryPct(ctx) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(unit * .09f, unit * .045f)) {
                    drawRoundRect(ink, size = Size(size.width * .9f, size.height), cornerRadius = CornerRadius(size.height * .25f), style = Stroke(size.height * .1f))
                    drawRect(ink, Offset(size.width * .93f, size.height * .3f), Size(size.width * .07f, size.height * .4f))
                    drawRect(ink, Offset(size.height * .18f, size.height * .18f), Size((size.width * .9f - size.height * .36f) * level.coerceIn(0, 100) / 100f, size.height * .64f))
                }
                Spacer(Modifier.width(unit * .015f))
                Text("$level%", color = ink, fontSize = fontOf(unit * .045f), style = shadow)
            }
        }
        "shortcut" -> Shortcut(item.value, unit * .14f, ink, torchOn, preview, onShortcut)
        else -> Text(
            item.value.ifBlank { "Your text" }, Modifier.widthIn(max = screen * .9f), color = ink, fontSize = fontOf(unit * .05f),
            fontFamily = listOf(FontFamily.SansSerif, FontFamily.Serif, FontFamily.Cursive, FontFamily.Monospace).getOrElse(item.style) { FontFamily.SansSerif },
            textAlign = TextAlign.Center, style = shadow,
        )
    }
}

val LOCK_FONTS = listOf(
    "Style's own" to "sans-serif", "Sans" to "sans-serif", "Light" to "sans-serif-light", "Condensed" to "sans-serif-condensed",
    "Black" to "sans-serif-black", "Serif" to "serif", "Mono" to "monospace", "Script" to "cursive", "Casual" to "casual", "Small caps" to "sans-serif-smallcaps",
)

private val HOUR_WORDS = listOf("twelve", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven")
private val ONES = listOf("", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen")
private val TENS = listOf("", "", "twenty", "thirty", "forty", "fifty")
private fun minuteWords(m: Int) = when {
    m == 0 -> "o'clock"
    m < 10 -> "oh ${ONES[m]}"
    m < 20 -> ONES[m]
    else -> "${TENS[m / 10]} ${ONES[m % 10]}".trim()
}

@Composable
private fun ClockFace(style: Int, time: Date, unit: Dp, ink: Color, chosen: Int) {
    fun format(pattern: String) = SimpleDateFormat(pattern, Locale.getDefault()).format(time)
    val hours = format(if (LP.h24) "HH" else "h")
    val two = format(if (LP.h24) "HH" else "hh")
    val minutes = format("mm")
    val line = "$hours:$minutes"
    val accent = LP.accentColor
    val condensed = FontFamily(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD))

    // A chosen font replaces the style's own.
    val own = if (chosen == 0) null else FontFamily(android.graphics.Typeface.create(LOCK_FONTS[chosen.coerceIn(0, LOCK_FONTS.lastIndex)].second, android.graphics.Typeface.NORMAL))

    @Composable
    fun digits(text: String, size: Float, weight: FontWeight, family: FontFamily = FontFamily.SansSerif, color: Color = ink, modifier: Modifier = Modifier, look: TextStyle = TextStyle.Default) {
        val font = fontOf(unit * size)
        Text(text, modifier, style = look.copy(color = if (look.brush == null) color else Color.Unspecified), fontSize = font, lineHeight = font, fontWeight = weight, fontFamily = own ?: family, maxLines = 1, softWrap = false)
    }

    when (style) {
        0 -> digits(line, .29f, FontWeight.Thin)
        1 -> Box(Modifier.height(unit * .46f), contentAlignment = Alignment.TopCenter) {
            digits(line, .27f, FontWeight.Bold, condensed, modifier = Modifier.graphicsLayer { scaleY = 1.55f; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 0f) })
        }
        2 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            digits(two, .28f, FontWeight.Black); digits(minutes, .28f, FontWeight.Light)
        }
        3 -> digits(line, .28f, FontWeight.Normal, FontFamily.Serif)
        4 -> DotDigits(line, unit * .03f, ink, 0)
        5 -> digits(line, .28f, FontWeight.Black)
        6 -> digits(line, .29f, FontWeight.Bold, look = TextStyle(drawStyle = Stroke(width = with(LocalDensity.current) { (unit * .006f).toPx() })))
        7 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            DotDigits(two, unit * .042f, ink, 0); Spacer(Modifier.height(unit * .035f)); DotDigits(minutes, unit * .042f, accent, 0)
        }
        8 -> DotDigits(line, unit * .03f, ink, 1)
        9 -> DotDigits(line, unit * .03f, ink, 2)
        10 -> digits(line, .29f, FontWeight.Light, look = TextStyle(shadow = Shadow(ink, Offset.Zero, 40f)), color = Color.White)
        11 -> digits(line, .29f, FontWeight.Black, look = TextStyle(brush = Brush.verticalGradient(listOf(Color.White, if (ink == Color.White) accent else ink))))
        12 -> Row { digits(two, .29f, FontWeight.Black); digits(minutes, .29f, FontWeight.Thin, color = if (ink == Color.White) accent else ink) }
        13 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            "$two$minutes".forEach { digits(it.toString(), .17f, FontWeight.Thin) }
        }
        14 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val calendar = Calendar.getInstance().apply { this.time = time }
            digits(HOUR_WORDS[calendar.get(Calendar.HOUR)], .12f, FontWeight.Black)
            digits(minuteWords(calendar.get(Calendar.MINUTE)), .09f, FontWeight.Light)
        }
        15, 16 -> Analog(time, unit * .55f, ink, accent, dots = style == 16)
        17 -> Row(horizontalArrangement = Arrangement.spacedBy(unit * .03f)) {
            listOf(two, minutes).forEach {
                Box(Modifier.clip(RoundedCornerShape(unit * .05f)).background(Color(0xD9141418)).padding(horizontal = unit * .035f, vertical = unit * .02f), contentAlignment = Alignment.Center) {
                    digits(it, .22f, FontWeight.Bold, condensed)
                    Box(Modifier.matchParentSize().wrapContentHeight().height(2.dp).background(Color(0xB3000000)))
                }
            }
        }
        18 -> Segments(line, unit * .2f, ink)
        20 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            digits(two, .46f, FontWeight.Black); digits(minutes, .46f, FontWeight.Black, color = if (ink == Color.White) accent else ink)
        }
        21 -> Row(verticalAlignment = Alignment.CenterVertically) {
            digits(two, .3f, FontWeight.Bold)
            Spacer(Modifier.width(unit * .03f))
            Column { digits(minutes, .12f, FontWeight.Medium); Text(format("EEE d MMM"), color = ink, fontSize = fontOf(unit * .045f)) }
        }
        22 -> Box(Modifier.size(unit * .62f), contentAlignment = Alignment.Center) {
            val seconds = Calendar.getInstance().apply { this.time = time }.get(Calendar.SECOND)
            Canvas(Modifier.matchParentSize()) {
                drawArc(ink.copy(alpha = .2f), 0f, 360f, false, style = Stroke(size.width * .025f))
                drawArc(accent, -90f, seconds * 6f, false, style = Stroke(size.width * .025f, cap = StrokeCap.Round))
            }
            digits(line, .17f, FontWeight.Light)
        }
        23 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            digits(line, .25f, FontWeight.Light)
            Box(Modifier.padding(top = unit * .02f).width(unit * .3f).height(unit * .012f).clip(CircleShape).background(accent))
        }
        24 -> Row(horizontalArrangement = Arrangement.spacedBy(unit * .04f), verticalAlignment = Alignment.CenterVertically) {
            digits(two, .3f, FontWeight.Black)
            Box(Modifier.width(unit * .008f).height(unit * .24f).background(accent))
            digits(minutes, .3f, FontWeight.Thin)
        }
        25 -> Box(contentAlignment = Alignment.Center) {
            for (i in 3 downTo 1) digits(line, .28f, FontWeight.Black, color = accent.copy(alpha = .22f * (4 - i)), modifier = Modifier.graphicsLayer { translationY = -i * size.height * .09f })
            digits(line, .28f, FontWeight.Black)
        }
        else -> Box(Modifier.clip(CircleShape).background(Color(0x66000000)).border(1.dp, ink.copy(alpha = .5f), CircleShape).padding(horizontal = unit * .07f, vertical = unit * .025f)) {
            digits(line, .17f, FontWeight.Medium)
        }
    }
}

/** Dot-matrix digits drawn as round dots, squares or rings. */
@Composable
private fun DotDigits(text: String, pitch: Dp, color: Color, shape: Int) {
    val columns = text.sumOf { (DOT_FONT[it]?.get(0)?.length ?: 0) + 1 } - 1
    Canvas(Modifier.size(pitch * columns, pitch * 7)) {
        val p = pitch.toPx()
        var x = 0
        for (ch in text) {
            val glyph = DOT_FONT[ch] ?: continue
            for (r in 0 until 7) for (c in 0 until glyph[0].length) {
                if (glyph[r][c] != '1') continue
                val centre = Offset((x + c + .5f) * p, (r + .5f) * p)
                when (shape) {
                    1 -> drawRect(color, centre - Offset(p * .36f, p * .36f), Size(p * .72f, p * .72f))
                    2 -> drawCircle(color, p * .33f, centre, style = Stroke(p * .14f))
                    else -> drawCircle(color, p * .4f, centre)
                }
            }
            x += glyph[0].length + 1
        }
    }
}

@Composable
private fun Analog(time: Date, size: Dp, ink: Color, accent: Color, dots: Boolean) {
    val calendar = Calendar.getInstance().apply { this.time = time }
    val minute = calendar.get(Calendar.MINUTE)
    val hour = calendar.get(Calendar.HOUR) + minute / 60f
    Canvas(Modifier.size(size)) {
        val r = this.size.width / 2
        fun point(turn: Float, length: Float) = Offset(
            r + length * r * cos((turn * 2 * Math.PI - Math.PI / 2).toFloat()),
            r + length * r * sin((turn * 2 * Math.PI - Math.PI / 2).toFloat()),
        )
        for (i in 0 until if (dots) 60 else 12) {
            val turn = i / if (dots) 60f else 12f
            if (dots) drawCircle(ink, r * if (i % 5 == 0) .035f else .014f, point(turn, .93f))
            else drawLine(ink, point(turn, .84f), point(turn, .96f), r * .025f, StrokeCap.Round)
        }
        drawLine(ink, center, point(hour / 12f, .48f), r * .07f, StrokeCap.Round)
        drawLine(ink, center, point(minute / 60f, .72f), r * .04f, StrokeCap.Round)
        drawCircle(accent, r * .07f, center)
    }
}

/** Seven-segment digits, like an instrument panel. */
@Composable
private fun Segments(text: String, height: Dp, ink: Color) {
    val lit = listOf("abcdef", "bc", "abged", "abgcd", "fgbc", "afgcd", "afgedc", "abc", "abcdefg", "abcdfg")
    Row(horizontalArrangement = Arrangement.spacedBy(height * .14f)) {
        text.forEach { ch ->
            Canvas(Modifier.size(if (ch == ':') height * .12f else height * .52f, height)) {
                val w = size.width
                val h = size.height
                val s = h * .085f
                if (ch == ':') { drawCircle(ink, w / 2, Offset(w / 2, h * .32f)); drawCircle(ink, w / 2, Offset(w / 2, h * .68f)) }
                else {
                    fun seg(on: Boolean, a: Offset, b: Offset) = drawLine(if (on) ink else ink.copy(alpha = .12f), a, b, s, StrokeCap.Round)
                    val on = lit[ch.digitToInt()]
                    val top = s / 2; val mid = h / 2; val bottom = h - s / 2; val left = s / 2; val right = w - s / 2
                    seg('a' in on, Offset(left + s, top), Offset(right - s, top))
                    seg('g' in on, Offset(left + s, mid), Offset(right - s, mid))
                    seg('d' in on, Offset(left + s, bottom), Offset(right - s, bottom))
                    seg('f' in on, Offset(left, top + s), Offset(left, mid - s))
                    seg('b' in on, Offset(right, top + s), Offset(right, mid - s))
                    seg('e' in on, Offset(left, mid + s), Offset(left, bottom - s))
                    seg('c' in on, Offset(right, mid + s), Offset(right, bottom - s))
                }
            }
        }
    }
}

private val TILES = mapOf(
    "torch" to (Color(0xFFFFD24A) to Color(0xFFFF8A00)), "camera" to (Color(0xFFB06CFF) to Color(0xFF5B3DF5)),
    "wifi" to (Color(0xFF4FC3FF) to Color(0xFF1971F0)), "bluetooth" to (Color(0xFF7C8CFF) to Color(0xFF3346C8)),
    "alarm" to (Color(0xFFFF8A65) to Color(0xFFE53965)), "phone" to (Color(0xFF5EE27A) to Color(0xFF0FA958)),
    "settings" to (Color(0xFF9AA5B1) to Color(0xFF4A5563)),
)

@Composable
private fun Shortcut(key: String, size: Dp, tint: Color, torchOn: Boolean, preview: Boolean, onShortcut: (String) -> Unit) {
    val ctx = LocalContext.current
    val on = key == "torch" && torchOn
    val look = LockStore.option(ctx, "shortcutLook", 0)
    val accent = LP.accentColor
    val shape = if (look == 1) CircleShape else RoundedCornerShape(size * .34f)
    val colours = TILES[key]
    // The colourful look: a lit gradient per action, turning white while the torch is on.
    val glossy = look == 0 && colours != null
    val fill = when {
        glossy && on -> Brush.verticalGradient(listOf(Color.White, Color(0xFFFFF3D0)))
        glossy -> Brush.verticalGradient(listOf(colours!!.first, colours.second))
        on -> androidx.compose.ui.graphics.SolidColor(accent)
        look == 3 || (look == 0 && colours == null) -> androidx.compose.ui.graphics.SolidColor(Color.Transparent)
        else -> androidx.compose.ui.graphics.SolidColor(Color(0xCC0B0B0C))
    }
    Box(
        Modifier.size(size).clip(shape).background(fill)
            .then(if (glossy) Modifier.border(1.dp, Color.White.copy(alpha = .3f), shape) else Modifier)
            .drawBehind {
                val r = this.size.minDimension / 2
                // Dot ring: the Vyom+ orbit drawn around the glyph.
                if (look == 1) for (i in 0 until 24) {
                    val turn = i / 24f * 2f * Math.PI.toFloat()
                    drawCircle(if (i % 6 == 0) accent else Color.White.copy(alpha = .55f), r * .035f, center + Offset(cos(turn), sin(turn)) * (r * .9f))
                }
            }
            .then(if (preview) Modifier else Modifier.clickable { onShortcut(key) }),
        contentAlignment = Alignment.Center,
    ) {
        val ink = when {
            glossy && on -> Color(0xFFFF8A00)
            glossy -> Color.White
            on -> Color.Black
            else -> tint
        }
        if (colours != null) LockIcon(key, ink, size * .5f)
        else {
            val icon = remember(key) {
                try {
                    val drawable = ctx.packageManager.getApplicationIcon(key)
                    val bitmap = android.graphics.Bitmap.createBitmap(144, 144, android.graphics.Bitmap.Config.ARGB_8888)
                    drawable.setBounds(0, 0, 144, 144); drawable.draw(android.graphics.Canvas(bitmap)); bitmap.asImageBitmap()
                } catch (e: Exception) { null }
            }
            // An app keeps its own icon, filling the tile.
            if (icon != null) Image(icon, null, Modifier.size(if (look == 0) size else size * .66f).clip(if (look == 0) shape else CircleShape))
            else VIcon("apps", ink, size * .45f)
        }
    }
}
