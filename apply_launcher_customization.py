from pathlib import Path
import sys

root = Path(sys.argv[1]) / "app/src/main/java/com/shiva/vyomplus/launcher"

def edit(name, changes):
    p = root / name
    s = p.read_text()
    for old, new, label in changes:
        if new in s:
            continue
        n = s.count(old)
        if n != 1:
            raise SystemExit(f"{name}: {label}: expected one anchor, found {n}")
        s = s.replace(old, new, 1)
    p.write_text(s)

edit("LP.kt", [
('    var shape by mutableIntStateOf(1); private set          // 0 circle, 1 squircle, 2 square',
 '    var shape by mutableIntStateOf(1); private set          // 0 circle, 1 squircle, 2 square\n    var iconThemeMode by mutableIntStateOf(0); private set // 0 Vyom+ Dot, 1 original app icons', "icon theme state"),
('    val widgetIds = mutableStateListOf<Int>()',
 '    val widgetIds = mutableStateListOf<Int>()\n    val widgetSizes = mutableStateMapOf<Int, Int>() // 0 small, 1 medium, 2 large, 3 extra-large', "widget sizes"),
('        accent = sp.getInt("accent", 0); shape = sp.getInt("shape", 1)',
 '        accent = sp.getInt("accent", 0); shape = sp.getInt("shape", 1)\n        iconThemeMode = sp.getInt("iconThemeMode", 0).coerceIn(0, 1)', "load icon theme"),
('        widgetIds.addAll(strings("widgets").mapNotNull { it.toIntOrNull() })',
 '        widgetIds.addAll(strings("widgets").mapNotNull { it.toIntOrNull() })\n        widgetSizes.clear(); widgetIds.forEach { id -> widgetSizes[id] = sp.getInt("widgetSize_$id", 1).coerceIn(0, 3) }', "load widget sizes"),
('            "accent" -> accent = v; "shape" -> shape = v; "cols" -> cols = v; "rows" -> rows = v',
 '            "accent" -> accent = v; "shape" -> shape = v; "iconThemeMode" -> iconThemeMode = v.coerceIn(0, 1); "cols" -> cols = v; "rows" -> rows = v', "save icon theme"),
('    fun addWidget(id: Int) { widgetIds.add(id); saveLists() }\n    fun removeWidget(id: Int) { widgetIds.remove(id); saveLists() }',
 '    fun addWidget(id: Int) { widgetIds.add(id); widgetSizes[id] = 1; sp.edit().putInt("widgetSize_$id", 1).apply(); saveLists() }\n    fun setWidgetSize(id: Int, size: Int) { val safe = size.coerceIn(0, 3); widgetSizes[id] = safe; sp.edit().putInt("widgetSize_$id", safe).apply() }\n    fun removeWidget(id: Int) { widgetIds.remove(id); widgetSizes.remove(id); sp.edit().remove("widgetSize_$id").apply(); saveLists() }', "widget size methods"),
])

edit("Organizer.kt", [
('.putString(k("widgets"), LP.widgetIds.joinToString("|"))\n            .putInt(k("accent"), LP.accent).putInt(k("shape"), LP.shape)',
 '.putString(k("widgets"), LP.widgetIds.joinToString("|"))\n        LP.widgetIds.forEach { id -> p.putInt(k("widgetSize_$id"), LP.widgetSizes[id] ?: 1) }\n        p.putInt(k("accent"), LP.accent).putInt(k("shape"), LP.shape).putInt(k("iconThemeMode"), LP.iconThemeMode)', "save branch customization"),
('        LP.widgetIds.clear(); LP.widgetIds.addAll(list("widgets").mapNotNull { it.toIntOrNull() })',
 '        LP.widgetIds.clear(); LP.widgetIds.addAll(list("widgets").mapNotNull { it.toIntOrNull() })\n        LP.widgetSizes.clear(); LP.widgetIds.forEach { id -> LP.setWidgetSize(id, p.getInt(k("widgetSize_$id"), 1)) }', "load widget sizes"),
('        LP.putInt("shape", p.getInt(k("shape"), LP.shape))',
 '        LP.putInt("shape", p.getInt(k("shape"), LP.shape))\n        LP.putInt("iconThemeMode", p.getInt(k("iconThemeMode"), LP.iconThemeMode))', "load icon theme"),
])

edit("Core.kt", [
('''    val iconShape = shapeOf(LP.shape)
    Box(Modifier.size(size).shadow(4.dp, iconShape, clip = false).clip(iconShape).background(Vx.Ghost), contentAlignment = Alignment.Center) {
        bmp?.let { Image(it, null, Modifier.fillMaxSize().padding(0.5.dp), contentScale = ContentScale.Fit) }
    }''',
'''    val iconShape = shapeOf(LP.shape)
    Box(Modifier.size(size).shadow(4.dp, iconShape, clip = false).clip(iconShape).background(Vx.Ghost), contentAlignment = Alignment.Center) {
        if (LP.iconThemeMode == 0) {
            // Launcher-only dot framing; never alters the installed app's icon resource.
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val minSide = minOf(this.size.width, this.size.height)
                val dot = minSide * .035f
                val pitch = minSide * .16f
                for (row in 0..2) for (col in 0..2) {
                    drawCircle(Vx.Ivory.copy(alpha = .22f), dot,
                        androidx.compose.ui.geometry.Offset(this.size.width * .13f + col * pitch, this.size.height * .13f + row * pitch))
                }
            }
            bmp?.let { Image(it, null, Modifier.fillMaxSize(.76f), contentScale = ContentScale.Fit) }
        } else {
            bmp?.let { Image(it, null, Modifier.fillMaxSize().padding(0.5.dp), contentScale = ContentScale.Fit) }
        }
    }''', "launcher dot icon rendering"),
])

edit("HomeScreen.kt", [
('    var homeEditMenu by remember { mutableStateOf(false) }',
'''    var homeEditMenu by remember { mutableStateOf(false) }
    val wallpaperPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            LP.putString("customWallpaperUri", uri.toString()); LP.putInt("wallpaper", 3)
        } catch (_: Exception) { toast(ctx, "Unable to access this wallpaper.") }
    }''', "wallpaper picker"),
('onLongPress = { buzz(); editHome = true; homeEditMenu = false },',
 'onLongPress = { buzz(); editHome = true; homeEditMenu = true },', "empty-area long press"),
('            if (widgetManager) WidgetManagerScreen(widgets, onAdd = { picker = true }, onClose = { widgetManager = false })',
'''            if (widgetManager) WidgetManagerScreen(widgets, onAdd = { picker = true }, onClose = { widgetManager = false })
            if (homeEditMenu) HomeEditSheet(
                onClose = { homeEditMenu = false },
                onApps = { homeEditMenu = false; editHome = false; appLibrary = true },
                onWidgets = { homeEditMenu = false; editHome = false; picker = true },
                onWallpaper = { homeEditMenu = false; editHome = false; wallpaperPicker.launch(arrayOf("image/*")) },
                onThemes = { homeEditMenu = false; editHome = false; settings = true },
                onFolders = { homeEditMenu = false; editHome = false; folderManager = true },
                onSettings = { homeEditMenu = false; editHome = false; settings = true },
            )''', "home customization menu"),
('''        2 -> Box(Modifier.fillMaxSize().background(Color(0x55000000)))   // system wallpaper shows through, with a legibility scrim''',
'''        2 -> {
            val context = LocalContext.current
            val bitmap = remember {
                try {
                    val drawable = WallpaperManager.getInstance(context).drawable ?: throw IllegalStateException("System wallpaper unavailable")
                    val w = drawable.intrinsicWidth.coerceAtLeast(1).coerceAtMost(1600)
                    val h = drawable.intrinsicHeight.coerceAtLeast(1).coerceAtMost(3000)
                    android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888).also { b ->
                        val canvas = android.graphics.Canvas(b)
                        drawable.setBounds(0, 0, w, h); drawable.draw(canvas)
                    }
                } catch (_: Exception) { null }
            }
            if (bitmap != null) Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Box(Modifier.fillMaxSize().background(Vx.Graphite))
            Box(Modifier.fillMaxSize().background(Color(0x44000000)))
        }''', "system wallpaper preview"),
('''                    }) { HostedWidget(widgets, id) }''',
'''                    }) {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            HostedWidget(widgets, id, editable = editMode)
                            if (editMode) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Mono("SIZE", Vx.Dim, 9, 1f)
                                    listOf("S", "M", "L", "XL").forEachIndexed { index, label ->
                                        VxButton(if ((LP.widgetSizes[id] ?: 1) == index) "• $label" else label, Modifier.weight(1f)) { LP.setWidgetSize(id, index) }
                                    }
                                    VxButton("REMOVE") { widgets.host.deleteAppWidgetId(id); LP.removeWidget(id) }
                                }
                            }
                        }
                    }''', "widget edit controls"),
('''    val h = with(density) { info.minHeight.toDp() }.coerceAtLeast(96.dp)
    val shape = RoundedCornerShape(18.dp)
    Box(Modifier.fillMaxWidth().height(h).clip(shape).background(Vx.Panel).border(1.dp, Vx.Edge, shape)) {''',
'''    val baseHeight = with(density) { info.minHeight.toDp() }.coerceAtLeast(96.dp)
    val sizeClass = LP.widgetSizes[id] ?: 1
    val h = when (sizeClass) { 0 -> baseHeight.coerceAtMost(120.dp); 1 -> baseHeight.coerceAtLeast(150.dp); 2 -> baseHeight.coerceAtLeast(230.dp); else -> baseHeight.coerceAtLeast(320.dp) }
    val widthFraction = when (sizeClass) { 0 -> .48f; 1 -> .72f; else -> 1f }
    val shape = RoundedCornerShape(18.dp)
    Box(Modifier.fillMaxWidth(widthFraction).height(h).clip(shape).background(Vx.Panel).border(1.dp, Vx.Edge, shape)) {''', "widget sizing"),
('''            ) { Mono("×", Vx.Ivory, 14) }
        }
    }
}

@Composable
private fun WidgetPicker''',
'''            ) { Mono("×", Vx.Ivory, 14) }
            Box(
                Modifier.align(Alignment.BottomEnd).padding(7.dp).size(30.dp).clip(RoundedCornerShape(8.dp))
                    .background(Color(0xCC000000)).pointerInput(id, sizeClass) {
                        var totalY = 0f
                        detectDragGestures(onDragStart = { totalY = 0f }, onDragEnd = {
                            if (kotlin.math.abs(totalY) > 24f) {
                                val steps = (kotlin.math.abs(totalY) / 80f).toInt().coerceAtLeast(1)
                                val next = (LP.widgetSizes[id] ?: 1) + steps * if (totalY > 0) 1 else -1
                                LP.setWidgetSize(id, next)
                            }
                        }, onDragCancel = { totalY = 0f }) { change, amount ->
                            change.consume(); totalY += amount.y
                        }
                    },
                contentAlignment = Alignment.Center,
            ) { Mono("↘", Vx.Ivory, 15) }
        }
    }
}

@Composable
private fun WidgetPicker''', "widget resize handle"),
('''private fun HomeEditSheet(onClose: () -> Unit, onWidgets: () -> Unit, onFolders: () -> Unit, onSettings: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { onClose() }, contentAlignment = Alignment.BottomCenter) {
        VxCard(Modifier.fillMaxWidth().padding(12.dp).clickable(enabled = false) {}) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Mono("HOME CUSTOMISE", Vx.Ivory, 12, 2f)
                Spacer(Modifier.weight(1f))
                VxButton("CLOSE") { onClose() }
            }
                    VxButton("CREATE / MANAGE FOLDERS", Modifier.fillMaxWidth()) { onFolders() }
            VxButton("HOME LAYOUT & SETTINGS", Modifier.fillMaxWidth()) { onSettings() }
            Mono("Long-press an app to move it, add it to a folder, or manage it.", Vx.Dim, 10)
        }
    }
}''',
'''private fun HomeEditSheet(
    onClose: () -> Unit, onApps: () -> Unit, onWidgets: () -> Unit,
    onWallpaper: () -> Unit, onThemes: () -> Unit, onFolders: () -> Unit, onSettings: () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { onClose() }, contentAlignment = Alignment.BottomCenter) {
        VxCard(Modifier.fillMaxWidth().padding(12.dp).clickable(enabled = false) {}) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Mono("CUSTOMIZE HOME SCREEN", Vx.Ivory, 12, 2f)
                Spacer(Modifier.weight(1f))
                VxButton("CLOSE") { onClose() }
            }
            VxButton("ADD APPS", Modifier.fillMaxWidth(), accent = true) { onApps() }
            VxButton("ADD WIDGETS · SIZE & POSITION", Modifier.fillMaxWidth()) { onWidgets() }
            VxButton("WALLPAPER · GALLERY / SYSTEM", Modifier.fillMaxWidth()) { onWallpaper() }
            VxButton("ICON THEMES · DOT / ORIGINAL", Modifier.fillMaxWidth()) { onThemes() }
            VxButton("CREATE / MANAGE FOLDERS", Modifier.fillMaxWidth()) { onFolders() }
            VxButton("HOME SCREEN SETTINGS", Modifier.fillMaxWidth()) { onSettings() }
            Mono("Long-press an app for app-specific actions. Changes are saved to the active branch.", Vx.Dim, 10)
        }
    }
}''', "home edit sheet"),
])

edit("Panels.kt", [
('''    val ctx = LocalContext.current
    var settingsQuery by remember { mutableStateOf("") }''',
'''    val ctx = LocalContext.current
    val wallpaperPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            LP.putString("customWallpaperUri", uri.toString()); LP.putInt("wallpaper", 3)
        } catch (_: Exception) { toast(ctx, "Unable to access this wallpaper.") }
    }
    var settingsQuery by remember { mutableStateOf("") }''', "settings wallpaper picker"),
('''            if (settingsQuery.isBlank() || "icons app icon shape size label names".contains(settingsQuery.trim(), ignoreCase = true)) Section("ICONS") {''',
'''            if (settingsQuery.isBlank() || "icons app icon shape size label names dot original theme".contains(settingsQuery.trim(), ignoreCase = true)) Section("ICON THEME") {
                Mono("LAUNCHER-ONLY · ORIGINAL APP ICONS ARE NEVER MODIFIED", Vx.Dim, 9, 1f)
                Chips(listOf("VYOM+ DOT", "ORIGINAL"), LP.iconThemeMode) { LP.putInt("iconThemeMode", it) }
                Mono("Dot styling is optional. Switching updates launcher icons immediately; app APK resources remain unchanged.", Vx.Dim, 11)
            }
            if (settingsQuery.isBlank() || "icons app icon shape size label names".contains(settingsQuery.trim(), ignoreCase = true)) Section("ICON APPEARANCE") {''', "icon theme setting"),
('''                Chips(listOf("DOTS", "SOLID", "SYSTEM"), LP.wallpaper) { LP.putInt("wallpaper", it) }
                Mono("SYSTEM shows your phone's own wallpaper. Change it from your phone's wallpaper settings.", Vx.Dim, 11)''',
'''                Chips(listOf("DOTS", "SOLID", "SYSTEM", "CUSTOM"), LP.wallpaper) { LP.putInt("wallpaper", it) }
                VxButton("CHOOSE IMAGE FROM GALLERY", Modifier.fillMaxWidth()) { wallpaperPicker.launch(arrayOf("image/*")) }
                Mono("Preview is applied to the active branch. SYSTEM uses the phone wallpaper; CUSTOM uses a gallery image.", Vx.Dim, 11)''', "wallpaper settings"),
])

print("Applied Vyom+ launcher customization source changes.")
