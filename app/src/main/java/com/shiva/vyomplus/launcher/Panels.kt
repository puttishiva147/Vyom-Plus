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

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Vx.Panel)
        .border(1.dp, Vx.Edge, RoundedCornerShape(26.dp)).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Mono(title, Vx.Ivory, 11, 2f)
        Box(Modifier.fillMaxWidth().height(1.dp).background(Vx.Edge))
        content()
    }
}

@Composable
private fun Chips(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { i, o -> VxButton(o, Modifier.weight(1f), active = i == selected) { onSelect(i) } }
    }
}

@Composable
private fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Mono(label, Vx.Ivory, 12, 0.2f, Modifier.weight(1f))
        androidx.compose.material3.Switch(checked = on, onCheckedChange = onChange)
    }
}

@Composable
private fun Status(label: String, ok: Boolean, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Mono(label, Vx.Ivory, 13)
            Mono(if (ok) "ON" else "OFF", if (ok) LocalAccent.current else Vx.Dim, 11, 2f)
        }
        VxButton(action) { onClick() }
    }
}


private fun makeLauncherBackup(ctx: Context): String {
    val root = JSONObject().put("format", "vyomplus-backup-v1")
    val names = listOf("vyomplus_launcher", "vyomplus_branches", "vyom_preferences", "vyomplus_folders_0", "vyomplus_folders_1", "vyomplus_folders_2", "vyomplus_icons_0", "vyomplus_icons_1", "vyomplus_icons_2")
    names.forEach { name ->
        val values = JSONObject()
        ctx.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (key, value) ->
            when (value) {
                is String -> values.put(key, JSONObject().put("type", "string").put("value", value))
                is Int -> values.put(key, JSONObject().put("type", "int").put("value", value))
                is Long -> values.put(key, JSONObject().put("type", "long").put("value", value))
                is Float -> values.put(key, JSONObject().put("type", "float").put("value", value.toDouble()))
                is Boolean -> values.put(key, JSONObject().put("type", "boolean").put("value", value))
                is Set<*> -> values.put(key, JSONObject().put("type", "strings").put("value", JSONArray(value.filterIsInstance<String>())))
            }
        }
        root.put(name, values)
    }
    return root.toString(2)
}

private fun restoreLauncherBackup(ctx: Context, raw: String): Boolean = try {
    val root = JSONObject(raw)
    require(root.optString("format") == "vyomplus-backup-v1")
    listOf("vyomplus_launcher", "vyomplus_branches", "vyom_preferences", "vyomplus_folders_0", "vyomplus_folders_1", "vyomplus_folders_2", "vyomplus_icons_0", "vyomplus_icons_1", "vyomplus_icons_2").forEach { name ->
        val values = root.optJSONObject(name) ?: return@forEach
        val edit = ctx.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
        values.keys().forEach keyLoop@{ key ->
            val item = values.optJSONObject(key) ?: return@keyLoop
            when (item.optString("type")) {
                "string" -> edit.putString(key, item.optString("value"))
                "int" -> edit.putInt(key, item.optInt("value"))
                "long" -> edit.putLong(key, item.optLong("value"))
                "float" -> edit.putFloat(key, item.optDouble("value").toFloat())
                "boolean" -> edit.putBoolean(key, item.optBoolean("value"))
                "strings" -> { val a = item.optJSONArray("value") ?: JSONArray(); edit.putStringSet(key, (0 until a.length()).map { a.optString(it) }.toSet()) }
            }
        }
        edit.apply()
    }
    LP.init(ctx)
    BranchProfiles.initialize(ctx)
    true
} catch (_: Exception) { false }

@Composable
fun SettingsScreen(repo: AppRepo, apps: List<AppInfo>, onClose: () -> Unit, onManageWidgets: () -> Unit, onAppLock: () -> Unit) {
    val ctx = LocalContext.current
    var pendingWallpaperUri by remember { mutableStateOf<String?>(null) }
    val wallpaperPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingWallpaperUri = uri.toString()
    }
    var settingsQuery by remember { mutableStateOf("") }
    var backupMessage by remember { mutableStateOf("") }
    val exportBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) try { ctx.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(makeLauncherBackup(ctx)) }; backupMessage = "Backup saved successfully." } catch (_: Exception) { backupMessage = "Could not save backup." }
    }
    val importBackup = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) try { val raw = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""; backupMessage = if (restoreLauncherBackup(ctx, raw)) "Backup restored. Reopen VYOM+ to refresh every screen." else "Invalid or unsupported backup file." } catch (_: Exception) { backupMessage = "Could not read backup file." }
    }
    val resumed = HomeSignal.resume
    val a11yOn by VyomPlusA11y.enabled.collectAsState()
    val isHome = remember(resumed) { isDefaultHome(ctx) }
    val badges = remember(resumed) { notificationListenerOn(ctx) }
    val canWrite = remember(resumed) { Settings.System.canWrite(ctx) }

    Column(Modifier.fillMaxSize().background(Vx.Graphite).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            DotLogo(30)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Mono("SETTINGS", Vx.Ivory, 17, 2.5f)
                Mono("Personalise your launcher", Vx.Dim, 9, 0.4f)
            }
            VxButton("DONE", accent = true) { onClose() }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(22.dp)).background(Vx.Panel).border(1.dp, Vx.Edge, RoundedCornerShape(22.dp))
            .padding(horizontal = 13.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Mono("⌕", Vx.Dim, 20)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (settingsQuery.isBlank()) Mono("Search settings", Vx.Dim, 12)
                BasicTextField(value = settingsQuery, onValueChange = { settingsQuery = it }, singleLine = true,
                    cursorBrush = SolidColor(LocalAccent.current),
                    textStyle = TextStyle(color = Vx.Ivory, fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                    modifier = Modifier.fillMaxWidth())
            }
            if (settingsQuery.isNotBlank()) VxButton("×") { settingsQuery = "" }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            if (settingsQuery.isBlank() || "access permissions default home launcher navigation notification dots brightness rotation".contains(settingsQuery.trim(), ignoreCase = true)) Section("ACCESS") {
                Status("Vyom+ is my home app", isHome, "SET") { requestDefaultHome(ctx) }
                Status("Navigation (lock, shade, recents, screenshot)", a11yOn, "OPEN") { open(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                Status("Notification dots on icons", badges, "OPEN") { open(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                Status("Brightness + rotation control", canWrite, "ALLOW") {
                    open(ctx, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}")))
                }
                Mono("Navigation does not read your screen. Dots only count notifications; their text is never read.", Vx.Dim, 11)
            }
            if (settingsQuery.isBlank() || "accent colour color theme appearance".contains(settingsQuery.trim(), ignoreCase = true)) Section("ACCENT COLOUR") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ACCENTS.forEachIndexed { i, c ->
                        Box(
                            Modifier.size(38.dp).clip(androidx.compose.foundation.shape.CircleShape).background(c)
                                .border(if (i == LP.accent) 3.dp else 1.dp, if (i == LP.accent) Vx.Ivory else Vx.Edge, androidx.compose.foundation.shape.CircleShape)
                                .clickable { LP.putInt("accent", i) },
                        )
                    }
                }
                Mono(ACCENT_NAMES[LP.accent], Vx.Dim, 11, 2f)
            }
            if (settingsQuery.isBlank() || "icons app icon shape size label names dot original theme".contains(settingsQuery.trim(), ignoreCase = true)) Section("ICON THEME") {
                Mono("LAUNCHER-ONLY · ORIGINAL APP ICONS ARE NEVER MODIFIED", Vx.Dim, 9, 1f)
                Chips(listOf("VYOM+ DOT", "ORIGINAL"), LP.iconThemeMode) { LP.putInt("iconThemeMode", it) }
                Mono("Dot styling is optional. Switching updates launcher icons immediately; app APK resources remain unchanged.", Vx.Dim, 11)
            }
            if (settingsQuery.isBlank() || "icons app icon shape size label names".contains(settingsQuery.trim(), ignoreCase = true)) Section("ICON APPEARANCE") {
                Mono("SHAPE", Vx.Dim, 10, 2f)
                Chips(listOf("CIRCLE", "SQUIRCLE", "SQUARE"), LP.shape) { LP.putInt("shape", it) }
                SliderRow("SIZE ${LP.iconScale}%", LP.iconScale.toFloat(), 70f..130f) { LP.putInt("iconScale", it.toInt()) }
                Toggle("App names", LP.labels) { LP.putBool("labels", it) }
                SliderRow("LABEL SIZE ${LP.labelScale}%", LP.labelScale.toFloat(), 80f..130f) { LP.putInt("labelScale", it.toInt()) }
            }
            if (settingsQuery.isBlank() || "home grid columns rows layout spacing".contains(settingsQuery.trim(), ignoreCase = true)) Section("HOME GRID") {
                Mono("COLUMNS", Vx.Dim, 10, 2f)
                Chips(listOf("3", "4", "5", "6"), LP.cols - 3) { LP.putInt("cols", it + 3) }
                Mono("ROWS", Vx.Dim, 10, 2f)
                Chips(listOf("4", "5", "6", "7"), LP.rows - 4) { LP.putInt("rows", it + 4) }
                SliderRow("GRID SPACING ${LP.gridSpacing}dp", LP.gridSpacing.toFloat(), 0f..20f) { LP.putInt("gridSpacing", it.toInt()) }
            }
            if (settingsQuery.isBlank() || "clock time 24 hour".contains(settingsQuery.trim(), ignoreCase = true)) Section("CLOCK") {
                Chips(listOf("DOTS", "BIG", "SMALL", "OFF"), LP.clockStyle) { LP.putInt("clockStyle", it) }
                Text("CLOCK POSITION", color = Vx.Dim, style = androidx.compose.ui.text.TextStyle(fontSize = 10.sp, letterSpacing = 1.sp))
                Chips(listOf("TOP", "MIDDLE", "BOTTOM"), LP.clockPosition) { LP.putInt("clockPosition", it) }
                Toggle("24-hour", LP.h24) { LP.putBool("h24", it) }
            }
            if (settingsQuery.isBlank() || "wallpaper background photo image".contains(settingsQuery.trim(), ignoreCase = true)) Section("WALLPAPER") {
                Chips(listOf("DOTS", "SOLID", "SYSTEM", "CUSTOM"), LP.wallpaper) { LP.putInt("wallpaper", it) }
                VxButton("CHOOSE IMAGE FROM GALLERY", Modifier.fillMaxWidth()) { wallpaperPicker.launch(arrayOf("image/*")) }
                Mono("Preview is applied to the active branch. SYSTEM uses the phone wallpaper; CUSTOM uses a gallery image.", Vx.Dim, 11)
            }
            if (settingsQuery.isBlank() || "gestures swipe double tap lock".contains(settingsQuery.trim(), ignoreCase = true)) Section("GESTURES") {
                Mono("SWIPE DOWN ON HOME", Vx.Dim, 10, 2f)
                Chips(listOf("SHADE", "PANEL", "SEARCH"), LP.swipeDown) { LP.putInt("swipeDown", it) }
                Toggle("Double-tap to lock", LP.doubleTapLock) { LP.putBool("doubleTapLock", it) }
                Mono("Swipe up: all apps. Long-press empty space: these settings. Swipe left: widgets. Home button: back to page 1.", Vx.Dim, 11)
            }
            if (settingsQuery.isBlank() || "feel haptics vibration animation".contains(settingsQuery.trim(), ignoreCase = true)) Section("FEEL") {
                Toggle("Haptics", LP.haptics) { LP.putBool("haptics", it) }
                Toggle("Animations (blinking clock colon)", LP.anim) { LP.putBool("anim", it) }
            }
            if (settingsQuery.isBlank() || "hidden apps privacy private hide show".contains(settingsQuery.trim(), ignoreCase = true)) Section("HIDDEN APPS (${LP.hidden.size})") {
                if (LP.hidden.isEmpty()) Mono("None. Long-press an app > HIDE APP.", Vx.Dim, 11)
                LP.hidden.toList().forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Mono(apps.firstOrNull { it.pkg == p }?.label ?: p, Vx.Ivory, 13, 0f, Modifier.weight(1f))
                        VxButton("SHOW") { LP.toggleHidden(p) }
                    }
                }
            }
            if (settingsQuery.isBlank() || "app drawer applications search sort columns".contains(settingsQuery.trim(), ignoreCase = true)) Section("APP DRAWER") {
                Mono("COLUMNS", Vx.Dim, 10, 2f)
                Chips(listOf("3", "4", "5", "6"), LP.drawerCols - 3) { LP.putInt("drawerCols", it + 3) }
                Mono("SORT ORDER", Vx.Dim, 10, 2f)
                Chips(listOf("A–Z", "Z–A", "PACKAGE"), LP.drawerSort) { LP.putInt("drawerSort", it) }
                Mono("Search apps instantly. The letter rail is available in A–Z mode.", Vx.Dim, 11)
                Mono("Hidden apps are revealed by triple-tapping the dock drawer icon.", Vx.Dim, 11)
            }
            if (settingsQuery.isBlank() || "folders groups folder size".contains(settingsQuery.trim(), ignoreCase = true)) Section("FOLDERS") {
                Mono("FOLDER PRESENTATION", Vx.Dim, 10, 2f)
                Chips(listOf("COMPACT", "LIST", "GRID"), LP.folderStyle) { LP.putInt("folderStyle", it) }
                VxButton("CREATE / MANAGE FOLDERS", Modifier.fillMaxWidth()) {
                    // Folder management is available from the home long-press menu.
                    toast(ctx, "Long-press an empty home area, then choose CREATE / MANAGE FOLDERS.")
                }
            }
            if (settingsQuery.isBlank() || "widgets home screen manage".contains(settingsQuery.trim(), ignoreCase = true)) Section("WIDGETS") {
                Mono("Add, review and remove widgets from one place. Android widget providers keep their own permissions and configuration.", Vx.Dim, 11)
                VxButton("MANAGE HOME WIDGETS", Modifier.fillMaxWidth(), accent = true) { onManageWidgets() }
            }
            if (settingsQuery.isBlank() || "dock apps slots launcher button".contains(settingsQuery.trim(), ignoreCase = true)) Section("DOCK") {
                Mono("APP SLOTS · ${LP.dockSlots - 1}", Vx.Dim, 10, 2f)
                Chips(listOf("3", "4", "5", "6"), LP.dockSlots - 1 - 2) { LP.putInt("dockSlots", it + 3) }
                Mono("Drawer button remains centred. Add or remove dock apps from an app's long-press menu.", Vx.Dim, 11)
            }
            if (settingsQuery.isBlank() || "transitions animations slide fade".contains(settingsQuery.trim(), ignoreCase = true)) Section("TRANSITIONS") {
                Mono("PAGE TRANSITION", Vx.Dim, 10, 2f)
                Chips(listOf("SLIDE", "FADE", "INSTANT"), LP.transitionStyle) { LP.putInt("transitionStyle", it) }
                Toggle("Launcher animations", LP.anim) { LP.putBool("anim", it) }
                Mono("SLIDE uses the standard pager motion. FADE blends adjacent pages. INSTANT disables animated page jumps when returning to the home page.", Vx.Dim, 11)
            }
            if (settingsQuery.isBlank() || "privacy hidden apps security".contains(settingsQuery.trim(), ignoreCase = true)) Section("PRIVACY") {
                Mono("Hidden apps are removed from the normal drawer. Triple-tap the dock drawer icon to reveal and restore them.", Vx.Dim, 11)
            }
            if (settingsQuery.isBlank() || "app lock applications security pin protection".contains(settingsQuery.trim(), ignoreCase = true)) Section("APP LOCK") {
                Mono("Protect individual installed applications with your existing VYOM security PIN. App Lock is separate from Folder Lock and does not hide apps.", Vx.Dim, 11)
                VxButton("OPEN APP LOCK SETTINGS", Modifier.fillMaxWidth(), accent = true) { onAppLock() }
                Mono("${LP.lockedApps.size} APPLICATIONS LOCKED", Vx.Dim, 9)
            }
            if (settingsQuery.isBlank() || "backup restore export import data".contains(settingsQuery.trim(), ignoreCase = true)) Section("BACKUP & RESTORE") {
                Mono("Export or restore home layout, dock, hidden apps, folders, branch profiles and launcher preferences as a local JSON file.", Vx.Dim, 11)
                VxButton("EXPORT FULL VYOM+ BACKUP", Modifier.fillMaxWidth(), accent = true) { exportBackup.launch("vyomplus-backup.json") }
                VxButton("RESTORE FROM BACKUP", Modifier.fillMaxWidth()) { importBackup.launch("application/json") }
                if (backupMessage.isNotBlank()) Mono(backupMessage, Vx.Ivory, 11)
                VxButton("OPEN ANDROID BACKUP SETTINGS", Modifier.fillMaxWidth()) { open(ctx, Intent(Settings.ACTION_PRIVACY_SETTINGS)) }
            }
            if (settingsQuery.isBlank() || "tv connect remote television".contains(settingsQuery.trim(), ignoreCase = true)) Section("TV") {
                VxButton("OPEN TV CONNECT", Modifier.fillMaxWidth()) { open(ctx, Intent(ctx, ConnectActivity::class.java)) }
            }
            if (settingsQuery.isNotBlank() && listOf(
                "access permissions default home launcher navigation notification dots brightness rotation",
                "accent colour color theme appearance", "icons app icon shape size label names",
                "home grid columns rows layout spacing", "clock time 24 hour", "wallpaper background photo image",
                "gestures swipe double tap lock", "feel haptics vibration animation", "hidden apps privacy private hide show",
                "app drawer applications search sort columns", "folders groups folder size", "widgets home screen manage",
                "dock apps slots launcher button", "transitions animations slide fade", "privacy hidden apps security",
                "backup restore export import data", "tv connect remote television",
            ).none { it.contains(settingsQuery.trim(), ignoreCase = true) }) {
                Column(Modifier.fillMaxWidth().padding(top = 42.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Mono("NO MATCHING SETTINGS", Vx.Ivory, 13, 1.5f)
                    Mono("Try another keyword.", Vx.Dim, 10)
                }
            }
            Spacer(Modifier.height(30.dp))
        }
        pendingWallpaperUri?.let { uri ->
            WallpaperPreviewDialog(uri,
                onApply = {
                    try {
                        ctx.contentResolver.takePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        LP.putString("customWallpaperUri", uri); LP.putInt("wallpaper", 3)
                    } catch (_: Exception) { toast(ctx, "Unable to save this wallpaper.") }
                    pendingWallpaperUri = null
                },
                onCancel = { pendingWallpaperUri = null },
            )
        }
    }
}
