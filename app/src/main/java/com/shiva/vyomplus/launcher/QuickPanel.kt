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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
internal class Control(val id: String, val label: String, val isOn: (() -> Boolean)?, val press: () -> Unit)

private val DEFAULT_TILES = listOf(
    TileSpec("wifi", false), TileSpec("data", false), TileSpec("bluetooth", false), TileSpec("vani", false), TileSpec("cursor", false), TileSpec("airplane", false),
    TileSpec("people", false),
    TileSpec("torch", false), TileSpec("rotation", false), TileSpec("dnd", false), TileSpec("ringer", false),
    TileSpec("location", false), TileSpec("saver", false), TileSpec("theme", false), TileSpec("screenshot", false),
    TileSpec("lock", false), TileSpec("shade", false), TileSpec("tv", false),
    TileSpec("hotspot", false), TileSpec("record", false), TileSpec("dark", false), TileSpec("night", false),
    TileSpec("datasaver", false), TileSpec("share", false), TileSpec("qr", false), TileSpec("cast", false),
    TileSpec("display", false), TileSpec("sound", false), TileSpec("recents", false), TileSpec("power", false),
)

/** Drawn marks for tiles that have none of their own. */
private val ICON_OF = mapOf("cursor" to "edit", "record" to "screenshot", "dark" to "theme", "night" to "sun", "datasaver" to "data", "share" to "cast", "qr" to "apps",
    "silent" to "bell", "modes" to "dnd", "alarms" to "alarm", "extradim" to "sun", "cleaner" to "sound", "pulse" to "sun", "onehand" to "shade", "focus" to "dnd",
    "camaccess" to "camera", "micaccess" to "chat", "caption" to "chat", "security" to "security", "colorfix" to "theme", "invert" to "theme", "font" to "education",
    "hearing" to "sound", "speak" to "chat", "devices" to "tools", "wallet" to "finance", "storage" to "folder", "calc" to "tools", "song" to "music", "search" to "search",
    "applock" to "lock", "riding" to "travel", "pay" to "finance", "chatgpt" to "chat", "newrun" to "play", "voicerun" to "chat", "camera" to "camera", "notes" to "edit")

private fun controls(ctx: Context, torch: Torch, canWrite: Boolean, changed: () -> Unit, close: () -> Unit, openSettings: () -> Unit): List<Control> {
    val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val notifications = ctx.getSystemService(NotificationManager::class.java)
    fun system(action: String) { open(ctx, Intent(action)); close() }
    fun writeAccess() { open(ctx, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}"))); close() }
    fun global(name: String) = Settings.Global.getInt(ctx.contentResolver, name, 0) == 1
    fun rotating() = Settings.System.getInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
    fun safely(read: () -> Boolean) = { try { read() } catch (e: Exception) { false } }
    fun dnd() = notifications.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL

    // One tap switches where that can be done behind the panel; otherwise the phone's own switch opens.
    fun flip(id: String, read: () -> Boolean, action: String) = ShadeSwitch.press(id, read, changed, close) { system(action) }
    val wifiOn = safely { (ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).isWifiEnabled }
    val bluetoothOn = safely { @Suppress("DEPRECATION") (BluetoothAdapter.getDefaultAdapter()?.isEnabled == true) }
    val dataOn = safely { global("mobile_data") }
    val airplaneOn = safely { global(Settings.Global.AIRPLANE_MODE_ON) }
    val locationOn = safely { Build.VERSION.SDK_INT >= 28 && ctx.getSystemService(LocationManager::class.java).isLocationEnabled }
    val saverOn = safely { ctx.getSystemService(PowerManager::class.java).isPowerSaveMode }
    val internet = if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIFI_SETTINGS

    // Android reserves most radios for the system, so those tiles show the real state and open the system switch.
    return listOf(
        Control("wifi", "Wi-Fi", wifiOn) { flip("wifi", wifiOn, internet) },
        Control("bluetooth", "Bluetooth", bluetoothOn) { flip("bluetooth", bluetoothOn, Settings.ACTION_BLUETOOTH_SETTINGS) },
        Control("data", "Mobile data", dataOn) { flip("data", dataOn, internet) },
        Control("airplane", "Airplane", airplaneOn) { flip("airplane", airplaneOn, Settings.ACTION_AIRPLANE_MODE_SETTINGS) },
        Control("people", "Switch user", null) { system("android.settings.USER_SETTINGS") },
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
        Control("location", "Location", locationOn) { flip("location", locationOn, Settings.ACTION_LOCATION_SOURCE_SETTINGS) },
        Control("saver", "Battery saver", saverOn) { flip("saver", saverOn, Settings.ACTION_BATTERY_SAVER_SETTINGS) },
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
        Control("hotspot", "Hotspot", null) { close(); ShadeSwitch.tap(listOf("hotspot", "हॉटस्पॉट")) { system(Settings.ACTION_WIRELESS_SETTINGS) } },
        Control("record", "Screen record", null) { close(); ShadeSwitch.tap(listOf("screen record", "screen recorder", "record screen", "स्क्रीन रिकॉर्ड")) { openShade(ctx) } },
        Control("dark", "Dark mode", safely { ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES }) {
            close(); ShadeSwitch.tap(listOf("dark theme", "dark mode", "गहरे रंग")) { system(Settings.ACTION_DISPLAY_SETTINGS) }
        },
        Control("night", "Eye comfort", null) { close(); ShadeSwitch.tap(listOf("night light", "eye comfort", "eye care", "नाइट लाइट")) { system(Settings.ACTION_NIGHT_DISPLAY_SETTINGS) } },
        Control("datasaver", "Data saver", null) { close(); ShadeSwitch.tap(listOf("data saver", "डेटा सेवर")) { system(Settings.ACTION_DATA_USAGE_SETTINGS) } },
        Control("share", "Quick share", null) { close(); ShadeSwitch.tap(listOf("quick share", "nearby share", "क्विक शेयर")) { system(Settings.ACTION_BLUETOOTH_SETTINGS) } },
        Control("qr", "QR scanner", null) { close(); ShadeSwitch.tap(listOf("qr code", "qr scanner", "scan qr", "क्यूआर")) { system(Settings.ACTION_SETTINGS) } },
        Control("cast", "Cast", null) { system(Settings.ACTION_CAST_SETTINGS) },
        Control("nfc", "NFC", null) { system(Settings.ACTION_NFC_SETTINGS) },
        Control("settings", "Vyom settings", null, openSettings),
        Control("space", "My Space", null) { open(ctx, Intent(ctx, com.shiva.vyomplus.space.SpaceActivity::class.java)); close() },
        Control("vani", "Vyom Vani", null) { close(); VyomPlusA11y.instance?.let { Vani.show(it) } ?: toast(ctx, "Vyom Vani needs Vyom+ Navigation") },
        Control("cursor", "Live cursor", null) { close(); VyomPlusA11y.instance?.let { VaniCursor.start(it) } ?: toast(ctx, "The live cursor needs Vyom+ Navigation") },
        Control("tv", "TV Connect", null) { open(ctx, Intent(ctx, ConnectActivity::class.java)); close() },
        Control("silent", "Silent", safely { am.ringerMode == AudioManager.RINGER_MODE_SILENT }) {
            if (!notifications.isNotificationPolicyAccessGranted) system(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            else { am.ringerMode = if (am.ringerMode == AudioManager.RINGER_MODE_SILENT) AudioManager.RINGER_MODE_NORMAL else AudioManager.RINGER_MODE_SILENT; changed() }
        },
        Control("modes", "Modes", null) { system("android.settings.ZEN_MODE_SETTINGS") },
        Control("alarms", "Alarm", null) { system(android.provider.AlarmClock.ACTION_SHOW_ALARMS) },
        Control("cleaner", "Speaker cleaner", null) { cleanSpeaker(ctx) },
        Control("security", "Security and privacy", null) { system(Settings.ACTION_SECURITY_SETTINGS) },
        Control("font", "Font size", null) { system("android.settings.TEXT_READING_SETTINGS") },
        Control("storage", "Storage", null) { system(Settings.ACTION_INTERNAL_STORAGE_SETTINGS) },
        Control("calc", "Calculator", null) { open(ctx, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR)); close() },
        Control("song", "Song search", null) { system("com.google.android.googlequicksearchbox.MUSIC_SEARCH") },
        Control("search", "Search", null) { system("android.search.action.GLOBAL_SEARCH") },
        Control("camera", "Camera", null) { system(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA) },
        Control("notes", "Notes", null) { open(ctx, Intent(ctx, NotesActivity::class.java)); close() },
        Control("applock", "App lock", null, openSettings),
        Control("chatgpt", "ChatGPT", null) {
            val app = ctx.packageManager.getLaunchIntentForPackage("com.openai.chatgpt")
            if (app == null) toast(ctx, "ChatGPT is not installed") else { open(ctx, app); close() }
        },
    ) + PHONE_TILES.map { t ->
        // These live only in the phone's own quick settings; one tap presses the switch there, or opens its settings page.
        Control(t.id, t.label, null) { close(); ShadeSwitch.tap(t.words) { if (t.page == null) toast(ctx, "This phone has no ${t.label} switch") else system(t.page) } }
    }
}

private class PhoneTile(val id: String, val label: String, val words: List<String>, val page: String?)

private val PHONE_TILES = listOf(
    PhoneTile("extradim", "Extra dim", listOf("extra dim"), "android.settings.REDUCE_BRIGHT_COLORS_SETTINGS"),
    PhoneTile("pulse", "Pulse light", listOf("pulse light"), "android.settings.NOTIFICATION_SETTINGS"),
    PhoneTile("onehand", "One-handed mode", listOf("one-handed", "one handed"), "android.settings.action.ONE_HANDED_SETTINGS"),
    PhoneTile("focus", "Focus mode", listOf("focus mode"), Settings.ACTION_SETTINGS),
    PhoneTile("camaccess", "Camera access", listOf("camera access"), Settings.ACTION_PRIVACY_SETTINGS),
    PhoneTile("micaccess", "Mic access", listOf("mic access", "microphone access"), Settings.ACTION_PRIVACY_SETTINGS),
    PhoneTile("caption", "Live caption", listOf("live caption"), Settings.ACTION_CAPTIONING_SETTINGS),
    PhoneTile("colorfix", "Color correction", listOf("color correction", "colour correction"), Settings.ACTION_ACCESSIBILITY_SETTINGS),
    PhoneTile("invert", "Color inversion", listOf("color inversion", "colour inversion"), Settings.ACTION_ACCESSIBILITY_SETTINGS),
    PhoneTile("hearing", "Hearing devices", listOf("hearing devices", "hearing aids"), Settings.ACTION_ACCESSIBILITY_SETTINGS),
    PhoneTile("speak", "Select to speak", listOf("select to speak"), Settings.ACTION_ACCESSIBILITY_SETTINGS),
    PhoneTile("devices", "Device controls", listOf("device controls"), Settings.ACTION_SETTINGS),
    PhoneTile("wallet", "E-wallet", listOf("wallet"), "android.settings.NFC_PAYMENT_SETTINGS"),
    PhoneTile("riding", "Riding mode", listOf("riding mode", "driving mode"), Settings.ACTION_SETTINGS),
    PhoneTile("pay", "Scan and pay", listOf("scan & pay", "scan and pay", "scan to pay"), null),
    PhoneTile("newrun", "New run", listOf("new run"), null),
    PhoneTile("voicerun", "Voice run", listOf("voice run"), null),
)

/** A low tone for fifteen seconds, which shakes water and dust out of the speaker. */
private fun cleanSpeaker(ctx: Context) {
    try {
        val rate = 22050
        val wave = ShortArray(rate) { (kotlin.math.sin(2 * Math.PI * 180 * it / rate) * 30000).toInt().toShort() }
        val track = android.media.AudioTrack(AudioManager.STREAM_MUSIC, rate, android.media.AudioFormat.CHANNEL_OUT_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT, wave.size * 2, android.media.AudioTrack.MODE_STATIC)
        track.write(wave, 0, wave.size)
        track.setLoopPoints(0, wave.size, 14)
        track.play()
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ track.release() }, 15_500)
        toast(ctx, "Cleaning the speaker for 15 seconds. Turn the volume up.")
    } catch (e: Exception) { toast(ctx, "The speaker is busy") }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuickPanel(onClose: () -> Unit, onSettings: () -> Unit, top: Dp = 0.dp) {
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
    // Controls added by an update are put at the end of a list the person arranged earlier, once.
    LaunchedEffect(Unit) {
        if (!LP.tilesAdded) {
            if (LP.tiles.isNotEmpty()) save(tiles + DEFAULT_TILES.filter { new -> tiles.none { it.id == new.id } })
            LP.putBool("tilesAdded", true)
        }
        if (!LP.vaniTile) {
            if (LP.tiles.isNotEmpty()) save(listOf(TileSpec("vani", false)) + decodeTiles(LP.tiles, all.keys, DEFAULT_TILES).filter { it.id != "vani" })
            LP.putBool("vaniTile", true)
        }
        // Wi-Fi, mobile data and Bluetooth lead; Vani follows them.
        if (!LP.vaniPlace) {
            if (LP.tiles.isNotEmpty()) {
                val now = decodeTiles(LP.tiles, all.keys, DEFAULT_TILES)
                val first = listOf("wifi", "data", "bluetooth", "vani").mapNotNull { id -> now.firstOrNull { it.id == id } }
                save(first + now.filter { it !in first })
            }
            LP.putBool("vaniPlace", true)
        }
        if (!LP.cursorTile) {
            if (LP.tiles.isNotEmpty()) {
                val now = decodeTiles(LP.tiles, all.keys, DEFAULT_TILES).filter { it.id != "cursor" }
                val at = now.indexOfFirst { it.id == "vani" } + 1
                save(now.take(at) + TileSpec("cursor", false) + now.drop(at))
            }
            LP.putBool("cursorTile", true)
        }
    }

    var menu by remember { mutableStateOf(false) }
    // The whole screen and fully solid, so nothing underneath competes with it.
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { menu = false } }) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().padding(top = top).verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (LP.quickTop > 0) Spacer(Modifier.height(LP.quickTop.dp))
            Header(tick, menu, onMenu = { menu = !menu })
            if (menu) Column(
                Modifier.align(Alignment.End).width(220.dp).clip(RoundedCornerShape(20.dp)).background(Vx.Panel).border(1.dp, Vx.Edge, RoundedCornerShape(20.dp))
                    .padding(vertical = 6.dp),
            ) {
                if (!namesAllowed(ctx)) MenuLine("wifi", "Show network names") { open(ctx, Intent(ctx, NamesActivity::class.java)); onClose() }
                MenuLine("edit", if (editing) "Finish editing" else "Edit controls") { editing = !editing; menu = false }
                MenuLine("settings", "Phone settings") { open(ctx, Intent(Settings.ACTION_SETTINGS)); onClose() }
                MenuLine("apps", "Vyom+ settings", onSettings)
            }

            if (editing) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VxButton("↶ Undo", Modifier.weight(1f), active = LP.canUndo) { LP.undo() }
                    VxButton("↷ Redo", Modifier.weight(1f), active = LP.canRedo) { LP.redo() }
                    VxButton("Done", Modifier.weight(1f), accent = true) { editing = false }
                }
                if (!LP.freeQuick) Mono("Drag a ≡ bar to move a block. Drag a ↕ bar to make it bigger or smaller.", Vx.Dim, 11)
            }
            val hero = tiles.take(4)
            val rest = tiles.drop(4)
            val gap = LP.tileGap.dp
            val order = quickSections()
            // Sections come in the order, and with the gaps, chosen in the editor.
            if (editing) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VxButton("Blocks", Modifier.weight(1f), accent = !LP.freeQuick) { LP.putBool("freeQuick", false) }
                VxButton("Move anything", Modifier.weight(1f), accent = LP.freeQuick) { LP.putBool("freeQuick", true) }
            }
            if (LP.freeQuick) {
                if (editing) {
                    Mono("Drag any button, key or slider to move it. Drag its corner dot to size it.", Vx.Dim, 11)
                    VxButton("Reset positions") { LP.reset("freeItems") }
                }
                FreeBoard(all, tiles, tick, canWrite, editing)
            }
            order.forEach { (section, on) ->
                if (LP.freeQuick || (!on && !editing)) return@forEach
                key(section) {
                    SectionBox(section, on, editing, order) {
                        when (section) {
                            "connect" -> {
                                hero.chunked(2).forEach { row ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                                        row.forEach { spec -> WideKey(all.getValue(spec.id), tick, Modifier.weight(1f), LP.heroHeight.dp) }
                                        if (row.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                                if (LP.panelMedia) MediaCard(tick, Modifier.fillMaxWidth())
                            }
                            "sliders" -> if (LP.panelSliders) Sliders(expanded, canWrite)
                            else -> if (LP.bigTiles) {
                                (if (expanded) rest else rest.take(LP.quickRows * 2)).chunked(2).forEach { row ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                                        row.forEach { spec -> WideKey(all.getValue(spec.id), tick, Modifier.weight(1f), LP.tileHeight.dp) }
                                        if (row.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            } else {
                                // Pages that swipe sideways, as on the phone, so every control is one flick away.
                                val columns = LP.tileColumns.coerceAtLeast(4)
                                val rows = tileRows(rest, columns)
                                val pages = rows.chunked(if (expanded || editing) rows.size.coerceAtLeast(1) else LP.quickRows.coerceAtLeast(1))
                                val pager = rememberPagerState { pages.size }
                                HorizontalPager(pager, Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) { page ->
                                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                                        pages.getOrNull(page)?.forEach { row ->
                                            Row(Modifier.fillMaxWidth()) {
                                                row.forEach { spec ->
                                                    val control = all.getValue(spec.id)
                                                    Column(Modifier.weight(if (spec.wide) 2f else 1f)) {
                                                        RoundKey(control, tick, Modifier.fillMaxWidth(), LP.tileHeight.dp, spec.wide) { control.press() }
                                                    }
                                                }
                                                val used = row.sumOf { if (it.wide) 2.0 else 1.0 }.toFloat()
                                                if (used < columns) Spacer(Modifier.weight(columns - used))
                                            }
                                        }
                                    }
                                }
                                if (pages.size > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                                    repeat(pages.size) { Box(Modifier.padding(horizontal = 3.dp).size(if (it == pager.currentPage) 8.dp else 6.dp).clip(CircleShape).background(if (it == pager.currentPage) Vx.Ivory else Vx.Dim)) }
                                }
                            }
                        }
                    }
                }
            }
            if (editing) QuickEditor(tiles, all.mapValues { it.value.label }, ::save) { editing = false }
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

/** A block of the panel. While editing, it carries a bar to move it and a bar to size it, and its keys are asleep. */
@Composable
private fun SectionBox(id: String, on: Boolean, editing: Boolean, order: List<Pair<String, Boolean>>, content: @Composable ColumnScope.() -> Unit) {
    val spacing = Arrangement.spacedBy(LP.tileGap.dp)
    if (!editing) { Column(verticalArrangement = spacing, content = content); return }
    val latest by rememberUpdatedState(order)
    val shape = RoundedCornerShape(18.dp)
    val (name, size, range) = when (id) {
        "connect" -> Triple("Connections and music", "heroHeight", 48..110)
        "sliders" -> Triple("Sliders", "sliderHeight", 34..80)
        else -> Triple("Tiles", "tileHeight", 46..100)
    }
    Column(Modifier.fillMaxWidth().border(1.dp, LocalAccent.current.copy(alpha = .6f), shape).padding(6.dp), verticalArrangement = spacing) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.weight(1f).height(40.dp).clip(shape).background(Vx.Ghost).pointerInput(Unit) {
                    var total = 0f
                    detectVerticalDragGestures(onDragStart = { total = 0f }) { change, amount ->
                        change.consume()
                        total += amount
                        val from = latest.indexOfFirst { it.first == id }
                        val to = from + if (total > 60.dp.toPx()) 1 else if (total < -60.dp.toPx()) -1 else 0
                        if (to != from && to in latest.indices) { keepSections(latest.toMutableList().apply { add(to, removeAt(from)) }); total = 0f }
                    }
                },
                contentAlignment = Alignment.Center,
            ) { Mono("≡  $name", Vx.Ivory, 12) }
            Spacer(Modifier.width(8.dp))
            VxButton(if (on) "Hide" else "Show") { keepSections(latest.map { if (it.first == id) id to !on else it }) }
        }
        if (on) Box {
            Column(verticalArrangement = spacing, content = content)
            Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { } })
        }
        if (on) Box(
            Modifier.fillMaxWidth().height(34.dp).clip(shape).background(Vx.Ghost).pointerInput(Unit) {
                var value = 0f
                detectVerticalDragGestures(onDragStart = { value = when (size) { "heroHeight" -> LP.heroHeight; "sliderHeight" -> LP.sliderHeight; else -> LP.tileHeight }.toFloat() }) { change, amount ->
                    change.consume()
                    value = (value + amount / density).coerceIn(range.first.toFloat(), range.last.toFloat())
                    LP.putInt(size, value.roundToInt())
                }
            },
            contentAlignment = Alignment.Center,
        ) { Mono("↕  drag to resize", Vx.Dim, 11) }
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
private fun Header(tick: Int, menu: Boolean, onMenu: () -> Unit) {
    val now = remember(tick) { Date() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Mono(SimpleDateFormat(if (LP.h24) "HH:mm" else "h:mm a", Locale.getDefault()).format(now), Vx.Ivory, 34)
            Mono(SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(now), Vx.Dim, 12)
        }
        Box(Modifier.size(48.dp).clip(CircleShape).background(if (menu) Vx.Ghost else Color.Transparent).clickable(onClick = onMenu).semantics { contentDescription = "More" }, contentAlignment = Alignment.Center) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { repeat(3) { Box(Modifier.size(4.dp).clip(CircleShape).background(Vx.Ivory)) } }
        }
    }
}

@Composable
private fun MenuLine(icon: String, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        VIcon(icon, Vx.Ivory, 18.dp)
        Spacer(Modifier.width(12.dp))
        Mono(label, Vx.Ivory, 13)
    }
}

/** What a tile was just asked to become, shown until the phone reports the same. */
private val asked = mutableStateMapOf<String, Pair<Boolean, Long>>()

private fun shownOn(control: Control, tick: Int): Boolean {
    // Reading the tick keeps the state fresh; the torch also reports through its own callback.
    val real = tick >= 0 && control.isOn?.invoke() == true
    val wish = asked[control.id] ?: return real
    return if (real == wish.first || android.os.SystemClock.elapsedRealtime() - wish.second > 3500) real else wish.first
}

/** The tile changes under the finger; the phone catches up a moment later. */
private fun tapped(view: android.view.View, control: Control, run: () -> Unit = control.press) {
    view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
    val instant = control.id in setOf("wifi", "bluetooth", "data", "airplane", "location", "saver") && LP.directSwitch && VyomPlusA11y.instance != null
    if (instant) control.isOn?.let { asked[control.id] = !it() to android.os.SystemClock.elapsedRealtime() }
    run()
}

private val PAGES = mapOf(
    "wifi" to Settings.ACTION_WIFI_SETTINGS, "bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS, "data" to Settings.ACTION_DATA_ROAMING_SETTINGS,
    "hotspot" to "android.settings.TETHER_SETTINGS", "airplane" to Settings.ACTION_AIRPLANE_MODE_SETTINGS, "location" to Settings.ACTION_LOCATION_SOURCE_SETTINGS,
    "saver" to Settings.ACTION_BATTERY_SAVER_SETTINGS, "dnd" to "android.settings.ZEN_MODE_SETTINGS", "silent" to Settings.ACTION_SOUND_SETTINGS,
    "ringer" to Settings.ACTION_SOUND_SETTINGS, "rotation" to Settings.ACTION_DISPLAY_SETTINGS, "dark" to Settings.ACTION_DISPLAY_SETTINGS,
    "night" to Settings.ACTION_NIGHT_DISPLAY_SETTINGS, "datasaver" to Settings.ACTION_DATA_USAGE_SETTINGS, "cast" to Settings.ACTION_CAST_SETTINGS,
    "nfc" to Settings.ACTION_NFC_SETTINGS,
)

/** Held: the phone's settings page for that switch. */
private fun held(view: android.view.View, control: Control) {
    val page = PAGES[control.id] ?: return control.press()
    view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
    val ctx = view.context
    fun go(intent: Intent) = try { ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (e: Exception) { false }
    val shown = (control.id == "hotspot" && go(Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings"))) ||
        go(Intent(page)) || go(Intent(Settings.ACTION_WIRELESS_SETTINGS))
    if (shown) VyomPlusA11y.instance?.closePulled() else toast(ctx, "Not available on this phone")
}

/** A connection: its mark, its name and whether it is on, in one wide pill. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun WideKey(control: Control, tick: Int, modifier: Modifier, height: Dp) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val active = shownOn(control, tick)
    val detail = remember(tick, control.id, active) { if (active) networkName(ctx, control.id) else null }
    val fill by animateColorAsState(if (active) LocalAccent.current else Vx.Ghost, label = "tile")
    val ink = if (active) onColor(LocalAccent.current) else Vx.Ivory
    val press = remember { MutableInteractionSource() }
    val give by animateFloatAsState(if (press.collectIsPressedAsState().value) .93f else 1f, spring(.5f, 700f), label = "give")
    val shape = RoundedCornerShape(when (LP.tileShape) { 1 -> 22.dp; 2 -> 10.dp; else -> 36.dp })
    Row(
        modifier.graphicsLayer { scaleX = give; scaleY = give }.height(height).clip(shape).background(fill).combinedClickable(press, LocalIndication.current, onLongClick = { held(view, control) }) { tapped(view, control) }.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VIcon(tileIcons()[control.id] ?: ICON_OF[control.id] ?: control.id, ink, 24.dp)
        Spacer(Modifier.width(12.dp))
        Column {
            Mono(control.label, ink, 13, maxLines = 1)
            if (control.isOn != null) Mono(detail ?: if (active) "On" else "Off", ink.copy(alpha = .6f), 10, maxLines = 1)
        }
    }
}

/** A round control with its name underneath. A wide one stretches into a pill. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun RoundKey(control: Control, tick: Int, modifier: Modifier, size: Dp, wide: Boolean = false, onClick: () -> Unit) {
    val view = LocalView.current
    val active = shownOn(control, tick)
    val shape = when (LP.tileShape) { 1 -> RoundedCornerShape(18.dp); 2 -> RoundedCornerShape(8.dp); else -> CircleShape }
    val fill by animateColorAsState(if (active) LocalAccent.current else Vx.Ghost, label = "tile")
    val ink = if (active) onColor(LocalAccent.current) else Vx.Ivory
    val press = remember { MutableInteractionSource() }
    val give by animateFloatAsState(if (press.collectIsPressedAsState().value) .88f else 1f, spring(.5f, 700f), label = "give")
    Column(modifier.graphicsLayer { scaleX = give; scaleY = give }.combinedClickable(press, null, onLongClick = { held(view, control) }) { tapped(view, control, onClick) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(
            (if (wide) Modifier.fillMaxWidth().padding(horizontal = 6.dp).height(size) else Modifier.size(size)).clip(shape).background(fill),
            contentAlignment = Alignment.Center,
        ) { VIcon(tileIcons()[control.id] ?: ICON_OF[control.id] ?: control.id, ink, size * .46f) }
        Spacer(Modifier.height(4.dp))
        Mono(control.label, Vx.Ivory, 10, maxLines = 1)
    }
}

/** Controls whatever is playing. Android only shares media sessions with apps that have notification access. */
@Composable
private fun MediaCard(tick: Int, modifier: Modifier) {
    val ctx = LocalContext.current
    val player: MediaController? = remember(tick) {
        try {
            ctx.getSystemService(MediaSessionManager::class.java)
                .getActiveSessions(ComponentName(ctx, NotifListener::class.java)).firstOrNull { !onTv(it) && it.alive() }
        } catch (e: SecurityException) { null }
    }
    val playing = remember(tick) { player?.playbackState?.state == PlaybackState.STATE_PLAYING }
    val meta = remember(tick) { player?.metadata }
    val allowed = remember(tick) { notificationListenerOn(ctx) }
    GlassCard(modifier) {
        // The name gets a line of its own; the buttons sit under it.
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            VIcon("music", LocalAccent.current, 24.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Mono(meta?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: if (allowed) "Nothing playing" else "Media controls", Vx.Ivory, 14, maxLines = 1)
                Mono(meta?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: if (allowed) "" else "Needs permission", Vx.Dim, 11, maxLines = 1)
            }
            if (!allowed) VxButton("Allow", accent = true) { open(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            else if (player != null) IconKey("close", 32.dp, Vx.Ghost, Vx.Ivory) { player.closePlayer() }
        }
        if (allowed) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconKey("prev", (40 * LP.mediaSize / 100).dp, Color.Transparent, Vx.Ivory) { player?.transportControls?.skipToPrevious() }
            IconKey(if (playing) "pause" else "playSolid", (46 * LP.mediaSize / 100).dp, LocalAccent.current, onColor(LocalAccent.current)) {
                if (playing) player?.transportControls?.pause() else player?.transportControls?.play()
            }
            IconKey("next", (40 * LP.mediaSize / 100).dp, Color.Transparent, Vx.Ivory) { player?.transportControls?.skipToNext() }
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
internal fun PillSlider(icon: String, label: String, fraction: Float, high: Dp = LP.sliderHeight.dp, onChange: (Float) -> Unit) {
    val accent = LocalAccent.current
    val latest by rememberUpdatedState(onChange)
    val shape = RoundedCornerShape(27.dp)
    Box(
        Modifier.fillMaxWidth().height(high).clip(shape).background(Vx.Panel).border(1.dp, Vx.Edge, shape)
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
