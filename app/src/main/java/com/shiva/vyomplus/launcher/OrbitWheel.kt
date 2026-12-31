package com.shiva.vyomplus.launcher

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.DecelerateInterpolator
import kotlin.math.*

class Spoke(val key: String, val label: String, val icon: Drawable? = null)
class Wheel(val name: String, val spokes: List<Spoke>)

/**
 * A tray of actions that really turns: the items sit on a ring in space, seen in perspective, with the chosen one
 * brought to the front. Drag up or down to turn it, sideways to change section.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class OrbitWheel(
    context: Context, private val wheels: List<Wheel>, private val leftSide: Boolean, private val scale: Float,
    private val strength: Int, private val position: Int, private var section: Int,
    private val onSection: (Int) -> Unit, private val onRun: (Spoke) -> Unit, private val onClose: () -> Unit,
) : View(context) {
    private val dens = resources.displayMetrics.density
    private fun dp(v: Float) = v * dens
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val camera = Camera()
    private val matrix3 = Matrix()

    /** Which item is at the front, counted in items; fractions are between two. */
    private var turn = 0f
    private var grown = 0f
    private var animator: ValueAnimator? = null
    private var tracker: VelocityTracker? = null
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var dragging = 0 // 0 not yet, 1 turning, 2 sideways
    private var felt = 0

    private val spokes get() = wheels[section].spokes
    private val count get() = spokes.size
    private val step get() = (360f / count.coerceAtLeast(1)).coerceIn(40f, 90f)

    private val radius get() = minOf(height * .24f, dp(150f) * scale, width * .42f)
    private val depth get() = radius * .62f
    private val tile get() = minOf(dp(58f) * scale, radius * .5f).coerceAtLeast(dp(46f))
    private val cy get() = (height * position / 100f).coerceIn(radius + tile, maxOf(radius + tile, height - radius - tile - dp(78f)))
    private val cx get() = if (leftSide) depth + dp(14f) else width - depth - dp(14f)

    /** How far item [i] is from the front, going the short way round. */
    private fun away(i: Int): Float {
        var d = (i - turn) % count
        if (d > count / 2f) d -= count
        if (d < -count / 2f) d += count
        return d
    }

    private class Spot(val x: Float, val y: Float, val size: Float, val z: Float)

    private fun spot(degrees: Float): Spot {
        val a = Math.toRadians(degrees.toDouble())
        val z = cos(a).toFloat()
        val near = 1f / (1.28f - .28f * z) // perspective: what is nearer looks bigger
        val out = depth * z * (if (leftSide) 1f else -1f)
        return Spot(cx + out, cy + radius * sin(a).toFloat() * (.86f + .14f * near), near, z)
    }

    private val front get() = if (count == 0) 0 else ((turn.roundToInt() % count) + count) % count

    private fun tabRects(): List<RectF> {
        val w = minOf(dp(68f), (width - dp(24f)) / wheels.size)
        val h = dp(48f)
        val total = w * wheels.size
        val left = if (leftSide) dp(12f) else width - total - dp(12f)
        val top = minOf(cy + radius + tile, height - h - dp(20f))
        return wheels.indices.map { RectF(left + it * w, top, left + (it + 1) * w, top + h) }
    }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        requestFocus()
        if (!LP.anim) grown = 1f else ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 320
            interpolator = DecelerateInterpolator(2.2f)
            addUpdateListener { grown = it.animatedValue as Float; invalidate() }
            start()
        }
        describe()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { postDelayed(::report, 400) }

    /** Positions for tests, in screen pixels; nothing personal. */
    private fun report() {
        if (count == 0) return
        val f = spot(0f)
        val n = spot(step)
        val at = IntArray(2).also(::getLocationOnScreen)
        fun point(x: Float, y: Float) = "${x.toInt() + at[0]},${y.toInt() + at[1]}"
        Log.d("VyomWheel", "geom front=${point(f.x, f.y)} next=${point(n.x, n.y)} tabs=" + tabRects().joinToString(";") { point(it.centerX(), it.centerY()) })
    }

    private fun say() {
        Log.d("VyomWheel", "front section=$section index=$front")
        describe()
    }

    private fun describe() {
        val s = spokes.getOrNull(front) ?: return
        contentDescription = "${wheels[section].name}: ${s.label}. ${front + 1} of $count"
        announceForAccessibility(contentDescription)
    }

    private fun settle(target: Float, time: Long) {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(turn, target).apply {
            duration = if (LP.anim) time else 0
            interpolator = DecelerateInterpolator(2f)
            var cancelled = false
            addUpdateListener { turn = it.animatedValue as Float; tick(); invalidate() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationCancel(a: android.animation.Animator) { cancelled = true }
                override fun onAnimationEnd(a: android.animation.Animator) { if (!cancelled) say() }
            })
            start()
        }
    }

    /** A small click as each item passes the front, like the detents of a wheel. */
    private fun tick() {
        if (front != felt) { felt = front; orbBuzz(context, minOf(1, LP.orbHaptics)) }
    }

    private fun show(next: Int) {
        if (next !in wheels.indices || next == section) return
        animator?.cancel()
        section = next
        turn = 0f
        felt = 0
        onSection(next)
        orbBuzz(context)
        if (LP.anim) ValueAnimator.ofFloat(-2f, 0f).apply {
            duration = 340
            interpolator = DecelerateInterpolator(2f)
            addUpdateListener { turn = it.animatedValue as Float; invalidate() }
            animator = this
            start()
        }
        invalidate()
        // Spoken once the new section has come to rest on its first item.
        postDelayed({ say() }, 360)
        report()
    }

    // ---- drawing

    private fun white(a: Float) = ((a.coerceIn(0f, 1f) * 255).toInt() shl 24) or 0xFFFFFF
    private fun ink(a: Float, rgb: Int) = ((a.coerceIn(0f, 1f) * 255).toInt() shl 24) or rgb

    private fun ring(grow: Float): Path = Path().apply {
        for (i in 0..72) {
            val s = spot(i * 5f)
            val x = cx + (s.x - cx) * grow
            val y = cy + (s.y - cy) * grow
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    private fun glow(canvas: Canvas, x: Float, y: Float, r: Float, colour: Int) {
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(x, y, r, colour, colour and 0xFFFFFF, Shader.TileMode.CLAMP)
        canvas.drawCircle(x, y, r, paint)
        paint.shader = null
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(ink(.55f * grown, 0))
        val solid = strength / 100f
        // The wheel swings in from its edge.
        canvas.save()
        canvas.translate((1f - grown) * (depth * 2 + tile) * (if (leftSide) -1 else 1), 0f)

        // The tray: its shadow, its glass and its rim.
        glow(canvas, cx, cy + dp(18f), radius * 1.45f, ink(.55f, 0))
        val tray = ring(1.16f)
        paint.style = Paint.Style.FILL
        paint.color = ink(.86f * solid, 0x131316)
        canvas.drawPath(tray, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(1f)
        paint.color = white(.28f)
        canvas.drawPath(tray, paint)
        paint.color = white(.14f)
        canvas.drawPath(ring(1f), paint)
        canvas.drawPath(ring(.62f), paint)

        val shown = (0 until count).filter { abs(away(it) * step) <= 181f }.sortedBy { spot(away(it) * step).z }
        for (i in shown) {
            val d = away(i)
            item(canvas, spokes[i], d * step, (1f - abs(d)).coerceIn(0f, 1f))
        }

        // The name of what is at the front, beside it.
        spokes.getOrNull(front)?.let { s ->
            val f = spot(0f)
            paint.textSize = dp(14f)
            paint.typeface = Typeface.DEFAULT_BOLD
            val wide = paint.measureText(s.label) + dp(28f)
            val edge = f.x + (if (leftSide) 1 else -1) * (tile * .8f)
            val l = if (leftSide) edge else edge - wide
            paint.style = Paint.Style.FILL
            paint.color = ink(.94f, 0x17171A)
            canvas.drawRoundRect(l, f.y - dp(17f), l + wide, f.y + dp(17f), dp(17f), dp(17f), paint)
            paint.color = white(.95f)
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(s.label, l + wide / 2, f.y + dp(5f), paint)
            paint.typeface = Typeface.DEFAULT
        }
        if (count == 0) {
            paint.style = Paint.Style.FILL
            paint.color = white(.7f)
            paint.textSize = dp(13f)
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText("Nothing here yet", cx, cy, paint)
        }

        tabRects().forEachIndexed { i, r ->
            val on = i == section
            paint.style = Paint.Style.FILL
            paint.color = if (on) white(.92f) else ink(.9f * solid, 0x17171A)
            val pill = RectF(r.left + dp(3f), r.top + dp(6f), r.right - dp(3f), r.bottom - dp(6f))
            canvas.drawRoundRect(pill, pill.height() / 2, pill.height() / 2, paint)
            paint.color = if (on) 0xFF0B0B0D.toInt() else white(.75f)
            paint.textSize = dp(11.5f)
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(wheels[i].name, pill.centerX(), pill.centerY() + dp(4f), paint)
        }
        canvas.restore()
    }

    private fun item(canvas: Canvas, spoke: Spoke, degrees: Float, chosen: Float) {
        val s = spot(degrees)
        val size = tile * s.size * (1f + .22f * chosen)
        val seen = .42f + .58f * ((s.z + 1f) / 2f)
        val half = size / 2
        glow(canvas, s.x, s.y + half * .5f, size * .85f, ink(.6f * seen, 0))
        if (chosen > 0f) glow(canvas, s.x, s.y, size * 1.15f, white(.34f * chosen))
        canvas.save()
        // Each tile leans with the ring it stands on.
        camera.save()
        camera.rotateX(-sin(Math.toRadians(degrees.toDouble())).toFloat() * 42f)
        camera.rotateY((if (leftSide) 1 else -1) * 12f * (1f - chosen))
        camera.getMatrix(matrix3)
        camera.restore()
        matrix3.preTranslate(-s.x, -s.y)
        matrix3.postTranslate(s.x, s.y)
        canvas.concat(matrix3)
        val box = RectF(s.x - half, s.y - half, s.x + half, s.y + half)
        paint.style = Paint.Style.FILL
        paint.color = ink(seen, if (chosen > .5f) 0x2E2E33 else 0x1D1D21)
        canvas.drawRoundRect(box, size * .3f, size * .3f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(1f) + dp(.8f) * chosen
        paint.color = white(.12f + .7f * chosen)
        canvas.drawRoundRect(box, size * .3f, size * .3f, paint)
        val icon = spoke.icon
        if (icon != null) {
            val r = size * .34f
            icon.alpha = (seen * 255).toInt()
            icon.setBounds((s.x - r).toInt(), (s.y - r).toInt(), (s.x + r).toInt(), (s.y + r).toInt())
            icon.draw(canvas)
        } else glyph(canvas, spoke.key, s.x, s.y, size * .22f, white(seen))
        canvas.restore()
    }

    private fun glyph(canvas: Canvas, key: String, x: Float, y: Float, r: Float, colour: Int) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = maxOf(dp(1.4f), r * .14f)
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = colour
        fun line(a: Float, b: Float, c: Float, d: Float) = canvas.drawLine(x + a * r, y + b * r, x + c * r, y + d * r, paint)
        fun circle(a: Float, b: Float, c: Float) = canvas.drawCircle(x + a * r, y + b * r, c * r, paint)
        fun box(l: Float, t: Float, rt: Float, b: Float) = canvas.drawRoundRect(x + l * r, y + t * r, x + rt * r, y + b * r, r * .2f, r * .2f, paint)
        fun arc(l: Float, t: Float, rt: Float, b: Float, from: Float, sweep: Float) = canvas.drawArc(x + l * r, y + t * r, x + rt * r, y + b * r, from, sweep, false, paint)
        when (key) {
            "back" -> { line(.4f, -.8f, -.5f, 0f); line(-.5f, 0f, .4f, .8f) }
            "home" -> { line(-.9f, -.05f, 0f, -.85f); line(0f, -.85f, .9f, -.05f); line(-.65f, -.15f, -.65f, .85f); line(-.65f, .85f, .65f, .85f); line(.65f, .85f, .65f, -.15f) }
            "recents" -> { box(-.9f, -.4f, .4f, .9f); line(-.4f, -.85f, .9f, -.85f); line(.9f, -.85f, .9f, .4f) }
            "notifications" -> { line(-.6f, .4f, -.5f, -.3f); line(.6f, .4f, .5f, -.3f); arc(-.5f, -.85f, .5f, .25f, 180f, 180f); line(-.9f, .45f, .9f, .45f); line(-.2f, .85f, .2f, .85f) }
            "settings" -> { line(-.9f, -.5f, .9f, -.5f); line(-.9f, .5f, .9f, .5f); circle(-.3f, -.5f, .25f); circle(.35f, .5f, .25f) }
            "screenshot" -> { box(-.9f, -.65f, .9f, .75f); circle(0f, .05f, .35f) }
            "lock" -> { box(-.65f, -.05f, .65f, .9f); arc(-.45f, -.85f, .45f, .2f, 180f, 180f) }
            "power" -> { arc(-.8f, -.7f, .8f, .9f, 305f, 290f); line(0f, -.95f, 0f, 0f) }
            "camera" -> { box(-.95f, -.5f, .95f, .75f); line(-.35f, -.5f, -.15f, -.85f); line(-.15f, -.85f, .15f, -.85f); line(.15f, -.85f, .35f, -.5f); circle(0f, .12f, .32f) }
            "space" -> { line(0f, -.95f, .8f, -.6f); line(.8f, -.6f, .65f, .35f); line(.65f, .35f, 0f, .95f); line(0f, .95f, -.65f, .35f); line(-.65f, .35f, -.8f, -.6f); line(-.8f, -.6f, 0f, -.95f) }
            "tv" -> { box(-.95f, -.45f, .95f, .75f); line(-.5f, -.9f, 0f, -.45f); line(.5f, -.9f, 0f, -.45f) }
            "quick" -> { line(.2f, -.95f, -.55f, .1f); line(-.55f, .1f, .05f, .1f); line(.05f, .1f, -.2f, .95f); line(-.2f, .95f, .55f, -.15f); line(.55f, -.15f, -.05f, -.15f); line(-.05f, -.15f, .2f, -.95f) }
            "create" -> { circle(0f, 0f, .9f); line(0f, -.45f, 0f, .45f); line(-.45f, 0f, .45f, 0f) }
            "voice" -> { box(-.32f, -.95f, .32f, .25f); arc(-.65f, -.5f, .65f, .55f, 0f, 180f); line(0f, .55f, 0f, .95f); line(-.35f, .95f, .35f, .95f) }
            "saved" -> { line(-.55f, -.85f, .55f, -.85f); line(.55f, -.85f, .55f, .9f); line(.55f, .9f, 0f, .45f); line(0f, .45f, -.55f, .9f); line(-.55f, .9f, -.55f, -.85f) }
            "recent" -> { circle(0f, 0f, .9f); line(0f, -.5f, 0f, 0f); line(0f, 0f, .4f, .25f) }
            else -> { line(-.5f, -.9f, .5f, -.9f); line(.5f, -.9f, .25f, -.25f); line(.25f, -.25f, .25f, .9f); line(.25f, .9f, -.25f, .9f); line(-.25f, .9f, -.25f, -.25f); line(-.25f, -.25f, -.5f, -.9f) }
        }
    }

    // ---- touch

    private fun run(i: Int) {
        val s = spokes.getOrNull(i) ?: return
        orbBuzz(context)
        Log.i("VyomWheel", "run section=$section index=$i key=${if (s.icon == null) s.key else "app"}")
        onRun(s)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                animator?.cancel()
                downX = event.x; downY = event.y; lastY = event.y; dragging = 0
                tracker?.recycle()
                tracker = VelocityTracker.obtain().apply { addMovement(event) }
            }
            MotionEvent.ACTION_MOVE -> {
                tracker?.addMovement(event)
                val dx = event.x - downX
                val dy = event.y - downY
                if (dragging == 0 && hypot(dx, dy) > slop) dragging = if (abs(dy) >= abs(dx)) 1 else 2
                if (dragging == 1 && count > 1) {
                    turn -= (event.y - lastY) / perItem()
                    tick()
                    invalidate()
                }
                lastY = event.y
            }
            MotionEvent.ACTION_UP -> {
                val t = tracker
                t?.addMovement(event)
                t?.computeCurrentVelocity(1000)
                when {
                    dragging == 1 && count > 1 -> {
                        // A flick carries on and comes to rest exactly on an item.
                        val throwBy = (-(t?.yVelocity ?: 0f) / perItem() * .16f).coerceIn(-count.toFloat() * 2, count.toFloat() * 2)
                        settle((turn + throwBy).roundToInt().toFloat(), (260 + abs(throwBy) * 90).toLong().coerceAtMost(1100))
                    }
                    dragging == 2 && abs(event.x - downX) > dp(40f) -> show(section + if (event.x < downX) 1 else -1)
                    dragging == 0 -> tap(event.x, event.y)
                    else -> settle(turn.roundToInt().toFloat(), 220)
                }
                t?.recycle()
                tracker = null
            }
            MotionEvent.ACTION_CANCEL -> { tracker?.recycle(); tracker = null; settle(turn.roundToInt().toFloat(), 220) }
        }
        return true
    }

    private fun perItem() = maxOf(dp(52f), radius * sin(Math.toRadians(step.toDouble())).toFloat())

    private fun tap(x: Float, y: Float) {
        tabRects().indexOfFirst { it.contains(x, y) }.let { if (it >= 0) { show(it); return } }
        val hit = (0 until count).filter { abs(away(it) * step) <= 130f }
            .sortedByDescending { spot(away(it) * step).z }
            .firstOrNull { val s = spot(away(it) * step); val reach = maxOf(dp(26f), tile * s.size * .65f); abs(x - s.x) < reach && abs(y - s.y) < reach }
        when {
            hit == null -> if (hypot(x - cx, y - cy) > radius * 1.3f) onClose() else settle(turn.roundToInt().toFloat(), 220)
            abs(away(hit)) < .5f -> run(hit)
            else -> settle(turn + away(hit), 340)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_UP) onClose()
        return true
    }

    // A screen reader turns the wheel with scroll gestures and opens the front item with a double tap.
    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.isScrollable = true
        info.isClickable = true
        info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
        info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
        info.addAction(AccessibilityNodeInfo.ACTION_CLICK)
        wheels.forEachIndexed { i, w -> info.addAction(AccessibilityNodeInfo.AccessibilityAction(0x01000000 + i, "Show ${w.name}")) }
        info.addAction(AccessibilityNodeInfo.ACTION_DISMISS)
    }

    override fun performAccessibilityAction(action: Int, arguments: Bundle?): Boolean = when {
        action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD && count > 0 -> { turn = (turn.roundToInt() + 1).toFloat(); invalidate(); say(); true }
        action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD && count > 0 -> { turn = (turn.roundToInt() - 1).toFloat(); invalidate(); say(); true }
        action == AccessibilityNodeInfo.ACTION_CLICK -> { run(front); true }
        action == AccessibilityNodeInfo.ACTION_DISMISS -> { onClose(); true }
        action - 0x01000000 in wheels.indices -> { show(action - 0x01000000); true }
        else -> super.performAccessibilityAction(action, arguments)
    }
}
