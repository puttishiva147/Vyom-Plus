package com.shiva.vyomplus.launcher

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiva.vyomplus.ui.DotLogo
import com.shiva.vyomplus.ui.Mono
import com.shiva.vyomplus.ui.Motion
import com.shiva.vyomplus.ui.Vx

/** Who made this. The signature writes itself each time the page opens, and again on a tap. */
@Composable
fun AboutPage() {
    val ctx = LocalContext.current
    val accent = LocalAccent.current
    val version = remember { try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty() } catch (e: Exception) { "" } }
    var replay by remember { mutableIntStateOf(0) }
    val written = remember { Animatable(0f) }
    val flourish = remember { Animatable(0f) }
    LaunchedEffect(replay) {
        written.snapTo(if (Motion.on) 0f else 1f); flourish.snapTo(if (Motion.on) 0f else 1f)
        written.animateTo(1f, tween(1400, 250, FastOutSlowInEasing))
        flourish.animateTo(1f, tween(600, easing = FastOutSlowInEasing))
    }
    val shape = RoundedCornerShape(Vx.corner.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Vx.Panel).border(1.dp, Vx.Edge, shape).padding(horizontal = 20.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        DotLogo(64)
        Spacer(Modifier.height(10.dp))
        Mono("VYOM+", Vx.Ivory, 30, 8f)
        Mono("Designed with freedom. Built with identity.", Vx.Dim, 10, .5f)
        Spacer(Modifier.height(28.dp))
        Mono("CREATED BY", Vx.Dim, 9, 4f)
        Column(Modifier.clickable { replay++ }.padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "Shiva", color = Vx.Ivory, fontSize = 84.sp, fontFamily = FontFamily.Cursive, textAlign = TextAlign.Center,
                // Room on both sides, so the slanted strokes are never cut.
                modifier = Modifier.drawWithContent { clipRect(right = size.width * written.value) { this@drawWithContent.drawContent() } }
                    .padding(horizontal = 18.dp),
            )
            Canvas(Modifier.fillMaxWidth(.62f).height(20.dp)) {
                val line = Path().apply {
                    moveTo(0f, size.height * .7f)
                    cubicTo(size.width * .3f, size.height * .1f, size.width * .65f, size.height, size.width, size.height * .2f)
                }
                val part = Path()
                val measure = PathMeasure().apply { setPath(line, false) }
                measure.getSegment(0f, measure.length * flourish.value, part, true)
                if (flourish.value > 0f) drawPath(part, accent, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                if (flourish.value >= 1f) drawCircle(accent, 3.dp.toPx(), Offset(size.width + 7.dp.toPx(), size.height * .1f))
            }
        }
        Spacer(Modifier.height(30.dp))
        Mono("A Product of", Vx.Dim, 9, 1f)
        Mono("SHIVA TECHNOLOGIES GROUP (STG)", Vx.Ivory, 10, 1.5f)
        if (version.isNotEmpty()) Mono("Version $version", Vx.Dim, 9)
    }
}
