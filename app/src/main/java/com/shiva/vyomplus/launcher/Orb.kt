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
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private class OrbAction(val key: String, val label: String, val minSdk: Int = 26)

private val ORB_ACTIONS = listOf(
    OrbAction("back", "Back"), OrbAction("home", "Home"), OrbAction("recents", "Recents"), OrbAction("notifications", "Alerts"),
    OrbAction("settings", "Controls"), OrbAction("screenshot", "Capture", 28), OrbAction("lock", "Lock", 28), OrbAction("torch", "Torch"),
)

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
        p.x = if (store.getBoolean("right", true)) screen.widthPixels - size else 0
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
            else -> { torch.toggle(); return }
        }
        // A moment for the ring to disappear, so it is not in the screenshot.
        button?.postDelayed({ service.performGlobalAction(global) }, if (key == "screenshot") 250L else 0L)
    }

    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    private inner class ButtonView(context: Context, private val p: WindowManager.LayoutParams) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var dragging = false
        private val rest = Runnable { animate().alpha(LP.orbAlpha / 100f * .6f).setDuration(400).start() }

        init {
            contentDescription = "Vyom Orb"
            alpha = LP.orbAlpha / 100f
            postDelayed(rest, 3000)
        }

        override fun onDraw(canvas: Canvas) {
            val c = width / 2f
            val accent = accentArgb()
            paint.style = Paint.Style.FILL
            paint.color = 0xE6101013.toInt()
            canvas.drawCircle(c, c, c * .86f, paint)
            // Orbit and satellite, the same signature as Vyom+ folders.
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = c * .07f
            paint.strokeCap = Paint.Cap.ROUND
            paint.color = 0x55EDEDEA
            canvas.drawCircle(c, c, c * .84f, paint)
            paint.color = accent
            val r = c * .56f
            canvas.drawArc(RectF(c - r, c - r, c + r, c + r), 290f, 220f, false, paint)
            paint.style = Paint.Style.FILL
            canvas.drawCircle(c + r * cos(Math.toRadians(250.0)).toFloat(), c + r * sin(Math.toRadians(250.0)).toFloat(), c * .09f, paint)
            paint.color = 0xFFEDEDEA.toInt()
            canvas.drawCircle(c, c, c * .2f, paint)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    removeCallbacks(rest); animate().cancel(); alpha = 1f
                    downX = event.rawX; downY = event.rawY; startX = p.x; startY = p.y; dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (!dragging && hypot(dx, dy) > ViewConfiguration.get(context).scaledTouchSlop) dragging = true
                    if (dragging) { p.x = startX + dx.toInt(); p.y = startY + dy.toInt(); windows.updateViewLayout(this, p) }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (dragging) {
                        val screen = context.resources.displayMetrics
                        val right = p.x + width / 2 > screen.widthPixels / 2
                        p.x = if (right) screen.widthPixels - width else 0
                        windows.updateViewLayout(this, p)
                        store.edit().putBoolean("right", right).putFloat("y", (p.y.toFloat() / screen.heightPixels).coerceIn(.03f, .9f)).apply()
                    } else if (event.actionMasked == MotionEvent.ACTION_UP) openMenu()
                    postDelayed(rest, 3000)
                }
            }
            return true
        }
    }

    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    private inner class MenuView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val actions = ORB_ACTIONS.filter { Build.VERSION.SDK_INT >= it.minSdk }
        private fun ringRadius() = minOf(width, height) * .34f
        private fun itemRadius() = 31 * density
        private fun centre(i: Int): Pair<Float, Float> {
            val angle = Math.toRadians(-90.0 + i * 360.0 / actions.size)
            return width / 2f + ringRadius() * cos(angle).toFloat() to height / 2f + ringRadius() * sin(angle).toFloat()
        }

        override fun onDraw(canvas: Canvas) {
            canvas.drawColor(0xB3000000.toInt())
            val accent = accentArgb()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = density
            paint.color = 0x40EDEDEA
            canvas.drawCircle(width / 2f, height / 2f, ringRadius(), paint)
            paint.color = accent
            canvas.drawCircle(width / 2f, height / 2f, 30 * density, paint)
            paint.style = Paint.Style.FILL
            canvas.drawCircle(width / 2f, height / 2f, 7 * density, paint)
            actions.forEachIndexed { i, action ->
                val (x, y) = centre(i)
                paint.style = Paint.Style.FILL
                paint.color = 0xF2141418.toInt()
                canvas.drawCircle(x, y, itemRadius(), paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = density
                paint.color = 0x55EDEDEA
                canvas.drawCircle(x, y, itemRadius(), paint)
                glyph(canvas, action.key, x, y, 12 * density)
                paint.style = Paint.Style.FILL
                paint.color = 0xFFEDEDEA.toInt()
                paint.textSize = 11 * density
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText(action.label, x, y + itemRadius() + 15 * density, paint)
            }
        }

        private fun glyph(canvas: Canvas, key: String, x: Float, y: Float, r: Float) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2 * density
            paint.strokeCap = Paint.Cap.ROUND
            paint.color = 0xFFEDEDEA.toInt()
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
                else -> { line(-.5f, -.9f, .5f, -.9f); line(.5f, -.9f, .25f, -.25f); line(.25f, -.25f, .25f, .9f); line(.25f, .9f, -.25f, .9f); line(-.25f, .9f, -.25f, -.25f); line(-.25f, -.25f, -.5f, -.9f) }
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_UP) {
                val hit = actions.indices.firstOrNull { val (x, y) = centre(it); hypot(event.x - x, event.y - y) < itemRadius() * 1.4f }
                if (hit == null) closeMenu() else run(actions[hit].key)
            }
            return true
        }
    }

    private fun accentArgb(): Int {
        val c = LP.accentColor
        return android.graphics.Color.argb(255, (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())
    }
}
