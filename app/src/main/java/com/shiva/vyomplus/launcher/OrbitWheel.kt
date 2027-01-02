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
    private val step = 38f

    // One solid dial whose centre lies on the screen's edge; the front is its point furthest into the screen.
    private val radius get() = minOf(width * .7f, height * .3f, dp(260f)) * scale.coerceIn(.8f, 1.15f)
    private val hub get() = radius * .5f
    private val track get() = (radius + hub) / 2
    private val tile get() = minOf(dp(56f) * scale, radius * .25f).coerceAtLeast(dp(44f))
    private val cy get() = (height * position / 100f).coerceIn(radius + dp(24f), maxOf(radius + dp(24f), height - radius - dp(24f)))
    private val cx get() = if (leftSide) 0f else width.toFloat()
    private val inward get() = if (leftSide) 1f else -1f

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
        return Spot(cx + inward * track * z, cy + track * sin(a).toFloat(), .8f + .2f * maxOf(0f, z), z)
    }

    private val front get() = if (count == 0) 0 else ((turn.roundToInt() % count) + count) % count

    /** The sections are stacked inside the hub, so the dial is one object. */
    private fun tabRects(): List<RectF> {
        val w = minOf(dp(86f), hub - dp(26f))
        val h = minOf(dp(46f), hub * 1.5f / wheels.size)
        val left = if (leftSide) dp(10f) else width - w - dp(10f)
        val top = cy - h * wheels.size / 2
        return wheels.indices.map { RectF(left, top + it * h, left + w, top + (it + 1) * h) }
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

    private fun glow(canvas: Canvas, x: Float, y: Float, r: Float, colour: Int) {
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(x, y, r, colour, colour and 0xFFFFFF, Shader.TileMode.CLAMP)
        canvas.drawCircle(x, y, r, paint)
        paint.shader = null
    }

    private fun disc(canvas: Canvas, x: Float, y: Float, r: Float, colour: Int) {
        paint.style = Paint.Style.FILL
        paint.color = colour
        canvas.drawCircle(x, y, r, paint)
    }

    private fun edge(canvas: Canvas, r: Float, wide: Float, colour: Int) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = wide
        paint.color = colour
        canvas.drawCircle(cx, cy, r, paint)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(ink(.72f * grown, 0))
        // Never thinner than nearly solid: a see-through dial cannot be read over a wallpaper.
        val solid = .9f + .1f * strength / 100f
        canvas.save()
        canvas.translate((1f - grown) * radius * -inward, 0f)

        // The tray: shadow, the thickness of its side, then its face.
        glow(canvas, cx, cy + dp(16f), radius * 1.25f, ink(.85f, 0))
        disc(canvas, cx, cy + dp(12f), radius, ink(1f, 0x08080A))
        disc(canvas, cx, cy + dp(6f), radius, ink(1f, 0x0E0E11))
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(cx, cy - radius, cx, cy + radius, ink(solid, 0x2C2C32), ink(solid, 0x16161A), Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, radius, paint)
        paint.shader = null
        edge(canvas, radius - dp(1f), dp(1.5f), white(.3f))
        disc(canvas, cx, cy, hub, ink(1f, 0x0F0F12))
        edge(canvas, hub, dp(1.5f), white(.18f))
        // The mark on the rim that the chosen item stops at.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(4f)
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = white(.95f)
        canvas.drawArc(cx - radius + dp(5f), cy - radius + dp(5f), cx + radius - dp(5f), cy + radius - dp(5f), (if (leftSide) 0f else 180f) - 7f, 14f, false, paint)

        (0 until count).filter { abs(away(it) * step) <= 100f }.sortedBy { cos(Math.toRadians((away(it) * step).toDouble())) }.forEach { i ->
            val d = away(i)
            item(canvas, spokes[i], d * step, (1f - abs(d)).coerceIn(0f, 1f))
        }
        if (count == 0) {
            paint.style = Paint.Style.FILL
            paint.color = white(.7f)
            paint.textSize = dp(13f)
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText("Nothing here", spot(0f).x, cy, paint)
        }

        tabRects().forEachIndexed { i, r ->
            val on = i == section
            val pill = RectF(r.left, r.top + dp(4f), r.right, r.bottom - dp(4f))
            paint.style = Paint.Style.FILL
            paint.color = if (on) white(.95f) else white(.07f)
            canvas.drawRoundRect(pill, pill.height() / 2, pill.height() / 2, paint)
            paint.color = if (on) 0xFF0B0B0D.toInt() else white(.8f)
            paint.textSize = dp(12.5f)
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = if (on) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            canvas.drawText(wheels[i].name, pill.centerX(), pill.centerY() + dp(4.5f), paint)
        }
        paint.typeface = Typeface.DEFAULT
        canvas.restore()
    }

    private fun item(canvas: Canvas, spoke: Spoke, degrees: Float, chosen: Float) {
        val s = spot(degrees)
        val size = tile * s.size * (1f + .24f * chosen)
        val seen = (1f - (abs(degrees) - 60f) / 40f).coerceIn(0f, 1f)
        val half = size / 2
        val y = s.y - dp(8f)
        glow(canvas, s.x, y + half * .45f, size * .85f, ink(.7f * seen, 0))
        if (chosen > 0f) glow(canvas, s.x, y, size * 1.05f, white(.4f * chosen))
        canvas.save()
        // A slight lean, as things on a turning tray show.
        camera.save()
        camera.rotateX(-degrees * .22f)
        camera.getMatrix(matrix3)
        camera.restore()
        matrix3.preTranslate(-s.x, -y)
        matrix3.postTranslate(s.x, y)
        canvas.concat(matrix3)
        val box = RectF(s.x - half, y - half, s.x + half, y + half)
        val icon = spoke.icon
        val lit = chosen > .5f
        if (icon == null) {
            paint.style = Paint.Style.FILL
            paint.color = ink(seen, if (lit) 0xF4F4F1 else 0x3A3A41)
            canvas.drawRoundRect(box, size * .32f, size * .32f, paint)
            glyph(canvas, spoke.key, s.x, y, size * .23f, if (lit) ink(seen, 0x0B0B0D) else white(seen))
        } else {
            icon.alpha = (seen * 255).toInt()
            icon.setBounds(box.left.toInt(), box.top.toInt(), box.right.toInt(), box.bottom.toInt())
            icon.draw(canvas)
        }
        canvas.restore()
        paint.style = Paint.Style.FILL
        paint.color = white(seen * (if (lit) 1f else .7f))
        paint.textSize = dp(if (lit) 13f else 11f)
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = if (lit) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        var name = spoke.label
        while (name.length > 4 && paint.measureText(name) > size * 1.45f) name = name.dropLast(2) + "…"
        canvas.drawText(name, s.x, y + half + dp(15f), paint)
        paint.typeface = Typeface.DEFAULT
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
            "vani" -> {
                circle(0f, 0f, .24f)
                canvas.save(); canvas.rotate(-30f, x, y); canvas.drawOval(x - r, y - r * .46f, x + r, y + r * .46f, paint); canvas.restore()
                circle(.74f, -.66f, .12f)
            }
            "cursor" -> { line(-.55f, -.85f, -.4f, .65f); line(-.4f, .65f, .02f, .18f); line(.02f, .18f, .65f, .18f); line(.65f, .18f, -.55f, -.85f) }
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

    private fun perItem() = track * Math.toRadians(step.toDouble()).toFloat()

    private fun tap(x: Float, y: Float) {
        tabRects().indexOfFirst { it.contains(x, y) }.let { if (it >= 0) { show(it); return } }
        val hit = (0 until count).filter { abs(away(it) * step) <= 90f }
            .sortedByDescending { spot(away(it) * step).z }
            .firstOrNull { val s = spot(away(it) * step); val reach = maxOf(dp(26f), tile * s.size * .65f); abs(x - s.x) < reach && abs(y - s.y) < reach }
        when {
            hit == null -> if (hypot(x - cx, y - cy) > radius) onClose() else settle(turn.roundToInt().toFloat(), 220)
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
