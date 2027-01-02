package com.shiva.vyomplus.launcher

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.view.Display
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale

/**
 * The glass behind the panels. Many phones cannot blur behind a window, so the screen is pictured just before a
 * panel opens, shrunk until nothing can be read, and drawn under it. Kept in memory only and dropped on close.
 */
object Frost {
    private var picture by mutableStateOf<ImageBitmap?>(null)

    private val worker by lazy { java.util.concurrent.Executors.newSingleThreadExecutor() }
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    @Volatile private var turn = 0

    fun drop() { turn++; picture = null }
    val current get() = picture

    fun capture(service: AccessibilityService) {
        drop()
        val mine = turn
        if (Build.VERSION.SDK_INT < 30) return
        try {
            service.takeScreenshot(Display.DEFAULT_DISPLAY, worker, object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(shot: AccessibilityService.ScreenshotResult) {
                    val buffer = shot.hardwareBuffer
                    try {
                        val full = Bitmap.wrapHardwareBuffer(buffer, shot.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false) ?: return
                        val glass = blurred(full).asImageBitmap()
                        main.post { if (mine == turn) picture = glass }
                        full.recycle()
                    } catch (e: Exception) { com.shiva.vyomplus.Health.note(service, "glass", e) } finally { buffer.close() }
                }
                override fun onFailure(error: Int) {}
            })
        } catch (e: Exception) { com.shiva.vyomplus.Health.note(service, "glass", e) }
    }

    /** One blurred copy of what is on screen now, for a window that draws its own glass. */
    fun shot(service: AccessibilityService, done: (Bitmap) -> Unit, failed: () -> Unit = {}, fine: Int = 16) {
        if (Build.VERSION.SDK_INT < 30) return failed()
        try {
            service.takeScreenshot(Display.DEFAULT_DISPLAY, worker, object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(shot: AccessibilityService.ScreenshotResult) {
                    val buffer = shot.hardwareBuffer
                    try {
                        val full = Bitmap.wrapHardwareBuffer(buffer, shot.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false) ?: run { main.post { failed() }; return }
                        val glass = blurred(full, fine)
                        main.post { done(glass) }
                        full.recycle()
                    } catch (e: Exception) { com.shiva.vyomplus.Health.note(service, "glass", e); main.post { failed() } } finally { buffer.close() }
                }
                override fun onFailure(error: Int) { main.post { failed() } }
            })
        } catch (e: Exception) { com.shiva.vyomplus.Health.note(service, "glass", e); failed() }
    }

    private fun blurred(full: Bitmap, fine: Int = 16): Bitmap {
        val half = Bitmap.createScaledBitmap(full, full.width / 4, full.height / 4, true)
        val small = Bitmap.createScaledBitmap(half, full.width / fine, full.height / fine, true).copy(Bitmap.Config.ARGB_8888, true)
        val w = small.width
        val h = small.height
        var from = IntArray(w * h).also { small.getPixels(it, 0, w, 0, 0, w, h) }
        // Averaged along the rows and then down the columns, twice.
        repeat(4) { pass ->
            val across = pass % 2 == 0
            val to = IntArray(w * h)
            for (y in 0 until h) for (x in 0 until w) {
                var r = 0; var g = 0; var b = 0
                for (d in -2..2) {
                    val c = if (across) from[y * w + (x + d).coerceIn(0, w - 1)] else from[(y + d).coerceIn(0, h - 1) * w + x]
                    r += c shr 16 and 255; g += c shr 8 and 255; b += c and 255
                }
                to[y * w + x] = (255 shl 24) or (r / 5 shl 16) or (g / 5 shl 8) or (b / 5)
            }
            from = to
        }
        small.setPixels(from, 0, w, 0, 0, w, h)
        return small
    }

    /** Solid [base] until the picture is there, so the phone's own shade never shows through. */
    @Composable
    fun Background(base: Color) {
        Box(Modifier.fillMaxSize().background(base.copy(alpha = 1f)))
        picture?.let {
            Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.Medium)
            Box(Modifier.fillMaxSize().background(base.copy(alpha = LP.glass / 100f)))
        }
    }
}
