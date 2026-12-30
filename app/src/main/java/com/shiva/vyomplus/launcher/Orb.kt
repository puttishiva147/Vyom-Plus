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
    private var button: ButtonView? = null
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

    private fun openMenu() {
        closeMenu()
        val p = params(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        button?.visibility = View.INVISIBLE
        menu = try { MenuView(service).also { windows.addView(it, p) } }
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
            duration = 460
            interpolator = android.view.animation.OvershootInterpolator(1.5f)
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
        private val rest = Runnable { if (LP.orbIdle) animate().alpha(LP.orbAlpha / 100f * .65f).setDuration(400).start() }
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
            val disc = c * .82f
            paint.style = Paint.Style.FILL
            // A soft shadow lifts it off whatever is behind.
            paint.shader = android.graphics.RadialGradient(c, c + c * .06f, c,
                intArrayOf(0x66000000, 0x66000000, 0x00000000), floatArrayOf(0f, .8f, 1f), android.graphics.Shader.TileMode.CLAMP)
            canvas.drawCircle(c, c + c * .06f, c * .94f, paint)
            // Dark polished glass, lit from the upper left; "Solid" is the same body in the accent colour.
            val light = if (style == 1) blend(accent, -1, .35f) else 0xFF3A3B42.toInt()
            val deep = if (style == 1) blend(accent, 0xFF000000.toInt(), .25f) else 0xFF0C0C0F.toInt()
            paint.color = -1
            paint.shader = android.graphics.RadialGradient(c * .68f, c * .6f, disc * 1.5f, light, deep, android.graphics.Shader.TileMode.CLAMP)
            canvas.drawCircle(c, c, disc, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = c * .035f
            paint.shader = android.graphics.LinearGradient(c - disc, c - disc, c + disc, c + disc,
                intArrayOf(0xCCFFFFFF.toInt(), 0x1AFFFFFF, 0x66FFFFFF), null, android.graphics.Shader.TileMode.CLAMP)
            canvas.drawCircle(c, c, disc, paint)
            paint.shader = null
            paint.style = Paint.Style.FILL
            when (style) {
                0 -> {
                    // The Vyom+ mark in dots.
                    val pitch = c * .145f
                    fun dot(col: Int, row: Int, color: Int) { paint.color = color; canvas.drawCircle(c + (col - 3) * pitch, c + (row - 2) * pitch, pitch * .4f, paint) }
                    for (row in 0..3) { dot(row, row, -1); dot(6 - row, row, -1) }
                    for ((col, row) in listOf(5 to 3, 4 to 4, 5 to 4, 6 to 4, 5 to 5)) dot(col, row, accent)
                }
                2 -> {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = c * .07f
                    paint.color = accent
                    canvas.drawCircle(c, c, c * .42f, paint)
                    paint.style = Paint.Style.FILL
                    paint.color = -1
                    canvas.drawCircle(c, c, c * .09f, paint)
                }
                else -> {
                    paint.color = if (style == 1) -1 else accent
                    canvas.drawCircle(c, c, c * .2f, paint)
                    paint.color = paint.color and 0x00FFFFFF or 0x33000000
                    canvas.drawCircle(c, c, c * .34f, paint)
                }
            }
        }

        private fun blend(a: Int, b: Int, t: Float): Int {
            fun part(shift: Int) = ((a ushr shift and 255) * (1 - t) + (b ushr shift and 255) * t).toInt() shl shift
            return 0xFF000000.toInt() or part(16) or part(8) or part(0)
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
    private inner class MenuView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val actions = orbItems().mapNotNull { key -> ORB_ACTIONS.firstOrNull { it.key == key && Build.VERSION.SDK_INT >= it.minSdk } }
        private val columns = if (actions.size <= 4) actions.size.coerceAtLeast(1) else if (actions.size <= 6 || actions.size == 9) 3 else 4
        private val rows = (actions.size + columns - 1) / columns

        private fun panel(): RectF {
            val w = minOf(width - 32 * density, columns * 90 * density + 24 * density)
            val h = rows * 92 * density + 28 * density
            return RectF((width - w) / 2f, (height - h) / 2f, (width + w) / 2f, (height + h) / 2f)
        }

        private fun centre(i: Int): Pair<Float, Float> {
            val p = panel()
            val cell = (p.width() - 16 * density) / columns
            return p.left + 8 * density + cell * (i % columns + .5f) to p.top + 14 * density + 92 * density * (i / columns) + 34 * density
        }

        /** A soft colour for each kind of action, so they are found by colour as well as by picture. */
        private fun tint(key: String) = when (key) {
            "back", "home", "recents" -> 0xFF7AA2FF
            "notifications", "settings" -> 0xFFB893FF
            "screenshot", "camera" -> 0xFF5FD0B5
            "lock", "power" -> 0xFFFF8A80
            "torch" -> 0xFFFFC857
            else -> 0xFF8FD16A
        }.toInt()

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            alpha = 0f; scaleX = .94f; scaleY = .94f
            animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).start()
        }

        override fun onDraw(canvas: Canvas) {
            canvas.drawColor(0x8A000000.toInt())
            paint.style = Paint.Style.FILL
            paint.color = 0xF21B1B20.toInt()
            canvas.drawRoundRect(panel(), 30 * density, 30 * density, paint)
            actions.forEachIndexed { i, action ->
                val (x, y) = centre(i)
                val half = 28 * density
                paint.style = Paint.Style.FILL
                paint.color = tint(action.key) and 0x00FFFFFF or 0x2E000000
                canvas.drawRoundRect(x - half, y - half, x + half, y + half, 20 * density, 20 * density, paint)
                glyph(canvas, action.key, x, y, 12 * density, tint(action.key))
                paint.style = Paint.Style.FILL
                paint.color = 0xFFEDEDEA.toInt()
                paint.textSize = 11.5f * density
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText(action.label, x, y + half + 17 * density, paint)
            }
        }

        private fun glyph(canvas: Canvas, key: String, x: Float, y: Float, r: Float, ink: Int) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2 * density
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
                val hit = actions.indices.firstOrNull { val (x, y) = centre(it); hypot(event.x - x, event.y - y) < 40 * density }
                if (hit == null) { if (!panel().contains(event.x, event.y)) closeMenu() } else { orbBuzz(context); run(actions[hit].key) }
            }
            return true
        }
    }

    private fun accentArgb(): Int {
        val c = if (LP.orbColor != 0) androidx.compose.ui.graphics.Color(LP.orbColor) else LP.accentColor
        return android.graphics.Color.argb(255, (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())
    }
}
