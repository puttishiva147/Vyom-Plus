package com.shiva.vyomplus.launcher

import com.shiva.vyomplus.ui.fall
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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shiva.vyomplus.ConnectActivity
import com.shiva.vyomplus.ui.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** One control. [isOn] is null for controls that only open something. */
private class Control(val id: String, val label: String, val isOn: (() -> Boolean)?, val press: () -> Unit)

private val DEFAULT_TILES = listOf(
    TileSpec("wifi", false), TileSpec("data", false), TileSpec("bluetooth", false), TileSpec("airplane", false),
    TileSpec("torch", false), TileSpec("rotation", false), TileSpec("dnd", false), TileSpec("ringer", false),
    TileSpec("location", false), TileSpec("saver", false), TileSpec("theme", false), TileSpec("screenshot", false),
    TileSpec("lock", false), TileSpec("shade", false), TileSpec("tv", false),
)

private fun controls(ctx: Context, torch: Torch, canWrite: Boolean, changed: () -> Unit, close: () -> Unit, openSettings: () -> Unit): List<Control> {
    val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val notifications = ctx.getSystemService(NotificationManager::class.java)
    fun system(action: String) { open(ctx, Intent(action)); close() }
    fun writeAccess() { open(ctx, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}"))); close() }
    fun global(name: String) = Settings.Global.getInt(ctx.contentResolver, name, 0) == 1
    fun rotating() = Settings.System.getInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
    fun safely(read: () -> Boolean) = { try { read() } catch (e: Exception) { false } }
    fun dnd() = notifications.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL

    // Android reserves most radios for the system, so those tiles show the real state and open the system switch.
    return listOf(
        Control("wifi", "Wi-Fi", safely { (ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).isWifiEnabled }) {
            system(if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIFI_SETTINGS)
        },
        Control("bluetooth", "Bluetooth", safely { @Suppress("DEPRECATION") (BluetoothAdapter.getDefaultAdapter()?.isEnabled == true) }) {
            system(Settings.ACTION_BLUETOOTH_SETTINGS)
        },
        Control("data", "Mobile data", safely { global("mobile_data") }) {
            system(if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_DATA_ROAMING_SETTINGS)
        },
        Control("airplane", "Airplane", safely { global(Settings.Global.AIRPLANE_MODE_ON) }) { system(Settings.ACTION_AIRPLANE_MODE_SETTINGS) },
        Control("torch", "Flashlight", { torch.on }) { if (torch.available) torch.toggle() else toast(ctx, "No flashlight") },
        Control("rotation", "Auto-rotate", safely(::rotating)) {
            if (canWrite) Settings.System.putInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (rotating()) 0 else 1)
            else writeAccess()
            changed()
        },
        Control("dnd", "Do not disturb", safely(::dnd)) {
            if (notifications.isNotificationPolicyAccessGranted) {
                notifications.setInterruptionFilter(
                    if (dnd()) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY
                )
                changed()
            } else system(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        },
        Control("ringer", "Vibrate", safely { am.ringerMode != AudioManager.RINGER_MODE_NORMAL }) {
            try { am.ringerMode = if (am.ringerMode == AudioManager.RINGER_MODE_NORMAL) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL }
            catch (e: SecurityException) { system(Settings.ACTION_SOUND_SETTINGS) }
            changed()
        },
        Control("location", "Location", safely {
            Build.VERSION.SDK_INT >= 28 && ctx.getSystemService(LocationManager::class.java).isLocationEnabled
        }) { system(Settings.ACTION_LOCATION_SOURCE_SETTINGS) },
        Control("saver", "Battery saver", safely { ctx.getSystemService(PowerManager::class.java).isPowerSaveMode }) {
            system(Settings.ACTION_BATTERY_SAVER_SETTINGS)
        },
        Control("theme", "Vyom theme", null) { LP.putInt("themeMode", (LP.themeMode + 1) % 3) },
        Control("display", "Display", null) { system(Settings.ACTION_DISPLAY_SETTINGS) },
        Control("sound", "Sound", null) { system(Settings.ACTION_SOUND_SETTINGS) },
        Control("screenshot", "Screenshot", null) {
            close(); a11y(ctx, AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT, "Screenshot")
        },
        Control("lock", "Lock screen", null) { a11y(ctx, AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN, "Lock") },
        Control("recents", "Recent apps", null) { a11y(ctx, AccessibilityService.GLOBAL_ACTION_RECENTS, "Recents") },
        Control("power", "Power menu", null) { a11y(ctx, AccessibilityService.GLOBAL_ACTION_POWER_DIALOG, "Power menu") },
        // Screen recording has no API for apps; the system tile for it lives in the notification shade.
        Control("shade", "System panel", null) { close(); openShade(ctx) },
        Control("hotspot", "Hotspot", null) { system(Settings.ACTION_WIRELESS_SETTINGS) },
        Control("cast", "Cast", null) { system(Settings.ACTION_CAST_SETTINGS) },
        Control("nfc", "NFC", null) { system(Settings.ACTION_NFC_SETTINGS) },
        Control("settings", "Vyom settings", null, openSettings),
        Control("space", "My Space", null) { open(ctx, Intent(ctx, com.shiva.vyomplus.space.SpaceActivity::class.java)); close() },
        Control("tv", "TV Connect", null) { open(ctx, Intent(ctx, ConnectActivity::class.java)); close() },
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

    val shape = RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp)
    val base = if (LP.cQuick != 0) Color(LP.cQuick) else Vx.Graphite
    Box(Modifier.fillMaxSize().background(Color(0x80000000)).clickable { onClose() }) {
        Column(
            Modifier.fillMaxWidth().clip(shape).background(base.copy(alpha = LP.quickAlpha / 100f))
                .background(Brush.verticalGradient(listOf(LocalAccent.current.copy(alpha = .14f), Color.Transparent)))
                .border(1.dp, Vx.Edge, shape)
                .pointerInput(Unit) { detectTapGestures {} } // taps on blank space must not close the panel
                .statusBarsPadding().then(if (LP.anim) Modifier.animateContentSize() else Modifier)
                .heightIn(max = 720.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Header(tick, editing, onEdit = { editing = !editing }, onSettings = onSettings)

            // The first four tiles form the large connection card; the rest are round keys below.
            val hero = if (editing) emptyList() else tiles.take(4)
            val rest = if (editing) tiles else tiles.drop(4)
            if (hero.isNotEmpty() || (LP.panelMedia && !editing)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (hero.isNotEmpty()) GlassCard(Modifier.weight(1f).height(184.dp)) {
                    hero.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth().weight(1f)) {
                            row.forEach { spec -> RoundKey(all.getValue(spec.id), tick, Modifier.weight(1f), 50.dp) { all.getValue(spec.id).press() } }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                if (LP.panelMedia && !editing) MediaCard(tick, Modifier.weight(1f).height(184.dp))
            }

            if (LP.panelSliders && !editing) Sliders(expanded, canWrite)

            val columns = LP.tileColumns.coerceAtLeast(4)
            val shown = if (expanded || editing) rest else rest.take(columns * 2)
            if (shown.isNotEmpty()) GlassCard(Modifier.fillMaxWidth()) {
                tileRows(shown, columns).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                        row.forEach { spec ->
                            val control = all.getValue(spec.id)
                            Column(Modifier.weight(if (spec.wide) 2f else 1f)) {
                                RoundKey(control, tick, Modifier.fillMaxWidth().fall(row.indexOf(spec) + 4), 52.dp, spec.wide) { if (!editing) control.press() }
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
            }
            if (editing) {
                Mono("The first four form the large card at the top.", Vx.Dim, 10)
                val missing = all.values.filter { c -> tiles.none { it.id == c.id } }
                if (missing.isNotEmpty()) Mono("Tap to add", Vx.Dim, 10)
                missing.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { c -> VxButton("+ ${c.label}", Modifier.weight(1f)) { save(tiles + TileSpec(c.id, false)) } }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VxButton("Reset tiles", Modifier.weight(1f)) { LP.reset("tiles") }
                    VxButton("Done", Modifier.weight(1f), accent = true) { editing = false }
                }
            }
            if (LP.panelInfo && expanded && !editing) BatteryCard(tick)
            // Pull down for everything, push up to fold or close; a tap toggles.
            Box(
                Modifier.fillMaxWidth().height(30.dp)
                    .pointerInput(Unit) { detectTapGestures { expanded = !expanded } }
                    .pointerInput(Unit) {
                        var total = 0f
                        detectVerticalDragGestures(onDragStart = { total = 0f }, onDragEnd = {
                            if (total < -40f) { if (expanded) expanded = false else onClose() } else if (total > 40f) expanded = true
                        }) { change, amount -> change.consume(); total += amount }
                    },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.width(48.dp).height(5.dp).clip(CircleShape).background(Vx.Dim)) }
        }
    }
}

@Composable
private fun GlassCard(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Column(modifier.clip(shape).background(Vx.Panel.copy(alpha = .9f)).border(1.dp, Vx.Edge, shape).padding(10.dp), content = content)
}

@Composable
private fun IconKey(icon: String, size: Dp, fill: Color, ink: Color, shape: Shape = CircleShape, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(shape).background(fill).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        VIcon(icon, ink, size * .48f)
    }
}

@Composable
private fun Header(tick: Int, editing: Boolean, onEdit: () -> Unit, onSettings: () -> Unit) {
    val now = remember(tick) { Date() }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Mono(SimpleDateFormat(if (LP.h24) "HH:mm" else "h:mm a", Locale.getDefault()).format(now), Vx.Ivory, 30)
            Mono(SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(now), Vx.Dim, 11)
        }
        IconKey("edit", 42.dp, if (editing) LocalAccent.current else Vx.Ghost, if (editing) onColor(LocalAccent.current) else Vx.Ivory, onClick = onEdit)
        IconKey("settings", 42.dp, Vx.Ghost, Vx.Ivory, onClick = onSettings)
    }
}

/** A round control with its name underneath. A wide one stretches into a pill. */
@Composable
private fun RoundKey(control: Control, tick: Int, modifier: Modifier, size: Dp, wide: Boolean = false, onClick: () -> Unit) {
    val on = remember(tick, control.id) { control.isOn?.invoke() ?: false }
    // The torch reports through its own callback, so read it directly.
    val active = if (control.id == "torch") control.isOn?.invoke() == true else on
    val shape = when (LP.tileShape) { 1 -> RoundedCornerShape(18.dp); 2 -> RoundedCornerShape(8.dp); else -> CircleShape }
    val fill = if (active) LocalAccent.current else Vx.Ghost
    val ink = if (active) onColor(fill) else Vx.Ivory
    Column(modifier.clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(
            (if (wide) Modifier.fillMaxWidth().padding(horizontal = 6.dp).height(size) else Modifier.size(size)).clip(shape).background(fill),
            contentAlignment = Alignment.Center,
        ) { VIcon(control.id, ink, size * .46f) }
        Spacer(Modifier.height(4.dp))
        Mono(control.label, if (active) Vx.Ivory else Vx.Dim, 9, maxLines = 1)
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
private fun MediaCard(tick: Int, modifier: Modifier) {
    val ctx = LocalContext.current
    val player: MediaController? = remember(tick) {
        try {
            ctx.getSystemService(MediaSessionManager::class.java)
                .getActiveSessions(ComponentName(ctx, NotifListener::class.java)).firstOrNull()
        } catch (e: SecurityException) { null }
    }
    val playing = remember(tick) { player?.playbackState?.state == PlaybackState.STATE_PLAYING }
    val meta = remember(tick) { player?.metadata }
    val allowed = remember(tick) { notificationListenerOn(ctx) }
    GlassCard(modifier) {
        Column(Modifier.fillMaxSize().padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
            VIcon("music", LocalAccent.current, 28.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Mono(meta?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: if (allowed) "Nothing playing" else "Media controls", Vx.Ivory, 12, maxLines = 1)
                Mono(meta?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: if (allowed) "" else "Needs permission", Vx.Dim, 10, maxLines = 1)
            }
            if (!allowed) VxButton("Allow", accent = true) { open(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconKey("prev", 38.dp, Vx.Ghost, Vx.Ivory) { player?.transportControls?.skipToPrevious() }
                IconKey(if (playing) "pause" else "playSolid", 48.dp, LocalAccent.current, onColor(LocalAccent.current)) {
                    if (playing) player?.transportControls?.pause() else player?.transportControls?.play()
                }
                IconKey("next", 38.dp, Vx.Ghost, Vx.Ivory) { player?.transportControls?.skipToNext() }
            }
        }
    }
}

@Composable
private fun Sliders(all: Boolean, canWrite: Boolean) {
    val ctx = LocalContext.current
    val am = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var brightness by remember { mutableFloatStateOf(Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128).toFloat()) }
    PillSlider("sun", if (canWrite) "Brightness" else "Tap to allow brightness", if (canWrite) ((brightness - 1f) / 254f).coerceIn(0f, 1f) else 0f) {
        if (canWrite) {
            brightness = 1f + it * 254f
            Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, brightness.toInt())
        } else open(ctx, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")))
    }
    val streams = listOf(
        Triple("Media", "sound" to AudioManager.STREAM_MUSIC, true), Triple("Ring", "ringer" to AudioManager.STREAM_RING, false),
        Triple("Alarm", "alarm" to AudioManager.STREAM_ALARM, false),
    )
    streams.filter { all || it.third }.forEach { (name, pair, _) ->
        val (icon, stream) = pair
        val max = am.getStreamMaxVolume(stream).coerceAtLeast(1)
        var volume by remember(stream) { mutableFloatStateOf(am.getStreamVolume(stream).toFloat() / max) }
        PillSlider(if (name == "Media") "music" else icon, "$name volume", volume) {
            volume = it
            try { am.setStreamVolume(stream, (it * max).roundToInt(), 0) } catch (e: SecurityException) { toast(ctx, "Turn off Do not disturb first") }
        }
    }
}

/** A thick slider that fills as you slide, with its icon inside. */
@Composable
private fun PillSlider(icon: String, label: String, fraction: Float, onChange: (Float) -> Unit) {
    val accent = LocalAccent.current
    val latest by rememberUpdatedState(onChange)
    val shape = RoundedCornerShape(27.dp)
    Box(
        Modifier.fillMaxWidth().height(54.dp).clip(shape).background(Vx.Panel).border(1.dp, Vx.Edge, shape)
            .pointerInput(Unit) { detectTapGestures { latest((it.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> change.consume(); latest((change.position.x / size.width).coerceIn(0f, 1f)) } },
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(accent.copy(alpha = .85f)))
        Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            VIcon(icon, if (fraction > .1f) onColor(accent) else Vx.Ivory, 24.dp)
            Spacer(Modifier.weight(1f))
            Mono(label, if (fraction > .9f) onColor(accent) else Vx.Ivory, 11)
        }
    }
}

@Composable
private fun BatteryCard(tick: Int) {
    val ctx = LocalContext.current
    val status = remember(tick / 10) { ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) } ?: return
    val level = status.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / status.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
    val charging = status.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
    val temperature = status.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(6.dp)) {
            Mono("Battery $level%" + if (charging) " · charging" else "", Vx.Ivory, 13)
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Vx.Ghost)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth((level / 100f).coerceIn(0f, 1f)).background(LocalAccent.current))
            }
            Spacer(Modifier.height(6.dp))
            Mono("Temperature $temperature °C", Vx.Dim, 11)
        }
    }
}
