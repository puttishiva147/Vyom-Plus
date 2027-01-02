package com.shiva.vyomplus.launcher

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.KeyEvent
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.shiva.vyomplus.ui.Motion
import com.shiva.vyomplus.ui.Vx
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.shiva.vyomplus.ui.VyomPlusTheme

internal class PanelOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    init { saved.performRestore(null); registry.currentState = Lifecycle.State.RESUMED }
    fun end() { registry.currentState = Lifecycle.State.DESTROYED }
    fun pause() { registry.currentState = Lifecycle.State.CREATED }
    fun resume() { registry.currentState = Lifecycle.State.RESUMED }
}

/**
 * Pulling down from the top opens Vyom+ over any app: notifications on the left of the camera,
 * the control centre on the right.
 */
class PullPanel(private val service: AccessibilityService) {
    private val windows = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val edges = ArrayList<View>()
    private var panel: View? = null
    private var homeKey: BroadcastReceiver? = null
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    private fun params(w: Int, h: Int, at: Int = Gravity.END, keys: Boolean = false) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        (if (keys) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or at
        if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        if (Build.VERSION.SDK_INT >= 30) fitInsetsTypes = 0
    }

    val shown get() = edges.isNotEmpty()

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        hide()
        // Sideways, the top edge belongs to the video or game.
        if (service.resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT) return
        val screen = service.resources.displayMetrics
        val bar = service.resources.getIdentifier("status_bar_height", "dimen", "android")
            .let { if (it > 0) service.resources.getDimensionPixelSize(it) else (28 * screen.density).toInt() }
        // The two halves together leave no gap where Android's own shade could be caught instead.
        for (left in listOf(true, false)) {
            val view = object : View(service) {
                private var downY = 0f
                private var pulled = false
                override fun onTouchEvent(event: MotionEvent): Boolean {
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> { downY = event.rawY; pulled = false; if (panel == null) Frost.capture(service)
                            touchedAt = android.os.SystemClock.uptimeMillis(); touchedLeft = left
                            main.removeCallbacks(watchShade); main.postDelayed(watchShade, 60) }
                        MotionEvent.ACTION_MOVE -> if (event.rawY - downY > 3 * screen.density) { pulled = true; open(left); dismissSystemShade() }
                        // Some phones open their shade as the finger lifts, or take the touch away to do it.
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                            if (pulled) sendShadeAway()
                            // Taken away mid-swipe: the phone wants it for its own shade, so Vyom+ opens over that at once.
                            else if (event.actionMasked == MotionEvent.ACTION_CANCEL) { open(left); sendShadeAway() }
                            else if (event.actionMasked == MotionEvent.ACTION_UP && kotlin.math.abs(event.rawX - screen.widthPixels / 2) < 48 * screen.density)
                                if (event.eventTime - event.downTime > 450) Vani.show(service) else VyomPlusA11y.instance?.tapNotch()
                    }
                    return true
                }
                override fun onConfigurationChanged(newConfig: Configuration) { post { if (this in edges) this@PullPanel.show() } }
            }
            // A swipe that starts under the status bar never reaches the phone's own shade.
            val reach = if (LP.pullBelow) bar + (24 * screen.density).toInt() else bar
            windows.addView(view, params(screen.widthPixels / 2, reach, if (left) Gravity.START else Gravity.END))
            edges.add(view)
        }
        main.removeCallbacks(warm)
        main.postDelayed(warm, 3500)
    }

    fun hide() {
        close()
        edges.forEach { try { windows.removeView(it) } catch (e: Exception) {} }
        edges.clear()
    }

    /** Some phones pull their own shade down from the same swipe; it is sent away again. */
    private fun dismissSystemShade() {
        if (Build.VERSION.SDK_INT >= 31) service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
    }

    /** The notch window asks for a panel directly. */
    fun openPanel(left: Boolean) {
        Frost.capture(service)
        main.postDelayed({ open(left) }, 120)
    }

    private val away = Runnable { dismissSystemShade() }

    private var touchedAt = 0L
    companion object {
        /** When the phone's own shade was last asked for on purpose. */
        var wantedAt = 0L
        fun wantSystem() { wantedAt = android.os.SystemClock.uptimeMillis() }
    }
    private var touchedLeft = false
    private val watchShade = object : Runnable {
        override fun run() {
            guardShade()
            if (android.os.SystemClock.uptimeMillis() - touchedAt < 3000) main.postDelayed(this, 35)
        }
    }

    /** Told apart from the power menu and other full-screen parts of the system by what is in it. */
    private fun looksLikeShade(root: android.view.accessibility.AccessibilityNodeInfo): Boolean {
        val queue = ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>().apply { add(root) }
        var looked = 0
        while (queue.isNotEmpty() && looked++ < 250) {
            val node = queue.removeFirst()
            val id = node.viewIdResourceName?.substringAfter('/').orEmpty()
            if (node.isVisibleToUser && (id.contains("qs") || id.contains("quick") || id.contains("notification_stack") || id.contains("shade_header"))) return true
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }
        return false
    }

    /** True while the phone's notification shade or quick settings cover the screen. */
    private fun shadeOpen(): Boolean = try {
        val tall = service.resources.displayMetrics.heightPixels * .3f
        service.windows.any { w ->
            val box = android.graphics.Rect()
            w.getBoundsInScreen(box)
            val root = if (box.height() > tall) w.root else null
            root?.packageName?.toString() == "com.android.systemui" && looksLikeShade(root)
        }
    } catch (e: RuntimeException) { false }

    /** Some phones open their own shade whatever covers the status bar, so it is swapped for ours as it appears. */
    private var looked = 0L
    fun guardShade() {
        val now = android.os.SystemClock.uptimeMillis()
        // Reading the windows costs time, so it is not done more often than this.
        if (ShadeSwitch.busy || now - looked < if (panel != null) 150L else if (now - touchedAt < 3000) 25L else 120L) return
        looked = now
        if (!shadeOpen()) { if (now - wantedAt > 1500) wantedAt = 0; return }
        // Asked for by name: left alone until it is closed again.
        if (wantedAt != 0L || !LP.replaceShade || !LP.pullPanel) return
        if (service.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) return
        dismissSystemShade()
        if (panel == null) open(now - touchedAt < 3000 && touchedLeft)
    }

    private fun sendShadeAway() {
        for (after in longArrayOf(0, 120, 300, 550, 850, 1300)) main.postDelayed(away, after)
    }

    /** A panel is built once and afterwards only hidden, so that it opens at once. */
    private class Built(val view: FrameLayout, val life: PanelOwner, val window: WindowManager.LayoutParams, val opens: androidx.compose.runtime.MutableIntState)
    private val cache = HashMap<Boolean, Built>()
    private val flagsAway = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE

    private fun build(left: Boolean): Built? {
        cache[left]?.let { return it }
        val life = PanelOwner()
        val opens = androidx.compose.runtime.mutableIntStateOf(0)
        // An overlay is given no status bar inset, so the room for it is measured here.
        val screen = service.resources.displayMetrics
        val id = service.resources.getIdentifier("status_bar_height", "dimen", "android")
        val top = (if (id > 0) service.resources.getDimensionPixelSize(id) / screen.density else 28f).dp
        // A focused window of its own, so that the Back key reaches it.
        val view = object : FrameLayout(service) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
                if (event.action == KeyEvent.ACTION_UP) close()
                return true
            }
        }.apply {
            setViewTreeLifecycleOwner(life)
            setViewTreeSavedStateRegistryOwner(life)
            isFocusableInTouchMode = true
            // Having focus is what lets the clipboard be read.
            viewTreeObserver.addOnWindowFocusChangeListener { if (it) Clips.grab(service) }
            addView(ComposeView(service).apply {
                setContent {
                    VyomPlusTheme {
                        Box(Modifier.fillMaxSize()) {
                            // The glass stays put; only what is on it slides in.
                            Frost.Background(if (left) Color(0xFF0A0A0C) else if (LP.cQuick != 0) Color(LP.cQuick) else Vx.Graphite)
                            // The glass is shown at once; building the controls waits for the frame after.
                            var ready by remember { mutableStateOf(false) }
                            LaunchedEffect(Unit) { withFrameNanos { }; withFrameNanos { }; ready = true }
                            if (ready) Sliding(opens.intValue) { if (left) NotePanel(::close, top) else QuickPanel(onClose = ::close, onSettings = ::settings, top = top) }
                        }
                    }
                }
            })
        }
        val window = params(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, keys = true)
        window.alpha = 0f
        window.flags = window.flags or flagsAway
        try { windows.addView(view, window) }
        catch (e: Exception) { com.shiva.vyomplus.Health.note(service, "panel", e); life.end(); return null }
        return Built(view, life, window, opens).also { cache[left] = it }
    }

    /** The control centre is painted ahead of the first swipe. */
    private val warm = Runnable {
        if (cache[false] != null || panel != null) return@Runnable
        val made = build(false) ?: return@Runnable
        main.postDelayed({ if (panel !== made.view) made.life.pause() }, 1200)
    }

    private fun open(left: Boolean) {
        if (panel != null) return
        orbBuzz(service, 1)
        Motion.drop()
        val made = build(left) ?: return
        val view = made.view
        val window = made.window
        made.life.resume()
        made.opens.intValue++
        window.alpha = 1f
        window.flags = window.flags and flagsAway.inv()
        try { windows.updateViewLayout(view, window) }
        catch (e: Exception) { com.shiva.vyomplus.Health.note(service, "panel", e); forget(left); return }
        view.requestFocus()
        // While a system tile is being pressed underneath, this window lets the service see past it.
        val flags = window.flags
        ShadeSwitch.letThrough = { through ->
            if (through) main.removeCallbacks(away)
            window.flags = if (through) flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE else flags
            try { windows.updateViewLayout(view, window) } catch (e: Exception) {}
        }
        // Home and Recents do not send a key, only this notice.
        homeKey = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = close() }.also {
            ContextCompat.registerReceiver(service, it, IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS), ContextCompat.RECEIVER_EXPORTED)
        }
        panel = view
        sendShadeAway()
    }

    private fun forget(left: Boolean) {
        val made = cache.remove(left) ?: return
        try { windows.removeView(made.view) } catch (e: Exception) {}
        made.life.end()
    }

    fun drop() {
        main.removeCallbacks(warm)
        close()
        forget(true); forget(false)
    }

    fun close() {
        val view = panel ?: return
        touchedAt = 0
        panel = null
        Frost.drop()
        ShadeSwitch.letThrough = null
        homeKey?.let { try { service.unregisterReceiver(it) } catch (e: Exception) {} }
        homeKey = null
        val made = cache.values.firstOrNull { it.view === view } ?: return
        made.window.alpha = 0f
        made.window.flags = made.window.flags or flagsAway
        try { windows.updateViewLayout(view, made.window) } catch (e: Exception) {}
        // Posted: closing is often asked for from inside the panel's own tap.
        view.post { if (panel !== view) made.life.pause() }
    }

    private fun settings() {
        close()
        open(service, android.content.Intent(service, HomeActivity::class.java).putExtra("vani_open", "settings").addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }

    @Composable
    private fun Sliding(opened: Int, content: @Composable () -> Unit) {
        val t = remember { Animatable(if (Motion.on) .5f else 1f) }
        LaunchedEffect(opened) { if (Motion.on) t.snapTo(.5f); t.animateTo(1f, androidx.compose.animation.core.tween(160, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) }
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = -(1f - t.value) * size.height * .25f; alpha = (t.value * 1.5f).coerceIn(0f, 1f) }) { content() }
    }
}
