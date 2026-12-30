package com.shiva.vyomplus.launcher

/* The Vyom Orb: a floating button that opens a ring of phone actions, drawn over every app by the
   accessibility service. */

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.content.Intent
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.MediaStore
import kotlin.math.hypot

class OrbAction(val key: String, val label: String, val minSdk: Int = 26)

val ORB_ACTIONS = listOf(
    OrbAction("back", "Back"), OrbAction("home", "Home"), OrbAction("recents", "Recents"), OrbAction("notifications", "Alerts"),
    OrbAction("settings", "Controls"), OrbAction("screenshot", "Capture", 28), OrbAction("lock", "Lock", 28), OrbAction("torch", "Torch"),
    OrbAction("power", "Power"), OrbAction("camera", "Camera"), OrbAction("space", "My Space"), OrbAction("tv", "TV remote"),
)
const val ORB_MAX = 10

/** What a tap, double tap or hold on the orb can do. The position in this list is what is saved. */
val ORB_DOES: List<Pair<String, String>> = listOf("menu" to "Open the ring", "none" to "Nothing") + ORB_ACTIONS.map { it.key to it.label }

fun orbItems(): List<String> = LP.orbItems.split(',').filter { key -> ORB_ACTIONS.any { it.key == key } }
    .ifEmpty { ORB_ACTIONS.take(8).map { it.key } }.take(ORB_MAX)

/** A short buzz of its own, so it is felt even where the phone's touch feedback is faint or off. */
fun orbBuzz(context: Context, strength: Int = LP.orbHaptics) {
    if (strength <= 0) return
    try {
        @Suppress("DEPRECATION") val motor = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        val level = intArrayOf(0, 70, 150, 255)[strength.coerceIn(0, 3)]
        motor.vibrate(VibrationEffect.createOneShot(intArrayOf(0, 14, 24, 40)[strength.coerceIn(0, 3)].toLong(), if (motor.hasAmplitudeControl()) level else VibrationEffect.DEFAULT_AMPLITUDE))
    } catch (e: Exception) {}
}

class Orb(private val service: AccessibilityService) {
    private val windows = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val store = service.getSharedPreferences("vyomplus_orb", Context.MODE_PRIVATE)
    private val torch = Torch(service)
    private var button: View? = null
    private var menu: MenuView? = null
    private val density = service.resources.displayMetrics.density

    private fun params(w: Int, h: Int) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START }

    val shown get() = button != null

    fun show() {
        hide()
        torch.start()
        if (LP.orbEdge != 0) { showHandle(LP.orbEdge); return }
        val size = (LP.orbSize * density).toInt()
        val screen = service.resources.displayMetrics
        val p = params(size, size)
        p.x = if (LP.orbSnap) { if (store.getBoolean("right", true)) screen.widthPixels - size else 0 }
        else (store.getFloat("x", .85f) * screen.widthPixels).toInt()
        p.y = (store.getFloat("y", .45f) * screen.heightPixels).toInt()
        button = try { ButtonView(service, p).also { windows.addView(it, p) } }
        catch (e: Exception) { com.shiva.vyomplus.Health.note(service, "orb", e); null }
    }

    fun hide() {
        closeMenu()
        button?.let { try { windows.removeView(it) } catch (e: Exception) {} }
        button = null
        torch.stop()
    }

    /** Instead of the ball: a thin mark on one edge; a swipe inward from it opens the circle there. */
    @SuppressLint("ClickableViewAccessibility")
    private fun showHandle(side: Int) {
        val screen = service.resources.displayMetrics
        val upright = side <= 2
        val long = (150 * density).toInt()
        val thick = (20 * density).toInt()
        val p = params(if (upright) thick else long, if (upright) long else thick)
        p.x = when (side) { 1 -> screen.widthPixels - thick; 2 -> 0; else -> (screen.widthPixels - long) / 2 }
        p.y = when (side) { 3 -> (36 * density).toInt(); 4 -> (screen.heightPixels * .93f).toInt(); else -> (screen.heightPixels - long) / 2 }
        val view = object : View(service) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            private var fromX = 0f
            private var fromY = 0f
            private var opened = false
            override fun onDraw(canvas: Canvas) {
                val bar = 4 * density
                val length = 64 * density
                val box = when (side) {
                    1 -> RectF(width - bar - 2 * density, (height - length) / 2, width - 2 * density, (height + length) / 2)
                    2 -> RectF(2 * density, (height - length) / 2, bar + 2 * density, (height + length) / 2)
                    3 -> RectF((width - length) / 2, 2 * density, (width + length) / 2, bar + 2 * density)
                    else -> RectF((width - length) / 2, height - bar - 2 * density, (width + length) / 2, height - 2 * density)
                }
                paint.color = 0x80FFFFFF.toInt()
                canvas.drawRoundRect(box, bar / 2, bar / 2, paint)
            }
            override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
                // Keeps the phone's own back gesture off this short stretch of the edge.
                if (Build.VERSION.SDK_INT >= 29) systemGestureExclusionRects = listOf(android.graphics.Rect(0, 0, width, height))
            }
            override fun onTouchEvent(event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { fromX = event.rawX; fromY = event.rawY; opened = false }
                    MotionEvent.ACTION_MOVE -> {
                        val inward = when (side) { 1 -> fromX - event.rawX; 2 -> event.rawX - fromX; 3 -> event.rawY - fromY; else -> fromY - event.rawY }
                        if (!opened && inward > 24 * density) { opened = true; orbBuzz(context); openMenu(side) }
                    }
                }
                return true
            }
        }
        button = try { view.also { windows.addView(it, p) } }
        catch (e: Exception) { com.shiva.vyomplus.Health.note(service, "orb", e); null }
    }

    /** [side] is the edge the circle comes out of; 0 takes it from where the ball is. */
    private fun openMenu(side: Int = LP.orbEdge) {
        closeMenu()
        val screen = service.resources.displayMetrics
        val ball = button?.layoutParams as? WindowManager.LayoutParams
        val from = if (side != 0) side else if (ball != null && ball.x + ball.width / 2 < screen.widthPixels / 2) 2 else 1
        val along = if (side == 0 && ball != null) ball.y + ball.height / 2f else screen.heightPixels / 2f
        val p = params(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        button?.visibility = View.INVISIBLE
        menu = try { MenuView(service, from, along).also { windows.addView(it, p) } }
        catch (e: Exception) { button?.visibility = View.VISIBLE; null }
    }

    private fun closeMenu() {
        menu?.let { try { windows.removeView(it) } catch (e: Exception) {} }
        menu = null
        button?.visibility = View.VISIBLE
    }

    private fun run(key: String) {
        closeMenu()
        val global = when (key) {
            "back" -> AccessibilityService.GLOBAL_ACTION_BACK
            "home" -> AccessibilityService.GLOBAL_ACTION_HOME
            "recents" -> AccessibilityService.GLOBAL_ACTION_RECENTS
            "notifications" -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
            "settings" -> AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
            "screenshot" -> if (Build.VERSION.SDK_INT >= 28) AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT else return
            "lock" -> if (Build.VERSION.SDK_INT >= 28) AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN else return
            "power" -> AccessibilityService.GLOBAL_ACTION_POWER_DIALOG
            "torch" -> { torch.toggle(); return }
            "camera" -> {
                val usual = service.packageManager.resolveActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), 0)?.activityInfo?.packageName
                // A locked camera app still asks for the PIN.
                if (usual != null && usual in LP.lockedApps) UnlockActivity.deliver(service, usual, null)
                else start(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
                return
            }
            "space" -> { start(Intent(service, com.shiva.vyomplus.space.SpaceActivity::class.java)); return }
            "tv" -> { start(Intent(service, com.shiva.vyomplus.ConnectActivity::class.java)); return }
            else -> return
        }
        // A moment for the ring to disappear, so it is not in the screenshot.
        button?.postDelayed({ service.performGlobalAction(global) }, if (key == "screenshot") 250L else 0L)
    }

    private fun start(intent: Intent) {
        try { service.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { toast(service, "Could not open that") }
    }

    private fun act(index: Int) {
        when (val key = ORB_DOES[index.coerceIn(0, ORB_DOES.lastIndex)].first) {
            "menu" -> openMenu()
            "none" -> {}
            else -> run(key)
        }
    }

    /** A thrown ball keeps going, then settles against the edge with a bounce. */
    private fun throwBall(view: View, p: WindowManager.LayoutParams, vx: Float, vy: Float, done: () -> Unit) {
        val screen = service.resources.displayMetrics
        val fromX = p.x
        val fromY = p.y
        var toX = (p.x + vx * .16f).toInt().coerceIn(0, screen.widthPixels - p.width)
        val toY = (p.y + vy * .16f).toInt().coerceIn((screen.heightPixels * .03f).toInt(), (screen.heightPixels * .9f).toInt())
        if (LP.orbSnap) toX = if (toX + p.width / 2 > screen.widthPixels / 2) screen.widthPixels - p.width else 0
        android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 280
            interpolator = android.view.animation.DecelerateInterpolator(2f)
            addUpdateListener {
                val t = it.animatedValue as Float
                p.x = (fromX + (toX - fromX) * t).toInt()
                p.y = (fromY + (toY - fromY) * t).toInt()
                try { windows.updateViewLayout(view, p) } catch (e: Exception) { it.cancel() }
                if (it.animatedFraction >= 1f) { p.x = toX; p.y = toY; done() }
            }
            start()
        }
    }

    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    private inner class ButtonView(context: Context, private val p: WindowManager.LayoutParams) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var dragging = false
        private val speed = android.view.VelocityTracker.obtain()
        private val rest = Runnable { if (LP.orbIdle) animate().alpha(LP.orbAlpha / 100f * .45f).setDuration(400).start() }
        private var held = false
        private var waitingSecond = false
        private val hold = Runnable { if (!dragging && LP.orbHold != 1) { held = true; orbBuzz(context); act(LP.orbHold) } }
        private val single = Runnable { waitingSecond = false; act(LP.orbTap) }

        init {
            contentDescription = "Vyom Orb"
            alpha = LP.orbAlpha / 100f
            postDelayed(rest, 3000)
        }

        override fun onDraw(canvas: Canvas) {
            val c = width / 2f
            val accent = accentArgb()
            val style = LP.orbStyle
            paint.style = Paint.Style.FILL
            paint.color = when (style) { 1 -> accent; 2 -> 0x33101013; else -> 0xE6101013.toInt() }
            canvas.drawCircle(c, c, c * .86f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            when (style) {
                0 -> {
                    // A pearl in a soft ring: calm, round, easy to find.
                    paint.strokeWidth = c * .05f
                    paint.color = 0x66FFFFFF
                    canvas.drawCircle(c, c, c * .83f, paint)
                    paint.style = Paint.Style.FILL
                    paint.color = 0x1FFFFFFF
                    canvas.drawCircle(c, c, c * .62f, paint)
                    paint.color = 0xFFF4F2EE.toInt()
                    canvas.drawCircle(c, c, c * .42f, paint)
                    paint.color = accent
                    canvas.drawCircle(c + c * .14f, c - c * .14f, c * .1f, paint)
                }
                1 -> { paint.style = Paint.Style.FILL; paint.color = 0xFFFFFFFF.toInt(); canvas.drawCircle(c, c, c * .28f, paint) }
                2 -> { paint.strokeWidth = c * .18f; paint.color = accent; canvas.drawCircle(c, c, c * .68f, paint) }
                else -> { paint.style = Paint.Style.FILL; paint.color = accent; canvas.drawCircle(c, c, c * .42f, paint) }
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            // Measured on screen positions: the window itself moves under the finger.
            MotionEvent.obtain(event).let { it.setLocation(event.rawX, event.rawY); if (event.actionMasked == MotionEvent.ACTION_DOWN) speed.clear(); speed.addMovement(it); it.recycle() }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    removeCallbacks(rest); animate().cancel(); alpha = 1f
                    downX = event.rawX; downY = event.rawY; startX = p.x; startY = p.y; dragging = false; held = false
                    orbBuzz(context)
                    postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (!held && !dragging && hypot(dx, dy) > ViewConfiguration.get(context).scaledTouchSlop) { dragging = true; removeCallbacks(hold) }
                    if (dragging) { p.x = startX + dx.toInt(); p.y = startY + dy.toInt(); windows.updateViewLayout(this, p) }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    removeCallbacks(hold)
                    if (dragging) {
                        speed.computeCurrentVelocity(1000)
                        throwBall(this, p, speed.xVelocity, speed.yVelocity) {
                            val screen = context.resources.displayMetrics
                            store.edit().putBoolean("right", p.x + width / 2 > screen.widthPixels / 2)
                                .putFloat("x", (p.x.toFloat() / screen.widthPixels).coerceIn(0f, .95f))
                                .putFloat("y", (p.y.toFloat() / screen.heightPixels).coerceIn(.03f, .9f)).apply()
                            orbBuzz(context)
                        }
                    } else if (event.actionMasked == MotionEvent.ACTION_UP && !held) {
                        // A single tap only waits for a second one when a double tap does something.
                        if (LP.orbDouble == 1) act(LP.orbTap)
                        else if (waitingSecond) { removeCallbacks(single); waitingSecond = false; orbBuzz(context); act(LP.orbDouble) }
                        else { waitingSecond = true; postDelayed(single, ViewConfiguration.getDoubleTapTimeout().toLong()) }
                    }
                    postDelayed(rest, 3000)
                }
            }
            return true
        }
    }

    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    private inner class MenuView(context: Context, private val side: Int, private val along: Float) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val actions = orbItems().mapNotNull { key -> ORB_ACTIONS.firstOrNull { it.key == key && Build.VERSION.SDK_INT >= it.minSdk } }
        /** How many sit on the inner curve; the rest go on the outer one. */
        private val inner = if (actions.size <= 6) 0 else minOf(5, actions.size * 2 / 5)
        private val rings = if (inner == 0) floatArrayOf(124f) else floatArrayOf(92f, 160f)
        private val radius get() = (rings.last() + 40) * density
        private var grown = 0f

        private fun anchor(): Pair<Float, Float> = when (side) {
            1 -> width.toFloat() to along.coerceIn(radius, maxOf(radius, height - radius))
            2 -> 0f to along.coerceIn(radius, maxOf(radius, height - radius))
            3 -> width / 2f to 28 * density
            else -> width / 2f to height - 16 * density
        }

        /** Spread evenly over the half circle that faces into the screen. */
        private fun centre(i: Int): Pair<Float, Float> {
            val (cx, cy) = anchor()
            val onInner = i < inner
            val count = if (onInner) inner else actions.size - inner
            val at = if (onInner) i else i - inner
            val ring = (if (onInner) rings.first() else rings.last()) * density
            val facing = when (side) { 1 -> 180.0; 2 -> 0.0; 3 -> 90.0; else -> 270.0 }
            val angle = Math.toRadians(facing - 82 + 164.0 * (at + .5) / count.coerceAtLeast(1))
            return cx + ring * kotlin.math.cos(angle).toFloat() to cy + ring * kotlin.math.sin(angle).toFloat()
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            if (!LP.anim) { grown = 1f; return }
            android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 180
                interpolator = android.view.animation.DecelerateInterpolator(1.8f)
                addUpdateListener { grown = it.animatedValue as Float; invalidate() }
                start()
            }
        }

        override fun onDraw(canvas: Canvas) {
            canvas.drawColor((0x80 * grown).toInt() shl 24)
            val (cx, cy) = anchor()
            canvas.save()
            val scale = .7f + .3f * grown
            canvas.scale(scale, scale, cx, cy)
            paint.style = Paint.Style.FILL
            paint.color = 0xF7101012.toInt()
            canvas.drawCircle(cx, cy, radius, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = density
            paint.color = 0x2EFFFFFF
            canvas.drawCircle(cx, cy, radius, paint)
            canvas.drawCircle(cx, cy, 40 * density, paint)
            actions.forEachIndexed { i, action ->
                val (x, y) = centre(i)
                glyph(canvas, action.key, x, y - 6 * density, 10 * density, 0xFFEDEDEA.toInt())
                paint.style = Paint.Style.FILL
                paint.color = 0xFF9A9AA0.toInt()
                paint.textSize = 10 * density
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText(action.label, x, y + 19 * density, paint)
            }
            canvas.restore()
        }

        private fun glyph(canvas: Canvas, key: String, x: Float, y: Float, r: Float, ink: Int) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.6f * density
            paint.strokeCap = Paint.Cap.ROUND
            paint.color = ink
            fun line(a: Float, b: Float, c: Float, d: Float) = canvas.drawLine(x + a * r, y + b * r, x + c * r, y + d * r, paint)
            fun circle(cx: Float, cy: Float, radius: Float) = canvas.drawCircle(x + cx * r, y + cy * r, radius * r, paint)
            fun box(l: Float, t: Float, rt: Float, b: Float) = canvas.drawRoundRect(x + l * r, y + t * r, x + rt * r, y + b * r, r * .2f, r * .2f, paint)
            when (key) {
                "back" -> { line(.4f, -.8f, -.5f, 0f); line(-.5f, 0f, .4f, .8f) }
                "home" -> { line(-.9f, -.05f, 0f, -.85f); line(0f, -.85f, .9f, -.05f); line(-.65f, -.15f, -.65f, .85f); line(-.65f, .85f, .65f, .85f); line(.65f, .85f, .65f, -.15f) }
                "recents" -> { box(-.9f, -.4f, .4f, .9f); line(-.4f, -.85f, .9f, -.85f); line(.9f, -.85f, .9f, .4f) }
                "notifications" -> { line(-.6f, .4f, -.5f, -.3f); line(.6f, .4f, .5f, -.3f); canvas.drawArc(x - .5f * r, y - .85f * r, x + .5f * r, y + .25f * r, 180f, 180f, false, paint); line(-.9f, .45f, .9f, .45f); line(-.2f, .85f, .2f, .85f) }
                "settings" -> { line(-.9f, -.5f, .9f, -.5f); line(-.9f, .5f, .9f, .5f); circle(-.3f, -.5f, .25f); circle(.35f, .5f, .25f) }
                "screenshot" -> { box(-.9f, -.65f, .9f, .75f); circle(0f, .05f, .35f) }
                "lock" -> { box(-.65f, -.05f, .65f, .9f); canvas.drawArc(x - .45f * r, y - .85f * r, x + .45f * r, y + .2f * r, 180f, 180f, false, paint) }
                "power" -> { canvas.drawArc(x - .8f * r, y - .7f * r, x + .8f * r, y + .9f * r, 305f, 290f, false, paint); line(0f, -.95f, 0f, 0f) }
                "camera" -> { box(-.95f, -.5f, .95f, .75f); line(-.35f, -.5f, -.15f, -.85f); line(-.15f, -.85f, .15f, -.85f); line(.15f, -.85f, .35f, -.5f); circle(0f, .12f, .32f) }
                "space" -> { line(0f, -.95f, .8f, -.6f); line(.8f, -.6f, .65f, .35f); line(.65f, .35f, 0f, .95f); line(0f, .95f, -.65f, .35f); line(-.65f, .35f, -.8f, -.6f); line(-.8f, -.6f, 0f, -.95f) }
                "tv" -> { box(-.95f, -.45f, .95f, .75f); line(-.5f, -.9f, 0f, -.45f); line(.5f, -.9f, 0f, -.45f) }
                else -> { line(-.5f, -.9f, .5f, -.9f); line(.5f, -.9f, .25f, -.25f); line(.25f, -.25f, .25f, .9f); line(.25f, .9f, -.25f, .9f); line(-.25f, .9f, -.25f, -.25f); line(-.25f, -.25f, -.5f, -.9f) }
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_UP) {
                val hit = actions.indices.firstOrNull { val (x, y) = centre(it); hypot(event.x - x, event.y - y) < 30 * density }
                val (cx, cy) = anchor()
                val far = hypot(event.x - cx, event.y - cy)
                if (hit != null) { orbBuzz(context); run(actions[hit].key) } else if (far > radius || far < 40 * density) closeMenu()
            }
            return true
        }
    }

    private fun accentArgb(): Int {
        val c = if (LP.orbColor != 0) androidx.compose.ui.graphics.Color(LP.orbColor) else LP.accentColor
        return android.graphics.Color.argb(255, (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())
    }
}
