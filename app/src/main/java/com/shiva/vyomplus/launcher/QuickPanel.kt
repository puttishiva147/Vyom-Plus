package com.shiva.vyomplus.launcher

import android.accessibilityservice.AccessibilityService
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.shiva.vyomplus.ConnectActivity
import com.shiva.vyomplus.ui.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One control. [isOn] is null for controls that only open something. */
private class Control(val id: String, val label: String, val glyph: String, val isOn: (() -> Boolean)?, val press: () -> Unit)

private val DEFAULT_TILES = listOf(
    TileSpec("wifi", true), TileSpec("bluetooth", true), TileSpec("torch", false), TileSpec("rotation", false),
    TileSpec("dnd", false), TileSpec("ringer", false), TileSpec("data", false), TileSpec("airplane", false),
    TileSpec("location", false), TileSpec("saver", false), TileSpec("theme", false), TileSpec("screenshot", false),
    TileSpec("lock", false), TileSpec("shade", false), TileSpec("tv", true),
)

private fun controls(ctx: Context, torch: Torch, canWrite: Boolean, changed: () -> Unit, close: () -> Unit, openSettings: () -> Unit): List<Control> {
    val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val notifications = ctx.getSystemService(NotificationManager::class.java)
    fun system(action: String) = open(ctx, Intent(action))
    fun writeAccess() = open(ctx, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")))
    fun global(name: String) = Settings.Global.getInt(ctx.contentResolver, name, 0) == 1
    fun rotating() = Settings.System.getInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
    fun safely(read: () -> Boolean) = { try { read() } catch (e: Exception) { false } }
    fun dnd() = notifications.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL

    // Android reserves most radios for the system, so those tiles show the real state and open the system switch.
    return listOf(
        Control("wifi", "Wi-Fi", "≋", safely { (ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).isWifiEnabled }) {
            system(if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIFI_SETTINGS)
        },
        Control("bluetooth", "Bluetooth", "ᛒ", safely { @Suppress("DEPRECATION") (BluetoothAdapter.getDefaultAdapter()?.isEnabled == true) }) {
            system(Settings.ACTION_BLUETOOTH_SETTINGS)
        },
        Control("data", "Mobile data", "⇅", safely { global("mobile_data") }) {
            system(if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_DATA_ROAMING_SETTINGS)
        },
        Control("airplane", "Airplane", "✈", safely { global(Settings.Global.AIRPLANE_MODE_ON) }) { system(Settings.ACTION_AIRPLANE_MODE_SETTINGS) },
        Control("torch", "Flashlight", "☀", { torch.on }) { if (torch.available) torch.toggle() else toast(ctx, "No flashlight") },
        Control("rotation", "Auto-rotate", "⟳", safely(::rotating)) {
            if (canWrite) Settings.System.putInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (rotating()) 0 else 1)
            else writeAccess()
            changed()
        },
        Control("dnd", "Do not disturb", "⊖", safely(::dnd)) {
            if (notifications.isNotificationPolicyAccessGranted) {
                notifications.setInterruptionFilter(
                    if (dnd()) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY
                )
                changed()
            } else system(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        },
        Control("ringer", "Vibrate", "〰", safely { am.ringerMode != AudioManager.RINGER_MODE_NORMAL }) {
            try { am.ringerMode = if (am.ringerMode == AudioManager.RINGER_MODE_NORMAL) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL }
            catch (e: SecurityException) { system(Settings.ACTION_SOUND_SETTINGS) }
            changed()
        },
        Control("location", "Location", "⌖", safely {
            Build.VERSION.SDK_INT >= 28 && ctx.getSystemService(LocationManager::class.java).isLocationEnabled
        }) { system(Settings.ACTION_LOCATION_SOURCE_SETTINGS) },
        Control("saver", "Battery saver", "▮", safely { ctx.getSystemService(PowerManager::class.java).isPowerSaveMode }) {
            system(Settings.ACTION_BATTERY_SAVER_SETTINGS)
        },
        Control("theme", "Vyom theme", "◐", null) { LP.putInt("themeMode", (LP.themeMode + 1) % 3) },
        Control("display", "Display", "▣", null) { system(Settings.ACTION_DISPLAY_SETTINGS) },
        Control("sound", "Sound", "♪", null) { system(Settings.ACTION_SOUND_SETTINGS) },
        Control("screenshot", "Screenshot", "⧉", null) {
            close(); a11y(ctx, AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT, "Screenshot")
        },
        Control("lock", "Lock screen", "⚿", null) { a11y(ctx, AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN, "Lock") },
        Control("recents", "Recent apps", "❐", null) { a11y(ctx, AccessibilityService.GLOBAL_ACTION_RECENTS, "Recents") },
        Control("power", "Power menu", "⏻", null) { a11y(ctx, AccessibilityService.GLOBAL_ACTION_POWER_DIALOG, "Power menu") },
        // Screen recording has no API for apps; the system tile for it lives in the notification shade.
        Control("shade", "System panel", "▤", null) { close(); openShade(ctx) },
        Control("hotspot", "Hotspot", "◎", null) { system(Settings.ACTION_WIRELESS_SETTINGS) },
        Control("cast", "Cast", "⇱", null) { system(Settings.ACTION_CAST_SETTINGS) },
        Control("nfc", "NFC", "⌁", null) { system(Settings.ACTION_NFC_SETTINGS) },
        Control("settings", "Vyom settings", "⚙", null, openSettings),
        Control("tv", "TV Connect", "▭", null) { open(ctx, Intent(ctx, ConnectActivity::class.java)); close() },
    )
}

@Composable
fun QuickPanel(onClose: () -> Unit, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val torch = remember { Torch(ctx) }
    DisposableEffect(Unit) { torch.start(); onDispose { torch.stop() } }
    var expanded by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    // System state changes outside Compose, so it is re-read on a short timer while the panel is open.
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }

    val canWrite = remember(tick) { Settings.System.canWrite(ctx) }
    val all = controls(ctx, torch, canWrite, { tick++ }, onClose, onSettings).associateBy { it.id }
    val tiles = decodeTiles(LP.tiles, all.keys, DEFAULT_TILES)
    fun save(next: List<TileSpec>) = LP.putString("tiles", encodeTiles(next))

    val shape = RoundedCornerShape(bottomStart = (Vx.corner * 1.5f).dp, bottomEnd = (Vx.corner * 1.5f).dp)
    val base = if (LP.cQuick != 0) Color(LP.cQuick) else Vx.Panel
    Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable { onClose() }) {
        Column(
            Modifier.fillMaxWidth().clip(shape).background(base.copy(alpha = LP.quickAlpha / 100f)).border(1.dp, Vx.Edge, shape)
                .pointerInput(Unit) { detectTapGestures {} } // taps on blank space must not close the panel
                .statusBarsPadding().then(if (LP.anim) Modifier.animateContentSize() else Modifier)
                .heightIn(max = 680.dp).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Header(tick)
            val columns = LP.tileColumns
            val shown = if (expanded || editing) tiles else tiles.take(columns * 2)
            tileRows(shown, columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { spec ->
                        val control = all.getValue(spec.id)
                        Column(Modifier.weight(if (spec.wide) 2f else 1f)) {
                            TileView(control, spec.wide, tick) { if (!editing) control.press() }
                            if (editing) TileEditor(
                                onLeft = { val i = tiles.indexOf(spec); if (i > 0) save(tiles.toMutableList().apply { add(i - 1, removeAt(i)) }) },
                                onSize = { save(tiles.map { if (it.id == spec.id) it.copy(wide = !it.wide) else it }) },
                                onRight = { val i = tiles.indexOf(spec); if (i < tiles.lastIndex) save(tiles.toMutableList().apply { add(i + 1, removeAt(i)) }) },
                                onRemove = { save(tiles - spec) },
                            )
                        }
                    }
                    val used = row.sumOf { if (it.wide) 2.0 else 1.0 }.toFloat()
                    if (used < columns) Spacer(Modifier.weight(columns - used))
                }
            }
            if (editing) {
                val missing = all.values.filter { c -> tiles.none { it.id == c.id } }
                if (missing.isNotEmpty()) Mono("Tap to add", Vx.Dim, 10)
                missing.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { c -> VxButton("+ ${c.label}", Modifier.weight(1f)) { save(tiles + TileSpec(c.id, false)) } }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                VxButton("Reset tiles", Modifier.fillMaxWidth()) { LP.reset("tiles") }
            }
            if (LP.panelMedia) MediaCard(tick)
            if (LP.panelSliders) Sliders(expanded, canWrite)
            if (LP.panelInfo && expanded) BatteryCard(tick)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VxButton(if (expanded) "Less ▲" else "More ▼", Modifier.weight(1f)) { expanded = !expanded }
                VxButton(if (editing) "Done" else "Edit tiles", Modifier.weight(1f), accent = editing) { editing = !editing }
                VxButton("Close", Modifier.weight(1f)) { onClose() }
            }
            // Pull down for everything, push up to fold or close.
            Box(
                Modifier.fillMaxWidth().height(28.dp).pointerInput(Unit) {
                    var total = 0f
                    detectVerticalDragGestures(onDragStart = { total = 0f }, onDragEnd = {
                        if (total < -40f) { if (expanded) expanded = false else onClose() } else if (total > 40f) expanded = true
                    }) { change, amount -> change.consume(); total += amount }
                },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.width(44.dp).height(5.dp).clip(CircleShape).background(Vx.Edge)) }
        }
    }
}

@Composable
private fun Header(tick: Int) {
    val now = remember(tick) { Date() }
    Row(verticalAlignment = Alignment.Bottom) {
        Mono(SimpleDateFormat(if (LP.h24) "HH:mm" else "h:mm a", Locale.getDefault()).format(now), Vx.Ivory, 30)
        Spacer(Modifier.weight(1f))
        Mono(SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(now), Vx.Dim, 12)
    }
}

@Composable
private fun TileView(control: Control, wide: Boolean, tick: Int, onClick: () -> Unit) {
    val on = remember(tick, control.id) { control.isOn?.invoke() ?: false }
    // The torch reports through its own callback, so read it directly.
    val active = if (control.id == "torch") control.isOn?.invoke() == true else on
    val shape = when (LP.tileShape) { 1 -> CircleShape; 2 -> RoundedCornerShape(4.dp); else -> RoundedCornerShape(Vx.corner.dp) }
    val fill = if (active) LocalAccent.current else Vx.Ghost
    val ink = if (active) onColor(fill) else Vx.Ivory
    Row(
        Modifier.fillMaxWidth().height(68.dp).clip(shape).background(fill).clickable(onClick = onClick).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (wide) {
            Mono(control.glyph, ink, 20); Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Mono(control.label, ink, 12, maxLines = 1)
                if (control.isOn != null) Mono(if (active) "On" else "Off", ink, 10)
            }
        } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Mono(control.glyph, ink, 19)
            Mono(control.label, ink, 9, maxLines = 1)
        }
    }
}

@Composable
private fun TileEditor(onLeft: () -> Unit, onSize: () -> Unit, onRight: () -> Unit, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf("‹" to onLeft, "⤢" to onSize, "›" to onRight, "×" to onRemove).forEach { (label, action) ->
            Box(Modifier.weight(1f).height(30.dp).clickable(onClick = action), contentAlignment = Alignment.Center) { Mono(label, Vx.Ivory, 15) }
        }
    }
}

/** Controls whatever is playing. Android only shares media sessions with apps that have notification access. */
@Composable
private fun MediaCard(tick: Int) {
    val ctx = LocalContext.current
    val player: MediaController? = remember(tick) {
        try {
            ctx.getSystemService(MediaSessionManager::class.java)
                .getActiveSessions(ComponentName(ctx, NotifListener::class.java)).firstOrNull()
        } catch (e: SecurityException) { null }
    }
    if (player == null) {
        if (!notificationListenerOn(ctx)) VxButton("Allow notification access for media controls", Modifier.fillMaxWidth()) {
            open(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        return
    }
    val playing = remember(tick) { player.playbackState?.state == PlaybackState.STATE_PLAYING }
    val meta = remember(tick) { player.metadata }
    VxCard {
        Mono(meta?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Media", Vx.Ivory, 13, maxLines = 1)
        Mono(meta?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "", Vx.Dim, 11, maxLines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VxButton("⏮", Modifier.weight(1f)) { player.transportControls.skipToPrevious() }
            VxButton(if (playing) "⏸" else "▶", Modifier.weight(1f), accent = true) {
                if (playing) player.transportControls.pause() else player.transportControls.play()
            }
            VxButton("⏭", Modifier.weight(1f)) { player.transportControls.skipToNext() }
        }
    }
}

@Composable
private fun Sliders(all: Boolean, canWrite: Boolean) {
    val ctx = LocalContext.current
    val am = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var brightness by remember { mutableFloatStateOf(Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128).toFloat()) }
    if (canWrite) LabeledSlider("Brightness", brightness, 1f..255f) {
        brightness = it
        Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, it.toInt())
    } else VxButton("Allow brightness control", Modifier.fillMaxWidth()) {
        open(ctx, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")))
    }
    val streams = listOf("Media" to AudioManager.STREAM_MUSIC, "Ring" to AudioManager.STREAM_RING, "Alarm" to AudioManager.STREAM_ALARM)
    (if (all) streams else streams.take(1)).forEach { (name, stream) ->
        var volume by remember(stream) { mutableFloatStateOf(am.getStreamVolume(stream).toFloat()) }
        LabeledSlider("$name volume", volume, 0f..am.getStreamMaxVolume(stream).toFloat()) {
            volume = it
            try { am.setStreamVolume(stream, it.toInt(), 0) } catch (e: SecurityException) { toast(ctx, "Turn off Do not disturb first") }
        }
    }
}

@Composable
private fun LabeledSlider(title: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val accent = LocalAccent.current
    Column {
        Mono(title, Vx.Dim, 10)
        Slider(value, onChange, Modifier.height(32.dp), valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = Vx.Edge))
    }
}

@Composable
private fun BatteryCard(tick: Int) {
    val ctx = LocalContext.current
    val status = remember(tick / 10) { ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) } ?: return
    val level = status.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / status.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
    val charging = status.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
    val temperature = status.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
    VxCard {
        Mono("Battery $level%" + if (charging) " · charging" else "", Vx.Ivory, 13)
        Mono("Temperature $temperature °C", Vx.Dim, 11)
    }
}
