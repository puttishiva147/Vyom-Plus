package com.shiva.vyomplus.launcher

/* Puts the Vyom+ lock screen over the phone's own. It is drawn by the accessibility service, so it covers the
   system clock; swiping it away always leaves Android's real lock underneath. */

import androidx.compose.ui.draw.blur
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.app.KeyguardManager
import android.app.PendingIntent
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.platform.LocalDensity
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.WindowManager
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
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
import com.shiva.vyomplus.ui.VyomPlusTheme
import kotlinx.coroutines.delay

/** Compose needs a lifecycle; a window added by a service has to bring its own. */
private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    init { saved.performRestore(null); registry.currentState = Lifecycle.State.RESUMED }
    fun end() { registry.currentState = Lifecycle.State.DESTROYED }
    /** Stopped, Compose draws no more frames but the window keeps its last one. */
    fun pause() { registry.currentState = Lifecycle.State.CREATED }
    fun resume() { registry.currentState = Lifecycle.State.RESUMED }
}

class LockOverlay(private val service: AccessibilityService, private val onGone: () -> Unit) {
    private val windows = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var layout: WindowManager.LayoutParams? = null
    /** Set once the phone's keypad or another app has been asked for; nothing may close it then. */
    var leaving = false; private set
    /** The pictures fade to black while the keypad opens underneath, so nothing jumps back. */
    private var going by mutableStateOf(false)

    /** Built beforehand and not yet seen: it neither shows, takes touches nor acts. */
    private var waitingUnseen = false

    /** Puts an already painted lock in front at once. */
    fun reveal(): Boolean = try {
        val content = view!!
        val params = layout!!
        waitingUnseen = false
        owner?.resume()
        params.alpha = 1f
        params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        windows.updateViewLayout(content, params)
        true
    } catch (e: Exception) { false }

    fun show(unseen: Boolean = false): Boolean = try {
        val life = OverlayOwner()
        val screen = android.util.DisplayMetrics()
        @Suppress("DEPRECATION") windows.defaultDisplay.getRealMetrics(screen)
        val content = ComposeView(service).apply {
            setViewTreeLifecycleOwner(life)
            setViewTreeSavedStateRegistryOwner(life)
            setContent { VyomPlusTheme { Content(screen.widthPixels, screen.heightPixels) } }
        }
        val params = WindowManager.LayoutParams(
            screen.widthPixels, screen.heightPixels, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.OPAQUE,
        )
        if (Build.VERSION.SDK_INT >= 28) params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        if (Build.VERSION.SDK_INT >= 30) params.fitInsetsTypes = 0
        if (unseen) {
            waitingUnseen = true
            params.alpha = 0f
            params.format = PixelFormat.TRANSLUCENT
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        windows.addView(content, params)
        view = content; owner = life; layout = params
        // Painted once, it is then left still.
        if (unseen) content.postDelayed({ if (waitingUnseen) life.pause() }, 1500)
        true
    } catch (e: Exception) { false } // the system lock screen is still there

    private class Waiting(val app: String?, val then: PendingIntent?, val at: Long)

    companion object {
        val vaniAsked = androidx.compose.runtime.mutableIntStateOf(0)
        private var shared: AppRepo? = null
        private var after: Waiting? = null

        /** Opens what was tapped before the PIN, unless the person gave up on unlocking a while ago. */
        fun unlocked(ctx: Context) {
            val waiting = after ?: return
            after = null
            if (android.os.SystemClock.elapsedRealtime() - waiting.at > 60_000) return
            UnlockActivity.deliver(ctx, waiting.app, waiting.then)
        }

        @Synchronized private fun apps(ctx: Context): AppRepo = shared ?: AppRepo(ctx.applicationContext).also { it.reload(); shared = it }

        /** Loads what the next lock screen needs, off the main thread. */
        fun prepare(ctx: Context) {
            Thread {
                try {
                    if (!LockStore.enabled(ctx)) return@Thread
                    val screen = android.util.DisplayMetrics()
                    @Suppress("DEPRECATION") (ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(screen)
                    LockStore.layers(ctx, LockStore.load(ctx), screen.widthPixels, screen.heightPixels)
                    apps(ctx).reload()
                } catch (e: Throwable) {} // it is loaded again when the screen is shown
            }.start()
        }
    }

    fun hide() {
        view?.let { try { windows.removeView(it) } catch (e: Exception) {} }
        owner?.end()
        view = null; owner = null
    }

    @Composable
    private fun Content(width: Int, height: Int) {
        val torch = remember { Torch(service) }
        DisposableEffect(Unit) { torch.start(); onDispose { torch.stop() } }
        val config = remember { LockStore.load(service) }
        val layers = remember { LockStore.layers(service, config, width, height) }
        LaunchedEffect(Unit) {
            val audio = service.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            // A ringing phone takes the screen back.
            val keyguard = service.getSystemService(KeyguardManager::class.java)
            var wasLocked = false
            while (true) {
                if (waitingUnseen) { delay(250); continue }
                if (audio.mode != AudioManager.MODE_NORMAL) onGone()
                // Unlocked by fingerprint or face underneath: some phones never announce it.
                if (keyguard.isKeyguardLocked) wasLocked = true
                else if (wasLocked && keyguard.isDeviceSecure) onGone()
                delay(250)
            }
        }
        var pulled by remember { mutableFloatStateOf(0f) }
        var hearing by remember { mutableStateOf<String?>(null) }
        val mic = remember { arrayOfNulls<com.shiva.vyomplus.VoiceController>(1) }
        val trail = remember { ArrayList<androidx.compose.ui.geometry.Offset>() }
        DisposableEffect(Unit) { onDispose { mic[0]?.stop(); mic[0] = null } }
        var mood by remember { mutableStateOf(VaniMood.IDLE) }
        var loud by remember { mutableFloatStateOf(0f) }
        var order by remember { mutableStateOf<List<String>?>(null) }
        val shown by animateFloatAsState(if (going) 0f else 1f, tween(110), label = "leaving")
        val repo = remember { apps(service) }
        var asking by remember { mutableStateOf<(() -> Unit)?>(null) }
        // Exactly one password: the phone's when it is locked, otherwise the Vyom+ one if that is switched on.
        fun gate(then: () -> Unit) {
            // With a lock of its own the phone asks with its own keypad, and Vyom+ never adds a second one.
            if (LockStore.askPin(service) && !service.getSystemService(KeyguardManager::class.java).isDeviceSecure) asking = then
            else then()
        }
        asking?.let { then ->
            LockPinPad(onCancel = { asking = null }, onVerified = then)
            return
        }
        fun hush() { mic[0]?.stop(); mic[0] = null; hearing = null; order = null; mood = VaniMood.IDLE }
        fun callVani() {
            orbBuzz(service, 2)
            hush()
            if (service.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                hearing = "Unlock and allow the microphone for Vani first"; return
            }
            hearing = "Listening…"; mood = VaniMood.LISTENING
            mic[0] = com.shiva.vyomplus.VoiceController(
                service, onPartial = { hearing = it },
                onFinal = { heard -> mic[0]?.stop(); hearing = heard.first(); mood = VaniMood.THINKING; order = heard },
                onLevel = { loud = it }, onState = { _, problem -> if (problem != null) { hearing = problem; mood = VaniMood.IDLE } },
            ).also { it.start("en-IN") }
        }
        // It thinks, says okay, and then acts.
        // The volume buttons ask for it from outside.
        val asked = remember { vaniAsked.intValue }
        LaunchedEffect(vaniAsked.intValue) { if (vaniAsked.intValue != asked) callVani() }
        LaunchedEffect(order) {
            val words = order ?: return@LaunchedEffect
            kotlinx.coroutines.delay(420); mood = VaniMood.SPEAKING; VaniVoice.say(service, "Okay")
            kotlinx.coroutines.delay(680); mood = VaniMood.DOING
            kotlinx.coroutines.delay(650); hush()
            Vani.locked(service, words) { gate { leave(null) } }
        }
        LaunchedEffect(hearing) { if (hearing != null && order == null) { kotlinx.coroutines.delay(9000); hush() } }
        val said = hearing
        if (said != null) Box(
            Modifier.fillMaxSize().zIndex(6f).background(Color(0xE6070812)).pointerInput(Unit) { detectTapGestures { hush() } },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                Modifier.padding(horizontal = 24.dp, vertical = 40.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(said, color = Color.White, fontSize = 17.sp, fontFamily = VANI_FONT, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                VaniCore(mood, loud, Modifier.fillMaxWidth().height(260.dp))
            }
        }
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { pulled = 0f; trail.clear(); trail.add(it) },
                    // A deliberate pull is needed, so a stray touch does not leave the lock screen.
                    onDragEnd = {
                        // A "V" drawn on the screen calls Vyom Vani: down, then up again, moving sideways.
                        val low = trail.indices.maxByOrNull { trail[it].y } ?: 0
                        val side = 70.dp.toPx()
                        if (trail.size > 6 && low > trail.size / 6 && low < trail.size * 5 / 6 && trail[low].y - trail.first().y > side && trail[low].y - trail.last().y > side &&
                            kotlin.math.abs(trail.last().x - trail.first().x) > side) {
                            pulled = 0f
                            callVani()
                            return@detectVerticalDragGestures
                        }
                        // A completed swipe stays where it was let go; only a short one springs back.
                        if (pulled < -size.height * LockStore.option(service, "swipe", 25) / 100f) gate { leave(null) } else pulled = 0f
                    },
                    onDragCancel = { pulled = 0f },
                ) { change, amount -> change.consume(); pulled += amount; trail.add(change.position) }
            }.pointerInput(Unit) {
                detectTapGestures(onLongPress = { if (LP.vaniLock) callVani() }, onDoubleTap = {
                    if (LockStore.option(service, "doubletap", 1) == 1 && Build.VERSION.SDK_INT >= 28)
                        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
                })
            }.graphicsLayer { translationY = (pulled * .35f).coerceAtMost(0f); alpha = shown }
        ) {
            val screenHeight = with(LocalDensity.current) { height.toDp() }
            val signs = remember { SignatureVault.configured(service) && LockStore.askPin(service) && !service.getSystemService(KeyguardManager::class.java).isDeviceSecure }
            LockFace(
                config, layers.first.asImageBitmap(), layers.second?.asImageBitmap(), torchOn = torch.on,
                // With a signature set, tapping your name on the lock screen opens the signing pad.
                onText = if (signs) ({ gate { leave(null) } }) else null,
                live = { LockLive(repo, screenHeight, top = config.items.filter { it.type != "shortcut" && it.y < .6f }.maxOfOrNull { it.y } ?: .3f, onOpen = { app, intent -> gate { leave(app, intent) } }, onUnlock = { gate { leave(null) } }) },
                onShortcut = { key ->
                    when (key) {
                        "torch" -> if (torch.available) torch.toggle()
                        "camera" -> camera(::gate)
                        else -> gate { leave(key) }
                    }
                },
            )
            VolumeBar(Modifier.align(Alignment.CenterEnd))
        }
    }

    private fun start(intent: Intent): Boolean =
        try { service.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (e: Exception) { false }

    // Android lets an app open screens while it is visible, so the lock screen goes only after the app has started.
    private fun goSoon(after: Long = 200) { Handler(Looper.getMainLooper()).postDelayed({ if (view != null) onGone() }, after) }

    private fun camera(gate: (() -> Unit) -> Unit) {
        val keyguard = service.getSystemService(KeyguardManager::class.java)
        fun open(action: String) {
            leaving = true
            val usual = service.packageManager.resolveActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), 0)?.activityInfo?.packageName
            // The phone's own camera first, so no "open with" question appears; then any camera.
            val opened = (usual != null && start(Intent(action).setPackage(usual))) || start(Intent(action)) ||
                (usual != null && service.packageManager.getLaunchIntentForPackage(usual)?.let(::start) == true)
            if (opened) goSoon(600) else { leaving = false; toast(service, "No camera app could be opened") }
        }
        val usual = service.packageManager.resolveActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), 0)?.activityInfo?.packageName
        if (keyguard.isDeviceLocked) open(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE)
        // A locked camera app goes through the Vyom+ PIN like any other locked app.
        else if (usual != null && usual in LP.lockedApps) gate { leaving = true; UnlockActivity.deliver(service, usual, null); goSoon(600) }
        else gate { open(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA) }
    }

    /**
     * Gets out of the way and opens the phone's keypad. The lock screen is swiped for the person, which works
     * even where Android will not let another screen ask for the keypad over the lock screen.
     */
    private fun leave(app: String?, then: PendingIntent? = null) {
        val keyguard = service.getSystemService(KeyguardManager::class.java)
        fun throughActivity() {
            UnlockActivity.pending = then
            start(Intent(service, UnlockActivity::class.java).putExtra(UnlockActivity.APP, app))
        }
        leaving = true
        val wanted = app != null || then != null
        if (!keyguard.isKeyguardLocked) {
            if (wanted) throughActivity()
            goSoon()
            return
        }
        val vyom = service as? VyomPlusA11y
        if (vyom?.canSwipe() != true) {
            throughActivity()
            goSoon()
            return
        }
        // Anything tapped opens once the phone reports that it has been unlocked.
        after = if (wanted) Waiting(app, then, android.os.SystemClock.elapsedRealtime()) else null
        // Our lock stays on top, letting touches through, until the keypad is ready underneath it.
        passThrough()
        going = true
        fun uncover() { if (view != null) onGone() }
        val main = Handler(Looper.getMainLooper())
        main.postDelayed({
            if (view == null || !keyguard.isKeyguardLocked) return@postDelayed
            if (vyom.swipeUp()) {
                vyom.watchKeypad(::uncover)
                // A keypad that is not recognised must still not stay covered.
                main.postDelayed({ uncover() }, 350)
            } else { uncover(); throughActivity() }
        }, 16)
    }

    private fun passThrough() {
        val window = view ?: return
        val params = layout ?: return
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        try { windows.updateViewLayout(window, params) } catch (e: Exception) {}

    }
}

/** Invisible: asks Android to unlock, then opens the chosen app. */
class UnlockActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true)
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
    }

    private var asked = false

    override fun onResume() {
        super.onResume()
        if (asked) return
        asked = true
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (!keyguard.isKeyguardLocked) return open()
        keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = open()
            override fun onDismissCancelled() { pending = null; finish(); VyomPlusA11y.instance?.relock() }
            override fun onDismissError() { finish(); VyomPlusA11y.instance?.swipeUp() }
        })
    }

    private fun open() {
        deliver(this, intent.getStringExtra(APP), pending)
        pending = null
        finish()
    }

    companion object {
        val vaniAsked = androidx.compose.runtime.mutableIntStateOf(0)
        const val APP = "app"
        var pending: PendingIntent? = null

        /** A tapped notification goes to its own screen; otherwise, or if that fails, the app or panel opens. */
        fun deliver(ctx: Context, key: String?, then: PendingIntent?) {
            // A locked app asks for the Vyom+ PIN first, however it was tapped.
            val locked = key?.let { lockedTarget(ctx, it) }
            if (locked != null) return PinGateActivity.start(ctx, locked, key, then)
            openNow(ctx, key, then)
        }

        private fun panelAction(key: String) = when (key) {
                "wifi" -> android.provider.Settings.ACTION_WIFI_SETTINGS
                "bluetooth" -> android.provider.Settings.ACTION_BLUETOOTH_SETTINGS
                "alarm" -> android.provider.AlarmClock.ACTION_SHOW_ALARMS
                "phone" -> Intent.ACTION_DIAL
                "settings" -> android.provider.Settings.ACTION_SETTINGS
                else -> null
        }

        /** The locked app that opening [key] would show, or null. */
        private fun lockedTarget(ctx: Context, key: String): String? {
            if (key in LP.lockedApps) return key
            val action = panelAction(key) ?: return null
            val owner = Intent(action).resolveActivity(ctx.packageManager)?.packageName
            return owner?.takeIf { it in LP.lockedApps }
        }

        fun openNow(ctx: Context, key: String?, then: PendingIntent?) {
            val sent = then?.let { try { it.send(); true } catch (e: PendingIntent.CanceledException) { false } } == true
            if (sent || key == null) return
            val panel = panelAction(key)
            val opened = if (panel == null && isCloneKey(key)) AppRepo(ctx).launch(key) else try {
                val intent = if (panel != null) Intent(panel) else ctx.packageManager.getLaunchIntentForPackage(key)
                if (intent != null) ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                intent != null
            } catch (e: Exception) { false }
            if (!opened) toast(ctx, "This phone could not open that shortcut")
        }
    }
}
