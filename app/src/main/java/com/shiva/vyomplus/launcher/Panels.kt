package com.shiva.vyomplus.launcher

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.net.Uri
import org.json.JSONObject
import org.json.JSONArray
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.shiva.vyomplus.ConnectActivity
import com.shiva.vyomplus.ui.*

@Composable
private fun Tile(label: String, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    VxButton(label, modifier, accent = active, onClick = onClick)
}

@Composable
private fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val accent = LocalAccent.current
    Column {
        Mono(title, Vx.Dim, 10, 2f)
        Slider(
            value, onChange, valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = Vx.Edge),
        )
    }
}

/** Control centre: real flashlight, volume, brightness, rotation, plus shortcuts to the system panels. */
@Composable
fun QuickPanel(onClose: () -> Unit, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val am = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val torch = remember { Torch(ctx) }
    DisposableEffect(Unit) { torch.start(); onDispose { torch.stop() } }
    val a11yOn by VyomPlusA11y.enabled.collectAsState()
    val canWrite = Settings.System.canWrite(ctx)
    val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()
    var vol by remember { mutableFloatStateOf(am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }
    var bright by remember { mutableFloatStateOf(Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128).toFloat()) }
    var rotate by remember { mutableStateOf(Settings.System.getInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1) }
    val shape = RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp)

    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { onClose() }) {
        Column(
            Modifier.fillMaxWidth().clip(shape).background(Vx.Panel).border(1.dp, Vx.Edge, shape)
                .clickable(enabled = false) {}.statusBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Mono("QUICK PANEL", Vx.Ivory, 13, 3f)
                Spacer(Modifier.weight(1f))
                VxButton("SETTINGS") { onSettings() }
            }
            fun panel(action: String) = open(ctx, Intent(action))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile("WI-FI", false, Modifier.weight(1f)) {
                    panel(if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIFI_SETTINGS)
                }
                Tile("BLUETOOTH", false, Modifier.weight(1f)) { panel(Settings.ACTION_BLUETOOTH_SETTINGS) }
                Tile("AIRPLANE", false, Modifier.weight(1f)) { panel(Settings.ACTION_AIRPLANE_MODE_SETTINGS) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile(if (torch.on) "TORCH ON" else "TORCH", torch.on, Modifier.weight(1f)) {
                    if (torch.available) torch.toggle() else toast(ctx, "No flashlight")
                }
                Tile(if (rotate) "ROTATE ON" else "ROTATE", rotate, Modifier.weight(1f)) {
                    if (canWrite) {
                        rotate = !rotate
                        Settings.System.putInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (rotate) 1 else 0)
                    } else open(ctx, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}")))
                }
                Tile("LOCATION", false, Modifier.weight(1f)) { panel(Settings.ACTION_LOCATION_SOURCE_SETTINGS) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile("SOUND", false, Modifier.weight(1f)) { panel(Settings.ACTION_SOUND_SETTINGS) }
                Tile("BATTERY", false, Modifier.weight(1f)) { panel(Settings.ACTION_BATTERY_SAVER_SETTINGS) }
                Tile("DISPLAY", false, Modifier.weight(1f)) { panel(Settings.ACTION_DISPLAY_SETTINGS) }
            }
            SliderRow("VOLUME", vol, 0f..maxVol) { vol = it; am.setStreamVolume(AudioManager.STREAM_MUSIC, it.toInt(), 0) }
            if (canWrite) {
                SliderRow("BRIGHTNESS", bright, 1f..255f) {
                    bright = it
                    Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                    Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, it.toInt())
                }
            } else {
                VxButton("ALLOW BRIGHTNESS + ROTATION CONTROL", Modifier.fillMaxWidth()) {
                    open(ctx, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}")))
                }
            }
            Mono(if (a11yOn) "NAVIGATION" else "NAVIGATION  (turn on Vyom+ Navigation in Settings > Access)", Vx.Dim, 10, 2f)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile("BACK", false, Modifier.weight(1f)) { a11y(ctx, AccessibilityService.GLOBAL_ACTION_BACK, "Back") }
                Tile("RECENTS", false, Modifier.weight(1f)) { a11y(ctx, AccessibilityService.GLOBAL_ACTION_RECENTS, "Recents") }
                Tile("SHADE", false, Modifier.weight(1f)) { openShade(ctx) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile("LOCK", false, Modifier.weight(1f)) { a11y(ctx, AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN, "Lock") }
                Tile("SCREENSHOT", false, Modifier.weight(1f)) { a11y(ctx, AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT, "Screenshot") }
                Tile("POWER", false, Modifier.weight(1f)) { a11y(ctx, AccessibilityService.GLOBAL_ACTION_POWER_DIALOG, "Power menu") }
            }
            Tile("TV CONNECT  (remote, keys, voice)", true, Modifier.fillMaxWidth()) {
                open(ctx, Intent(ctx, ConnectActivity::class.java)); onClose()
            }
        }
    }
}

// ------------------------------------------------------------------------ settings
