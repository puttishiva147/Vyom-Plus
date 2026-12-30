package com.shiva.vyomplus.ui

import android.app.ActivityOptions
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Indication
import androidx.compose.foundation.IndicationInstance
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.shiva.vyomplus.launcher.LP
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

/**
 * The Vyom+ motion language. Every screen takes its movement from here.
 * Each kind of interaction has its own spring: pages glide, panels grow from the finger,
 * controls snap, and only things that were thrown or dropped bounce.
 */
object Motion {
    val on get() = LP.anim
    private val style get() = LP.motionStyle // 0 calm, 1 alive, 2 playful
    private fun damping(calm: Float, alive: Float, playful: Float) = when (style) { 0 -> calm; 2 -> playful; else -> alive }
    private fun <T> off(threshold: T? = null): FiniteAnimationSpec<T> = androidx.compose.animation.core.snap()

    /** Moving between pages: quick, no wobble. */
    fun <T> page(threshold: T? = null): FiniteAnimationSpec<T> =
        if (!on) off() else spring(damping(1f, .9f, .78f), 380f, threshold)
    /** Panels and sheets arriving. */
    fun <T> panel(threshold: T? = null): FiniteAnimationSpec<T> =
        if (!on) off() else spring(damping(1f, .82f, .68f), 420f, threshold)
    /** Leaving is always quicker than arriving and never bounces. */
    fun <T> leave(threshold: T? = null): FiniteAnimationSpec<T> =
        if (!on) off() else spring(1f, 900f, threshold)
    /** Small controls: switches, dots, chips. */
    fun <T> control(threshold: T? = null): FiniteAnimationSpec<T> =
        if (!on) off() else spring(damping(.9f, .68f, .5f), Spring.StiffnessMedium, threshold)
    /** Something dropped or thrown settling into place. */
    fun <T> settle(threshold: T? = null): FiniteAnimationSpec<T> =
        if (!on) off() else spring(damping(.85f, .6f, .45f), 300f, threshold)
    var drops by androidx.compose.runtime.mutableIntStateOf(0)
        private set
    var droppedAt = 0L
        private set
    fun drop() { droppedAt = SystemClock.uptimeMillis(); drops++ }
    fun falls() = on && style > 0
    fun rebound() = if (style == 2) .28f else .14f
    fun pressDepth() = when (style) { 0 -> .04f; 2 -> .11f; else -> .07f }

    // ---- where the last touch landed, so screens and apps can grow out of it
    private var view = WeakReference<View>(null)
    private var x = 0f
    private var y = 0f
    private var touchedAt = 0L

    fun touched(v: View, px: Float, py: Float) { view = WeakReference(v); x = px; y = py; touchedAt = SystemClock.uptimeMillis() }

    private fun recent() = SystemClock.uptimeMillis() - touchedAt < 3000

    fun origin(): TransformOrigin {
        val v = view.get()
        return if (v == null || v.width == 0 || v.height == 0 || !recent()) TransformOrigin.Center
        else TransformOrigin((x / v.width).coerceIn(0f, 1f), (y / v.height).coerceIn(0f, 1f))
    }

    /** Makes Android open an app by expanding it from the touched spot. Null leaves the system animation. */
    fun launchOptions(): Bundle? {
        val v = view.get() ?: return null
        if (!on || !v.isAttachedToWindow || !recent()) return null
        val size = (48 * v.resources.displayMetrics.density).toInt()
        return ActivityOptions.makeClipRevealAnimation(v, (x - size / 2).toInt().coerceAtLeast(0), (y - size / 2).toInt().coerceAtLeast(0), size, size).toBundle()
    }

    private val slide get() = IntOffset.VisibilityThreshold

    fun fromLeft(): EnterTransition = slideInHorizontally(androidx.compose.animation.core.spring(1f, 600f, slide)) { -it / 4 } + fadeIn(page())
    fun toLeft(): ExitTransition = slideOutHorizontally(leave(slide)) { -it / 3 } + fadeOut(leave())
    fun fromTop(): EnterTransition = slideInVertically(panel(slide)) { -it / 3 } + fadeIn(page())
    fun toTop(): ExitTransition = slideOutVertically(leave(slide)) { -it / 3 } + fadeOut(leave())
    /** Grows out of the finger. */
    fun grow(): EnterTransition = scaleIn(panel(), .72f, origin()) + fadeIn(page())
    fun shrink(): ExitTransition = scaleOut(leave(), .86f, origin()) + fadeOut(leave())
    fun rise(): EnterTransition = slideInVertically(panel(slide)) { it / 7 } + fadeIn(page()) + scaleIn(panel(), .96f)
    fun sink(): ExitTransition = slideOutVertically(leave(slide)) { it / 10 } + fadeOut(leave())
}

/** Records touches without consuming them. */
fun Modifier.trackTouch(): Modifier = composed {
    val view = LocalView.current
    val offset = remember { floatArrayOf(0f, 0f) }
    onGloballyPositioned { val p = it.positionInWindow(); offset[0] = p.x; offset[1] = p.y }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.changedToDownIgnoreConsumed() }
                        ?.let { Motion.touched(view, offset[0] + it.position.x, offset[1] + it.position.y) }
                }
            }
        }
}

/** Springs a newly shown surface into place: from below, or out of the finger. */
fun Modifier.arrive(fromBottom: Boolean = true): Modifier = composed {
    val t = remember { Animatable(if (Motion.on) 0f else 1f) }
    LaunchedEffect(Unit) { t.animateTo(1f, Motion.panel()) }
    graphicsLayer {
        val v = t.value
        if (fromBottom) translationY = (1f - v) * size.height * .6f
        else { val s = .7f + .3f * v; scaleX = s; scaleY = s; transformOrigin = Motion.origin() }
        alpha = (v * 1.6f).coerceIn(0f, 1f)
    }
}

/** Touch feedback for every clickable thing: it gives way under the finger and springs back. */
object PressIndication : Indication {
    private class Instance(val depth: Animatable<Float, *>) : IndicationInstance {
        override fun ContentDrawScope.drawIndication() {
            val p = depth.value
            // Very large surfaces (scrims, whole screens) must not move.
            if (p == 0f || size.height > 360.dp.toPx()) { drawContent(); return }
            scale(1f - p * Motion.pressDepth()) {
                this@drawIndication.drawContent()
                drawRect(Color.Gray, alpha = (p * .12f).coerceIn(0f, 1f))
            }
        }
    }

    @Composable
    override fun rememberUpdatedInstance(interactionSource: InteractionSource): IndicationInstance {
        val depth = remember(interactionSource) { Animatable(0f) }
        LaunchedEffect(interactionSource) {
            coroutineScope {
                interactionSource.interactions.collect { i ->
                    when (i) {
                        is PressInteraction.Press -> launch { depth.animateTo(1f, spring(1f, 1400f)) }
                        is PressInteraction.Release, is PressInteraction.Cancel -> launch { depth.animateTo(0f, spring(1f, 700f)) }
                    }
                }
            }
        }
        return remember(depth) { Instance(depth) }
    }
}

/** Dropped from a height: it speeds up like a falling thing, hits its place and bounces, each time less. */
private fun bounce(strength: Float) = androidx.compose.animation.core.Easing { t ->
    val first = .52f
    when {
        t < first -> (t / first) * (t / first)
        t < .82f -> { val u = (t - .67f) / .15f; 1f - strength * (1f - u * u) }
        else -> { val u = (t - .91f) / .09f; 1f - strength * .3f * (1f - u * u) }
    }
}

/**
 * Icons rain into place after [Motion.drop]: coming home, opening the library or a folder. Things that only
 * appear later, such as the next home page during a swipe, do not move, so swiping stays immediate.
 */
fun Modifier.fall(order: Int): Modifier = composed {
    val lift = remember { Animatable(0f) }
    LaunchedEffect(Motion.drops) {
        if (!Motion.falls() || android.os.SystemClock.uptimeMillis() - Motion.droppedAt > 500) return@LaunchedEffect
        lift.snapTo(1f)
        kotlinx.coroutines.delay(order.coerceIn(0, 16) * 28L)
        // The curve runs from 0 (held up) to 1 (at rest).
        lift.animateTo(0f, androidx.compose.animation.core.tween(640, easing = bounce(Motion.rebound())))
    }
    graphicsLayer {
        translationY = -lift.value * 150.dp.toPx()
        alpha = (1.6f - lift.value * 1.6f).coerceIn(0f, 1f)
    }
}
