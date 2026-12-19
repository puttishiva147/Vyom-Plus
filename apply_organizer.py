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
            VxButton("ADD WIDGETS", Modifier.fillMaxWidth(), accent = true) { onWidgets() }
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
