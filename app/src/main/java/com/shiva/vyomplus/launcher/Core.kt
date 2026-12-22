package com.shiva.vyomplus.launcher

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shiva.vyomplus.ui.Vx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val LocalAccent = compositionLocalOf { Vx.Ember }

/** Signals from the Activity into Compose: HOME pressed again, or the app resumed. */
object HomeSignal {
    var tick by mutableIntStateOf(0)
    var resume by mutableIntStateOf(0)
}

fun shapeOf(i: Int): Shape = when (i) {
    0 -> CircleShape
    1 -> RoundedCornerShape(30)
    else -> RoundedCornerShape(12)
}

@Composable
fun rememberBuzz(): () -> Unit {
    val h = LocalHapticFeedback.current
    return { if (LP.haptics) h.performHapticFeedback(HapticFeedbackType.LongPress) }
}

@Composable
fun AppIcon(repo: AppRepo, pkg: String, size: Dp, original: Boolean = false) {
    val bmp by produceState<ImageBitmap?>(repo.cached(pkg), pkg) {
        if (value == null) value = withContext(Dispatchers.IO) { repo.iconFor(pkg) }
    }
    val iconShape = shapeOf(LP.shape)
    val sourceBitmap = bmp
    val dotPixels = remember(sourceBitmap) { sourceBitmap?.toPixelMap() }
    Box(Modifier.size(size).shadow(4.dp, iconShape, clip = false).clip(iconShape).background(Vx.Ghost), contentAlignment = Alignment.Center) {
        if (original || LP.iconThemeMode == 1) {
            // Category cards can request the complete app artwork regardless of the
            // launcher-wide dot icon preference. Fit preserves the source aspect ratio.
            sourceBitmap?.let {
                Image(it, null, Modifier.fillMaxSize().padding(0.5.dp), contentScale = ContentScale.Fit)
            }
        } else if (LP.iconThemeMode == 0 && dotPixels != null && sourceBitmap != null) {
            // Convert the original artwork to a recognizable dot matrix at launcher render time.
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val columns = 7
                val rows = 7
                val cellW = this.size.width / columns
                val cellH = this.size.height / rows
                for (row in 0 until rows) for (col in 0 until columns) {
                    val px = ((col + .5f) * sourceBitmap.width / columns).toInt().coerceIn(0, sourceBitmap.width - 1)
                    val py = ((row + .5f) * sourceBitmap.height / rows).toInt().coerceIn(0, sourceBitmap.height - 1)
                    val color = dotPixels[px, py]
                    if (color.alpha > .12f) {
                        drawCircle(color, minOf(cellW, cellH) * .43f,
                            androidx.compose.ui.geometry.Offset((col + .5f) * cellW, (row + .5f) * cellH))
                    }
                }
            }
        }
    }
}

fun toast(ctx: Context, s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()

fun open(ctx: Context, i: Intent) {
    try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { toast(ctx, "Not available on this phone") }
}

fun appInfo(ctx: Context, pkg: String) =
    open(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))

fun uninstall(ctx: Context, pkg: String) =
    open(ctx, Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")))

fun webSearch(ctx: Context, q: String) {
    val looksUrl = !q.contains(" ") && q.contains(".")
    val uri = if (looksUrl) (if (q.startsWith("http")) q else "https://$q") else "https://www.google.com/search?q=" + Uri.encode(q)
    open(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(uri)))
}

fun isDefaultHome(ctx: Context): Boolean {
    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val r = ctx.packageManager.resolveActivity(i, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
    return r?.activityInfo?.packageName == ctx.packageName
}

fun requestDefaultHome(ctx: Context) {
    if (Build.VERSION.SDK_INT >= 29) {
        val rm = ctx.getSystemService(RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
            open(ctx, rm.createRequestRoleIntent(RoleManager.ROLE_HOME)); return
        }
    }
    open(ctx, Intent(Settings.ACTION_HOME_SETTINGS))
}

fun notificationListenerOn(ctx: Context): Boolean =
    (Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: "").contains(ctx.packageName)

/** Notification shade: accessibility action if enabled, otherwise the status bar service (EXPAND_STATUS_BAR). */
fun openShade(ctx: Context) {
    if (VyomPlusA11y.act(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)) return
    try {
        val sb = ctx.getSystemService("statusbar")
        Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(sb)
    } catch (e: Exception) {
        toast(ctx, "Turn on Vyom+ Navigation in Settings > Access")
    }
}

fun a11y(ctx: Context, action: Int, what: String) {
    if (!VyomPlusA11y.act(action)) toast(ctx, "$what needs Vyom+ Navigation (Settings > Access)")
}

/** Flashlight, with live on/off state. */
class Torch(ctx: Context) {
    private val cm = ctx.getSystemService(CameraManager::class.java)
    private val id: String? = try {
        if (cm == null) null else cm.cameraIdList.firstOrNull {
            val c = cm.getCameraCharacteristics(it)
            c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
    } catch (e: Exception) { null }
    val available get() = id != null
    var on by mutableStateOf(false)
    private val cb = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) { if (cameraId == id) on = enabled }
    }
    fun start() { try { cm?.registerTorchCallback(cb, Handler(Looper.getMainLooper())) } catch (e: Exception) {} }
    fun stop() { try { cm?.unregisterTorchCallback(cb) } catch (e: Exception) {} }
    fun toggle() { try { id?.let { cm?.setTorchMode(it, !on) } } catch (e: Exception) {} }
}
