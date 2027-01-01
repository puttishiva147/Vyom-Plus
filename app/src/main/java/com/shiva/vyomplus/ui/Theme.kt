package com.shiva.vyomplus.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Same palette and monospace type as the VYOM TV launcher (ui/Theme.kt there). */
object Vx {
    /** 0 graphite, 1 black, 2 light. Every colour below follows it, so all screens switch together. */
    var mode by mutableIntStateOf(0)
    var fontStyle by mutableIntStateOf(0) // 0 mono, 1 sans, 2 serif, 3 condensed, 4 casual, 5 script, 6 own file
    var customFont by mutableStateOf<FontFamily?>(null)
    /** Custom colours; Unspecified keeps the theme's own. */
    var customBg by mutableStateOf(Color.Unspecified)
    var customPanel by mutableStateOf(Color.Unspecified)
    var customText by mutableStateOf(Color.Unspecified)
    var accent by mutableStateOf(Color(0xFFD27661))
    var corner by mutableIntStateOf(18)

    private fun pick(graphite: Long, black: Long, light: Long) = Color(when (mode) { 1 -> black; 2 -> light; else -> graphite })
    private fun or(custom: Color, fallback: Color) = if (custom != Color.Unspecified) custom else fallback

    val Graphite get() = or(customBg, pick(0xFF0B0B0C, 0xFF000000, 0xFFF4F3F0))
    val Panel get() = or(customPanel, pick(0xFF111113, 0xFF0A0A0B, 0xFFFFFFFF))
    val Ivory get() = or(customText, pick(0xFFEDEDEA, 0xFFEDEDEA, 0xFF17171A))
    // Borders, secondary text and chips are mixed from the surface and text so custom palettes stay legible.
    val Edge get() = lerp(Panel, Ivory, .13f)
    val Dim get() = lerp(Panel, Ivory, .55f)
    val Ghost get() = lerp(Panel, Ivory, .07f)
    val Ember get() = accent
    val font: FontFamily get() = when (fontStyle) {
        1 -> FontFamily.SansSerif; 2 -> FontFamily.Serif; 3 -> condensed; 4 -> casual; 5 -> FontFamily.Cursive
        6 -> customFont ?: FontFamily.Monospace
        else -> FontFamily.Monospace
    }
    private val condensed by lazy { FontFamily(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL)) }
    private val casual by lazy { FontFamily(android.graphics.Typeface.create("casual", android.graphics.Typeface.NORMAL)) }

    /** Uses a font file the person chose. False if the file is not a font. */
    fun loadFont(file: java.io.File): Boolean {
        val face = try { if (file.exists()) android.graphics.Typeface.Builder(file).build() else null } catch (e: Exception) { null }
        customFont = face?.let { FontFamily(it) }
        return face != null
    }
}


@Composable
fun VyomPlusTheme(content: @Composable () -> Unit) {
    // Read here so that the panels over other apps change the moment a setting does.
    val lp = com.shiva.vyomplus.launcher.LP
    fun custom(argb: Int) = if (argb == 0) Color.Unspecified else Color(argb)
    Vx.mode = lp.themeMode; Vx.fontStyle = lp.fontStyle
    Vx.customBg = custom(lp.cBg); Vx.customPanel = custom(lp.cPanel); Vx.customText = custom(lp.cText)
    Vx.accent = lp.accentColor; Vx.corner = lp.corner
    MaterialTheme(
        colorScheme = darkColorScheme(
            surfaceVariant = Vx.Ghost, onSurfaceVariant = Vx.Ivory, surfaceContainerHigh = Vx.Panel,
            primary = Vx.Ember, onPrimary = Vx.Graphite,
            background = Vx.Graphite, onBackground = Vx.Ivory,
            surface = Vx.Panel, onSurface = Vx.Ivory, outline = Vx.Edge,
        ),
        typography = Typography(
            bodyLarge = TextStyle(fontFamily = Vx.font, fontSize = 14.sp, color = Vx.Ivory),
            bodyMedium = TextStyle(fontFamily = Vx.font, fontSize = 13.sp, color = Vx.Ivory),
            labelLarge = TextStyle(fontFamily = Vx.font, fontSize = 12.sp, letterSpacing = 1.5.sp),
        ),
        // Every clickable in the app answers with the same spring.
        content = { androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.LocalIndication provides PressIndication, com.shiva.vyomplus.launcher.LocalAccent provides lp.accentColor) { content() } },
    )
}

@Composable
fun Mono(text: String, color: Color = Vx.Ivory, size: Int = 13, spacing: Float = 0f, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
    Text(text, color = color, fontSize = size.sp, fontFamily = Vx.font, letterSpacing = spacing.sp, modifier = modifier, maxLines = maxLines, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
}

@Composable
fun VxButton(label: String, modifier: Modifier = Modifier, accent: Boolean = false, active: Boolean = false, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape((Vx.corner * .75f).dp)
    Box(
        modifier
            .clip(shape)
            .background(androidx.compose.animation.animateColorAsState(if (accent) Vx.Ember else if (active) Vx.Ghost else Vx.Panel, label = "button").value)
            .border(1.dp, if (active) Vx.Ember else Vx.Edge, shape)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Mono(label, if (accent) onColor(Vx.Ember) else Vx.Ivory, 12, 1.5f)
    }
}

@Composable
fun VxCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(Vx.corner.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(Vx.Panel).border(1.dp, Vx.Edge, shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

fun onColor(fill: Color) = if (fill.luminance() > .4f) Color(0xFF111113) else Color.White

/** The Vyom+ mark: dot-matrix V in Ivory with an Ember plus on the same grid (matches the app icon). */
@Composable
fun DotLogo(size: Int = 28) {
    Canvas(Modifier.size(size.dp)) {
        val pitch = this.size.width / 7f
        val yOff = (this.size.height - 6f * pitch) / 2f
        fun at(c: Int, r: Int) = Offset(pitch * (c + 0.5f), yOff + pitch * (r + 0.5f))
        for (r in 0 until 4) {
            drawCircle(Vx.Ivory, pitch * 0.36f, at(r, r))
            drawCircle(Vx.Ivory, pitch * 0.36f, at(6 - r, r))
        }
        for ((c, r) in listOf(5 to 4, 4 to 4, 6 to 4, 5 to 3, 5 to 5)) {
            drawCircle(Vx.Ember, pitch * 0.36f, at(c, r))
        }
    }
}
