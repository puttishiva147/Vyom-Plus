package com.shiva.vyomplus.launcher

/* The edge sidebar: a swipe from one edge opens a slim rail of phone actions, drawn over every app by the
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
    OrbAction("notes", "Notes"), OrbAction("power", "Power"), OrbAction("camera", "Camera"), OrbAction("space", "My Space"), OrbAction("tv", "TV remote"),
)
const val ORB_MAX = 12
private val SIDE_DEFAULT = listOf("back", "home", "recents", "notes", "tv", "settings", "notifications", "screenshot", "lock")

/** The apps kept on the sidebar; the phone, messages, browser and camera until others are chosen. */
fun sideApps(context: Context): List<String> {
    val pm = context.packageManager
    val chosen = LP.sideApps.split(',').filter { it.isNotBlank() }.ifEmpty {
        listOf(Intent(Intent.ACTION_DIAL), Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:")),
            Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com")), Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            .mapNotNull { pm.resolveActivity(it, 0)?.activityInfo?.packageName }.distinct()
    }
    return chosen.filter { it !in LP.hidden && pm.getLaunchIntentForPackage(it) != null }.take(6)
}

/** What a tap, double tap or hold on the orb can do. The position in this list is what is saved. */
val ORB_DOES: List<Pair<String, String>> = listOf("menu" to "Open the ring", "none" to "Nothing") + ORB_ACTIONS.map { it.key to it.label }

fun orbItems(): List<String> = LP.orbItems.split(',').filter { key -> ORB_ACTIONS.any { it.key == key } }
    .ifEmpty { SIDE_DEFAULT }.take(ORB_MAX)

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
        showHandle(LP.orbEdge)
    }

    fun hide() {
        closeMenu()
        button?.let { try { windows.removeView(it) } catch (e: Exception) {} }
        button = null
        torch.stop()
    }

    /** A thin mark on one edge: swipe inward to open, slide along the edge to move it. */
    @SuppressLint("ClickableViewAccessibility")
    private fun showHandle(side: Int) {
        val screen = service.resources.displayMetrics
        val upright = side <= 2
        val long = (110 * density * LP.orbScale / 100).toInt()
        val thick = (20 * density).toInt()
        val span = (if (upright) screen.heightPixels else screen.widthPixels) - long
        val p = params(if (upright) thick else long, if (upright) long else thick)
        p.x = when (side) { 1 -> screen.widthPixels - thick; 2 -> 0; else -> span * LP.orbPos / 100 }
        p.y = when (side) { 3 -> (36 * density).toInt(); 4 -> (screen.heightPixels * .93f).toInt(); else -> span * LP.orbPos / 100 }
        val view = object : View(service) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            private var fromX = 0f
            private var fromY = 0f
            private var start = 0
            private var mode = 0 // 0 undecided, 1 opened, 2 being moved
            override fun onDraw(canvas: Canvas) {
                val bar = 4 * density
                val length = (if (upright) height else width) * .6f
                val box = when (side) {
                    1 -> RectF(width - bar - 2 * density, (height - length) / 2, width - 2 * density, (height + length) / 2)
                    2 -> RectF(2 * density, (height - length) / 2, bar + 2 * density, (height + length) / 2)
                    3 -> RectF((width - length) / 2, 2 * density, (width + length) / 2, bar + 2 * density)
                    else -> RectF((width - length) / 2, height - bar - 2 * density, (width + length) / 2, height - 2 * density)
                }
                paint.color = ((LP.orbAlpha * 2.55f * .6f).toInt() shl 24) or 0xFFFFFF
                canvas.drawRoundRect(box, bar / 2, bar / 2, paint)
            }
            override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
                // Keeps the phone's own back gesture off this short stretch of the edge.
                if (Build.VERSION.SDK_INT >= 29) systemGestureExclusionRects = listOf(android.graphics.Rect(0, 0, width, height))
            }
            override fun onTouchEvent(event: MotionEvent): Boolean {
                val dx = event.rawX - fromX
                val dy = event.rawY - fromY
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { fromX = event.rawX; fromY = event.rawY; start = if (upright) p.y else p.x; mode = 0 }
                    MotionEvent.ACTION_MOVE -> {
                        val inward = when (side) { 1 -> -dx; 2 -> dx; 3 -> dy; else -> -dy }
                        val along = if (upright) dy else dx
                        if (mode == 0 && inward > 22 * density && inward > kotlin.math.abs(along)) { mode = 1; orbBuzz(context); openMenu(side) }
                        else if (mode == 0 && kotlin.math.abs(along) > 24 * density) { mode = 2; orbBuzz(context) }
                        if (mode == 2) {
                            val at = (start + along).toInt().coerceIn(0, span.coerceAtLeast(0))
                            if (upright) p.y = at else p.x = at
                            try { windows.updateViewLayout(this, p) } catch (e: Exception) {}
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        if (mode == 2 && span > 0) LP.putInt("orbPos", (if (upright) p.y else p.x) * 100 / span)
                }
                return true
            }
        }
        button = try { view.also { windows.addView(it, p) } }
        catch (e: Exception) { com.shiva.vyomplus.Health.note(service, "orb", e); null }
    }

    private fun openMenu(side: Int = LP.orbEdge) {
        closeMenu()
        val p = params(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        button?.visibility = View.INVISIBLE
        menu = try { MenuView(service, side).also { windows.addView(it, p) } }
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
            "notes" -> { start(Intent(service, NotesActivity::class.java)); return }
            "space" -> { start(Intent(service, com.shiva.vyomplus.space.SpaceActivity::class.java)); return }
            "tv" -> { start(Intent(service, com.shiva.vyomplus.ConnectActivity::class.java)); return }
            else -> return
        }
        // A moment for the ring to disappear, so it is not in the screenshot.
        button?.postDelayed({ service.performGlobalAction(global) }, if (key == "screenshot") 250L else 0L)
    }

    private fun openApp(pkg: String) {
        closeMenu()
        if (pkg in LP.lockedApps) UnlockActivity.deliver(service, pkg, null)
        else service.packageManager.getLaunchIntentForPackage(pkg)?.let(::start)
    }

    private fun start(intent: Intent) {
        try { service.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { toast(service, "Could not open that") }
    }

    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    private inner class MenuView(context: Context, private val side: Int) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val actions = orbItems().mapNotNull { key -> ORB_ACTIONS.firstOrNull { it.key == key && Build.VERSION.SDK_INT >= it.minSdk } }
        private val upright = side <= 2
        private var grown = 0f
        private val apps = sideApps(context).mapNotNull { pkg -> try { pkg to context.packageManager.getApplicationIcon(pkg) } catch (e: Exception) { null } }
        private val scale = LP.orbScale / 100f
        private val total get() = actions.size + apps.size

        // Upright: actions in one column, apps beside them. Lying down: rows of six, apps last.
        private val columns get() = if (upright) (if (apps.isEmpty()) 1 else 2) else 6
        private val actionRows get() = (actions.size + 5) / 6
        private val rows get() = if (upright) maxOf(actions.size, apps.size, 1) else actionRows + (apps.size + 5) / 6
        private val cellW get() = if (upright) 62 * density * scale else (width - 24 * density) / 6 * minOf(scale, 1f)
        private val cellH get() = if (upright) minOf(60 * density * scale, (height * .84f) / rows) else 64 * density * scale

        /** A slim rail on the chosen edge, level with where the handle sits. */
        private fun rail(): RectF {
            val w = cellW * columns + 8 * density
            val h = cellH * rows + 16 * density
            val top = ((height - h) * LP.orbPos / 100f).coerceIn(32 * density, maxOf(32 * density, height - h - 16 * density))
            return when (side) {
                1 -> RectF(width - w - 8 * density, top, width - 8 * density, top + h)
                2 -> RectF(8 * density, top, w + 8 * density, top + h)
                3 -> RectF((width - w) / 2, 40 * density, (width + w) / 2, 40 * density + h)
                else -> RectF((width - w) / 2, height - h - 56 * density, (width + w) / 2, height - 56 * density)
            }
        }

        private fun centre(i: Int): Pair<Float, Float> {
            val r = rail()
            val app = i - actions.size
            val column: Int
            val row: Int
            if (upright) {
                // The apps take the column nearest the thumb.
                column = if (app < 0) (if (side == 1 || apps.isEmpty()) 0 else 1) else (if (side == 1) 1 else 0)
                row = if (app < 0) i else app
            } else {
                column = if (app < 0) i % 6 else app % 6
                row = if (app < 0) i / 6 else actionRows + app / 6
            }
            return r.left + 4 * density + cellW * (column + .5f) to r.top + 8 * density + cellH * (row + .5f)
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            if (!LP.anim) { grown = 1f; return }
            android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 190
                interpolator = android.view.animation.DecelerateInterpolator(2f)
                addUpdateListener { grown = it.animatedValue as Float; invalidate() }
                start()
            }
        }

        override fun onDraw(canvas: Canvas) {
            canvas.drawColor((0x66 * grown).toInt() shl 24)
            val box = rail()
            val away = (1f - grown) * 90 * density
            canvas.save()
            canvas.translate(when (side) { 1 -> away; 2 -> -away; else -> 0f }, when (side) { 3 -> -away; 4 -> away; else -> 0f })
            paint.style = Paint.Style.FILL
            paint.color = ((LP.orbAlpha * 2.55f).toInt() shl 24) or 0x161619
            canvas.drawRoundRect(box, 26 * density, 26 * density, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = density
            paint.color = 0x24FFFFFF
            canvas.drawRoundRect(box, 26 * density, 26 * density, paint)
            actions.forEachIndexed { i, action ->
                val (x, y) = centre(i)
                glyph(canvas, action.key, x, y - 7 * density, 9.5f * density, 0xFFF2F2EF.toInt())
                paint.style = Paint.Style.FILL
                paint.color = 0xFF8E8E95.toInt()
                paint.textSize = 9 * density
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText(action.label, x, y + 18 * density, paint)
            }
            apps.forEachIndexed { i, (_, icon) ->
                val (x, y) = centre(actions.size + i)
                val half = minOf(19 * density * scale, cellH * .36f)
                icon.setBounds((x - half).toInt(), (y - half).toInt(), (x + half).toInt(), (y + half).toInt())
                icon.draw(canvas)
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
                "notes" -> { box(-.7f, -.9f, .7f, .9f); line(-.35f, -.4f, .35f, -.4f); line(-.35f, 0f, .35f, 0f); line(-.35f, .4f, .1f, .4f) }
                else -> { line(-.5f, -.9f, .5f, -.9f); line(.5f, -.9f, .25f, -.25f); line(.25f, -.25f, .25f, .9f); line(.25f, .9f, -.25f, .9f); line(-.25f, .9f, -.25f, -.25f); line(-.25f, -.25f, -.5f, -.9f) }
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_UP) {
                val hit = (0 until total).firstOrNull { val (x, y) = centre(it); kotlin.math.abs(event.x - x) < cellW / 2 && kotlin.math.abs(event.y - y) < cellH / 2 }
                if (hit != null) { orbBuzz(context); if (hit < actions.size) run(actions[hit].key) else openApp(apps[hit - actions.size].first) } else if (!rail().contains(event.x, event.y)) closeMenu()
            }
            return true
        }
    }

    private fun accentArgb(): Int {
        val c = if (LP.orbColor != 0) androidx.compose.ui.graphics.Color(LP.orbColor) else LP.accentColor
        return android.graphics.Color.argb(255, (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())
    }
}
