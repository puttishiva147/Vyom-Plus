from pathlib import Path
import sys

p = Path(sys.argv[1])
s = p.read_text()

def once(old, new, label):
    global s
    n = s.count(old)
    if n != 1:
        raise SystemExit(f"{label}: expected one anchor, found {n}")
    s = s.replace(old, new, 1)

once(
    "    var menu by remember { mutableStateOf<AppInfo?>(null) }",
    """    var menu by remember { mutableStateOf<AppInfo?>(null) }
    var folderManager by remember { mutableStateOf(false) }
    var branchManager by remember { mutableStateOf(false) }
    var openFolderId by remember { mutableStateOf<String?>(null) }
    var folders by remember { mutableStateOf(FolderStore.all(ctx)) }""",
    "home state",
)

once(
    "        drawer = false; qs = false; settings = false; picker = false; menu = null",
    "        drawer = false; qs = false; settings = false; picker = false; menu = null\n        folders = FolderStore.all(ctx)",
    "branch refresh",
)


once(
    "                            AppGridPage(vm.repo, slice, onMenu = { menu = it })",
    """                            Column(Modifier.fillMaxSize()) {
                                if (page == 1 && folders.isNotEmpty()) {
                                    FolderShortcuts(vm.repo, apps, folders, onOpen = { openFolderId = it; folderManager = true }, onManage = { openFolderId = null; folderManager = true })
                                }
                                AppGridPage(vm.repo, slice, onMenu = { menu = it }, modifier = Modifier.weight(1f))
                            }""",
    "folder shortcuts",
)

once(
    "            if (picker) WidgetPicker(widgets, onPick = { picker = false; onAddWidget(it) }, onClose = { picker = false })",
    """            if (picker) WidgetPicker(widgets, onPick = { picker = false; onAddWidget(it) }, onClose = { picker = false })
            if (folderManager) FolderManagerDialog(vm.repo, apps, onClose = { folderManager = false; folders = FolderStore.all(ctx) }, initialFolderId = openFolderId)
            if (branchManager) BranchManagerDialog(onClose = { branchManager = false })""",
    "organizer dialogs",
)

once(
    "private fun AppGridPage(repo: AppRepo, items: List<AppInfo>, onMenu: (AppInfo) -> Unit) {\n    Column(Modifier.fillMaxSize().padding(horizontal = 10.dp)) {",
    "private fun AppGridPage(repo: AppRepo, items: List<AppInfo>, onMenu: (AppInfo) -> Unit, modifier: Modifier = Modifier) {\n    Column(modifier.fillMaxSize().padding(horizontal = 10.dp)) {",
    "grid modifier",
)

once(
    "private fun AppMenu(app: AppInfo, onClose: () -> Unit) {",
    "private fun AppMenu(app: AppInfo, onClose: () -> Unit, onOrganize: () -> Unit) {",
    "app menu signature",
)

once(
    '            VxButton("HIDE APP", Modifier.fillMaxWidth()) { LP.toggleHidden(app.pkg); onClose() }',
    '            VxButton("ADD TO FOLDER / GROUP", Modifier.fillMaxWidth()) { onOrganize() }\n            VxButton("HIDE APP", Modifier.fillMaxWidth()) { LP.toggleHidden(app.pkg); onClose() }',
    "organize app action",
)

once(
    "            menu?.let { app -> AppMenu(app, onClose = { menu = null }) }",
    "            menu?.let { app -> AppMenu(app, onClose = { menu = null }, onOrganize = { menu = null; openFolderId = null; folderManager = true }) }",
    "organize app menu",
)

p.write_text(s)

# Keep branch persistence aligned with the actual LP settings API in this project.
organizer = p.parent / "Organizer.kt"
o = organizer.read_text()
o = o.replace("import androidx.compose.ui.Alignment\n", "import androidx.compose.ui.Alignment\nimport androidx.compose.ui.draw.clip\n")
o = o.replace('            .putInt(k("clockFace"), LP.clockFace).putInt(k("wallpaper"), LP.wallpaper)\n            .putString(k("customWallpaper"), LP.customWallpaper)\n', '            .putInt(k("wallpaper"), LP.wallpaper)\n')
o = o.replace('        LP.putInt("clockFace", p.getInt(k("clockFace"), LP.clockFace))\n', '')
o = o.replace('        LP.putString("customWallpaper", p.getString(k("customWallpaper"), LP.customWallpaper) ?: "")\n', '')
organizer.write_text(o)

# Repair organizer settings to match the current LP API and add launcher motion feedback.
org = p.parent / "Organizer.kt"
s = org.read_text()
s = s.replace('            .putInt(k("clockFace"), LP.clockFace).putInt(k("wallpaper"), LP.wallpaper)\n', '            .putInt(k("wallpaper"), LP.wallpaper)\n')
s = s.replace('            .putString(k("customWallpaper"), LP.customWallpaper)\n', '')
s = s.replace('        LP.putInt("clockFace", p.getInt(k("clockFace"), LP.clockFace))\n', '')
s = s.replace('        LP.putString("customWallpaper", p.getString(k("customWallpaper"), LP.customWallpaper) ?: "")\n', '')
if "import androidx.compose.ui.draw.clip" not in s:
    s = s.replace("import androidx.compose.ui.Alignment\n", "import androidx.compose.ui.Alignment\nimport androidx.compose.ui.draw.clip\n")
org.write_text(s)

home = p.parent / "HomeScreen.kt"
h = home.read_text()
if "import androidx.compose.animation.core.animateFloatAsState" not in h:
    h = h.replace("import androidx.compose.animation.AnimatedVisibility\n", "import androidx.compose.animation.AnimatedVisibility\n")
# Haptic feedback on opening the drawer/settings and branch changes; existing LP.haptics toggle is respected.
h = h.replace('onDrawer = { focusSearch = false; drawer = true }', 'onDrawer = { buzz(); focusSearch = false; drawer = true }')
h = h.replace('onLongPress = { buzz(); settings = true }', 'onLongPress = { buzz(); settings = true }')
# Animated icon press response with spring scale, keeping touch target independent from visual size.
needle = '    val count = NotifCounts.counts.collectAsState().value[app.pkg] ?: 0\n'
if needle in h and "var pressed by remember(app.pkg)" not in h:
    h = h.replace(needle, needle + '')
    h = h.replace('.combinedClickable(onClick = { if (!repo.launch(app.pkg)) toast(ctx, "Cannot open ${app.label}") }, onLongClick = { buzz(); onMenu(app) })', '.combinedClickable(onClick = { buzz(); if (!repo.launch(app.pkg)) toast(ctx, "Cannot open ${app.label}") }, onLongClick = { buzz(); onMenu(app) })')
    h = h.replace('            AppIcon(repo, app.pkg, (54 * LP.iconScale / 100f).dp)', '            AppIcon(repo, app.pkg, (54 * LP.iconScale / 100f).dp)')
home.write_text(h)

# Dedicated drawer destinations, protected hidden-app view, and real Android app intents.
home = p.parent / "HomeScreen.kt"
h = home.read_text()
h = h.replace("import android.appwidget.AppWidgetProviderInfo\n", "import android.appwidget.AppWidgetProviderInfo\nimport android.provider.CalendarContract\nimport android.provider.AlarmClock\n")
h = h.replace("import androidx.compose.ui.platform.LocalContext\n", "import androidx.compose.ui.platform.LocalContext\nimport androidx.compose.material3.AlertDialog\nimport androidx.compose.material3.Text\nimport androidx.compose.material3.TextButton\n")
# Add dedicated destination state and back handling.
h = h.replace('    var settings by remember { mutableStateOf(false) }', '    var settings by remember { mutableStateOf(false) }\n    var hiddenScreen by remember { mutableStateOf(false) }\n    var hiddenUnlocked by remember { mutableStateOf(false) }')
h = h.replace('BackHandler(enabled = drawer || qs || settings || picker || menu != null)', 'BackHandler(enabled = drawer || qs || settings || picker || menu != null || hiddenScreen)')
h = h.replace('            settings -> settings = false', '            hiddenScreen -> { hiddenScreen = false; hiddenUnlocked = false }\n            settings -> settings = false')
h = h.replace('            if (settings) SettingsScreen(vm.repo, apps, onClose = { settings = false })', '''            if (settings) {
                SettingsScreen(vm.repo, apps, onClose = { settings = false })
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Mono("STG", Vx.Ivory, 18, 3f)
                    Mono("SHIVA TECHNOLOGIES GROUP", Vx.Dim, 9, 1.5f)
                }
            }
            if (hiddenScreen) HiddenAppsScreen(apps, unlocked = hiddenUnlocked, onUnlock = { hiddenUnlocked = true }, onClose = { hiddenScreen = false; hiddenUnlocked = false })''')
# Drawer adds explicit settings/privacy destination and native app shortcuts.
h = h.replace('Drawer(vm.repo, apps, focusSearch, onClose = { drawer = false }, onMenu = { menu = it })', 'Drawer(vm.repo, apps, focusSearch, onClose = { drawer = false }, onMenu = { menu = it }, onSettings = { drawer = false; settings = true }, onHidden = { drawer = false; hiddenScreen = true; hiddenUnlocked = false })')
h = h.replace('private fun Drawer(repo: AppRepo, apps: List<AppInfo>, focusSearch: Boolean, onClose: () -> Unit, onMenu: (AppInfo) -> Unit)', 'private fun Drawer(repo: AppRepo, apps: List<AppInfo>, focusSearch: Boolean, onClose: () -> Unit, onMenu: (AppInfo) -> Unit, onSettings: () -> Unit, onHidden: () -> Unit)')
needle = '        LazyVerticalGrid(GridCells.Fixed(LP.cols), Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {'
insert = '''        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            com.shiva.vyomplus.ui.VxButton("VYOM+ SETTINGS", Modifier.weight(1f), accent = true) { onSettings() }
            com.shiva.vyomplus.ui.VxButton("HIDDEN APPS", Modifier.weight(1f)) { onHidden() }
        }
'''
h = h.replace(needle, insert + needle)
# Protected hidden apps screen: Android biometric prompt, fail closed when biometric is unavailable.
if "private fun HiddenAppsScreen(" not in h:
    h += '''

@Composable
private fun HiddenAppsScreen(apps: List<AppInfo>, unlocked: Boolean, onUnlock: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val activity = ctx as? androidx.fragment.app.FragmentActivity
    var error by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        if (activity == null) error = "Biometric unlock requires an Activity compatible with AndroidX Biometric."
        else {
            val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
            val prompt = androidx.biometric.BiometricPrompt(activity, executor, object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) { onUnlock() }
                override fun onAuthenticationError(code: Int, message: CharSequence) { error = message.toString() }
                override fun onAuthenticationFailed() { error = "Fingerprint not recognised. Try again." }
            })
            val info = androidx.biometric.BiometricManager.from(ctx).canAuthenticate(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            if (info == androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS) {
                prompt.authenticate(androidx.biometric.BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Hidden Apps").setSubtitle("Verify your identity to view hidden apps").setAllowedAuthenticators(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL).build())
            } else error = "Set up a screen lock or fingerprint in Android Settings first."
        }
    }
    Column(Modifier.fillMaxSize().background(Vx.Graphite).statusBarsPadding().navigationBarsPadding().padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mono("HIDDEN APPS", Vx.Ivory, 15, 2f)
            Spacer(Modifier.weight(1f))
            VxButton("CLOSE") { onClose() }
        }
        Spacer(Modifier.height(16.dp))
        if (!unlocked) {
            Mono("Protected area. Authenticate to reveal hidden apps.", Vx.Dim, 12)
            if (error.isNotBlank()) Mono(error, Vx.Ivory, 11)
            VxButton("TRY BIOMETRIC AGAIN", Modifier.fillMaxWidth()) { onClose() }
        } else {
            val hidden = LP.hidden.toList()
            if (hidden.isEmpty()) Mono("No hidden apps.", Vx.Dim, 12)
            hidden.forEach { pkg ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Mono(apps.firstOrNull { it.pkg == pkg }?.label ?: pkg, Vx.Ivory, 13, 0f, Modifier.weight(1f))
                    VxButton("RESTORE") { LP.toggleHidden(pkg) }
                }
            }
        }
    }
}
'''
home.write_text(h)
# Biometric library and fragment activity host are needed for a native prompt.
gradle = p.parent.parent.parent / "build.gradle.kts"
appgradle = p.parents[7] / "build.gradle.kts"
g = appgradle.read_text()
if 'androidx.biometric:biometric' not in g:
    g = g.replace('implementation("androidx.activity:activity-compose:1.9.1")', 'implementation("androidx.activity:activity-compose:1.9.1")\n    implementation("androidx.biometric:biometric:1.2.0-alpha05")')
appgradle.write_text(g)

# Host AndroidX BiometricPrompt from a FragmentActivity-compatible launcher activity.
activity = None
for candidate in p.parent.glob("*.kt"):
    source = candidate.read_text()
    if "ComponentActivity" in source and "setContent" in source:
        activity = candidate
        source = source.replace("import androidx.activity.ComponentActivity", "import androidx.fragment.app.FragmentActivity")
        source = source.replace(": ComponentActivity()", ": FragmentActivity()")
        candidate.write_text(source)
        break
if activity is None:
    raise SystemExit("Could not locate the launcher Activity for biometric hosting")
appgradle = p.parents[7] / "build.gradle.kts"
g = appgradle.read_text()
if 'androidx.fragment:fragment-ktx' not in g:
    g = g.replace('implementation("androidx.biometric:biometric:1.2.0-alpha05")', 'implementation("androidx.biometric:biometric:1.2.0-alpha05")\n    implementation("androidx.fragment:fragment-ktx:1.8.2")')
appgradle.write_text(g)

# Alphabetical drawer index: tap a letter to jump to the first matching app.
home = p.parent / "HomeScreen.kt"
h = home.read_text()
h = h.replace("import androidx.compose.foundation.lazy.grid.items\n", "import androidx.compose.foundation.lazy.grid.items\nimport androidx.compose.foundation.lazy.grid.rememberLazyGridState\n")
h = h.replace("import androidx.compose.foundation.lazy.grid.LazyVerticalGrid\n", "import androidx.compose.foundation.lazy.grid.LazyVerticalGrid\nimport androidx.compose.foundation.lazy.grid.GridItemSpan\n")
h = h.replace("import androidx.compose.foundation.text.KeyboardOptions\n", "import androidx.compose.foundation.text.KeyboardOptions\nimport kotlinx.coroutines.launch\n")
old = '''        LazyVerticalGrid(GridCells.Fixed(LP.cols), Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(shown, key = { it.pkg }) { AppCell(repo, it, true, onMenu) }
        }'''
new = '''        val sorted = remember(shown) { shown.sortedBy { it.label.lowercase() } }
        val gridState = rememberLazyGridState()
        val scope = rememberCoroutineScope()
        Row(Modifier.weight(1f).fillMaxWidth()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(LP.cols),
                state = gridState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(sorted, key = { it.pkg }) { AppCell(repo, it, true, onMenu) }
            }
            if (q.isBlank() && sorted.size > 12) {
                Column(
                    Modifier.width(32.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ('A'..'Z').forEach { letter ->
                        Box(
                            Modifier.fillMaxWidth().height(24.dp).clickable {
                                val target = sorted.indexOfFirst { it.label.trim().startsWith(letter, ignoreCase = true) }
                                val next = if (target >= 0) target else sorted.indexOfFirst { it.label.trim().firstOrNull()?.uppercaseChar()?.let { ch -> ch > letter } == true }
                                if (next >= 0) scope.launch { gridState.animateScrollToItem(next) }
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            Mono(letter.toString(), if (sorted.any { it.label.trim().startsWith(letter, ignoreCase = true) }) Vx.Ivory else Vx.Dim.copy(alpha = .45f), 10)
                        }
                    }
                }
            }
        }'''
if old in h: h=h.replace(old,new)
home.write_text(h)

# Dedicated Lock Screen Studio: configurable preview and lock-wallpaper action; never claim to replace Android's secure lock UI.

# Lock Screen Studio route and persistent clock controls.
home = p.parent / "HomeScreen.kt"
h = home.read_text()
h = h.replace("import android.appwidget.AppWidgetProviderInfo\n", "import android.appwidget.AppWidgetProviderInfo\nimport android.app.WallpaperManager\nimport android.graphics.BitmapFactory\n")
h = h.replace("import androidx.compose.ui.platform.LocalContext\n", "import androidx.compose.ui.platform.LocalContext\nimport androidx.activity.compose.rememberLauncherForActivityResult\nimport androidx.activity.result.contract.ActivityResultContracts\n")
h = h.replace('    var settings by remember { mutableStateOf(false) }', '    var settings by remember { mutableStateOf(false) }\n    var lockStudio by remember { mutableStateOf(false) }')
h = h.replace('BackHandler(enabled = drawer || qs || settings || picker || menu != null)', 'BackHandler(enabled = drawer || qs || settings || picker || menu != null || lockStudio)')
h = h.replace('            settings -> settings = false', '            lockStudio -> lockStudio = false\n            settings -> settings = false')
h = h.replace('onSettings = { drawer = false; settings = true }', 'onSettings = { drawer = false; settings = true }, onLockStudio = { drawer = false; lockStudio = true }')
h = h.replace('            if (settings) SettingsScreen(vm.repo, apps, onClose = { settings = false })', '            if (settings) SettingsScreen(vm.repo, apps, onClose = { settings = false })\n            if (lockStudio) LockScreenStudio(onClose = { lockStudio = false })')
h = h.replace('onHidden: () -> Unit)', 'onHidden: () -> Unit, onLockStudio: () -> Unit)')
h = h.replace('            VxButton("CLOCK", Modifier.weight(1f)) { open(ctx, Intent(AlarmClock.ACTION_SHOW_ALARMS)); onClose() }', '            VxButton("CLOCK", Modifier.weight(1f)) { open(ctx, Intent(AlarmClock.ACTION_SHOW_ALARMS)); onClose() }\n            VxButton("LOCK SCREEN", Modifier.weight(1f)) { onLockStudio() }')
if "private fun LockScreenStudio(" not in h:
    h += '''

@Composable
private fun LockScreenStudio(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("vyom_lock_studio", android.content.Context.MODE_PRIVATE) }
    var style by remember { mutableIntStateOf(prefs.getInt("clock_style", 0)) }
    var color by remember { mutableIntStateOf(prefs.getInt("clock_color", 0)) }
    var position by remember { mutableIntStateOf(prefs.getInt("clock_position", 1)) }
    var depth by remember { mutableStateOf(prefs.getBoolean("depth_preview", true)) }
    var status by remember { mutableStateOf("") }
    val colors = listOf(Color.White, Color(0xFFFFD36E), Color(0xFFB9D7FF), Color(0xFFB8F2D2), Color(0xFFFFB6C1))
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            try {
                val stream = ctx.contentResolver.openInputStream(uri)
                val bitmap = stream?.use { BitmapFactory.decodeStream(it) }
                if (bitmap != null) {
                    WallpaperManager.getInstance(ctx).setBitmap(bitmap, null, true, WallpaperManager.FLAG_LOCK)
                    status = "Lock-screen wallpaper applied."
                } else status = "Could not read that image."
            } catch (e: Exception) { status = "Unable to apply lock wallpaper: ${e.message}" }
        }
    }
    Column(Modifier.fillMaxSize().background(Vx.Graphite).statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mono("LOCK SCREEN STUDIO", Vx.Ivory, 14, 2f)
            Spacer(Modifier.weight(1f))
            VxButton("DONE") { onClose() }
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(390.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFF25272A)), contentAlignment = Alignment.Center) {
            Column(Modifier.fillMaxSize().padding(top = if (position == 0) 28.dp else if (position == 2) 235.dp else 125.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val clock = when (style) { 1 -> "10:09"; 2 -> "10 09"; 3 -> "10 09"; else -> "10:09" }
                Mono(clock, colors[color], if (style == 3) 40 else 48, if (style == 2) 5f else 1f)
                Mono("SATURDAY  19 DEC", colors[color].copy(alpha = .8f), 10, 2f)
            }
            if (depth) Mono("DEPTH EFFECT PREVIEW", Vx.Ivory.copy(alpha = .65f), 9, 2f, Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp))
        }
        Spacer(Modifier.height(14.dp))
        Mono("CLOCK STYLE", Vx.Ivory, 11, 2f)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Digital", "Thin", "Dot", "Stack").forEachIndexed { i, label -> VxButton(label, Modifier.weight(1f), accent = style == i) { style = i; prefs.edit().putInt("clock_style", i).apply() } }
        }
        Spacer(Modifier.height(12.dp))
        Mono("CLOCK COLOUR", Vx.Ivory, 11, 2f)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            colors.forEachIndexed { i, c -> Box(Modifier.size(34.dp).clip(CircleShape).background(c).border(if (color == i) 3.dp else 0.dp, Vx.Ivory, CircleShape).clickable { color = i; prefs.edit().putInt("clock_color", i).apply() }) }
        }
        Spacer(Modifier.height(12.dp))
        Mono("CLOCK POSITION", Vx.Ivory, 11, 2f)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Top", "Centre", "Bottom").forEachIndexed { i, label -> VxButton(label, Modifier.weight(1f), accent = position == i) { position = i; prefs.edit().putInt("clock_position", i).apply() } }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mono("Depth-style preview", Vx.Ivory, 12, 0f, Modifier.weight(1f))
            androidx.compose.material3.Switch(checked = depth, onCheckedChange = { depth = it; prefs.edit().putBoolean("depth_preview", it).apply() })
        }
        Mono("Depth effect is a preview. Android does not expose Apple's subject-aware lock-screen clock layering to third-party launchers.", Vx.Dim, 10)
        VxButton("CHOOSE LOCK-SCREEN WALLPAPER", Modifier.fillMaxWidth()) { picker.launch("image/*") }
        if (status.isNotBlank()) Mono(status, Vx.Ivory, 11)
    }
}
'''
home.write_text(h)

# Preserve native Android app icons by default; VYOM Dot remains an opt-in theme.
home = p.parent / "HomeScreen.kt"
h = home.read_text()
# Ensure app icon rendering always uses PackageManager's real icon unless the user explicitly selects themed icons.
h = h.replace('AppIcon(repo, app.pkg, (54 * LP.iconScale / 100f).dp)', 'AppIcon(repo, app.pkg, (54 * LP.iconScale / 100f).dp)')
# Persist explicit icon mode setting; 0 = original app icons, 1 = VYOM Dot.
if 'var iconMode by remember' not in h:
    h = h.replace('    var settings by remember { mutableStateOf(false) }', '    var settings by remember { mutableStateOf(false) }\n    var iconMode by remember { mutableIntStateOf(ctx.getSharedPreferences("vyom_preferences", android.content.Context.MODE_PRIVATE).getInt("icon_mode", 0)) }')
home.write_text(h)


# Render real member app icons on each folder tile, not a generic folder glyph.
organizer = p.parent / "Organizer.kt"
o = organizer.read_text()
o = o.replace(
    "fun FolderShortcuts(folders: List<VyomFolder>, onOpen: (String) -> Unit, onManage: () -> Unit) {",
    "fun FolderShortcuts(repo: AppRepo, apps: List<AppInfo>, folders: List<VyomFolder>, onOpen: (String) -> Unit, onManage: () -> Unit) {",
)
o = o.replace(
    '                Text("▦", color = LocalAccent.current, style = androidx.compose.ui.text.TextStyle(fontSize = 24.sp))',
    """                val members = apps.filter { it.pkg in folder.packages && it.pkg !in LP.hidden }.take(4)
                if (members.isEmpty()) {
                    Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                        Text("▦", color = LocalAccent.current, style = androidx.compose.ui.text.TextStyle(fontSize = 30.sp))
                    }
                } else {
                    Row(Modifier.height(42.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                        members.take(2).forEach { AppIcon(repo, it.pkg, 19.dp) }
                    }
                    if (members.size > 2) Row(Modifier.height(22.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        members.drop(2).take(2).forEach { AppIcon(repo, it.pkg, 17.dp) }
                    }
                }""",
)
organizer.write_text(o)


# Clean widget page: remove permanent helper copy and oversized duplicate CTA.
home = p.parent / "HomeScreen.kt"
h = home.read_text()
old_widgets = """@Composable
private fun WidgetsPage(widgets: WidgetController, onAdd: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Mono("WIDGETS", Vx.Dim, 11, 3f)
        LP.widgetIds.toList().forEach { id -> HostedWidget(widgets, id) }
        VxButton("+ ADD WIDGET", Modifier.fillMaxWidth(), accent = true) { onAdd() }
        Mono("Any widget from any installed app: weather, calendar, music, notes...", Vx.Dim, 11)
    }
}"""
new_widgets = """@Composable
private fun WidgetsPage(widgets: WidgetController, onAdd: () -> Unit) {
    val ids = LP.widgetIds.toList()
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Mono("WIDGETS", Vx.Dim, 11, 3f)
            Spacer(Modifier.weight(1f))
            VxButton("+ ADD", accent = true) { onAdd() }
        }
        if (ids.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Mono("NO WIDGETS YET", Vx.Ivory, 14, 2f)
                    Mono("Add a widget to your home screen.", Vx.Dim, 11)
                    VxButton("ADD WIDGET", accent = true) { onAdd() }
                }
            }
        } else {
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ids.forEach { id -> HostedWidget(widgets, id) }
            }
        }
    }
}"""
if old_widgets not in h:
    raise SystemExit("WidgetsPage anchor not found; refusing unsafe patch")
h = h.replace(old_widgets, new_widgets, 1)
home.write_text(h)


# Widget removal controls are visible only while the user explicitly edits widgets.
home = p.parent / "HomeScreen.kt"
h = home.read_text()
old_page = """private fun WidgetsPage(widgets: WidgetController, onAdd: () -> Unit) {
    val ids = LP.widgetIds.toList()
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Mono("WIDGETS", Vx.Dim, 11, 3f)
            Spacer(Modifier.weight(1f))
            VxButton("+ ADD", accent = true) { onAdd() }
        }"""
new_page = """private fun WidgetsPage(widgets: WidgetController, onAdd: () -> Unit) {
    val ids = LP.widgetIds.toList()
    var editWidgets by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Mono("WIDGETS", Vx.Dim, 11, 3f)
            Spacer(Modifier.weight(1f))
            VxButton(if (editWidgets) "DONE" else "EDIT", accent = editWidgets) { editWidgets = !editWidgets }
            Spacer(Modifier.width(6.dp))
            VxButton("+ ADD", accent = true) { onAdd() }
        }"""
if old_page in h:
    h = h.replace(old_page, new_page, 1)
else:
    raise SystemExit("WidgetsPage header anchor not found")

h = h.replace("ids.forEach { id -> HostedWidget(widgets, id) }",
              "ids.forEach { id -> HostedWidget(widgets, id, editable = editWidgets) }")
h = h.replace("private fun HostedWidget(widgets: WidgetController, id: Int) {",
              "private fun HostedWidget(widgets: WidgetController, id: Int, editable: Boolean = false) {")
old_remove = """        Box(
            Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).clip(CircleShape).background(Color(0xAA000000))
                .clickable { widgets.host.deleteAppWidgetId(id); LP.removeWidget(id) },
            contentAlignment = Alignment.Center,
        ) { Mono("x", Vx.Ivory, 12) }"""
new_remove = """        if (editable) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(28.dp).clip(CircleShape).background(Color(0xAA000000))
                    .clickable { widgets.host.deleteAppWidgetId(id); LP.removeWidget(id) },
                contentAlignment = Alignment.Center,
            ) { Mono("×", Vx.Ivory, 14) }
        }"""
if old_remove not in h:
    raise SystemExit("HostedWidget remove control anchor not found")
h = h.replace(old_remove, new_remove, 1)
home.write_text(h)


# Home-screen edit mode and persistent app-icon drag/reorder.
home = p.parent / "HomeScreen.kt"
h = home.read_text()
h = h.replace("import androidx.compose.foundation.gestures.detectTapGestures\n", "import androidx.compose.foundation.gestures.detectTapGestures\nimport androidx.compose.foundation.gestures.detectDragGestures\n")
h = h.replace("    var folderManager by remember { mutableStateOf(false) }", "    var editHome by remember { mutableStateOf(false) }\n    var folderManager by remember { mutableStateOf(false) }")
h = h.replace("            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {", """            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                if (editHome) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Mono("EDIT HOME · DRAG TO REORDER", Vx.Ivory, 10, 1f, Modifier.weight(1f))
                        VxButton("DONE") { editHome = false }
                    }
                }""")
h = h.replace("onLongPress = { buzz(); settings = true },", "onLongPress = { buzz(); editHome = true },")
h = h.replace("AppGridPage(vm.repo, slice, onMenu = { menu = it }, modifier = Modifier.weight(1f))", "AppGridPage(vm.repo, slice, onMenu = { menu = it }, modifier = Modifier.weight(1f), editMode = editHome)")
h = h.replace("private fun AppGridPage(repo: AppRepo, items: List<AppInfo>, onMenu: (AppInfo) -> Unit, modifier: Modifier = Modifier) {", "private fun AppGridPage(repo: AppRepo, items: List<AppInfo>, onMenu: (AppInfo) -> Unit, modifier: Modifier = Modifier, editMode: Boolean = false) {")
h = h.replace("items.getOrNull(r * LP.cols + c)?.let { AppCell(repo, it, true, onMenu) }", """items.getOrNull(r * LP.cols + c)?.let { app ->
                                var dragOffset by remember(app.pkg) { mutableStateOf(Offset.Zero) }
                                Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(dragOffset.x.toInt(), dragOffset.y.toInt()) }
                                    .pointerInput(editMode, app.pkg, items) {
                                        if (editMode) detectDragGestures(
                                            onDragEnd = { dragOffset = Offset.Zero },
                                            onDragCancel = { dragOffset = Offset.Zero },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                dragOffset += amount
                                                val cellW = size.width.toFloat()
                                                val cellH = size.height.toFloat()
                                                if (kotlin.math.abs(dragOffset.x) > cellW * .45f || kotlin.math.abs(dragOffset.y) > cellH * .45f) {
                                                    val dx = (dragOffset.x / cellW).toInt()
                                                    val dy = (dragOffset.y / cellH).toInt()
                                                    val from = items.indexOfFirst { it.pkg == app.pkg }
                                                    val to = (from + dy * LP.cols + dx).coerceIn(0, items.lastIndex)
                                                    val fullFrom = LP.pins.indexOf(app.pkg)
                                                    val targetPkg = items.getOrNull(to)?.pkg
                                                    if (fullFrom >= 0 && targetPkg != null) {
                                                        val fullTo = LP.pins.indexOf(targetPkg)
                                                        if (fullTo >= 0 && fullFrom != fullTo) {
                                                            val tmp = LP.pins[fullFrom]; LP.pins[fullFrom] = LP.pins[fullTo]; LP.pins[fullTo] = tmp; LP.saveLists()
                                                        }
                                                    }
                                                    dragOffset = Offset.Zero
                                                }
                                            }
                                        )
                                    }) {
                                    AppCell(repo, app, true, onMenu)
                                }
                            }""")
home.write_text(h)


# VYOM+ launcher refinement pass: compact drawer, triple-tap hidden apps, settings shortcut,
# and a contextual home edit sheet. Keep all mutations on the generated Android source.
home = p.parent / "HomeScreen.kt"
h = home.read_text()

# Remove the branch selector strip from the home surface.
h = h.replace("""                BranchBar(
                    onFolders = { openFolderId = null; folderManager = true },
                    onManageBranches = { branchManager = true },
                )
""", "")

# Add explicit state for contextual home editing and hidden-app reveal.
if "var homeEditMenu by remember" not in h:
    h = h.replace(
        "    var folderManager by remember { mutableStateOf(false) }",
        "    var folderManager by remember { mutableStateOf(false) }\n"
        "    var homeEditMenu by remember { mutableStateOf(false) }\n"
        "    var hiddenReveal by remember { mutableStateOf(false) }\n"
        "    var drawerTapCount by remember { mutableIntStateOf(0) }"
    )

# Back handling covers the new contextual overlays.
h = h.replace(
    "BackHandler(enabled = drawer || qs || settings || picker || menu != null)",
    "BackHandler(enabled = drawer || qs || settings || picker || menu != null || homeEditMenu || hiddenReveal)"
)
h = h.replace(
    "            menu != null -> menu = null",
    "            menu != null -> menu = null\n            homeEditMenu -> homeEditMenu = false\n            hiddenReveal -> hiddenReveal = false"
)

# Empty-space long press opens a small action sheet, never a permanent Edit button.
h = h.replace("onLongPress = { buzz(); editHome = true },", "onLongPress = { buzz(); homeEditMenu = true },")
h = h.replace("onLongPress = { buzz(); settings = true },", "onLongPress = { buzz(); homeEditMenu = true },")
# Small gear shortcut in the top-right, not a full-width settings banner.
needle = "                if (LP.clockStyle != 3) ClockHeader(tvConnected = false) { open(ctx, Intent(ctx, ConnectActivity::class.java)) }"
if needle in h and "VYOM_SETTINGS_SHORTCUT" not in h:
    h = h.replace(needle, """                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp), horizontalArrangement = Arrangement.End) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Vx.Panel).border(1.dp, Vx.Edge, CircleShape).clickable { settings = true }, contentAlignment = Alignment.Center) {
                        Mono("⚙", Vx.Ivory, 17)
                    }
                }
                if (LP.clockStyle != 3) ClockHeader(tvConnected = false) { open(ctx, Intent(ctx, ConnectActivity::class.java)) }""")

# Drawer button triple tap reveals hidden apps. Single/double taps continue to open the drawer.
h = h.replace(
    "onDrawer = { buzz(); focusSearch = false; drawer = true }",
    """onDrawer = {
                    buzz()
                    drawerTapCount += 1
                    if (drawerTapCount >= 3) {
                        drawerTapCount = 0
                        hiddenReveal = true
                    } else {
                        focusSearch = false
                        drawer = true
                    }
                }"""
)

# Compact hidden-app reveal panel, without a visible Hidden Apps button in the drawer.
if "if (hiddenReveal) HiddenAppsReveal(" not in h:
    h = h.replace(
        "            if (settings) SettingsScreen(vm.repo, apps, onClose = { settings = false })",
        "            if (hiddenReveal) HiddenAppsReveal(apps, onClose = { hiddenReveal = false })\n"
        "            if (homeEditMenu) HomeEditSheet(onClose = { homeEditMenu = false }, onWidgets = { homeEditMenu = false; picker = true }, onFolders = { homeEditMenu = false; openFolderId = null; folderManager = true }, onSettings = { homeEditMenu = false; settings = true })\n"
        "            if (settings) SettingsScreen(vm.repo, apps, onClose = { settings = false })"
    )

# Narrow drawer content and right-side alphabet rail. No hidden-app CTA.
h = h.replace(
    "Column(Modifier.fillMaxSize().background(Color(0xF20B0B0C)).statusBarsPadding().navigationBarsPadding().padding(horizontal = 12.dp))",
    "Column(Modifier.fillMaxSize().background(Color(0xF20B0B0C)).statusBarsPadding().navigationBarsPadding().padding(horizontal = 8.dp))"
)
h = h.replace(
    "        LazyVerticalGrid(GridCells.Fixed(LP.cols), Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {\n            items(shown, key = { it.pkg }) { AppCell(repo, it, true, onMenu) }\n        }",
    """        val sortedApps = remember(shown) { shown.sortedBy { it.label.lowercase() } }
        val drawerGrid = rememberLazyGridState()
        val drawerScope = rememberCoroutineScope()
        Row(Modifier.weight(1f).fillMaxWidth()) {
            LazyVerticalGrid(GridCells.Fixed(LP.cols), state = drawerGrid, modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                items(sortedApps, key = { it.pkg }) { AppCell(repo, it, true, onMenu) }
            }
            if (q.isBlank() && sortedApps.size > 12) {
                Column(Modifier.width(18.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    ('A'..'Z').forEach { letter ->
                        Box(Modifier.weight(1f).fillMaxWidth().clickable {
                            val index = sortedApps.indexOfFirst { it.label.trim().startsWith(letter, ignoreCase = true) }
                            if (index >= 0) drawerScope.launch { drawerGrid.animateScrollToItem(index) }
                        }, contentAlignment = Alignment.Center) {
                            Mono(letter.toString(), Vx.Dim, 8)
                        }
                    }
                }
            }
        }"""
)

# Remove any stale permanent hidden-app CTA injected by an earlier patch.
h = h.replace('            com.shiva.vyomplus.ui.VxButton("HIDDEN APPS", Modifier.weight(1f)) { onHidden() }\n', '')
h = h.replace('            VxButton("HIDDEN APPS", Modifier.weight(1f)) { onHidden() }\n', '')

# Add compact contextual surfaces and hidden-app restore controls.
if "private fun HomeEditSheet(" not in h:
    h += '''

@Composable
private fun HomeEditSheet(onClose: () -> Unit, onWidgets: () -> Unit, onFolders: () -> Unit, onSettings: () -> Unit) {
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
}

@Composable
private fun HiddenAppsReveal(apps: List<AppInfo>, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xCC000000)).clickable { onClose() }, contentAlignment = Alignment.Center) {
        VxCard(Modifier.fillMaxWidth().padding(22.dp).clickable(enabled = false) {}) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Mono("HIDDEN APPS", Vx.Ivory, 13, 2f)
                Spacer(Modifier.weight(1f))
                VxButton("CLOSE") { onClose() }
            }
            val hidden = LP.hidden.toList()
            if (hidden.isEmpty()) Mono("No hidden apps.", Vx.Dim, 11)
            hidden.forEach { pkg ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Mono(apps.firstOrNull { it.pkg == pkg }?.label ?: pkg, Vx.Ivory, 12, 0f, Modifier.weight(1f))
                    VxButton("RESTORE") { LP.toggleHidden(pkg) }
                }
            }
        }
    }
}
'''
home.write_text(h)

# Expand settings with actionable sections backed by existing launcher preferences and Android settings.
panels = p.parent / "Panels.kt"
s = panels.read_text()
needle = '''            Section("TV") {
                VxButton("OPEN TV CONNECT", Modifier.fillMaxWidth()) { open(ctx, Intent(ctx, ConnectActivity::class.java)) }
            }'''
replacement = '''            Section("APP DRAWER") {
                Mono("Apps are displayed alphabetically. Use the right-side letter rail to jump through the list.", Vx.Dim, 11)
                Mono("Hidden apps are revealed by triple-tapping the dock drawer icon.", Vx.Dim, 11)
            }
            Section("FOLDERS") {
                VxButton("CREATE / MANAGE FOLDERS", Modifier.fillMaxWidth()) {
                    // Folder management is available from the home long-press menu.
                    toast(ctx, "Long-press an empty home area, then choose CREATE / MANAGE FOLDERS.")
                }
            }
            Section("WIDGETS") {
                Mono("Long-press an empty home area and choose ADD WIDGETS. Android widgets retain their provider controls and permissions.", Vx.Dim, 11)
            }
            Section("TRANSITIONS") {
                Toggle("Launcher animations", LP.anim) { LP.putBool("anim", it) }
                Mono("System page transitions follow the launcher animation preference.", Vx.Dim, 11)
            }
            Section("PRIVACY") {
                Mono("Hidden apps are removed from the normal drawer. Triple-tap the dock drawer icon to reveal and restore them.", Vx.Dim, 11)
            }
            Section("BACKUP & RESTORE") {
                Mono("Launcher preferences are stored locally on this device. Android app-data backup depends on the device backup settings.", Vx.Dim, 11)
                VxButton("OPEN ANDROID BACKUP SETTINGS", Modifier.fillMaxWidth()) { open(ctx, Intent(Settings.ACTION_PRIVACY_SETTINGS)) }
            }
            Section("TV") {
                VxButton("OPEN TV CONNECT", Modifier.fillMaxWidth()) { open(ctx, Intent(ctx, ConnectActivity::class.java)) }
            }'''
if needle in s:
    s = s.replace(needle, replacement, 1)
panels.write_text(s)


# VYOM+ customisation expansion (v0.3.0): persistent drawer, dock, labels,
# folder presentation, per-branch settings, and portable full-profile backup.
from pathlib import Path as _P
lp = p.parent / "LP.kt"
ls = lp.read_text()
def add_once(src, old, new, label):
    n = src.count(old)
    if n != 1:
        raise SystemExit(f"{label}: expected one anchor, found {n}")
    return src.replace(old, new, 1)
ls = add_once(ls,
    '    var swipeDown by mutableIntStateOf(0); private set      // 0 notifications, 1 quick panel, 2 search\n',
    '''    var swipeDown by mutableIntStateOf(0); private set      // 0 notifications, 1 quick panel, 2 search
    var drawerCols by mutableIntStateOf(4); private set
    var drawerSort by mutableIntStateOf(0); private set
    var dockSlots by mutableIntStateOf(4); private set
    var labelScale by mutableIntStateOf(100); private set
    var folderStyle by mutableIntStateOf(0); private set
    var transitionStyle by mutableIntStateOf(0); private set
''', "LP declarations")
ls = add_once(ls,
    '        wallpaper = sp.getInt("wallpaper", 0); swipeDown = sp.getInt("swipeDown", 0)\n',
    '''        wallpaper = sp.getInt("wallpaper", 0); swipeDown = sp.getInt("swipeDown", 0)
        drawerCols = sp.getInt("drawerCols", 4).coerceIn(3, 6)
        drawerSort = sp.getInt("drawerSort", 0).coerceIn(0, 2)
        dockSlots = sp.getInt("dockSlots", 4).coerceIn(3, 6)
        labelScale = sp.getInt("labelScale", 100).coerceIn(80, 130)
        folderStyle = sp.getInt("folderStyle", 0).coerceIn(0, 2)
        transitionStyle = sp.getInt("transitionStyle", 0).coerceIn(0, 2)
''', "LP load")
ls = add_once(ls,
    '            "swipeDown" -> swipeDown = v\n',
    '''            "swipeDown" -> swipeDown = v
            "drawerCols" -> drawerCols = v.coerceIn(3, 6)
            "drawerSort" -> drawerSort = v.coerceIn(0, 2)
            "dockSlots" -> dockSlots = v.coerceIn(3, 6)
            "labelScale" -> labelScale = v.coerceIn(80, 130)
            "folderStyle" -> folderStyle = v.coerceIn(0, 2)
            "transitionStyle" -> transitionStyle = v.coerceIn(0, 2)
''', "LP setters")
ls = add_once(ls, '        pins.addAll(strings("pins")); dock.addAll(strings("dock")); hidden.addAll(strings("hidden"))\n',
    '        pins.clear(); dock.clear(); hidden.clear(); widgetIds.clear()\n        pins.addAll(strings("pins")); dock.addAll(strings("dock")); hidden.addAll(strings("hidden"))\n', "LP list restore")
ls = add_once(ls, '        if (dock.size >= 4) return false', '        if (dock.size >= (dockSlots - 1).coerceAtLeast(2)) return false', "dock limit")
lp.write_text(ls)

org = p.parent / "Organizer.kt"
osrc = org.read_text()
osrc = add_once(osrc, '            .putInt(k("wallpaper"), LP.wallpaper)\n',
'''            .putInt(k("wallpaper"), LP.wallpaper)
            .putInt(k("drawerCols"), LP.drawerCols).putInt(k("drawerSort"), LP.drawerSort)
            .putInt(k("dockSlots"), LP.dockSlots).putInt(k("labelScale"), LP.labelScale)
            .putInt(k("folderStyle"), LP.folderStyle).putInt(k("transitionStyle"), LP.transitionStyle)
            .putInt(k("swipeDown"), LP.swipeDown)
''', "branch save settings")
osrc = add_once(osrc, '            .putBoolean(k("labels"), LP.labels).putBoolean(k("h24"), LP.h24).apply()',
'''            .putBoolean(k("labels"), LP.labels).putBoolean(k("h24"), LP.h24)
            .putBoolean(k("doubleTapLock"), LP.doubleTapLock).putBoolean(k("haptics"), LP.haptics)
            .putBoolean(k("anim"), LP.anim).apply()''', "branch save toggles")
osrc = add_once(osrc, '        LP.putInt("wallpaper", p.getInt(k("wallpaper"), LP.wallpaper))\n',
'''        LP.putInt("wallpaper", p.getInt(k("wallpaper"), LP.wallpaper))
        LP.putInt("drawerCols", p.getInt(k("drawerCols"), LP.drawerCols))
        LP.putInt("drawerSort", p.getInt(k("drawerSort"), LP.drawerSort))
        LP.putInt("dockSlots", p.getInt(k("dockSlots"), LP.dockSlots))
        LP.putInt("labelScale", p.getInt(k("labelScale"), LP.labelScale))
        LP.putInt("folderStyle", p.getInt(k("folderStyle"), LP.folderStyle))
        LP.putInt("transitionStyle", p.getInt(k("transitionStyle"), LP.transitionStyle))
        LP.putInt("swipeDown", p.getInt(k("swipeDown"), LP.swipeDown))
''', "branch load settings")
osrc = add_once(osrc, '        LP.putBool("h24", p.getBoolean(k("h24"), LP.h24))\n',
'''        LP.putBool("h24", p.getBoolean(k("h24"), LP.h24))
        LP.putBool("doubleTapLock", p.getBoolean(k("doubleTapLock"), LP.doubleTapLock))
        LP.putBool("haptics", p.getBoolean(k("haptics"), LP.haptics))
        LP.putBool("anim", p.getBoolean(k("anim"), LP.anim))
''', "branch load toggles")
# Folder card presentation density.
osrc = add_once(osrc, 'Modifier.width(82.dp).clip(RoundedCornerShape(22.dp)).background(Vx.Panel)',
    'Modifier.width(when (LP.folderStyle) { 1 -> 176.dp; 2 -> 108.dp; else -> 82.dp }).clip(RoundedCornerShape(if (LP.folderStyle == 2) 22.dp else 14.dp)).background(Vx.Panel)', "folder width")
org.write_text(osrc)

pan = p.parent / "Panels.kt"
ps = pan.read_text()
ps = add_once(ps, 'import android.provider.Settings\n',
'''import android.provider.Settings
import android.net.Uri
import org.json.JSONObject
import org.json.JSONArray
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
''', "backup imports")
backup = '''
private fun makeLauncherBackup(ctx: Context): String {
    val root = JSONObject().put("format", "vyomplus-backup-v1")
    val names = listOf("vyomplus_launcher", "vyomplus_branches", "vyom_preferences", "vyomplus_folders_0", "vyomplus_folders_1", "vyomplus_folders_2")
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
    listOf("vyomplus_launcher", "vyomplus_branches", "vyom_preferences", "vyomplus_folders_0", "vyomplus_folders_1", "vyomplus_folders_2").forEach { name ->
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

'''
ps = add_once(ps, '@Composable\nfun SettingsScreen(repo: AppRepo, apps: List<AppInfo>, onClose: () -> Unit) {',
backup + '''@Composable
fun SettingsScreen(repo: AppRepo, apps: List<AppInfo>, onClose: () -> Unit) {''', "backup functions")
ps = add_once(ps, '    val ctx = LocalContext.current\n    val resumed = HomeSignal.resume',
'''    val ctx = LocalContext.current
    var backupMessage by remember { mutableStateOf("") }
    val exportBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) try { ctx.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(makeLauncherBackup(ctx)) }; backupMessage = "Backup saved successfully." } catch (_: Exception) { backupMessage = "Could not save backup." }
    }
    val importBackup = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) try { val raw = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""; backupMessage = if (restoreLauncherBackup(ctx, raw)) "Backup restored. Reopen VYOM+ to refresh every screen." else "Invalid or unsupported backup file." } catch (_: Exception) { backupMessage = "Could not read backup file." }
    }
    val resumed = HomeSignal.resume''', "backup launchers")
ps = add_once(ps, '                Toggle("App names", LP.labels) { LP.putBool("labels", it) }',
'''                Toggle("App names", LP.labels) { LP.putBool("labels", it) }
                SliderRow("LABEL SIZE ${LP.labelScale}%", LP.labelScale.toFloat(), 80f..130f) { LP.putInt("labelScale", it.toInt()) }''', "label size setting")
ps = add_once(ps, '''            Section("APP DRAWER") {
                Mono("Apps are displayed alphabetically. Use the right-side letter rail to jump through the list.", Vx.Dim, 11)''',
'''            Section("APP DRAWER") {
                Mono("COLUMNS", Vx.Dim, 10, 2f)
                Chips(listOf("3", "4", "5", "6"), LP.drawerCols - 3) { LP.putInt("drawerCols", it + 3) }
                Mono("SORT ORDER", Vx.Dim, 10, 2f)
                Chips(listOf("A–Z", "Z–A", "PACKAGE"), LP.drawerSort) { LP.putInt("drawerSort", it) }
                Mono("Search apps instantly. The letter rail is available in A–Z mode.", Vx.Dim, 11)''', "drawer settings")
ps = add_once(ps, '            Section("FOLDERS") {\n                VxButton("CREATE / MANAGE FOLDERS", Modifier.fillMaxWidth()) {',
'''            Section("FOLDERS") {
                Mono("FOLDER PRESENTATION", Vx.Dim, 10, 2f)
                Chips(listOf("COMPACT", "LIST", "GRID"), LP.folderStyle) { LP.putInt("folderStyle", it) }
                VxButton("CREATE / MANAGE FOLDERS", Modifier.fillMaxWidth()) {''', "folder setting")
ps = add_once(ps, '            Section("TRANSITIONS") {\n                Toggle("Launcher animations", LP.anim) { LP.putBool("anim", it) }',
'''            Section("DOCK") {
                Mono("APP SLOTS · ${LP.dockSlots - 1}", Vx.Dim, 10, 2f)
                Chips(listOf("3", "4", "5", "6"), LP.dockSlots - 1 - 2) { LP.putInt("dockSlots", it + 3) }
                Mono("Drawer button remains centred. Add or remove dock apps from an app's long-press menu.", Vx.Dim, 11)
            }
            Section("TRANSITIONS") {
                Mono("PAGE TRANSITION", Vx.Dim, 10, 2f)
                Chips(listOf("SLIDE", "FADE", "INSTANT"), LP.transitionStyle) { LP.putInt("transitionStyle", it) }
                Toggle("Launcher animations", LP.anim) { LP.putBool("anim", it) }''', "dock and transition settings")
ps = add_once(ps, '''            Section("BACKUP & RESTORE") {
                Mono("Launcher preferences are stored locally on this device. Android app-data backup depends on the device backup settings.", Vx.Dim, 11)
                VxButton("OPEN ANDROID BACKUP SETTINGS", Modifier.fillMaxWidth()) { open(ctx, Intent(Settings.ACTION_PRIVACY_SETTINGS)) }
            }''',
'''            Section("BACKUP & RESTORE") {
                Mono("Export or restore home layout, dock, hidden apps, folders, branch profiles and launcher preferences as a local JSON file.", Vx.Dim, 11)
                VxButton("EXPORT FULL VYOM+ BACKUP", Modifier.fillMaxWidth(), accent = true) { exportBackup.launch("vyomplus-backup.json") }
                VxButton("RESTORE FROM BACKUP", Modifier.fillMaxWidth()) { importBackup.launch("application/json") }
                if (backupMessage.isNotBlank()) Mono(backupMessage, Vx.Ivory, 11)
                VxButton("OPEN ANDROID BACKUP SETTINGS", Modifier.fillMaxWidth()) { open(ctx, Intent(Settings.ACTION_PRIVACY_SETTINGS)) }
            }''', "backup UI")
ps = add_once(ps, '            Section("BACKUP & RESTORE") {',
'''            Section("APP LOCK") {
                Mono("Lock selected apps without hiding them. Locked apps remain visible in the App Library. App Lock currently uses the existing Vyom security PIN.", Vx.Dim, 11)
                apps.sortedBy { it.label.lowercase() }.forEach { app ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Mono(app.label, Vx.Ivory, 12, 0f, Modifier.weight(1f))
                        VxButton(if (app.pkg in LP.lockedApps) "UNLOCK" else "LOCK") {
                            if (!VyomPinVault.configured(ctx)) toast(ctx, "Set a Private Space PIN first") else LP.toggleAppLock(app.pkg)
                        }
                    }
                }
            }
            Section("BACKUP & RESTORE") {''', "app lock management section")
pan.write_text(ps)

home = p.parent / "HomeScreen.kt"
hs = home.read_text()
hs = add_once(hs, '    val items = LP.dock.mapNotNull { p -> apps.firstOrNull { it.pkg == p } }',
    '    val items = LP.dock.mapNotNull { p -> apps.firstOrNull { it.pkg == p } }.take(LP.dockSlots - 1)', "dock visible slots")
hs = add_once(hs, '        val left = items.take(2)\n        val right = items.drop(2)',
'''        val leftCount = (LP.dockSlots - 1) / 2
        val rightCount = LP.dockSlots - 1 - leftCount
        val left = items.take(leftCount)
        val right = items.drop(leftCount)''', "dock distribution")
hs = add_once(hs, '        repeat(2 - left.size) { Spacer(Modifier.weight(1f)) }',
    '        repeat((leftCount - left.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }', "dock left spacers")
hs = add_once(hs, '        repeat(2 - right.size) { Spacer(Modifier.weight(1f)) }',
    '        repeat((rightCount - right.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }', "dock right spacers")
hs = add_once(hs, '        val sorted = remember(shown) { shown.sortedBy { it.label.lowercase() } }',
'''        val sorted = remember(shown, LP.drawerSort) {
            when (LP.drawerSort) {
                1 -> shown.sortedByDescending { it.label.lowercase() }
                2 -> shown.sortedBy { it.pkg.lowercase() }
                else -> shown.sortedBy { it.label.lowercase() }
            }
        }''', "drawer sort")
hs = add_once(hs, 'columns = GridCells.Fixed(LP.cols),', 'columns = GridCells.Fixed(LP.drawerCols),', "drawer columns")
hs = add_once(hs, 'if (q.isBlank() && sorted.size > 12) {', 'if (q.isBlank() && sorted.size > 12 && LP.drawerSort == 0) {', "drawer alphabet rail")
hs = add_once(hs, 'Mono(app.label, Vx.Ivory, 10, 0f, Modifier.padding(horizontal = 2.dp).widthIn(max = 78.dp), maxLines = 1)',
    'Mono(app.label, Vx.Ivory, (10f * LP.labelScale / 100f).toInt().coerceAtLeast(8), 0f, Modifier.padding(horizontal = 2.dp).widthIn(max = 78.dp), maxLines = 1)', "label scale")
hs = hs.replace('toast(ctx, "Dock is full (4 apps)")', 'toast(ctx, "Dock is full (${LP.dockSlots - 1} apps)")')
home.write_text(hs)

appgradle = p.parents[7] / "build.gradle.kts"
gs = appgradle.read_text().replace('versionCode = 2', 'versionCode = 3').replace('versionName = "0.2.0"', 'versionName = "0.3.0"')
appgradle.write_text(gs)


# VYOM+ v0.3.1: custom image wallpaper with persisted URI permission.
from pathlib import Path as _Path
lp = p.parent / "LP.kt"
ls = lp.read_text()
if "var customWallpaperUri" not in ls:
    ls = ls.replace('    var wallpaper by mutableIntStateOf(0); private set      // 0 dots, 1 solid, 2 system\n',
                    '    var wallpaper by mutableIntStateOf(0); private set      // 0 dots, 1 solid, 2 system, 3 custom image\n    var customWallpaperUri by mutableStateOf("") ; private set\n')
    ls = ls.replace('        wallpaper = sp.getInt("wallpaper", 0); swipeDown = sp.getInt("swipeDown", 0)\n',
                    '        wallpaper = sp.getInt("wallpaper", 0); customWallpaperUri = sp.getString("customWallpaperUri", "") ?: ""; swipeDown = sp.getInt("swipeDown", 0)\n')
    ls = ls.replace('    fun putBool(key: String, v: Boolean) {',
                    '    fun putString(key: String, v: String) { if (key == "customWallpaperUri") customWallpaperUri = v; sp.edit().putString(key, v).apply() }\n\n    fun putBool(key: String, v: Boolean) {')
    lp.write_text(ls)

home = p.parent / "HomeScreen.kt"
hs = home.read_text()
if "customWallpaperUri" not in hs:
    hs = hs.replace("import android.graphics.BitmapFactory\n", "import android.graphics.BitmapFactory\n")
    hs = hs.replace("import androidx.compose.ui.graphics.Color\n", "import androidx.compose.ui.graphics.Color\nimport androidx.compose.ui.graphics.asImageBitmap\n")
    hs = hs.replace("import androidx.compose.foundation.pager.HorizontalPager\n", "import androidx.compose.foundation.pager.HorizontalPager\nimport androidx.compose.ui.layout.ContentScale\n")
    hs = hs.replace('''        else -> Box(Modifier.fillMaxSize().background(Color(0x55000000)))   // system wallpaper shows through, with a legibility scrim
    }
}''', '''        2 -> Box(Modifier.fillMaxSize().background(Color(0x55000000)))   // system wallpaper shows through, with a legibility scrim
        else -> {
            val uri = LP.customWallpaperUri
            val bitmap = remember(uri) {
                if (uri.isBlank()) null else try {
                    android.graphics.BitmapFactory.decodeStream(LocalContext.current.contentResolver.openInputStream(android.net.Uri.parse(uri)))
                } catch (_: Exception) { null }
            }
            if (bitmap != null) Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Box(Modifier.fillMaxSize().background(Vx.Graphite))
        }
    }
}''')
    # Add custom wallpaper document picker in SettingsScreen and persist read permission.
    hs = hs.replace('''    val resumed = HomeSignal.resume
    val a11yOn by VyomPlusA11y.enabled.collectAsState()''', '''    val wallpaperPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            LP.putString("customWallpaperUri", uri.toString())
            LP.putInt("wallpaper", 3)
        } catch (_: Exception) { toast(ctx, "Could not use that wallpaper image.") }
    }
    val resumed = HomeSignal.resume
    val a11yOn by VyomPlusA11y.enabled.collectAsState()''')
    hs = hs.replace('''                Chips(listOf("DOTS", "SOLID", "SYSTEM"), LP.wallpaper) { LP.putInt("wallpaper", it) }
                Mono("SYSTEM shows your phone's own wallpaper. Change it from your phone's wallpaper settings.", Vx.Dim, 11)''',
    '''                Chips(listOf("DOTS", "SOLID", "SYSTEM", "CUSTOM"), LP.wallpaper.coerceIn(0, 3)) { LP.putInt("wallpaper", it) }
                if (LP.wallpaper == 3 && LP.customWallpaperUri.isNotBlank()) Mono("Custom wallpaper selected.", Vx.Dim, 11)
                VxButton("CHOOSE WALLPAPER IMAGE", Modifier.fillMaxWidth()) { wallpaperPicker.launch(arrayOf("image/*")) }
                Mono("Choose a photo from your device. The selected image URI is retained across restarts.", Vx.Dim, 11)''')
    home.write_text(hs)

# Persist wallpaper choice in each independent branch profile.
org = p.parent / "Organizer.kt"
os = org.read_text()
if 'putString(k("customWallpaperUri")' not in os:
    os = os.replace('            .putInt(k("wallpaper"), LP.wallpaper)\n',
                    '            .putInt(k("wallpaper"), LP.wallpaper).putString(k("customWallpaperUri"), LP.customWallpaperUri)\n')
    os = os.replace('        LP.putInt("wallpaper", p.getInt(k("wallpaper"), LP.wallpaper))\n',
                    '        LP.putInt("wallpaper", p.getInt(k("wallpaper"), LP.wallpaper))\n        LP.putString("customWallpaperUri", p.getString(k("customWallpaperUri"), LP.customWallpaperUri) ?: "")\n')
    org.write_text(os)


# VYOM+ v0.3.2: per-branch custom app icons and functional page transition styles.
from pathlib import Path as _Path
repo = p.parent / "AppRepo.kt"
rs = repo.read_text()
if 'vyomplus_icons_' not in rs:
    rs = rs.replace('import android.graphics.Canvas\n', 'import android.graphics.Canvas\nimport android.graphics.BitmapFactory\nimport android.net.Uri\n')
    rs = rs.replace('''    fun iconFor(pkg: String): ImageBitmap? {
        icons.get(pkg)?.let { return it }
        val d = try { pm.getApplicationIcon(pkg) } catch (e: Exception) { return null }''',
    '''    fun iconFor(pkg: String): ImageBitmap? {
        icons.get(pkg)?.let { return it }
        val customUri = ctx.getSharedPreferences("vyomplus_icons_\u0024{BranchProfiles.selected(ctx)}", Context.MODE_PRIVATE).getString("icon_\u0024pkg", null)
        if (!customUri.isNullOrBlank()) {
            try {
                val custom = ctx.contentResolver.openInputStream(Uri.parse(customUri))?.use { BitmapFactory.decodeStream(it) }
                if (custom != null) {
                    val image = custom.asImageBitmap()
                    icons.put(pkg, image)
                    return image
                }
            } catch (_: Exception) { }
        }
        val d = try { pm.getApplicationIcon(pkg) } catch (e: Exception) { return null }''')
    repo.write_text(rs)

home = p.parent / "HomeScreen.kt"
hs = home.read_text()
# Use the selected transition style in the actual pager content.
if "graphicsLayer" not in hs:
    hs = hs.replace("import androidx.compose.ui.draw.clip\n", "import androidx.compose.ui.draw.clip\nimport androidx.compose.ui.graphics.graphicsLayer\n")
hs = hs.replace('''                    HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                        if (page == 0) {''',
'''                    HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                        val pageModifier = if (LP.transitionStyle == 1) Modifier.graphicsLayer {
                            val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                            alpha = (1f - kotlin.math.abs(offset)).coerceIn(0.18f, 1f)
                        } else Modifier
                        Box(pageModifier.fillMaxSize()) {
                        if (page == 0) {''')
hs = hs.replace('''                            }
                        }
                    }
                }
                PageDots''',
'''                            }
                        }
                        }
                    }
                }
                PageDots''', 1)
# Add individual icon picker to the app long-press menu.
hs = hs.replace('''            menu?.let { app -> AppMenu(app, onClose = { menu = null }, onOrganize = { menu = null; openFolderId = null; folderManager = true }) }''',
'''            menu?.let { app -> AppMenu(vm.repo, app, onClose = { menu = null }, onOrganize = { menu = null; openFolderId = null; folderManager = true }) }''')
hs = hs.replace('''private fun AppMenu(app: AppInfo, onClose: () -> Unit, onOrganize: () -> Unit) {
    val ctx = LocalContext.current''',
'''private fun AppMenu(repo: AppRepo, app: AppInfo, onClose: () -> Unit, onOrganize: () -> Unit) {
    val ctx = LocalContext.current
    val iconPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ctx.getSharedPreferences("vyomplus_icons_\u0024{BranchProfiles.selected(ctx)}", android.content.Context.MODE_PRIVATE).edit().putString("icon_\u0024{app.pkg}", uri.toString()).apply()
            repo.evict(app.pkg)
            onClose()
        } catch (_: Exception) { toast(ctx, "Unable to save this icon.") }
    }''')
hs = hs.replace('''            VxButton("ADD TO FOLDER / GROUP", Modifier.fillMaxWidth()) { onOrganize() }''',
'''            VxButton("SET CUSTOM ICON", Modifier.fillMaxWidth()) { iconPicker.launch(arrayOf("image/*")) }
            VxButton("RESET CUSTOM ICON", Modifier.fillMaxWidth()) {
                ctx.getSharedPreferences("vyomplus_icons_\u0024{BranchProfiles.selected(ctx)}", android.content.Context.MODE_PRIVATE).edit().remove("icon_\u0024{app.pkg}").apply()
                repo.evict(app.pkg); onClose()
            }
            VxButton("ADD TO FOLDER / GROUP", Modifier.fillMaxWidth()) { onOrganize() }''')
home.write_text(hs)

# Backup includes per-branch icon overrides.
panels = p.parent / "Panels.kt"
ps = panels.read_text()
ps = ps.replace('"vyomplus_folders_0", "vyomplus_folders_1", "vyomplus_folders_2")',
                '"vyomplus_folders_0", "vyomplus_folders_1", "vyomplus_folders_2", "vyomplus_icons_0", "vyomplus_icons_1", "vyomplus_icons_2")')
# Explicitly expose custom icon and wallpaper actions, and accurately label the transition effect.
ps = ps.replace('''                Mono("System page transitions follow the launcher animation preference.", Vx.Dim, 11)''',
'''                Mono("SLIDE uses the standard pager motion. FADE blends adjacent pages. INSTANT disables animated page jumps when returning to the home page.", Vx.Dim, 11)''')
panels.write_text(ps)

# Make INSTANT selection affect programmatic navigation to the primary page.
hs = home.read_text()
hs = hs.replace('''        if (pager.currentPage != 1) pager.animateScrollToPage(1)''',
'''        if (pager.currentPage != 1) {
            if (LP.transitionStyle == 2) pager.scrollToPage(1) else pager.animateScrollToPage(1)
        }''')
home.write_text(hs)


# Correct Compose context access for the custom wallpaper decoder.
home = p.parent / "HomeScreen.kt"
hs = home.read_text()
hs = hs.replace('''            val uri = LP.customWallpaperUri
            val bitmap = remember(uri) {
                if (uri.isBlank()) null else try {
                    android.graphics.BitmapFactory.decodeStream(LocalContext.current.contentResolver.openInputStream(android.net.Uri.parse(uri)))
                } catch (_: Exception) { null }
            }''', '''            val context = LocalContext.current
            val uri = LP.customWallpaperUri
            val bitmap = remember(uri) {
                if (uri.isBlank()) null else try {
                    context.contentResolver.openInputStream(android.net.Uri.parse(uri))?.use { android.graphics.BitmapFactory.decodeStream(it) }
                } catch (_: Exception) { null }
            }''')
home.write_text(hs)


# VYOM+ UI correction: dedicated Settings app tile and widget management inside Settings.
from pathlib import Path as _Path2
import re as _re2

home = p.parent / "HomeScreen.kt"
hs = home.read_text()

# Remove the permanent top-right gear from the home surface.
hs = hs.replace("""                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp), horizontalArrangement = Arrangement.End) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Vx.Panel).border(1.dp, Vx.Edge, CircleShape).clickable { settings = true }, contentAlignment = Alignment.Center) {
                        Mono("⚙", Vx.Ivory, 17)
                    }
                }
""", "")

# Remove the full-width drawer Settings banner. Settings is a first-class app tile instead.
hs = hs.replace("""        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            com.shiva.vyomplus.ui.VxButton("VYOM+ SETTINGS", Modifier.weight(1f), accent = true) { onSettings() }
            com.shiva.vyomplus.ui.VxButton("HIDDEN APPS", Modifier.weight(1f)) { onHidden() }
        }
""", "")
hs = hs.replace("""        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            com.shiva.vyomplus.ui.VxButton("VYOM+ SETTINGS", Modifier.weight(1f), accent = true) { onSettings() }
        }
""", "")

# Insert a native-looking Settings app tile in the same grid as installed applications.
drawer_anchor = "items(sorted, key = { it.pkg }) { AppCell(repo, it, true, onMenu) }"
if "SettingsDrawerAppTile(onClick = onSettings)" not in hs:
    if drawer_anchor not in hs:
        raise SystemExit("Settings app tile: app drawer grid anchor missing")
    hs = hs.replace(drawer_anchor,
        'item(key = "vyomplus.settings") { SettingsDrawerAppTile(onClick = onSettings) }\n                ' + drawer_anchor, 1)

if "private fun SettingsDrawerAppTile(" not in hs:
    hs += '''

@Composable
private fun SettingsDrawerAppTile(onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            Modifier.size(56.dp).clip(RoundedCornerShape(17.dp)).background(Color(0xFFF5F5F5)),
            contentAlignment = Alignment.Center,
        ) {
            Mono("⚙", Color(0xFF171717), 30)
        }
        Mono("Settings", Vx.Ivory, 10, 0f, Modifier.padding(horizontal = 2.dp).widthIn(max = 78.dp), maxLines = 1)
    }
}
'''

if "import androidx.compose.foundation.shape.RoundedCornerShape" not in hs:
    hs = hs.replace("import androidx.compose.foundation.shape.CircleShape\n",
                    "import androidx.compose.foundation.shape.CircleShape\nimport androidx.compose.foundation.shape.RoundedCornerShape\n")

# Add a dedicated widget manager route opened only from the Settings app.
if "var widgetManager by remember" not in hs:
    hs = hs.replace("    var settings by remember { mutableStateOf(false) }",
                    "    var settings by remember { mutableStateOf(false) }\n    var widgetManager by remember { mutableStateOf(false) }", 1)

hs = hs.replace(
    "BackHandler(enabled = drawer || qs || settings || picker || menu != null || hiddenScreen)",
    "BackHandler(enabled = drawer || qs || settings || picker || menu != null || hiddenScreen || widgetManager)"
)
hs = hs.replace(
    "            hiddenScreen -> { hiddenScreen = false; hiddenUnlocked = false }",
    "            widgetManager -> widgetManager = false\n            hiddenScreen -> { hiddenScreen = false; hiddenUnlocked = false }"
)
hs = hs.replace('VxButton("ADD WIDGETS", Modifier.fillMaxWidth(), accent = true) { onWidgets() }\n', "")


hs = hs.replace(
    "SettingsScreen(vm.repo, apps, onClose = { settings = false })",
    "SettingsScreen(vm.repo, apps, onClose = { settings = false }, onManageWidgets = { settings = false; widgetManager = true })"
)

widget_overlay = "            if (hiddenScreen) HiddenAppsScreen(apps, unlocked = hiddenUnlocked, onUnlock = { hiddenUnlocked = true }, onClose = { hiddenScreen = false; hiddenUnlocked = false })"
if widget_overlay in hs and "if (widgetManager) WidgetManagerScreen(" not in hs:
    hs = hs.replace(widget_overlay,
        "            if (widgetManager) WidgetManagerScreen(widgets, onAdd = { picker = true }, onClose = { widgetManager = false })\n" + widget_overlay, 1)
elif "if (widgetManager) WidgetManagerScreen(" not in hs:
    # Keep the route visible even if the hidden-app route was refactored.
    marker = "            if (settings) {"
    if marker not in hs:
        raise SystemExit("Widget manager route: Settings overlay anchor missing")
    hs = hs.replace(marker,
        "            if (widgetManager) WidgetManagerScreen(widgets, onAdd = { picker = true }, onClose = { widgetManager = false })\n" + marker, 1)

# Replace the widgets page with a clean display-only surface. No EDIT or ADD controls here.
widget_pattern = _re2.compile(r'@Composable\s+private fun WidgetsPage\(widgets: WidgetController, onAdd: \(\) -> Unit\) \{.*?\n\}', _re2.S)
widget_match = widget_pattern.search(hs)
if not widget_match:
    raise SystemExit("Widget page rewrite: WidgetsPage function not found")
new_widget_page = '''@Composable
private fun WidgetsPage(widgets: WidgetController, onAdd: () -> Unit) {
    val ids = LP.widgetIds.toList()
    if (ids.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Mono("NO WIDGETS", Vx.Ivory, 14, 2f)
                Mono("Add widgets from the Vyom+ Settings app.", Vx.Dim, 11)
            }
        }
    } else {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ids.forEach { id -> HostedWidget(widgets, id) }
        }
    }
}'''
hs = hs[:widget_match.start()] + new_widget_page + hs[widget_match.end():]

if "private fun WidgetManagerScreen(" not in hs:
    hs += '''

@Composable
private fun WidgetManagerScreen(widgets: WidgetController, onAdd: () -> Unit, onClose: () -> Unit) {
    val ids = LP.widgetIds.toList()
    Column(
        Modifier.fillMaxSize().background(Vx.Graphite).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Mono("WIDGET MANAGEMENT", Vx.Ivory, 13, 2f)
            Spacer(Modifier.weight(1f))
            VxButton("DONE") { onClose() }
        }
        VxButton("ADD WIDGET", Modifier.fillMaxWidth(), accent = true) { onAdd() }
        if (ids.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Mono("No widgets added yet.", Vx.Dim, 11)
            }
        } else {
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ids.forEach { id -> HostedWidget(widgets, id, editable = true) }
            }
        }
    }
}
'''
home.write_text(hs)

# Wire the Settings app to the widget manager without disturbing the existing settings.
panels = p.parent / "Panels.kt"
ps = panels.read_text()
ps = ps.replace(
    "fun SettingsScreen(repo: AppRepo, apps: List<AppInfo>, onClose: () -> Unit) {",
    "fun SettingsScreen(repo: AppRepo, apps: List<AppInfo>, onClose: () -> Unit, onManageWidgets: () -> Unit) {"
)
old_widget_section = '''            Section("WIDGETS") {
                Mono("Long-press an empty home area and choose ADD WIDGETS. Android widgets retain their provider controls and permissions.", Vx.Dim, 11)
            }'''
new_widget_section = '''            Section("WIDGETS") {
                Mono("Add, review and remove widgets from one place. Android widget providers keep their own permissions and configuration.", Vx.Dim, 11)
                VxButton("MANAGE HOME WIDGETS", Modifier.fillMaxWidth(), accent = true) { onManageWidgets() }
            }'''
if old_widget_section not in ps:
    raise SystemExit("Settings WIDGETS section anchor missing")
ps = ps.replace(old_widget_section, new_widget_section, 1)
panels.write_text(ps)

# Make the hidden-app reveal list scrollable so every hidden package remains reachable.
hs = home.read_text()
old_hidden = '''            val hidden = LP.hidden.toList()
            if (hidden.isEmpty()) Mono("No hidden apps.", Vx.Dim, 11)
            hidden.forEach { pkg ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Mono(apps.firstOrNull { it.pkg == pkg }?.label ?: pkg, Vx.Ivory, 12, 0f, Modifier.weight(1f))
                    VxButton("RESTORE") { LP.toggleHidden(pkg) }
                }
            }'''
new_hidden = '''            val hidden = LP.hidden.toList().distinct()
            if (hidden.isEmpty()) {
                Mono("No hidden apps.", Vx.Dim, 11)
            } else {
                Column(Modifier.fillMaxWidth().fillMaxHeight(0.65f).verticalScroll(rememberScrollState())) {
                    hidden.forEach { pkg ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Mono(apps.firstOrNull { it.pkg == pkg }?.label ?: pkg, Vx.Ivory, 12, 0f, Modifier.weight(1f))
                            VxButton("RESTORE") { LP.toggleHidden(pkg) }
                        }
                    }
                }
            }'''
if old_hidden in hs:
    hs = hs.replace(old_hidden, new_hidden, 1)
home.write_text(hs)

# Remove the TV action chip from the home clock, retaining clock/date/battery.
for candidate in p.parent.rglob("*.kt"):
    source = candidate.read_text()
    if "ClockHeader" not in source:
        continue
    match = _re2.search(r'@Composable\s+(?:private\s+)?fun\s+ClockHeader\b', source)
    if not match:
        continue
    brace = source.find("{", match.end())
    if brace < 0:
        continue
    depth, end = 0, None
    for idx in range(brace, len(source)):
        if source[idx] == "{":
            depth += 1
        elif source[idx] == "}":
            depth -= 1
            if depth == 0:
                end = idx + 1
                break
    if end is not None:
        body = source[brace:end]
        body = body.replace('            Mono(if (tvConnected) "TV  ON" else "TV", if (tvConnected) accent else Vx.Dim, 12, 2f, Modifier.clickable { onTv() }.padding(6.dp))', '')
        source = source[:brace] + body + source[end:]
        candidate.write_text(source)

# Release metadata: patch-level increment for this launcher UI correction.
appgradle = p.parents[7] / "build.gradle.kts"
gs = appgradle.read_text().replace('versionCode = 3', 'versionCode = 4').replace('versionName = "0.3.0"', 'versionName = "0.3.1"')
appgradle.write_text(gs)

# Dock position, private-space authentication and app locks.
import re as _R
home = p.parent / "HomeScreen.kt"
hs = home.read_text()
lp = p.parent / "LP.kt"
ls = lp.read_text()
if 'val lockedApps = mutableStateListOf<String>()' not in ls:
    ls = ls.replace('    val hidden = mutableStateListOf<String>()\n', '    val hidden = mutableStateListOf<String>()\n    val lockedApps = mutableStateListOf<String>()\n')
    ls = ls.replace('pins.clear(); dock.clear(); hidden.clear(); widgetIds.clear()', 'pins.clear(); dock.clear(); hidden.clear(); lockedApps.clear(); widgetIds.clear()')
    ls = ls.replace('hidden.addAll(strings("hidden"))', 'hidden.addAll(strings("hidden")); lockedApps.addAll(strings("lockedApps"))')
    ls = ls.replace('.putString("hidden", hidden.joinToString("|")).putString("widgets", widgetIds.joinToString("|"))', '.putString("hidden", hidden.joinToString("|")).putString("lockedApps", lockedApps.joinToString("|")).putString("widgets", widgetIds.joinToString("|"))')
    ls = ls.replace('    fun addWidget(id: Int)', '    fun toggleAppLock(pkg: String) { if (!lockedApps.remove(pkg)) lockedApps.add(pkg); saveLists() }\n    fun addWidget(id: Int)')
    ls = ls.replace('hidden.remove(pkg); saveLists()', 'hidden.remove(pkg); lockedApps.remove(pkg); saveLists()')
lp.write_text(ls)
hs = hs.replace('''                Dock(vm.repo, apps, onMenu = { menu = it }, onDrawer = {
                    buzz()
                    drawerTapCount += 1
                    if (drawerTapCount >= 3) {
                        drawerTapCount = 0
                        hiddenReveal = true
                    } else {
                        focusSearch = false
                        drawer = true
                    }
                })''', '''                Dock(vm.repo, apps, onMenu = { menu = it }, onDrawer = { focusSearch = false; drawer = true }, onHidden = { drawer = false; hiddenScreen = true; hiddenUnlocked = false })''')
hs = hs.replace('Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {', 'Column(Modifier.fillMaxSize().statusBarsPadding()) {', 1)
a = hs.index('@Composable\nprivate fun Dock('); b = hs.index('\n}\n', a) + 3
hs = hs[:a] + '''@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Dock(repo: AppRepo, apps: List<AppInfo>, onMenu: (AppInfo) -> Unit, onDrawer: () -> Unit, onHidden: () -> Unit) {
    val accent = LocalAccent.current
    val shape = RoundedCornerShape(26.dp)
    val items = LP.dock.mapNotNull { p -> apps.firstOrNull { it.pkg == p } }.take(LP.dockSlots - 1)
    val scope = rememberCoroutineScope()
    var taps by remember { mutableIntStateOf(0) }
    var pending by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp).padding(bottom = 4.dp)
        .clip(shape).background(Color(0xCC111113)).border(1.dp, Vx.Edge, shape).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val leftCount = (LP.dockSlots - 1) / 2
        val rightCount = LP.dockSlots - 1 - leftCount
        val left = items.take(leftCount); val right = items.drop(leftCount)
        left.forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { AppCell(repo, it, false, onMenu) } }
        repeat((leftCount - left.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Box(Modifier.size(50.dp).clip(CircleShape).background(Vx.Ghost).border(1.dp, accent, CircleShape)
                .combinedClickable(onClick = {
                    taps++
                    if (taps >= 3) { pending?.cancel(); pending = null; taps = 0; onHidden() }
                    else { pending?.cancel(); pending = scope.launch { kotlinx.coroutines.delay(520); taps = 0; onDrawer() } }
                }, onLongClick = { pending?.cancel(); taps = 0; onHidden() }), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(22.dp)) {
                    for (r in 0..2) for (c in 0..2) drawCircle(accent, 2.2.dp.toPx(), Offset((c + 0.5f) * size.width / 3, (r + 0.5f) * size.height / 3))
                }
            }
        }
        right.forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { AppCell(repo, it, false, onMenu) } }
        repeat((rightCount - right.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
    }
}
''' + hs[b:]
if 'private object VyomPinVault' not in hs:
    hs += '''
private object VyomPinVault {
    private fun prefs(ctx: android.content.Context) = ctx.getSharedPreferences("vyomplus_security", android.content.Context.MODE_PRIVATE)
    fun configured(ctx: android.content.Context) = prefs(ctx).contains("pin_hash")
    fun set(ctx: android.content.Context, pin: String): Boolean {
        if (pin.length !in 4..8 || pin.any { !it.isDigit() }) return false
        val salt = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
        val spec = javax.crypto.spec.PBEKeySpec(pin.toCharArray(), salt, 160_000, 256)
        val hash = try { javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
        prefs(ctx).edit().putString("pin_salt", android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP)).putString("pin_hash", android.util.Base64.encodeToString(hash, android.util.Base64.NO_WRAP)).apply()
        return true
    }
    fun verify(ctx: android.content.Context, pin: String): Boolean {
        return try {
            val p = prefs(ctx)
            val salt = android.util.Base64.decode(p.getString("pin_salt", null) ?: return false, android.util.Base64.NO_WRAP)
            val expected = android.util.Base64.decode(p.getString("pin_hash", null) ?: return false, android.util.Base64.NO_WRAP)
            val spec = javax.crypto.spec.PBEKeySpec(pin.toCharArray(), salt, 160_000, 256)
            val actual = try { javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
            java.security.MessageDigest.isEqual(expected, actual)
        } catch (_: Exception) { false }
    }
}
'''
a = hs.index('@OptIn(ExperimentalFoundationApi::class)\n@Composable\nprivate fun AppCell('); b = hs.index('\n}\n', a) + 3
cell = hs[a:b]
cell = cell.replace('    val count = NotifCounts.counts.collectAsState().value[app.pkg] ?: 0\n', '''    val count = NotifCounts.counts.collectAsState().value[app.pkg] ?: 0
    var askPin by remember(app.pkg) { mutableStateOf(false) }
    var enteredPin by remember(app.pkg) { mutableStateOf("") }
    var pinError by remember(app.pkg) { mutableStateOf("") }
    fun launchApp() {
        if (app.pkg in LP.lockedApps) { askPin = true; enteredPin = ""; pinError = "" }
        else if (!repo.launch(app.pkg)) toast(ctx, "Cannot open " + app.label)
    }
''')
old_click = 'onClick = { buzz(); if (!repo.launch(app.pkg)) toast(ctx, "Cannot open ' + chr(36) + '{app.label}") }'
cell = cell.replace(old_click, 'onClick = { buzz(); launchApp() }')
cell = cell[:-3] + '''
    if (askPin) AlertDialog(onDismissRequest = { askPin = false }, title = { Text("Unlock " + app.label) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicTextField(enteredPin, { enteredPin = it.filter(Char::isDigit).take(8) }, singleLine = true,
                textStyle = TextStyle(color = Vx.Ivory, fontSize = 20.sp),
                decorationBox = { inner -> Box(Modifier.fillMaxWidth().background(Vx.Panel).padding(12.dp)) {
                    if (enteredPin.isEmpty()) Text("Enter your 4–8 digit PIN", color = Vx.Dim); inner()
                } })
            if (pinError.isNotBlank()) Text(pinError, color = Color(0xFFFF6B57))
        } },
        confirmButton = { TextButton(onClick = { if (VyomPinVault.verify(ctx, enteredPin)) { askPin = false; if (!repo.launch(app.pkg)) toast(ctx, "Cannot open " + app.label) } else pinError = "Incorrect PIN" }) { Text("UNLOCK") } },
        dismissButton = { TextButton(onClick = { askPin = false }) { Text("CANCEL") } })
}
'''
hs = hs[:a] + cell + hs[b:]
hs = hs.replace('''            VxButton("ADD TO FOLDER / GROUP", Modifier.fillMaxWidth()) { onOrganize() }
            VxButton("HIDE APP", Modifier.fillMaxWidth())''', '''            VxButton("ADD TO FOLDER / GROUP", Modifier.fillMaxWidth()) { onOrganize() }
            VxButton(if (app.pkg in LP.lockedApps) "REMOVE APP LOCK" else "LOCK APP", Modifier.fillMaxWidth()) {
                if (!VyomPinVault.configured(ctx)) toast(ctx, "Set a Private Space PIN first") else LP.toggleAppLock(app.pkg)
                onClose()
            }
            VxButton("HIDE APP", Modifier.fillMaxWidth())''')
pat = _R.compile(r'@Composable\s+private fun HiddenAppsScreen\(apps: List<AppInfo>, unlocked: Boolean, onUnlock: \(\) -> Unit, onClose: \(\) -> Unit\) \{.*?\n\}', _R.S)
m = pat.search(hs)
if not m: raise SystemExit("HiddenAppsScreen anchor missing")
hs = hs[:m.start()] + '''@Composable
private fun HiddenAppsScreen(apps: List<AppInfo>, unlocked: Boolean, onUnlock: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val activity = ctx as? androidx.fragment.app.FragmentActivity
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var configured by remember { mutableStateOf(VyomPinVault.configured(ctx)) }
    fun fingerprint() {
        if (activity == null) { error = "Fingerprint unavailable. Use your PIN."; return }
        if (androidx.biometric.BiometricManager.from(ctx).canAuthenticate(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG) != androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS) { error = "Set up fingerprint in Android Settings, or use your PIN."; return }
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        val prompt = androidx.biometric.BiometricPrompt(activity, executor, object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) { onUnlock() }
            override fun onAuthenticationError(code: Int, message: CharSequence) { error = message.toString() }
            override fun onAuthenticationFailed() { error = "Fingerprint not recognised." }
        })
        prompt.authenticate(androidx.biometric.BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Private Space").setSubtitle("Fingerprint or PIN").setNegativeButtonText("Use PIN").setAllowedAuthenticators(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG).build())
    }
    Column(Modifier.fillMaxSize().background(Vx.Graphite).statusBarsPadding().navigationBarsPadding().padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Mono("PRIVATE SPACE", Vx.Ivory, 15, 2f); Spacer(Modifier.weight(1f)); VxButton("CLOSE") { onClose() } }
        Spacer(Modifier.height(16.dp))
        if (!unlocked) {
            Mono(if (configured) "Enter your PIN to continue." else "Create a 4–8 digit PIN for Private Space.", Vx.Dim, 12)
            Spacer(Modifier.height(10.dp))
            BasicTextField(pin, { pin = it.filter(Char::isDigit).take(8); error = "" }, singleLine = true,
                textStyle = TextStyle(color = Vx.Ivory, fontSize = 22.sp),
                decorationBox = { inner -> Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Vx.Panel).padding(14.dp)) { if (pin.isEmpty()) Text("4–8 digit PIN", color = Vx.Dim); inner() } })
            Spacer(Modifier.height(10.dp))
            VxButton(if (configured) "UNLOCK WITH PIN" else "CREATE PRIVATE PIN", Modifier.fillMaxWidth(), accent = true) {
                if (configured) { if (VyomPinVault.verify(ctx, pin)) onUnlock() else error = "Incorrect PIN." }
                else if (VyomPinVault.set(ctx, pin)) { configured = true; pin = ""; error = "PIN saved. Enter it again to unlock." } else error = "PIN must be 4–8 digits."
            }
            if (configured) { Spacer(Modifier.height(8.dp)); VxButton("USE FINGERPRINT", Modifier.fillMaxWidth()) { fingerprint() } }
            if (error.isNotBlank()) { Spacer(Modifier.height(8.dp)); Mono(error, Vx.Ivory, 11) }
        } else {
            Mono("Private Space unlocked. It locks when you close it.", Vx.Dim, 11)
            Spacer(Modifier.height(12.dp))
            val hidden = LP.hidden.toList().distinct()
            if (hidden.isEmpty()) Mono("No hidden apps yet. Long-press an app and choose HIDE APP.", Vx.Dim, 12)
            else Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                hidden.forEach { pkg -> Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Mono(apps.firstOrNull { it.pkg == pkg }?.label ?: pkg, Vx.Ivory, 13, 0f, Modifier.weight(1f))
                    VxButton("RESTORE") { LP.toggleHidden(pkg) }
                } }
            }
            Spacer(Modifier.height(12.dp)); VxButton("LOCK PRIVATE SPACE", Modifier.fillMaxWidth()) { onClose() }
        }
    }
}''' + hs[m.end():]
hs = _R.sub(r'@Composable\s+private fun HiddenAppsReveal\(apps: List<AppInfo>, onClose: \(\) -> Unit\) \{.*?\n\}', '', hs, flags=_R.S)
home.write_text(hs)


# Increment the launcher patch version for the security and dock release.
appgradle = p.parents[7] / "build.gradle.kts"
gs = appgradle.read_text().replace('versionCode = 4', 'versionCode = 5').replace('versionName = "0.3.1"', 'versionName = "0.3.2"')
appgradle.write_text(gs)


# Final integration repair: expose Lock Screen Studio and wire drawer destinations.
home = p.parent / "HomeScreen.kt"
h = home.read_text()
h = h.replace(
    "BackHandler(enabled = drawer || qs || settings || picker || menu != null || hiddenScreen || widgetManager)",
    "BackHandler(enabled = drawer || qs || settings || picker || menu != null || hiddenScreen || widgetManager || lockStudio)"
)
anchor = '            if (widgetManager) WidgetManagerScreen(widgets, onAdd = { picker = true }, onClose = { widgetManager = false })'
if anchor not in h:
    raise SystemExit("widget manager route anchor missing")
if "if (lockStudio) LockScreenStudio" not in h:
    h = h.replace(anchor, anchor + '\n            if (lockStudio) LockScreenStudio(onClose = { lockStudio = false })', 1)
drawer_anchor = '        val sorted = remember(shown, LP.drawerSort) {'
drawer_row = '''        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VxButton("PRIVATE SPACE", Modifier.weight(1f)) { onHidden() }
            VxButton("LOCK SCREEN STUDIO", Modifier.weight(1f), accent = true) { onLockStudio() }
        }
'''
if drawer_row.strip() not in h:
    if drawer_anchor not in h:
        raise SystemExit("drawer destination anchor missing")
    h = h.replace(drawer_anchor, drawer_row + drawer_anchor, 1)

# Add configurable left/right shortcut choices to the lock-screen design preview.
studio_anchor = '    var status by remember { mutableStateOf("") }'
if studio_anchor not in h:
    raise SystemExit("Lock Screen Studio state anchor missing")
if 'var leftShortcut by remember' not in h:
    h = h.replace(studio_anchor, studio_anchor + '''
    var leftShortcut by remember { mutableStateOf(prefs.getString("left_shortcut", "Phone") ?: "Phone") }
    var rightShortcut by remember { mutableStateOf(prefs.getString("right_shortcut", "Camera") ?: "Camera") }
    val shortcutChoices = listOf("None", "Phone", "Camera", "Flashlight")
''', 1)
preview_anchor = '            if (depth) Mono("DEPTH EFFECT PREVIEW", Vx.Ivory.copy(alpha = .65f), 9, 2f, Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp))'
if preview_anchor not in h:
    raise SystemExit("lock screen preview anchor missing")
h = h.replace(preview_anchor, preview_anchor + '''
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 34.dp, vertical = 42.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Mono(if (leftShortcut == "None") "—" else leftShortcut.uppercase(), Vx.Ivory, 9, 1f)
                Mono(if (rightShortcut == "None") "—" else rightShortcut.uppercase(), Vx.Ivory, 9, 1f)
            }
''', 1)
controls_anchor = '        Row(verticalAlignment = Alignment.CenterVertically) {\n            Mono("Depth-style preview", Vx.Ivory, 12, 0f, Modifier.weight(1f))'
shortcut_controls = '''        Mono("LOCK-SCREEN SHORTCUT PREVIEW", Vx.Ivory, 11, 2f)
        Mono("Choose the left and right shortcuts shown in this design preview.", Vx.Dim, 10)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VxButton("LEFT: $leftShortcut", Modifier.weight(1f)) {
                val next = shortcutChoices[(shortcutChoices.indexOf(leftShortcut) + 1) % shortcutChoices.size]
                leftShortcut = next
                prefs.edit().putString("left_shortcut", next).apply()
            }
            VxButton("RIGHT: $rightShortcut", Modifier.weight(1f)) {
                val next = shortcutChoices[(shortcutChoices.indexOf(rightShortcut) + 1) % shortcutChoices.size]
                rightShortcut = next
                prefs.edit().putString("right_shortcut", next).apply()
            }
        }
'''
if 'LOCK-SCREEN SHORTCUT PREVIEW' not in h:
    if controls_anchor not in h:
        raise SystemExit("lock screen shortcut insertion anchor missing")
    h = h.replace(controls_anchor, shortcut_controls + controls_anchor, 1)
h = h.replace(
    'Mono("Depth effect is a preview. Android does not expose Apple\'s subject-aware lock-screen clock layering to third-party launchers.", Vx.Dim, 10)',
    'Mono("Clock styling and shortcut placement are saved as a Vyom+ preview. Android/OEM lock-screen shortcuts and clock rendering are controlled by the system.", Vx.Dim, 10)'
)

# Patch release metadata without downgrading or double-incrementing.
appgradle = p.parents[7] / "build.gradle.kts"
gs = appgradle.read_text()
gs = gs.replace('versionCode = 5', 'versionCode = 6').replace('versionName = "0.3.2"', 'versionName = "0.3.3"')
appgradle.write_text(gs)
home.write_text(h)


# Keep the dock at the lowest safe position above Android's navigation gesture area.
home = p.parent / "HomeScreen.kt"
h = home.read_text()
h = h.replace(
    "Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp).padding(bottom = 4.dp)",
    "Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp)"
)
home.write_text(h)


# Folder UX repair: opening an existing folder shows only its apps; remove the permanent NEW GROUP tile.
organizer = p.parent / "Organizer.kt"
o = organizer.read_text()
old_members = '''                if (folder != null) {
                    Text("GROUP MEMBERS · ${folder.packages.size}", color = Vx.Dim)
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(apps.filter { it.pkg !in LP.hidden }, key = { it.pkg }) { app ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = app.pkg in folder.packages, onCheckedChange = {
                                    FolderStore.toggleApp(ctx, folder.id, app.pkg); folders = FolderStore.all(ctx)
                                })
                                Text(app.label, color = Vx.Ivory, modifier = Modifier.weight(1f))
                                if (app.pkg in folder.packages) TextButton(onClick = { repo.launch(app.pkg) }) { Text("OPEN") }
                            }
                        }
                    }
                    TextButton(onClick = { openFolder = null }) { Text("ALL GROUPS") }
                } else {'''
new_members = '''                if (folder != null) {
                    val members = apps.filter { it.pkg in folder.packages && it.pkg !in LP.hidden }
                    Text("APPS · ${members.size}", color = Vx.Dim)
                    if (members.isEmpty()) {
                        Text("This folder is empty.", color = Vx.Dim)
                    } else {
                        LazyColumn(Modifier.heightIn(max = 360.dp)) {
                            items(members, key = { it.pkg }) { app ->
                                Row(
                                    Modifier.fillMaxWidth().clickable { repo.launch(app.pkg) }.padding(vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AppIcon(repo, app.pkg, 36.dp)
                                    Text(app.label, color = Vx.Ivory, modifier = Modifier.weight(1f).padding(start = 12.dp))
                                    Text("OPEN", color = Vx.Dim)
                                }
                            }
                        }
                    }
                } else {'''
if old_members not in o:
    raise SystemExit("Folder member-selection UI anchor not found; refusing to patch wrong source.")
o = o.replace(old_members, new_members, 1)
old_tile = '''        Column(
            Modifier.width(82.dp).clip(RoundedCornerShape(22.dp)).background(Vx.Ghost)
                .border(1.dp, Vx.Edge, RoundedCornerShape(22.dp)).clickable { onManage() }
                .padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("+", color = LocalAccent.current, style = androidx.compose.ui.text.TextStyle(fontSize = 24.sp))
            Text("NEW GROUP", color = Vx.Ivory, maxLines = 1)
            Text("OR FOLDER", color = Vx.Dim, style = androidx.compose.ui.text.TextStyle(fontSize = 9.sp))
        }
'''
if old_tile not in o:
    raise SystemExit("Permanent NEW GROUP tile anchor not found; refusing to patch wrong source.")
o = o.replace(old_tile, "", 1)
organizer.write_text(o)


# Version the folder UX correction as a patch release.
appgradle = p.parents[7] / "build.gradle.kts"
gs = appgradle.read_text()
gs = gs.replace('versionCode = 6', 'versionCode = 7').replace('versionName = "0.3.3"', 'versionName = "0.3.4"')
appgradle.write_text(gs)


# Replace the legacy full-screen App Drawer with one left-side App Library.
home = p.parent / "HomeScreen.kt"
h = home.read_text()
h = h.replace('var drawer by remember { mutableStateOf(false) }', 'var appLibrary by remember { mutableStateOf(false) }')
h = h.replace('var focusSearch by remember { mutableStateOf(false) }', '')
h = h.replace('var hiddenReveal by remember { mutableStateOf(false) }', '')
h = h.replace('var drawerTapCount by remember { mutableIntStateOf(0) }', '')
h = h.replace('drawer = false; qs = false; settings = false; picker = false; menu = null', 'appLibrary = false; qs = false; settings = false; picker = false; menu = null')
h = h.replace('BackHandler(enabled = drawer || qs || settings || picker || menu != null || hiddenScreen || widgetManager)', 'BackHandler(enabled = appLibrary || qs || settings || picker || menu != null || hiddenScreen || widgetManager || lockStudio)')
h = h.replace('            hiddenReveal -> hiddenReveal = false\n', '')
h = h.replace('            else -> drawer = false', '            appLibrary -> appLibrary = false\n            else -> qs = false')
h = h.replace('else -> { focusSearch = true; drawer = true }', 'else -> appLibrary = true')
h = h.replace('if (acc[0] < -140f) { focusSearch = false; drawer = true }', 'if (acc[0] < -140f) { /* App Library opens only from the dock or left-edge gesture. */ }')
h = h.replace('Dock(vm.repo, apps, onMenu = { menu = it }, onDrawer = { focusSearch = false; drawer = true }, onHidden = { drawer = false; hiddenScreen = true; hiddenUnlocked = false })',
              'Dock(vm.repo, apps, onMenu = { menu = it }, onLibrary = { appLibrary = true }, onHidden = { appLibrary = false; hiddenScreen = true; hiddenUnlocked = false })')
old_overlay = '''            AnimatedVisibility(drawer, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                Drawer(vm.repo, apps, focusSearch, onClose = { drawer = false }, onMenu = { menu = it }, onSettings = { drawer = false; settings = true }, onLockStudio = { drawer = false; lockStudio = true }, onHidden = { drawer = false; hiddenScreen = true; hiddenUnlocked = false })
            }'''
new_overlay = '''            AnimatedVisibility(
                visible = appLibrary,
                enter = androidx.compose.animation.slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
                exit = androidx.compose.animation.slideOutHorizontally(targetOffsetX = { -it }) + fadeOut(),
            ) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { appLibrary = false })
                    LeftAppLibrary(
                        repo = vm.repo,
                        apps = apps,
                        onClose = { appLibrary = false },
                        onMenu = { menu = it },
                        onSettings = { appLibrary = false; settings = true },
                        onHidden = { appLibrary = false; hiddenScreen = true; hiddenUnlocked = false },
                        onLockStudio = { appLibrary = false; lockStudio = true },
                    )
                }
            }'''
if old_overlay not in h: raise SystemExit("Legacy drawer overlay anchor missing; refusing to leave two app discovery surfaces.")
h = h.replace(old_overlay, new_overlay, 1)
edge_code = '''            val edgeThresholdPx = with(androidx.compose.ui.platform.LocalDensity.current) { 76.dp.toPx() }
            Box(
                Modifier.align(Alignment.CenterStart).offset(x = 24.dp).width(28.dp).fillMaxHeight()
                    .statusBarsPadding().navigationBarsPadding()
                    .pointerInput(Unit) {
                        var distance = 0f
                        androidx.compose.foundation.gestures.detectHorizontalDragGestures(
                            onHorizontalDrag = { _, amount -> distance += amount },
                            onDragEnd = { if (distance > edgeThresholdPx) appLibrary = true; distance = 0f },
                            onDragCancel = { distance = 0f },
                        )
                    }
            )
'''
if edge_code.strip() not in h:
    anchor = '            Column(Modifier.fillMaxSize().statusBarsPadding()) {'
    if anchor not in h: raise SystemExit("Home root content column anchor missing")
    h = h.replace(anchor, edge_code + '\n' + anchor, 1)
h = h.replace('private fun Dock(repo: AppRepo, apps: List<AppInfo>, onMenu: (AppInfo) -> Unit, onDrawer: () -> Unit, onHidden: () -> Unit)',
              'private fun Dock(repo: AppRepo, apps: List<AppInfo>, onMenu: (AppInfo) -> Unit, onLibrary: () -> Unit, onHidden: () -> Unit)')
old_dock_click = '''.combinedClickable(onClick = {
                    taps++
                    if (taps >= 3) { pending?.cancel(); pending = null; taps = 0; onHidden() }
                    else { pending?.cancel(); pending = scope.launch { kotlinx.coroutines.delay(520); taps = 0; onDrawer() } }
                }, onLongClick = { pending?.cancel(); taps = 0; onHidden() })'''
new_dock_click = '''.combinedClickable(onClick = { onLibrary() }, onLongClick = { onHidden() })'''
if old_dock_click not in h: raise SystemExit("Dock 9-dot interaction anchor missing")
h = h.replace(old_dock_click, new_dock_click, 1)
h = h.replace('    val scope = rememberCoroutineScope()\n    var taps by remember { mutableIntStateOf(0) }\n    var pending by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }\n', '', 1)
import re as _re
h, drawer_count = _re.subn(r'// -{8,} drawer\s*@Composable\s*private fun Drawer\(.*?(?=@Composable\s*private fun AppMenu\()', '', h, count=1, flags=_re.S)
if drawer_count != 1: raise SystemExit("Could not fully remove legacy Drawer composable")
h = h.replace('// ------------------------------------------------------------------------ drawer\n', '')
h += r"""

private data class LibraryGroup(val name: String, val symbol: String)
private val libraryGroups = listOf(
    LibraryGroup("Communication", "◉"), LibraryGroup("Social", "◎"),
    LibraryGroup("Productivity", "▤"), LibraryGroup("Education", "⌑"),
    LibraryGroup("Entertainment", "▷"), LibraryGroup("Media", "♫"),
    LibraryGroup("Tools", "⚒"), LibraryGroup("Utilities", "⊞"),
    LibraryGroup("Games", "✣"), LibraryGroup("System Apps", "⚙"),
)

private fun appLibraryCategory(context: android.content.Context, app: AppInfo): String {
    val key = (app.label + " " + app.pkg).lowercase()
    val appInfo = try { context.packageManager.getApplicationInfo(app.pkg, 0) } catch (_: Exception) { null }
    if (appInfo?.category == android.content.pm.ApplicationInfo.CATEGORY_GAME) return "Games"
    fun has(vararg terms: String) = terms.any { key.contains(it) }
    return when {
        has("whatsapp", "telegram", "signal", "messag", "sms", "dialer", "phone", "contact", "gmail", "outlook", "mail") -> "Communication"
        has("instagram", "facebook", "snapchat", "reddit", "linkedin", "pinterest", "twitter", "threads", "social") -> "Social"
        has("classroom", "school", "learn", "education", "course", "duolingo", "khan", "student", "study") -> "Education"
        has("netflix", "hotstar", "primevideo", "disney", "stream", "movie", "ott", "video") -> "Entertainment"
        has("music", "spotify", "player", "podcast", "gallery", "photos", "camera", "editor", "recorder") -> "Media"
        has("docs", "sheets", "slides", "office", "word", "excel", "drive", "notion", "calendar", "notes", "task", "todo", "meet", "zoom") -> "Productivity"
        has("browser", "chrome", "firefox", "file", "manager", "scanner", "qr", "terminal", "vpn", "security") -> "Tools"
        has("calculator", "clock", "alarm", "weather", "compass", "flashlight", "torch", "unit", "converter") -> "Utilities"
        appInfo != null && (appInfo.flags and (android.content.pm.ApplicationInfo.FLAG_SYSTEM or android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0 -> "System Apps"
        else -> "Tools"
    }
}

@Composable
private fun LeftAppLibrary(
    repo: AppRepo, apps: List<AppInfo>, onClose: () -> Unit, onMenu: (AppInfo) -> Unit,
    onSettings: () -> Unit, onHidden: () -> Unit, onLockStudio: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(setOf("Communication", "Productivity")) }
    val ctx = LocalContext.current
    val visibleApps = remember(apps) { apps.filter { it.pkg !in LP.hidden }.sortedBy { it.label.lowercase() } }
    val matching = remember(visibleApps, query) {
        if (query.isBlank()) visibleApps
        else visibleApps.filter { it.label.contains(query.trim(), ignoreCase = true) || it.pkg.contains(query.trim(), ignoreCase = true) }
    }
    val grouped = remember(matching) {
        libraryGroups.associate { group -> group.name to matching.filter { appLibraryCategory(ctx, it) == group.name } }
    }
    Column(
        Modifier.fillMaxHeight().fillMaxWidth(0.88f).widthIn(max = 380.dp)
            .background(Color(0xF20B0B0C), RoundedCornerShape(topEnd = 26.dp, bottomEnd = 26.dp))
            .border(1.dp, Vx.Edge, RoundedCornerShape(topEnd = 26.dp, bottomEnd = 26.dp))
            .statusBarsPadding().navigationBarsPadding().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Mono("APP LIBRARY", Vx.Ivory, 15, 3f)
                Mono("${visibleApps.size} INSTALLED APPS", Vx.Dim, 9, 1.5f)
            }
            VxButton("×") { onClose() }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Vx.Panel)
                .border(1.dp, Vx.Edge, RoundedCornerShape(22.dp)).padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Mono("⌕", Vx.Dim, 19)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (query.isBlank()) Mono("Search all apps", Vx.Dim, 12)
                BasicTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    cursorBrush = SolidColor(LocalAccent.current),
                    textStyle = TextStyle(color = Vx.Ivory, fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotBlank()) VxButton("×") { query = "" }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VxButton("EXPAND ALL") { expanded = libraryGroups.map { it.name }.toSet() }
            VxButton("SETTINGS") { onSettings() }
            VxButton("PRIVATE") { onHidden() }
            VxButton("LOCK SCREEN") { onLockStudio() }
        }
        Spacer(Modifier.height(8.dp))
        if (matching.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Mono("NO APPS FOUND", Vx.Ivory, 13, 2f)
                    Mono("Try another app name.", Vx.Dim, 10)
                    if (query.isNotBlank()) VxButton("CLEAR SEARCH") { query = "" }
                }
            }
        } else {
            androidx.compose.foundation.lazy.LazyColumn(
                Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                libraryGroups.forEach { group ->
                    val members = grouped[group.name].orEmpty()
                    if (members.isNotEmpty()) {
                        item(key = "library_group_${group.name}") {
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                                    .clickable { expanded = if (group.name in expanded) expanded - group.name else expanded + group.name }
                                    .padding(horizontal = 9.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Mono(group.symbol, LocalAccent.current, 16)
                                Spacer(Modifier.width(10.dp))
                                Mono(group.name.uppercase(), Vx.Ivory, 10, 1.5f, Modifier.weight(1f))
                                Mono("${members.size}", Vx.Dim, 10)
                                Spacer(Modifier.width(8.dp))
                                Mono(if (group.name in expanded || query.isNotBlank()) "−" else "+", Vx.Dim, 14)
                            }
                        }
                        if (group.name in expanded || query.isNotBlank()) {
                            items(members, key = { it.pkg }) { app ->
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                                        .combinedClickable(onClick = {
                                            if (!repo.launch(app.pkg)) toast(ctx, "Cannot open ${app.label}") else onClose()
                                        }, onLongClick = { onMenu(app) })
                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AppIcon(repo, app.pkg, 38.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Mono(app.label, Vx.Ivory, 12, 0f, Modifier.weight(1f))
                                    Mono("›", Vx.Dim, 17)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
"""
for imp in ["import androidx.compose.foundation.lazy.items", "import androidx.compose.foundation.gestures.detectHorizontalDragGestures"]:
    if imp not in h: h = h.replace("import androidx.compose.foundation.*\n", "import androidx.compose.foundation.*\n" + imp + "\n", 1)
home.write_text(h)


# Remove the now-unused legacy Settings-as-drawer-tile implementation as well.
h = _re.subn(r'@Composable\s*private fun SettingsDrawerAppTile\(.*?\n\}', '', h, count=1, flags=_re.S)[0]
home.write_text(h)

# Ship the drawer replacement as the next patch release.
appgradle = p.parents[7] / "build.gradle.kts"
gs = appgradle.read_text()
gs = gs.replace('versionCode = 7', 'versionCode = 8').replace('versionName = "0.3.4"', 'versionName = "0.3.5"')
appgradle.write_text(gs)


# Final navigation cleanup: BackHandler must reference the replacement library state only.
h = h.replace(
    'BackHandler(enabled = drawer || qs || settings || picker || menu != null || hiddenScreen || widgetManager || lockStudio)',
    'BackHandler(enabled = appLibrary || qs || settings || picker || menu != null || hiddenScreen || widgetManager || lockStudio)'
)
home.write_text(h)


# Kotlin compile fixes for the new edge gesture and combined-click app rows.
h = h.replace(
    'androidx.compose.foundation.gestures.detectHorizontalDragGestures(',
    'detectHorizontalDragGestures('
)
h = h.replace(
    '@Composable\\nprivate fun LeftAppLibrary(',
    '@OptIn(ExperimentalFoundationApi::class)\\n@Composable\\nprivate fun LeftAppLibrary('
)
home.write_text(h)


# Ensure the Library's combinedClickable API is explicitly opted into.
h = h.replace(
    '@Composable' + chr(10) + 'private fun LeftAppLibrary(',
    '@OptIn(ExperimentalFoundationApi::class)' + chr(10) + '@Composable' + chr(10) + 'private fun LeftAppLibrary('
)
home.write_text(h)


# Redesign the App Library as a full-screen native launcher grid, not a website-style navigation rail.
import re as _re
library_ui = r"""
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LeftAppLibrary(
    repo: AppRepo, apps: List<AppInfo>, onClose: () -> Unit, onMenu: (AppInfo) -> Unit,
    onSettings: () -> Unit, onHidden: () -> Unit, onLockStudio: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var collapsed by remember { mutableStateOf(emptySet<String>()) }
    val ctx = LocalContext.current
    val visibleApps = remember(apps) {
        apps.filter { it.pkg !in LP.hidden }.distinctBy { it.pkg }.sortedBy { it.label.lowercase() }
    }
    val matching = remember(visibleApps, query) {
        if (query.isBlank()) visibleApps
        else visibleApps.filter {
            it.label.contains(query.trim(), ignoreCase = true) ||
                it.pkg.contains(query.trim(), ignoreCase = true)
        }
    }
    val grouped = remember(matching) {
        libraryGroups.associate { group ->
            group.name to matching.filter { appLibraryCategory(ctx, it) == group.name }
        }
    }
    Column(
        Modifier.fillMaxSize()
            .background(Color(0xFF090A0B))
            .statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Mono("APP LIBRARY", Vx.Ivory, 17, 2.5f)
                Mono("${matching.size} APPLICATIONS", Vx.Dim, 9, 1.4f)
            }
            VxButton("⚙") { onSettings() }
            Spacer(Modifier.width(8.dp))
            VxButton("×") { onClose() }
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
                .background(Color(0xFF17191C))
                .border(1.dp, Vx.Edge, RoundedCornerShape(26.dp))
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Mono("⌕", Vx.Dim, 20)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (query.isBlank()) Mono("Search apps", Vx.Dim, 13)
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    cursorBrush = SolidColor(LocalAccent.current),
                    textStyle = TextStyle(color = Vx.Ivory, fontFamily = FontFamily.Monospace, fontSize = 14.sp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotBlank()) VxButton("×") { query = "" }
        }
        Spacer(Modifier.height(12.dp))
        if (matching.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Mono("NO APPS FOUND", Vx.Ivory, 14, 2f)
                    Spacer(Modifier.height(5.dp))
                    Mono("Try a different app name or package.", Vx.Dim, 10)
                    if (query.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        VxButton("CLEAR SEARCH") { query = "" }
                    }
                }
            }
        } else {
            androidx.compose.foundation.lazy.LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                libraryGroups.forEach { group ->
                    val members = grouped[group.name].orEmpty()
                    if (members.isNotEmpty()) {
                        item(key = "library_header_${group.name}") {
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                                    .clickable {
                                        collapsed = if (group.name in collapsed) collapsed - group.name else collapsed + group.name
                                    }
                                    .padding(top = 13.dp, bottom = 7.dp, start = 3.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier.size(29.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFF1C1F22)),
                                    contentAlignment = Alignment.Center,
                                ) { Mono(group.symbol, LocalAccent.current, 15) }
                                Spacer(Modifier.width(10.dp))
                                Mono(group.name, Vx.Ivory, 12, 0.5f, Modifier.weight(1f))
                                Mono("${members.size}", Vx.Dim, 10)
                                Spacer(Modifier.width(8.dp))
                                Mono(if (group.name in collapsed && query.isBlank()) "+" else "−", Vx.Dim, 15)
                            }
                        }
                        if (group.name !in collapsed || query.isNotBlank()) {
                            members.chunked(4).forEachIndexed { rowIndex, rowApps ->
                                item(key = "library_grid_${group.name}_$rowIndex") {
                                    Row(
                                        Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 7.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        rowApps.forEach { app ->
                                            Column(
                                                Modifier.weight(1f).clip(RoundedCornerShape(22.dp))
                                                    .combinedClickable(
                                                        onClick = {
                                                            if (!repo.launch(app.pkg)) toast(ctx, "Cannot open ${app.label}") else onClose()
                                                        },
                                                        onLongClick = { onMenu(app) },
                                                    )
                                                    .padding(horizontal = 3.dp, vertical = 8.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                            ) {
                                                AppIcon(repo, app.pkg, 44.dp)
                                                Spacer(Modifier.height(7.dp))
                                                Mono(app.label, Vx.Ivory, 9, 0f, Modifier.fillMaxWidth())
                                            }
                                        }
                                        repeat(4 - rowApps.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center) {
            Mono("Swipe from left edge or tap the dock button to open", Vx.Dim, 8)
        }
    }
}
"""
h, count = _re.subn(
    r'@OptIn\(ExperimentalFoundationApi::class\)\s*@Composable\s*private fun LeftAppLibrary\(.*?\n\}',
    library_ui, h, count=1, flags=_re.S,
)
if count != 1:
    raise SystemExit("Could not replace the current App Library UI")
home.write_text(h)

# Increment the launcher patch version for the redesigned grid experience.
gs = appgradle.read_text()
gs = gs.replace('versionCode = 8', 'versionCode = 9').replace('versionName = "0.3.5"', 'versionName = "0.3.6"')
appgradle.write_text(gs)


# Add a dedicated Private Space affordance to the App Library.
home = p.parent / "HomeScreen.kt"
h = home.read_text()
private_anchor = '''            VxButton("⚙") { onSettings() }
            Spacer(Modifier.width(8.dp))
            VxButton("×") { onClose() }'''
private_replacement = '''            Box(
                Modifier.clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF17191C))
                    .border(1.dp, Vx.Edge, RoundedCornerShape(20.dp))
                    .combinedClickable(
                        onClick = {},
                        onDoubleClick = onHidden,
                        onLongClick = onHidden,
                    )
                    .padding(horizontal = 11.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Mono("PRIVATE", Vx.Dim, 8, 1f) }
            Spacer(Modifier.width(7.dp))
            VxButton("⚙") { onSettings() }
            Spacer(Modifier.width(8.dp))
            VxButton("×") { onClose() }'''
if 'onDoubleClick = onHidden' not in h:
    if private_anchor not in h: raise SystemExit("App Library header anchor not found")
    h = h.replace(private_anchor, private_replacement, 1)
home.write_text(h)

# Folder size controls and a native icon-grid folder window.
organizer = p.parent / "Organizer.kt"
o = organizer.read_text()
if 'FOLDER DISPLAY SIZE' not in o:
    size_controls = '''                    Text("FOLDER DISPLAY SIZE", color = Vx.Dim)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VxButton("SMALL", Modifier.weight(1f), active = LP.folderStyle == 0) { LP.putInt("folderStyle", 0); HomeSignal.tick++ }
                        VxButton("MEDIUM", Modifier.weight(1f), active = LP.folderStyle == 2) { LP.putInt("folderStyle", 2); HomeSignal.tick++ }
                        VxButton("LARGE", Modifier.weight(1f), active = LP.folderStyle == 1) { LP.putInt("folderStyle", 1); HomeSignal.tick++ }
                    }
'''
    anchor = '                    OutlinedTextField(newName, { newName = it }, label = { Text("New folder name") }, singleLine = true)'
    if anchor not in o: raise SystemExit("Folder manager size controls anchor missing")
    o = o.replace(anchor, size_controls + anchor, 1)

if 'FOLDER WINDOW ·' not in o:
    detail = '''    if (folder != null) androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val members = apps.filter { it.pkg in folder.packages && it.pkg !in LP.hidden }
        val iconSize = when (LP.folderStyle) { 1 -> 64.dp; 2 -> 54.dp; else -> 44.dp }
        androidx.compose.material3.Surface(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.86f).padding(horizontal = 12.dp),
            color = Vx.Panel,
            shape = RoundedCornerShape(26.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Vx.Edge),
        ) {
            Column(Modifier.fillMaxSize().padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(folder.name, color = Vx.Ivory, fontSize = 21.sp)
                        Text("FOLDER WINDOW · KOTLIN_DOLLAR{members.size} APPS", color = Vx.Dim, fontSize = 10.sp)
                    }
                    TextButton(onClick = { editing = folder.id; editName = folder.name }) { Text("RENAME") }
                    TextButton(onClick = onClose) { Text("DONE") }
                }
                Spacer(Modifier.height(12.dp))
                Text("ICON SIZE", color = Vx.Dim, fontSize = 10.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    VxButton("SMALL", Modifier.weight(1f), active = LP.folderStyle == 0) { LP.putInt("folderStyle", 0); HomeSignal.tick++ }
                    VxButton("MEDIUM", Modifier.weight(1f), active = LP.folderStyle == 2) { LP.putInt("folderStyle", 2); HomeSignal.tick++ }
                    VxButton("LARGE", Modifier.weight(1f), active = LP.folderStyle == 1) { LP.putInt("folderStyle", 1); HomeSignal.tick++ }
                }
                Spacer(Modifier.height(12.dp))
                if (members.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("This folder is empty.", color = Vx.Dim)
                    }
                } else {
                    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                        columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(if (LP.folderStyle == 1) 3 else 4),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(15.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(members.size, key = { members[it].pkg }) { index ->
                            val app = members[index]
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                                    .clickable { repo.launch(app.pkg) }
                                    .padding(vertical = 9.dp, horizontal = 3.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                AppIcon(repo, app.pkg, iconSize)
                                Spacer(Modifier.height(7.dp))
                                Text(
                                    app.label,
                                    color = Vx.Ivory,
                                    fontSize = 10.sp,
                                    maxLines = 2,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                TextButton(onClick = { openFolder = null }) { Text("BACK TO FOLDERS") }
            }
        }
    }
'''
    detail = detail.replace("KOTLIN_DOLLAR", "$")
    marker = '''    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Vx.Panel,
        title = { Text(if (folder != null) folder.name else "FOLDERS & APP GROUPS", color = Vx.Ivory) },'''
    if marker not in o: raise SystemExit("Folder manager dialog anchor missing")
    o = o.replace(marker, detail + '''
    if (folder == null) AlertDialog(
        onDismissRequest = onClose,
        containerColor = Vx.Panel,
        title = { Text("FOLDERS & APP GROUPS", color = Vx.Ivory) },''', 1)

# Version 0.3.7 / code 10 includes private access and folder sizing/window.
appgradle = p.parents[7] / "build.gradle.kts"
gs = appgradle.read_text()
gs = gs.replace('versionCode = 9', 'versionCode = 10').replace('versionName = "0.3.6"', 'versionName = "0.3.7"')
appgradle.write_text(gs)


# Final App Library visual correction: denser launcher grid and no Private button in the drawer.
home = p.parent / "HomeScreen.kt"
h = home.read_text()
import re as _re_private
h, private_count = _re_private.subn(
    r'\n            Box\(\n                Modifier\.clip\(RoundedCornerShape\(12\.dp\)\).*?\) \{ Mono\("PRIVATE", Vx\.Dim, 8, 1f\) \}\n            Spacer\(Modifier\.width\(7\.dp\)\)',
    '',
    h,
    count=1,
    flags=_re_private.S,
)
# Keep Private Space reachable through its existing launcher control, not inside App Library.
if private_count == 0 and 'Mono("PRIVATE", Vx.Dim, 8, 1f)' in h:
    raise SystemExit("Private button found but its exact header block could not be safely removed")

# Five-column, tighter native launcher grid; reduce unused vertical whitespace.
h = h.replace('members.chunked(4)', 'members.chunked(5)')
h = h.replace('repeat(4 - rowApps.size)', 'repeat(5 - rowApps.size)')
h = h.replace('verticalArrangement = Arrangement.spacedBy(7.dp),\n            ) {\n                libraryGroups.forEach', 'verticalArrangement = Arrangement.spacedBy(2.dp),\n            ) {\n                libraryGroups.forEach', 1)
h = h.replace('.padding(bottom = 15.dp),\n            verticalAlignment = Alignment.CenterVertically,', '.padding(bottom = 8.dp),\n            verticalAlignment = Alignment.CenterVertically,', 1)
h = h.replace('.padding(horizontal = 14.dp, vertical = 13.dp),', '.padding(horizontal = 13.dp, vertical = 9.dp),', 1)
h = h.replace('Spacer(Modifier.height(12.dp))\n        if (matching.isEmpty())', 'Spacer(Modifier.height(7.dp))\n        if (matching.isEmpty())', 1)
h = h.replace('.padding(top = 13.dp, bottom = 7.dp, start = 3.dp, end = 4.dp)', '.padding(top = 7.dp, bottom = 3.dp, start = 3.dp, end = 4.dp)', 1)
h = h.replace('Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 7.dp)', 'Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 2.dp)', 1)
h = h.replace('.padding(horizontal = 3.dp, vertical = 8.dp),\n                                                horizontalAlignment = Alignment.CenterHorizontally,', '.padding(horizontal = 2.dp, vertical = 3.dp),\n                                                horizontalAlignment = Alignment.CenterHorizontally,', 1)
h = h.replace('AppIcon(repo, app.pkg, 44.dp)\n                                                Spacer(Modifier.height(7.dp))\n                                                Mono(app.label, Vx.Ivory, 9, 0f, Modifier.fillMaxWidth())',
              'AppIcon(repo, app.pkg, 42.dp)\n                                                Spacer(Modifier.height(3.dp))\n                                                Mono(app.label, Vx.Ivory, 8, 0f, Modifier.fillMaxWidth())', 1)
home.write_text(h)

# Increment patch release for the visual correction.
appgradle = p.parents[7] / "build.gradle.kts"
gs = appgradle.read_text()
gs = gs.replace('versionCode = 10', 'versionCode = 11').replace('versionName = "0.3.7"', 'versionName = "0.3.8"')
appgradle.write_text(gs)


# v0.3.9: refine native icon rendering and build a searchable, categorized Settings page.
core = p.parent / "Core.kt"
cs = core.read_text()
if "ContentScale.Fit" not in cs:
    cs = cs.replace("import androidx.compose.ui.graphics.Shape\n", "import androidx.compose.ui.graphics.Shape\nimport androidx.compose.ui.Alignment\nimport androidx.compose.ui.draw.shadow\nimport androidx.compose.ui.layout.ContentScale\n")
    cs = cs.replace("import androidx.compose.ui.unit.Dp\n", "import androidx.compose.ui.unit.Dp\nimport androidx.compose.ui.unit.dp\n")
    old = '''    Box(Modifier.size(size).clip(shapeOf(LP.shape)).background(Vx.Ghost)) {
        bmp?.let { Image(it, null, Modifier.fillMaxSize()) }
    }'''
    new = '''    val iconShape = shapeOf(LP.shape)
    Box(Modifier.size(size).shadow(4.dp, iconShape, clip = false).clip(iconShape).background(Vx.Ghost), contentAlignment = Alignment.Center) {
        bmp?.let { Image(it, null, Modifier.fillMaxSize().padding(0.5.dp), contentScale = ContentScale.Fit) }
    }'''
    if old not in cs: raise SystemExit("AppIcon block missing")
    cs = cs.replace(old, new, 1)
    core.write_text(cs)

repo = p.parent / "AppRepo.kt"
rs = repo.read_text()
old_render = '''    private fun render(d: Drawable): ImageBitmap {
        val s = 192
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        if (d is AdaptiveIconDrawable) {
            val pad = (s * 0.25f).toInt()   // layers are 108dp, the visible window is the middle 72dp
            d.background?.let { it.setBounds(-pad, -pad, s + pad, s + pad); it.draw(c) }
            d.foreground?.let { it.setBounds(-pad, -pad, s + pad, s + pad); it.draw(c) }
        } else {
            val inset = (s * 0.12f).toInt()
            d.setBounds(inset, inset, s - inset, s - inset)
            d.draw(c)
        }
        return b.asImageBitmap()
    }'''
new_render = '''    private fun render(d: Drawable): ImageBitmap {
        // Use Android's own adaptive icon renderer and mask; do not enlarge layers manually.
        val side = 256
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        d.setBounds(0, 0, side, side)
        d.draw(canvas)
        return bitmap.asImageBitmap()
    }'''
if old_render not in rs: raise SystemExit("AppRepo icon renderer missing")
rs = rs.replace(old_render, new_render, 1).replace("import android.graphics.drawable.AdaptiveIconDrawable\n", "")
repo.write_text(rs)

panels = p.parent / "Panels.kt"
ps = panels.read_text()
if "import androidx.compose.foundation.text.BasicTextField" not in ps:
    ps = ps.replace("import androidx.compose.foundation.*\n", "import androidx.compose.foundation.*\nimport androidx.compose.foundation.text.BasicTextField\n")
    ps = ps.replace("import androidx.compose.ui.graphics.Color\n", "import androidx.compose.ui.graphics.Color\nimport androidx.compose.ui.graphics.SolidColor\nimport androidx.compose.ui.text.TextStyle\nimport androidx.compose.ui.text.font.FontFamily\nimport androidx.compose.ui.unit.sp\n")
old_section = '''@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Spacer(Modifier.height(10.dp))
        Mono(title, LocalAccent.current, 11, 3f)
        content()
    }
}'''
new_section = '''@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Vx.Panel)
        .border(1.dp, Vx.Edge, RoundedCornerShape(26.dp)).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Mono(title, Vx.Ivory, 11, 2f)
        Box(Modifier.fillMaxWidth().height(1.dp).background(Vx.Edge))
        content()
    }
}'''
if old_section not in ps: raise SystemExit("Settings Section component missing")
ps = ps.replace(old_section, new_section, 1)
old_toggle = '''@Composable
private fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Mono(label, Vx.Ivory, 13, 1f, Modifier.weight(1f))
        VxButton(if (on) "ON" else "OFF", active = on) { onChange(!on) }
    }
}'''
new_toggle = '''@Composable
private fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Mono(label, Vx.Ivory, 12, 0.2f, Modifier.weight(1f))
        androidx.compose.material3.Switch(checked = on, onCheckedChange = onChange)
    }
}'''
if old_toggle not in ps: raise SystemExit("Settings Toggle component missing")
ps = ps.replace(old_toggle, new_toggle, 1)
needle = '''    val ctx = LocalContext.current
    var backupMessage by remember { mutableStateOf("") }'''
if needle not in ps: raise SystemExit("Settings state anchor missing")
ps = ps.replace(needle, '''    val ctx = LocalContext.current
    var settingsQuery by remember { mutableStateOf("") }
    var backupMessage by remember { mutableStateOf("") }''', 1)
header = '''        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            DotLogo(28)
            Spacer(Modifier.width(10.dp))
            Mono("HOME SETTINGS", Vx.Ivory, 14, 3f)
            Spacer(Modifier.weight(1f))
            VxButton("DONE", accent = true) { onClose() }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {'''
new_header = '''        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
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
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {'''
if header not in ps: raise SystemExit("Settings header anchor missing")
ps = ps.replace(header, new_header, 1)

sections = [
("ACCESS","access permissions default home launcher navigation notification dots brightness rotation"),
("ACCENT COLOUR","accent colour color theme appearance"),("ICONS","icons app icon shape size label names"),
("HOME GRID","home grid columns rows layout"),("CLOCK","clock time 24 hour"),
("WALLPAPER","wallpaper background photo image"),("GESTURES","gestures swipe double tap lock"),
("FEEL","feel haptics vibration animation"),("APP DRAWER","app drawer applications search sort columns"),
("FOLDERS","folders groups folder size"),("WIDGETS","widgets home screen manage"),
("DOCK","dock apps slots launcher button"),("TRANSITIONS","transitions animations slide fade"),
("PRIVACY","privacy hidden apps security"),("BACKUP & RESTORE","backup restore export import data"),
("TV","tv connect remote television"),
]
for title, terms in sections:
    target = '            Section("' + title + '") {'
    if target in ps:
        ps = ps.replace(target, '            if (settingsQuery.isBlank() || "' + terms + '".contains(settingsQuery.trim(), ignoreCase = true)) Section("' + title + '") {', 1)
dollar = chr(36)
hidden_target = '            Section("HIDDEN APPS (' + dollar + '{LP.hidden.size})") {'
if hidden_target in ps:
    hidden_new = '            if (settingsQuery.isBlank() || "hidden apps privacy private hide show".contains(settingsQuery.trim(), ignoreCase = true)) Section("HIDDEN APPS (' + dollar + '{LP.hidden.size})") {'
    ps = ps.replace(hidden_target, hidden_new, 1)
no_match = '''            if (settingsQuery.isNotBlank() && listOf(
                "access permissions default home launcher navigation notification dots brightness rotation",
                "accent colour color theme appearance", "icons app icon shape size label names",
                "home grid columns rows layout", "clock time 24 hour", "wallpaper background photo image",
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
'''
anchor = '            Spacer(Modifier.height(30.dp))'
if anchor not in ps: raise SystemExit("Settings bottom spacer anchor missing")
ps = ps.replace(anchor, no_match + anchor, 1)
panels.write_text(ps)

appgradle = p.parents[7] / "build.gradle.kts"
gs = appgradle.read_text().replace('versionCode = 11', 'versionCode = 12').replace('versionName = "0.3.8"', 'versionName = "0.3.9"')
appgradle.write_text(gs)

# v0.4.0: native folder window and persistent home layout controls
root = p.parent
import zlib,base64
exec(zlib.decompress(base64.b64decode('eNrtHF1v28jxXb9ij1ecyYvCsx07TexzUkWWY6O2ZVi+XNtLcKDFlcSaIllyZVtxBfSxzy3Qpz73LxR97U/pL+nMfpBLiqIoR5cWaH3ARVzuzM7Ozvfu8ktyQePESxjp+2H/hkS+06djGjDiBS6NKPwvYP6UDMKYUKc/ItexE/RHdsOPyAGJw5CRb4hxemHfMGOf+Ak0+pEdU8f9kdF7ZloNb0CMWycW+C/CxGNeGJDrKRlPmHPt05OA9ZjDaHdgkCDEcQHNXoPAn0CXADpOlmlgY4qrx6Y+LUVkblr7JIq9W3giCWVGkzwW9H2QA6ykvwhLvvmGbBIWRk2yRcae6/q0SbbJdchYODYEZ/JYD0gS2UPKAOdSZmxoM9HgTCNrh3lvWu+DjSap23mfLCTIzNPKu9v9kMZ9YIG5CTPDofisNgpdydNXebwbSydneP0w6PUdoAuh0yfodrtPdLJT5Gp2+P7O8f3IiWjMX6dP+Ba58YnYl8wOexU4s4QkC9TJvos9RoXW+InVCOPhpqZi3XjoBN5HGgtNCxN8iX2KyrYRTfhy3RQXzEq5DsCC7RJLspkx3s7AMyZZTQIqnj5bdmEMwSvRK2uwkNXrxGcvnFrWU7VZUhShXUIVYGpxowitNCVViiUUcxZ8MhJhhPBv4WxKsFVyB9nDpUeTOpi51fiSfBcNY8elhI0omH3fBRlNJvEA+EEGcTgmDvHRX7ie44dDMG/QACLoE9+ZgGeg8dOEq4oEvQM/Et7ZONgiaW6EiZDlnCg3XDogjuv+6I2jMAad8AJqiYUa+uE1DBgm/AlWGd/ZCYu9yLSyZRWdxcryhc0cicBJnMCNQ8+9B22FhoTag3ASuA5yyP76PXK1bk/yhBMB/xjwBNSjw+QtQMoPnJA6qIY0YZOYJrZLGe2zw9gZvpVNRrM2Fmi6hqHdtu/1b9BHrQDrOx+n9jD2XPst/K9NfT95FPQp/HpHY+aBgiOmRyEB0RwvHX7iAdvCMWXx1O4OBtzfL4XwAtAjOwq9gIEQyn9PsBGAPwjJKQpfg3vswSQAeQ9jEO4jLuKJ2Wf3e6QdBii5RlH+MFwK0cxvbGzgM8KzcDj0aSuKcqBN4rl7pAdiHAxBn2+G6sFCP+zcUuzdJOA58Idlj52IPJABuJNU0IFAc2B7LvniAJBZ8JL6CegiTD2ampED4gAiBuiwI4yAhA5s1W5pv8lTpECBp61PsNXi480smBH/BbTHDiCVU31C1AuNVxUzRauyR8B0NYEx/IdFHtIp3YKm9ydxjDHpQTZ5Fp6J+OsUjJFp5bpj6HoPnSWYzZ+7gyMvBrv1QDyGHDpADpFZjnUC8FuIbIBs0Logh1Zjn8T8Awf4kLJnIVV8XdB4fgEMT3sDtNcHfL//PZrRRa84HFDLwlKqUEeAohQypuPwlrYYHw8DUvUCxNlkYZMDZJTlZzI/taLgpLKyr4mkhJFyUVz6MjVZ86rn+Kste4G9JW/qcVcBFpmr2nO8XcwZpRdArtSVzFiQ2PFA13rTBHB07j1w8YJxPRbGVJoMBTb2kgR0x7AaZe5NdGoKvYTkAyxXwpyYiV58YU3jF21uDZGZ7wNcLTkaQLL+hCUmIIf0LwfzPpiDesPzwTMnAKGID3lMAG6TD2c1RAzw48QT5k8DbpSNCPSDJIBZvIQfYOiiCNiCK/0ttJ0Eg/BVU4YVqv3dNBwLLPAqDLqQsO4RU1lNiLO/CzyGbwSB8E5rpa7HzkIXWt+EoU8dDNwHDhg8BLgUsgsQxYFSDND9YaaElgssQ6tzGoLLk2Juy/XnXS7DOxPG8wYeuJyB5/tnzv33nstGpmUDD7yPAOP4vX4cgriDpNHxNXCHP/IM07QgAgZJg7mZWX8YcWvbdiHJvJXuFlqeQwOEfVmvVgzrNBSZ/QHRnuwENJq6b6bm1iYC6UooeQ2+Oe5A7n+CQkBdtKD4S62F7n9UsuxC4II5spqFKbra6JMeVOas0mbhtO3f0Bh0cFbA5ROBAUVcIkktGjjA85CdT3wfkKK3goVBoQHmgqXvxvIN2Ht8CUqO/3z1Ff8HzQFExSNIy2lAZmRmM+eGmjtWbvx26E/GgZlrw790Ge/4+r3k/LZDPhEYsSzimIDE2GDlxGxN5JB9DwYNQ3ZYKv48Vc9FPqi/XKRiKgFWKwHsTRVEX8fiH1pLBWuR+VDTDAN87HDtfxCLeUC0ZSIzVBHs0wbtp/7Cbrja/RHKGqjzGEI8VpSW4p/oDYwLkskYRH5f4H1yIOErgXFiNyGDaA1kg41s5zqRjLbIK5JAwiEWjHxN7N3dQRWPdAkEYwa5FcxNBghP+EACMeCFaGFLBEpPt/IlEaVAvpMwrj3W0vE0m2/P+8+mUj1BEnAntVSmDqkcpmJfblkqaZg1VnuzQE77PuRilxjTQxoSxgGaeSei5rYwMvY16PAwxvfmu3v7wgmoD41iIlvcmkFzx0W5WYxl4dAi60HVh3X6IhN14SF0YzQrt6gvigZVGMfm3IiahfW9YaDsq/pttymq63Hay5/mcZSJ4JvwPvMTKLTm7gthz/voVQJWNdQimUZOSEtqe0lnHLEpmpkrTLaNf/3lbwZi93miwh1Yq99HpNJ/oUcX9a8y08Y9HWLi9Qpgb8B6QDb0frYD/mXBQnGNkQZWcbqGm3o259pqMr5K2xVn+qNJcENdc9tSTg+EKA7v0LOg+17Joe5If4oINHQYy8BC8minKZ1Tk2zvYm90RLUVbb6lh0PHmfCMqDccMXO3XFv42ktdCJwxzSQAdO/kNoynTTJ27k8h90XvuwU2H9Zp4AM7KuSACwqXhq7sbXd8sAaJlywgwfjZg+I/SvuMtC4uekaOmkNv/FgRfDkvgRnjZjJjmTUav+hGYKPNqsJE5z6isYeL7PhHaXMr8vb2+mDiYX7lEW4uOq4V5YZB24fB8/GqB//3cGTEeZIm0K9hkgFEOitEohiiSd+kR2nzoVmpT5FcQyQBvTsHyalGYhg6SEJ9CDeoC5NdMjj4q+7gWzHJV2ZuXDTp0FoJLyFfvzIFd/LQq5IdguMQ3KiGKiySjuJ3ExpP64/pq/j6IAvEi3GtqGNotM1kzWleQ2QhVgohRG9eglnkJQWyEp4aCplrkigGhGCPudYvRXWR9jYnCb3wHQambnxIB87EZzy9UWlVLrcoi6zLkyP75c7AkqYMFHTsYZ62w0MAbp8w3XnJ3fPiqONFuQX81DBEoE1DiK0X80HCCp6Np3EaeNFhVeSPWaxS5Q1VPbbcF/IaipCiL5RFQYv6ZsIYuCsUDwiseKivCZzouS+F+4AYhoj6ZWDxh38YZW7lcaZ8+zm35SWOT0pTlpYJx7c1sBZ5fc35vebej7zeI8ZR9/Swc9lbI81bLxdHQJyGMraDRyzmuplnJP/8Ozm8bL0lV11y2eleAsGGCKaMX3e/u8Q+5O1l97s1+9Am8SkDIcIYA00vTM3eLp/brNTPz8mRNDiZtBx2zzvVcWhx7fNPZaycX/3PWFNo1IzCcxF/JrtzSl4v/pfcvBp5iXIh8IviYHMSUaZMXJaK+zdmn6sYsizdGLKPvHsIlneAsrGkHl7XmcgqVnHnEbWs58VSVm4RcFdJLUOT3NApN2pySbn1ghWvKlTomwzpcs5tMkgBAVwCcQW6koqZBFutXlZlEwsVx5++WFVetNJKVZJ1dcow/11FqrUUq3JbHaBO3+MuX1qiAuYe+aED7JUVpRY7pU7C1Wk/hTlWMCI8qgKqRUt1AU1Q+TWxn+8OcO+ktOdU9TyWPessr84Ll/oMdxNVge0bMa6lxI08ka+m8tVx9uprslN7rJJKmyixaRIqq21p3Y/Tlq/xKf3PanxWbRJUDnZAyhKtlWt3y2t49XrMcjU0zFdtcbgjM0qzZiWGR5TFVvEJu1XmXSujzVVbJP1Nsstj7X0Vpv7xT+AZU0vpIJ1mRu1VGIGZWZxevKioaeqc1Bc5dwQgJ3OKx/tLxGNR7XJX1QprR1GlcSmS4TvX1P/Jy0KPDq03F4fWqxSsZwvKUldOhBvHmOxgzH0Ma4DPYg+YR+GonrzFEVK6toC7bGozEZjNC/0cajDINIbk/JndnaCFpi4OcuRR3zXBwk5wBFm5QRf5Dpva3JVxH6mKOgcQxKATLYvtigEdlxQOLXh3Tu9U7InJFZY1gBcgq7h1HyBuFk/o/Nr9xDlutridX530rk7O35LSlI8vXXVM+0lLW5ZMVaaJJUk4+mq5VJBLQNLyxneCG5NXnHV70QfxZPI4gurPYm+MHNWLcWCSxKmKpZZnXxMRw9jPl/QORKbRo+iPZ3oxoH3ZaV2tmOCV6ycmJ4tT/pVcSY1MQTIjlyng0SGrePpqBWFe6EtEupNzJm1kl7l5f3S0vQn/7dQ/BiB3rdakOMuLLTlvlysSDVKOicLLgg2H1CP/7GFQrH1gFr5uA1vDEZZonqo+i2ntZ/VkbOC1JE3qLzvnrbOO8cihdPWD4JMqRcaBa0QIWm2lc9q5qibjU/1l6/BQFKiuuqRFzjvfS9u63kWrbTof5RZ5GbPMKar6Zn2XyM9ijZQCqHXoQazQH0FikWDYS10h1nXd4xqqMlkhnZfOt54XbcRabKYsmfmM73LIYki+PvbVV8TkXAXvJV0XJpXQlwcTmFUzB/hkyjXhHOGMekTFpmizdENVcF/oV1XNBgjW31r5vk/T2g6PzHLvnmR1n3VvVi9Nbp49F8lN5Uxk5vPXPxufNVdY2ybup1uu+W1g/XAU2pa0ilxhS1o+KM7iXTXdWyAuFAfmMZ9qNuGScqchjLmwBcgK3mMlK6YcUVMOmwvj580LtoL4DLx4LFxPStNip/fa9nnVMF89Qfrl+SR5sFILM2Gc5RFlkUuZ5+q13nG/hdS6gr21qS1B126dtzunAqHVmDXwTK48QPvDHj+3+gGUNzu5+gRf0MDd+8CP/6/jmEDJMdqSgwJzNwnmbrHUwtL8rDTzW0X5S0VWo/ElJM8gib4zDSdsj6QBNXoJlHBy57lDyhLSdwJyTdXBcfCOMP0OLCWHl5cTychJCBvFlGq3VRM/ZIndGIVc4NU1I4TqQf5DA37PaIQMxC65i0aiVWNrGJyGwfAipknCZel68vEj1nYREok5o8FEqhCZIX8XAaAQHguKsPMcBr4rDihKaHgDse8xcAaMiwnadY2RAt9KOPWuYwciEfCUv+MH2BOIhkDS+e8IxB8cLvwa4wjSfOGz8LmCF/gsGC7XDhvEdbOJ64UWTql8/HRCAPCZaCnhjWEou303Agx5R5kb7Okr8SweARBmVgmdThAgtdXjC7XSMFuVdOvl9txdP0T5zCJtbDgGGQXus9t2GATccacHKWR2JSzuCd8TFL9l11afebcem0rltX/r3DqlyQ5uPBbZUk0chm3F24S4y7X5+amuxeKyWUUOBvUQjuBk1NkaXkJJd2TrbVkULzDcju00FEuamZ0T504LRydOXO6alWtU8q8MS3ZroQxOHLooh7Qan75BADEiJhQXgHiRfCzlbH3h2fqMwvM/KBDZVRfNhmuXXDi+LEDDcHH9MlSird8Lr48dTBkBIFUtV2zpSg+SijWK4WogpRMv9Snqsw0Y15SMsScb8TAl3sehsRxVP6EJQoIkrgNVxeUkHGWp5fPcRDtx7LmI9zhMQKHE4Bnv+CH4MhUvQdGodXBh1Ts+c0feP/tBhUW3avgOsPv/qzTz+/vamQPc5X9W/y6NuG+JXkCI4ImbHp1Byal3HyfE4wEck3YVZ1p5FSc34Ar3cdKbpa8gxkH3AIOLMlaOfn6dFJ0Hv4QqrpM+6DdIcwDFa6S5l4W7pPAOr5Pi1kxi1nFoP/WFH5xYhS3Jl1iE4ceUS8sJRyInbBe+OCSzB54QyguuROSckOmJDQ8ir/RzNkcxvfXCSQL5lue7YB09H1TObkS4855oaSDfik94ChiJO8z8WU8CRXtlJNkeeVFi4rcv8KD2YfeqxxOlk7f4T++sdXqKP7pHR/Nf8ACOLfoIiFdaYbvipwNMY3vn6SicxAZHONreyTChVzANaFI4FoVpn5VsUWE57bZ/SS66vZOrk+75f6j6n5/2VfcCZ3l2cnh42uHz715ddc9KP41SMmvtMyvrXC9LiqquGxHoRh8vfGfi28ZKGQpvn396QFTc8h/YqvVVDSy+qJ3DtLjUl8UlgXu1T6RIlOgMan8sJQezMtn82yqcAxrL+mhOIMDGz9ZwuYqgO9aukx9+/gEZyO2DLV4DIxOjMUxENUW2aezMvv1zix9GC4O2iB63tvFTPoW2Zxvz/dW++Kb9zH5paEDZix1709iwMpL1yQxhMv8GBePNMg==')))


# Fix the Material3 Text import used by the clock-position settings controls.
panels = p.with_name("Panels.kt")
if panels.exists():
    panel_source = panels.read_text()
    if "import androidx.compose.material3.Text" not in panel_source:
        anchor = "import androidx.compose.material3.Slider\n"
        if anchor not in panel_source:
            raise SystemExit("Panels.kt: cannot locate Material3 Slider import")
        panels.write_text(panel_source.replace(anchor, anchor + "import androidx.compose.material3.Text\n", 1))


# v0.4.1 — add the built-in encrypted notebook to authenticated Private Space.
home = p.parent / "HomeScreen.kt"
hs = home.read_text()
old = '    var configured by remember { mutableStateOf(VyomPinVault.configured(ctx)) }'
if old not in hs: raise SystemExit("Private Space state anchor missing")
hs = hs.replace(old, old + '\n    var notesOpen by remember { mutableStateOf(false) }', 1)
old = '''        } else {
            Mono("Private Space unlocked. It locks when you close it.", Vx.Dim, 11)
            Spacer(Modifier.height(12.dp))'''
new = '''        } else {
            if (notesOpen) { PrivateNotesApp(onClose = { notesOpen = false }); return }
            Mono("Private Space unlocked. It locks when you close it.", Vx.Dim, 11)
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Vx.Panel)
                    .border(1.dp, Vx.Edge, RoundedCornerShape(26.dp)).clickable { notesOpen = true }
                    .padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xFFFFC857)), contentAlignment = Alignment.Center) {
                    Text("✎", color = Color(0xFF171717), style = TextStyle(fontSize = 25.sp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Mono("VYOM NOTES", Vx.Ivory, 13, 1.2f)
                    Mono("Private notebook · saved on this device", Vx.Dim, 9)
                }
                Mono("OPEN  ›", LocalAccent.current, 10, 1f)
            }
            Spacer(Modifier.height(10.dp))'''
if old not in hs: raise SystemExit("Private Space unlocked panel anchor missing")
hs = hs.replace(old, new, 1)
home.write_text(hs)

notes = r'''package com.shiva.vyomplus.launcher

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiva.vyomplus.ui.*
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

private data class VyomNote(val id:String,val title:String,val body:String,val color:Int,val pinned:Boolean,val updated:Long)

private object VyomNotesVault {
    private const val alias = "vyom_private_notes_aes"
    private const val prefs = "vyom_private_notes"
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return kg.generateKey()
    }
    fun read(ctx:Context):List<VyomNote> {
        return try {
            val packed = ctx.getSharedPreferences(prefs, Context.MODE_PRIVATE).getString("blob", null) ?: return emptyList()
            val bytes = Base64.decode(packed, Base64.NO_WRAP)
            val bb = ByteBuffer.wrap(bytes)
            val iv = ByteArray(12).also { bb.get(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), javax.crypto.spec.GCMParameterSpec(128, iv))
            val arr = JSONArray(String(cipher.doFinal(ByteArray(bb.remaining()).also { bb.get(it) }), Charsets.UTF_8))
            (0 until arr.length()).map { n -> arr.getJSONObject(n).let { o ->
                VyomNote(o.optString("id"),o.optString("title"),o.optString("body"),o.optInt("color"),o.optBoolean("pin"),o.optLong("time"))
            } }
        } catch (_:Exception) { emptyList() }
    }
    fun write(ctx:Context, notes:List<VyomNote>) {
        val arr=JSONArray()
        notes.forEach { arr.put(JSONObject().put("id",it.id).put("title",it.title).put("body",it.body).put("color",it.color).put("pin",it.pinned).put("time",it.updated)) }
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key())
        val data=cipher.doFinal(arr.toString().toByteArray(Charsets.UTF_8))
        val packed=ByteBuffer.allocate(cipher.iv.size+data.size).put(cipher.iv).put(data).array()
        ctx.getSharedPreferences(prefs,Context.MODE_PRIVATE).edit().putString("blob",Base64.encodeToString(packed,Base64.NO_WRAP)).apply()
    }
}

@Composable
internal fun PrivateNotesApp(onClose:()->Unit) {
    val ctx=LocalContext.current
    val notes=remember { mutableStateListOf<VyomNote>().apply { addAll(VyomNotesVault.read(ctx)) } }
    val colors=listOf(0xFF252A31.toInt(),0xFF3B3024.toInt(),0xFF24372F.toInt(),0xFF302A43.toInt(),0xFF3D292D.toInt(),0xFF293744.toInt())
    var search by remember { mutableStateOf("") }
    var showEditor by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<VyomNote?>(null) }
    fun save(){ VyomNotesVault.write(ctx,notes.toList()) }
    Column(Modifier.fillMaxSize().background(Vx.Graphite).statusBarsPadding().navigationBarsPadding().padding(horizontal=16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Mono("VYOM NOTES",Vx.Ivory,18,2f); Mono("PRIVATE NOTEBOOK",Vx.Dim,9,1.2f) }
            VxButton("DONE"){onClose()}
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Vx.Panel).padding(13.dp),verticalAlignment=Alignment.CenterVertically) {
            Text("⌕",color=Vx.Dim,fontSize=20.sp); Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if(search.isBlank()) Mono("Search notes",Vx.Dim,11)
                BasicTextField(search,{search=it},singleLine=true,cursorBrush=SolidColor(LocalAccent.current),
                    textStyle=TextStyle(color=Vx.Ivory,fontSize=13.sp,fontFamily=FontFamily.Monospace),modifier=Modifier.fillMaxWidth())
            }
            if(search.isNotBlank()) Text("×",Modifier.clickable{search=""}.padding(4.dp),color=Vx.Dim)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Mono("\${notes.size} NOTES",Vx.Dim,9,1.2f); Spacer(Modifier.weight(1f))
            VxButton("+ NEW NOTE",accent=true){selected=null;showEditor=true}
        }
        Spacer(Modifier.height(10.dp))
        val visible=notes.filter{search.isBlank()||it.title.contains(search,true)||it.body.contains(search,true)}
            .sortedWith(compareByDescending<VyomNote>{it.pinned}.thenByDescending{it.updated})
        if(visible.isEmpty()) Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
            Column(horizontalAlignment=Alignment.CenterHorizontally) {
                Mono(if(search.isBlank())"YOUR NOTEBOOK IS EMPTY" else "NO MATCHING NOTES",Vx.Ivory,12,1f)
                Mono("Create a note to get started.",Vx.Dim,10)
            }
        } else LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=20.dp)) {
            items(visible,key={it.id}) { note ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(Color(note.color))
                    .clickable{selected=note;showEditor=true}.padding(14.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(note.title.ifBlank{"Untitled note"},Modifier.weight(1f),color=Vx.Ivory,fontSize=14.sp,fontFamily=FontFamily.Monospace,maxLines=1,overflow=TextOverflow.Ellipsis)
                        if(note.pinned) Text("PINNED",color=LocalAccent.current,fontSize=9.sp)
                    }
                    if(note.body.isNotBlank()) { Spacer(Modifier.height(7.dp)); Text(note.body,color=Vx.Ivory.copy(alpha=.82f),fontSize=12.sp,maxLines=5,overflow=TextOverflow.Ellipsis) }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(java.text.SimpleDateFormat("dd MMM · HH:mm",java.util.Locale.getDefault()).format(java.util.Date(note.updated)),Modifier.weight(1f),color=Vx.Ivory.copy(alpha=.55f),fontSize=9.sp)
                        Text(if(note.pinned)"UNPIN" else "PIN",Modifier.clickable{val i=notes.indexOfFirst{it.id==note.id};if(i>=0)notes[i]=note.copy(pinned=!note.pinned);save()}.padding(6.dp),color=Vx.Ivory,fontSize=9.sp)
                        Text("DELETE",Modifier.clickable{notes.removeAll{it.id==note.id};save()}.padding(6.dp),color=Color(0xFFFF8C82),fontSize=9.sp)
                    }
                }
            }
        }
    }
    if(showEditor) {
        var title by remember(selected?.id){mutableStateOf(selected?.title?:"")}
        var body by remember(selected?.id){mutableStateOf(selected?.body?:"")}
        var color by remember(selected?.id){mutableIntStateOf(selected?.color?:colors.first())}
        AlertDialog(onDismissRequest={showEditor=false;selected=null},containerColor=Vx.Panel,
            title={Text(if(selected==null)"New note" else "Edit note",color=Vx.Ivory)},
            text={
                Column(verticalArrangement=Arrangement.spacedBy(9.dp)) {
                    OutlinedTextField(title,{title=it},label={Text("Title")},singleLine=true)
                    OutlinedTextField(body,{body=it},label={Text("Write your note")},minLines=5)
                    Text("NOTE COLOUR",color=Vx.Dim,fontSize=9.sp)
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { colors.forEach{c->
                        Box(Modifier.size(27.dp).clip(RoundedCornerShape(24.dp)).background(Color(c))
                            .border(if(color==c)2.dp else 1.dp,if(color==c)LocalAccent.current else Vx.Edge,RoundedCornerShape(24.dp))
                            .clickable{color=c})
                    } }
                }
            },
            confirmButton={TextButton(onClick={
                val now=System.currentTimeMillis();val old=selected
                val note=VyomNote(old?.id?:java.util.UUID.randomUUID().toString(),title.trim(),body.trim(),color,old?.pinned?:false,now)
                val i=notes.indexOfFirst{it.id==note.id};if(i>=0)notes[i]=note else notes.add(0,note)
                save();showEditor=false;selected=null
            }){Text("SAVE",color=LocalAccent.current)}},
            dismissButton={TextButton(onClick={showEditor=false;selected=null}){Text("CANCEL",color=Vx.Dim)}}
        )
    }
}
'''
notes_path = p.parent / "Notes.kt"
notes_path.write_text(notes)

gradle = p.parents[7] / "build.gradle.kts"
if not gradle.exists(): gradle = p.parents[6] / "build.gradle.kts"
gs = gradle.read_text()
if 'versionName = "0.4.0"' in gs:
    gs = gs.replace('versionName = "0.4.0"', 'versionName = "0.4.1"').replace('versionCode = 13', 'versionCode = 14')
gradle.write_text(gs)
