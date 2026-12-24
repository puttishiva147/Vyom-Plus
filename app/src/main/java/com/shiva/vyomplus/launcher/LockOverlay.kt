package com.shiva.vyomplus.launcher

/* Puts the Vyom+ lock screen over the phone's own. It is drawn by the accessibility service, so it covers the
   system clock; swiping it away always leaves Android's real lock underneath. */

import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
}

class LockOverlay(private val service: AccessibilityService, private val onGone: () -> Unit) {
    private val windows = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null

    fun show(): Boolean = try {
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
        windows.addView(content, params)
        view = content; owner = life
        true
    } catch (e: Exception) { false } // the system lock screen is still there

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
            while (true) { if (audio.mode != AudioManager.MODE_NORMAL) onGone(); delay(400) }
        }
        var pulled by remember { mutableFloatStateOf(0f) }
        var asking by remember { mutableStateOf<(() -> Unit)?>(null) }
        // Exactly one password: the phone's when it is locked, otherwise the Vyom+ one if that is switched on.
        fun gate(then: () -> Unit) {
            if (LockStore.askPin(service) && !service.getSystemService(KeyguardManager::class.java).isDeviceLocked) asking = then
            else then()
        }
        asking?.let { then ->
            LockPinPad(onCancel = { asking = null }, onVerified = then)
            return
        }
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { pulled = 0f },
                    onDragEnd = { if (pulled < -90.dp.toPx()) gate { leave(null) }; pulled = 0f },
                    onDragCancel = { pulled = 0f },
                ) { change, amount -> change.consume(); pulled += amount }
            }.graphicsLayer { translationY = (pulled * .35f).coerceAtMost(0f) }
        ) {
            LockFace(config, layers.first.asImageBitmap(), layers.second?.asImageBitmap(), torchOn = torch.on, onShortcut = { key ->
                when (key) {
                    "torch" -> if (torch.available) torch.toggle()
                    "camera" -> gate { onGone(); start(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE)) }
                    else -> gate { leave(key) }
                }
            })
        }
    }

    private fun start(intent: Intent) {
        try { service.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) {}
    }

    /** Gets out of the way and brings up the phone's own PIN or fingerprint. */
    private fun leave(app: String?) {
        onGone()
        if (service.getSystemService(KeyguardManager::class.java).isKeyguardLocked || app != null) {
            start(Intent(service, UnlockActivity::class.java).putExtra(UnlockActivity.APP, app))
        }
    }
}

/** Invisible: asks Android to unlock, then opens the chosen app. */
class UnlockActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true)
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (!keyguard.isKeyguardLocked) return open()
        keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = open()
            override fun onDismissCancelled() = finish()
            override fun onDismissError() = finish()
        })
    }

    private fun open() {
        intent.getStringExtra(APP)?.let { packageManager.getLaunchIntentForPackage(it) }?.let { startActivity(it) }
        finish()
    }

    companion object { const val APP = "app" }
}
