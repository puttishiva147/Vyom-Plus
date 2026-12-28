package com.shiva.vyomplus.launcher

/* The Settings page for the Vyom+ lock screen and its full-screen editor. */

import com.shiva.vyomplus.tr
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.shiva.vyomplus.ui.*

@Composable
private fun rememberLayers(config: LockConfig) = LocalContext.current.let { ctx ->
    remember(config.wall, config.photo, config.depth, LockStore.revision) {
        val screen = ctx.resources.displayMetrics
        val (back, front) = LockStore.layers(ctx, config, 720, 720 * screen.heightPixels / screen.widthPixels)
        back.asImageBitmap() to front?.asImageBitmap()
    }
}

@Composable
fun LockStudio(repo: AppRepo, apps: List<AppInfo>) {
    val ctx = LocalContext.current
    val config = LockStore.load(ctx)
    val screen = ctx.resources.displayMetrics
    val navigation by VyomPlusA11y.enabled.collectAsState()
    val layers = rememberLayers(config)
    var editing by remember { mutableStateOf(false) }
    fun openNavigation() = open(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    VxCard {
        val live = config.enabled && navigation
        Mono(if (live) "Vyom+ lock screen is ON" else "Vyom+ lock screen is OFF", if (live) LocalAccent.current else Vx.Ivory, 14)
        val context = androidx.compose.ui.platform.LocalContext.current
        Mono("Vyom+ version " + remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }, Vx.Dim, 10)
        Mono("1. Lock screen switched on: ${if (config.enabled) "yes" else "no"}", Vx.Ivory, 11)
        Mono("2. Vyom+ Navigation permission: ${if (navigation) "yes" else "no"}", Vx.Ivory, 11)
        val swipes = navigation && VyomPlusA11y.instance?.canSwipe() == true
        Mono("3. Swipe up opens the keypad directly: ${if (swipes) "yes" else "no. Switch Vyom+ Navigation off and on again"}", if (swipes) Vx.Ivory else LocalAccent.current, 11)
        if (!config.enabled) VxButton("Switch it on", Modifier.fillMaxWidth(), accent = true) { LockStore.save(ctx, config.copy(enabled = true)) }
        else VxButton("Switch it off", Modifier.fillMaxWidth()) { LockStore.save(ctx, config.copy(enabled = false)) }
        if (!navigation) {
            VxButton("Give Vyom+ Navigation permission", Modifier.fillMaxWidth(), accent = config.enabled) { openNavigation() }
            Mono("If it is greyed out: App info, three dots, Allow restricted settings.", Vx.Dim, 10)
        }
        Mono(tr("If the lock screen disappears after a while, the phone is closing Vyom+. Set Vyom+ to \"Don't optimise\" below and turn on Auto launch in App info."), Vx.Dim, 10)
        VxButton("Battery optimisation settings", Modifier.fillMaxWidth()) { open(ctx, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        Mono("It covers the phone's clock with yours. Only one password is asked: the phone's own when the phone is locked.", Vx.Dim, 10)
    }
    val askPin = LockStore.askPin(ctx)
    val phoneLocked = ctx.getSystemService(android.app.KeyguardManager::class.java).isDeviceSecure
    var creatingPin by remember { mutableStateOf(false) }
    VxCard {
        Mono("Password on the lock screen", LocalAccent.current, 11)
        if (phoneLocked) Mono("Your phone has its own screen lock, so only the phone's keypad is shown. Vyom+ asks nothing extra.", Vx.Ivory, 11)
        else {
            if (creatingPin) LockPasscodeSetup(onSaved = { LockStore.setAskPin(ctx, true); creatingPin = false }, onCancel = { creatingPin = false })
            else if (askPin) {
                VxButton("Lock screen passcode: ON (tap to switch off)", Modifier.fillMaxWidth()) { LockStore.setAskPin(ctx, false) }
                VxButton("Change lock screen passcode", Modifier.fillMaxWidth()) { creatingPin = true }
            } else VxButton("Set a lock screen passcode", Modifier.fillMaxWidth(), accent = true) { creatingPin = true }
            Mono(
                if (askPin) "This passcode is only for the lock screen. Your privacy PIN does not open it."
                else "No password is asked on the lock screen. Set one only if you want it; it must differ from your privacy PIN.",
                Vx.Ivory, 11,
            )
        }
        Mono("Vyom+ passcode alone is weaker than the phone's lock: no fingerprint, and someone who knows phones can get past it.", Vx.Dim, 10)
        VxButton("Open phone security settings", Modifier.fillMaxWidth()) { open(ctx, Intent(Settings.ACTION_SECURITY_SETTINGS)) }
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.width(230.dp).aspectRatio(screen.widthPixels / screen.heightPixels.toFloat())
                .clip(RoundedCornerShape(30.dp)).border(2.dp, Vx.Edge, RoundedCornerShape(30.dp))
        ) {
            LockFace(config, layers.first, layers.second, preview = true)
            Box(Modifier.matchParentSize().clickable { editing = true })
        }
    }
    VxButton("Edit my lock screen", Modifier.fillMaxWidth(), accent = true) { editing = true }
    VxCard {
        Mono("What the lock screen shows", LocalAccent.current, 11)
        if (!hasNotificationAccess(ctx)) {
            VxButton("Allow notification access (for notifications and music)", Modifier.fillMaxWidth(), accent = true) { open(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        }
        fun value(key: String, default: Int) = LockStore.option(ctx, key, default)
        @Composable
        fun pick(label: String, key: String, default: Int, names: List<String>, values: List<Int> = names.indices.toList()) {
            val now = value(key, default)
            VxButton("$label: ${names.getOrElse(values.indexOf(now)) { "$now" }}", Modifier.fillMaxWidth()) {
                LockStore.setOption(ctx, key, values[(values.indexOf(now) + 1) % values.size])
            }
        }
        val onOff = listOf("Off", "On")
        pick("Notifications", "notes", 2, listOf("Off", "App name only", "With message"))
        pick("Music player", "music", 1, onOff)
        pick("Charging animation", "charging", 1, onOff)
        pick("Status icons on top", "header", 1, onOff)
        pick("Fingerprint button", "finger", 0, onOff)
        pick("Shortcut design", "shortcutLook", 0, listOf("Glass", "Dot ring", "Dark tile", "Icon only"))
        pick("Double-tap to sleep", "doubletap", 1, onOff)
        pick("Show as soon as screen goes off", "instant", 1, onOff)
        pick("Swipe needed to unlock", "swipe", 25, listOf("Short", "Medium", "Long"), listOf(12, 25, 40))
        Mono("Tap a button to change it.", Vx.Dim, 10)
    }
    VxCard {
        Mono("Ready designs", LocalAccent.current, 11)
        LOCK_THEMES.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (name, apply) -> VxButton(name, Modifier.weight(1f)) { LockStore.save(ctx, apply(config)) } }
            }
        }
    }
    if (editing) LockEditor(repo, apps) { editing = false }
}

/** Drag anything to move it, pinch to resize it. Dragging empty space moves the wallpaper. */
@Composable
private fun LockEditor(repo: AppRepo, apps: List<AppInfo>, onClose: () -> Unit) {
    val ctx = LocalContext.current
        var config by remember { mutableStateOf(LockStore.load(ctx)) }
    var selected by remember { mutableStateOf<Int?>(null) }
    var tab by remember { mutableStateOf("wall") }
    var collapsed by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var version by remember { mutableIntStateOf(0) } // a new photo or cut-out was written
    val bounds = remember { HashMap<Int, Rect>() }
    val screen = ctx.resources.displayMetrics
    val layers = remember(config.wall, config.photo, config.depth, version) {
        val (back, front) = LockStore.layers(ctx, config, 720, 720 * screen.heightPixels / screen.widthPixels)
        back.asImageBitmap() to front?.asImageBitmap()
    }
    fun update(next: LockConfig) { config = next; LockStore.save(ctx, next) }
    fun cut() { message = "Finding the subject…"; LockStore.cutOut(ctx) { message = it; version++ } }
    fun add(type: String, value: String = "", behind: Boolean = false) {
        val item = LockItem(config.nextId(), type, .5f, .5f, value = value, behind = behind)
        update(config.copy(items = config.items + item)); selected = item.id; tab = "item"
    }
    val home = remember(ctx) {
        generateSequence(ctx) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<HomeActivity>().firstOrNull()
    }
    // A new photo or cut-out is written outside the editor.
    LaunchedEffect(LockStore.revision) { config = LockStore.load(ctx); version++ }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Box(Modifier.align(Alignment.Center).fillMaxSize()) {
                LockFace(config, layers.first, layers.second, preview = true, selected = selected, onBounds = { id, r -> bounds[id] = r })
                Box(
                    Modifier.matchParentSize().pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            // The smallest thing under the finger wins, so a clock does not swallow a date on top of it.
                            val hit = config.items.filter { bounds[it.id]?.contains(down.position) == true }
                                .minByOrNull { bounds[it.id]!!.width * bounds[it.id]!!.height }?.id
                            selected = hit
                            if (hit != null) tab = "item"
                            var moved = false
                            do {
                                val event = awaitPointerEvent()
                                val pan = event.calculatePan()
                                val zoom = event.calculateZoom()
                                if (pan != Offset.Zero || zoom != 1f) {
                                    moved = true
                                    val dx = pan.x / size.width
                                    val dy = pan.y / size.height
                                    config = if (hit != null) config.change(hit) {
                                        it.copy(x = (it.x + dx).coerceIn(.02f, .98f), y = (it.y + dy).coerceIn(.02f, .98f), scale = (it.scale * zoom).coerceIn(.4f, 2.6f))
                                    } else {
                                        val z = (config.zoom * zoom).coerceIn(1f, 3f)
                                        val room = (z - 1f) / 2f
                                        config.copy(zoom = z, panX = (config.panX + dx).coerceIn(-room, room), panY = (config.panY + dy).coerceIn(-room, room))
                                    }
                                }
                                event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                            if (moved) LockStore.save(ctx, config)
                        }
                    }
                )
            }
            // The panel stays on the half of the screen away from what is being edited.
            val item = config.items.firstOrNull { it.id == selected }
            val atTop = item != null && item.y > .55f
            Column(
                Modifier.align(if (atTop) Alignment.TopCenter else Alignment.BottomCenter).statusBarsPadding().navigationBarsPadding()
                    .padding(10.dp).clip(RoundedCornerShape(24.dp)).background(Vx.Panel.copy(alpha = .96f)).border(1.dp, Vx.Edge, RoundedCornerShape(24.dp)).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Chips {
                    VxButton("Add", accent = tab == "add") { tab = "add"; collapsed = false }
                    VxButton("Wallpaper", accent = tab == "wall") { tab = "wall"; selected = null; collapsed = false }
                    if (item != null) VxButton("Selected", accent = tab == "item") { tab = "item"; collapsed = false }
                    VxButton(if (collapsed) "Show" else "Hide") { collapsed = !collapsed }
                    VxButton("Done") { LockStore.save(ctx, config); onClose() }
                }
                if (!collapsed) Column(Modifier.heightIn(max = 270.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        tab == "wall" -> {
                            WallStrip(if (config.photo) -1 else config.wall) { update(config.copy(wall = it, photo = false, zoom = 1f, panX = 0f, panY = 0f)) }
                            VxButton("Use my own photo", Modifier.fillMaxWidth(), accent = config.photo) { home?.pickLockPhoto() }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Mono("Depth effect", Vx.Ivory, 12, 0f, Modifier.weight(1f))
                                Switch(config.depth, { update(config.copy(depth = it)); if (it && config.photo && !LockStore.hasCutout(ctx)) cut() })
                            }
                            if (config.photo && config.depth && !LockStore.hasCutout(ctx)) VxButton("Create depth from my photo", Modifier.fillMaxWidth()) { cut() }
                            Mono("Zoom (or pinch empty space)", Vx.Dim, 10)
                            Slider(config.zoom, { z -> val room = (z - 1f) / 2f; update(config.copy(zoom = z, panX = config.panX.coerceIn(-room, room), panY = config.panY.coerceIn(-room, room))) }, valueRange = 1f..3f)
                            Mono("Picture position: up or down", Vx.Dim, 10)
                            // Zooms just enough that moving the picture never shows an empty edge.
                            Slider(config.panY, { y -> update(config.copy(panY = y, zoom = maxOf(config.zoom, 1f + 2f * kotlin.math.abs(y)).coerceAtMost(3f))) }, valueRange = -.25f..25e-2f)
                            Mono("Dim ${config.dim}%", Vx.Dim, 10)
                            Slider(config.dim.toFloat(), { update(config.copy(dim = it.toInt())) }, valueRange = 0f..60f)
                        }
                        tab == "item" && item != null -> {
                            fun edit(change: (LockItem) -> LockItem) = update(config.change(item.id, change))
                            val styles = when (item.type) {
                                "clock" -> LOCK_CLOCKS
                                "date" -> listOf("Long", "Short", "Full", "Day", "Numbers")
                                "text" -> listOf("Sans", "Serif", "Script", "Mono")
                                else -> emptyList()
                            }
                            if (styles.isNotEmpty()) Chips { styles.forEachIndexed { i, name -> VxButton(name, accent = item.style == i) { edit { it.copy(style = i) } } } }
                            if (item.type == "clock") {
                                Mono("Font (not for dot, analog or digital styles)", Vx.Dim, 10)
                                Chips { LOCK_FONTS.forEachIndexed { i, f -> VxButton(f.first, accent = item.font == i) { edit { it.copy(font = i) } } } }
                            }
                            Mono("Any colour", Vx.Dim, 10)
                            val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(if (item.color == 0) android.graphics.Color.WHITE else item.color, it) }
                            Slider(hsv[0], { h -> edit { it.copy(color = android.graphics.Color.HSVToColor(floatArrayOf(h, .7f, 1f))) } }, valueRange = 0f..359f)
                            if (item.type == "text") SearchBar(item.value, { text -> edit { it.copy(value = text.take(80)) } }, "Your text", search = false)
                            if (item.type == "shortcut") ShortcutChoice(repo, apps, item.value) { key -> edit { it.copy(value = key) } }
                            Chips {
                                (listOf(0, -1) + listOf(0xFFD27661, 0xFFFFB020, 0xFFFFE9A8, 0xFF9BE564, 0xFF7CF5D0, 0xFF4DD4FF, 0xFFB388FF, 0xFFFF7BAC, 0xFF111113).map { it.toInt() }).filter { it != -1 }.forEach { c ->
                                    Box(
                                        Modifier.size(34.dp).clip(CircleShape).background(if (c == 0) Color.White else Color(c))
                                            .border(if (item.color == c) 3.dp else 1.dp, if (item.color == c) LocalAccent.current else Vx.Edge, CircleShape)
                                            .clickable { edit { it.copy(color = c) } }
                                    )
                                }
                            }
                            Mono("Size (or pinch it)", Vx.Dim, 10)
                            Slider(item.scale, { s -> edit { it.copy(scale = s) } }, valueRange = .4f..2.6f)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Mono("Behind the subject (depth)", Vx.Ivory, 12, 0f, Modifier.weight(1f))
                                Switch(item.behind, { on -> edit { it.copy(behind = on) } })
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                VxButton("Centre it", Modifier.weight(1f)) { edit { it.copy(x = .5f) } }
                                VxButton("Delete", Modifier.weight(1f)) { update(config.copy(items = config.items.filterNot { it.id == item.id })); selected = null; tab = "add" }
                            }
                        }
                        else -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                VxButton("Clock", Modifier.weight(1f)) { add("clock", behind = true) }
                                VxButton("Date", Modifier.weight(1f)) { add("date") }
                                VxButton("Text", Modifier.weight(1f)) { add("text") }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                VxButton("Battery", Modifier.weight(1f)) { add("battery") }
                                VxButton("Shortcut", Modifier.weight(1f)) { add("shortcut", "torch") }
                            }
                            VxButton("Add a row of shortcuts", Modifier.fillMaxWidth()) {
                                var next = config
                                listOf("phone", "wifi", "bluetooth", "alarm", "settings").forEachIndexed { i, key ->
                                    next = next.copy(items = next.items + LockItem(next.nextId(), "shortcut", .12f + i * .19f, .5f, scale = .9f, value = key))
                                }
                                update(next)
                            }
                            Chips { LOCK_THEMES.forEach { (name, apply) -> VxButton(name) { update(apply(config)); selected = null } } }
                            Mono("Drag to move, pinch to resize. Drag empty space to move the wallpaper.", Vx.Dim, 10)
                        }
                    }
                    if (message.isNotEmpty()) Mono(message, Vx.Ivory, 11)
                    if (LockStore.message.isNotEmpty()) Mono(LockStore.message, LocalAccent.current, 11)
                }
            }
        }
    }
}

@Composable
private fun Chips(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, content = content)

@Composable
private fun ShortcutChoice(repo: AppRepo, apps: List<AppInfo>, current: String, onPick: (String) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    val name = when (current) {
        "torch" -> "Flashlight"; "camera" -> "Camera"
        "wifi" -> "Wi-Fi"; "bluetooth" -> "Bluetooth"; "alarm" -> "Alarms"; "phone" -> "Phone"; "settings" -> "Settings"
        else -> apps.firstOrNull { it.pkg == current }?.let { repo.label(it) } ?: "App"
    }
    VxButton("Opens: $name", Modifier.fillMaxWidth()) { choosing = true }
    if (choosing) {
        val options = listOf("torch" to "Flashlight", "camera" to "Camera", "wifi" to "Wi-Fi", "bluetooth" to "Bluetooth", "alarm" to "Alarms", "phone" to "Phone", "settings" to "Settings") +
            apps.filter { it.pkg !in LP.hidden && it.pkg !in LP.lockedApps && !isCloneKey(it.pkg) }.map { it.pkg to repo.label(it) }
        AlertDialog(
            onDismissRequest = { choosing = false }, containerColor = Vx.Panel,
            title = { Text("Shortcut", color = Vx.Ivory) },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(options) { (key, label) -> Box(Modifier.fillMaxWidth().clickable { onPick(key); choosing = false }.padding(vertical = 13.dp)) { Mono(label, Vx.Ivory, 13) } }
                }
            },
            confirmButton = { TextButton(onClick = { choosing = false }) { Text("CANCEL") } },
        )
    }
}

/** Small pictures of the built-in wallpapers. */
@Composable
fun WallStrip(selected: Int, onPick: (Int) -> Unit) {
    val thumbs = remember { WALL_NAMES.indices.map { renderWall(it, 180, 390).asImageBitmap() } }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        thumbs.forEachIndexed { i, picture ->
            val shape = RoundedCornerShape(16.dp)
            Column(Modifier.clickable { onPick(i) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Image(picture, WALL_NAMES[i], Modifier.width(66.dp).height(143.dp).clip(shape).border(2.dp, if (i == selected) LocalAccent.current else Vx.Edge, shape))
                Mono(WALL_NAMES[i], if (i == selected) Vx.Ivory else Vx.Dim, 10)
            }
        }
    }
}
