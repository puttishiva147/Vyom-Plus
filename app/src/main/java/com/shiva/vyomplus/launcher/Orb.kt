package com.shiva.vyomplus.launcher

/* The edge sidebar: a swipe from one edge opens a turning wheel of phone actions, drawn over every app by the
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
    OrbAction("vani", "Vyom Vani"), OrbAction("cursor", "Live cursor"),
)
const val ORB_MAX = 16
private val ORB_SECTIONS = listOf("Navigate", "Tools", "Apps", "Notes")

/** The wheel's sections in their saved order; false means hidden. */
fun orbSections(): List<Pair<String, Boolean>> {
    val saved = LP.orbSections.split(',').filter { it.isNotBlank() }.map { it.removePrefix("-") to !it.startsWith("-") }.filter { it.first in ORB_SECTIONS }
    return saved + ORB_SECTIONS.filter { name -> saved.none { it.first == name } }.map { it to true }
}

/** The apps kept on the sidebar; the phone, messages, browser and camera until others are chosen. */
fun sideApps(context: Context): List<String> {
    val pm = context.packageManager
    val chosen = LP.sideApps.split(',').filter { it.isNotBlank() }.ifEmpty {
        listOf("com.whatsapp", "com.google.android.youtube", "org.telegram.messenger", "com.twitter.android", "com.ubercab") + listOf(Intent(Intent.ACTION_DIAL), Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:")),
            Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com")), Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            .mapNotNull { pm.resolveActivity(it, 0)?.activityInfo?.packageName }.distinct()
    }
    return chosen.filter { it !in LP.hidden && pm.getLaunchIntentForPackage(it) != null }.take(12)
}

/** What a tap, double tap or hold on the orb can do. The position in this list is what is saved. */
val ORB_DOES: List<Pair<String, String>> = listOf("menu" to "Open the ring", "none" to "Nothing") + ORB_ACTIONS.map { it.key to it.label }

fun orbItems(): List<String> = LP.orbItems.split(',').filter { key -> ORB_ACTIONS.any { it.key == key } }
    .ifEmpty { ORB_ACTIONS.map { it.key } }.take(ORB_MAX)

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
    private var menu: View? = null
    private var section = 0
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

    /** The four sections of the wheel. What is switched off in Settings stays off. */
    private fun wheels(): List<Wheel> {
        val on = orbItems()
        fun actions(vararg keys: String) = keys.sortedBy { on.indexOf(it) }.mapNotNull { key ->
            ORB_ACTIONS.firstOrNull { it.key == key && key in on && Build.VERSION.SDK_INT >= it.minSdk }?.let { Spoke(it.key, it.label) }
        }
        val pm = service.packageManager
        val apps = sideApps(service).mapNotNull { pkg ->
            try { Spoke(pkg, pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(), pm.getApplicationIcon(pkg)) } catch (e: Exception) { null }
        }
        val every = listOf(
            Wheel("Navigate", actions("back", "home", "recents", "settings", "notifications", "vani", "cursor")),
            Wheel("Tools", actions("screenshot", "lock", "torch", "power", "camera", "tv", "space")),
            Wheel("Apps", apps),
            Wheel("Notes", listOf(Spoke("quick", "Quick note"), Spoke("create", "New note"), Spoke("voice", "Voice note"), Spoke("saved", "Saved notes"), Spoke("recent", "Recent notes"))),
        )
        return orbSections().filter { it.second }.mapNotNull { (name, _) -> every.firstOrNull { it.name == name } }.ifEmpty { every }
    }

    private fun openMenu(side: Int = LP.orbEdge) {
        closeMenu()
        // It takes focus while open, so that the Back key closes it.
        val p = params(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        p.flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        button?.visibility = View.INVISIBLE
        val wheels = wheels()
        section = section.coerceIn(0, wheels.size - 1)
        val wheel = OrbitWheel(
            service, wheels, side == 2, LP.orbScale / 100f, LP.orbAlpha, LP.orbPos, section,
            onSection = { section = it },
            onRun = { spoke -> if (spoke.icon != null) openApp(spoke.key) else run(spoke.key) },
            onClose = ::closeMenu,
        )
        menu = try { wheel.also { windows.addView(it, p) } }
        catch (e: Exception) { com.shiva.vyomplus.Health.note(service, "orb", e); button?.visibility = View.VISIBLE; null }
    }

    private fun closeMenu() {
        menu?.let { try { windows.removeView(it) } catch (e: Exception) {} }
        menu = null
        button?.visibility = View.VISIBLE
    }

    private fun run(key: String) {
        closeMenu()
        if ((key == "notifications" || key == "settings") && LP.pullPanel && VyomPlusA11y.instance != null) {
            VyomPlusA11y.instance?.openPulled(key == "notifications")
            return
        }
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
            "vani" -> { button?.postDelayed({ Vani.show(service) }, 120); return }
            "cursor" -> { button?.postDelayed({ VaniCursor.start(service) }, 180); return }
            "camera" -> {
                val usual = service.packageManager.resolveActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), 0)?.activityInfo?.packageName
                // A locked camera app still asks for the PIN.
                if (usual != null && usual in LP.lockedApps) UnlockActivity.deliver(service, usual, null)
                else start(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
                return
            }
            "quick", "create", "voice", "saved", "recent" -> { start(Intent(service, NotesActivity::class.java).putExtra("mode", key)); return }
            "space" -> { start(Intent(service, com.shiva.vyomplus.space.SpaceActivity::class.java)); return }
            "tv" -> { start(Intent(service, com.shiva.vyomplus.ConnectActivity::class.java)); return }
            else -> return
        }
        // A moment for the ring to disappear, so it is not in the screenshot.
        // Focus must be back with the app underneath before it is asked to do anything.
        button?.postDelayed({ service.performGlobalAction(global) }, if (key == "screenshot") 400L else 180L)
    }

    private fun openApp(pkg: String) {
        closeMenu()
        if (pkg in LP.lockedApps) UnlockActivity.deliver(service, pkg, null)
        else service.packageManager.getLaunchIntentForPackage(pkg)?.let(::start)
    }

    private fun start(intent: Intent) {
        try { service.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { toast(service, "Could not open that") }
    }
}
