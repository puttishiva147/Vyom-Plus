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
    "            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {",
    """            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                BranchBar(
                    onFolders = { openFolderId = null; folderManager = true },
                    onManageBranches = { branchManager = true },
                )""",
    "branch bar",
)

once(
    "                            AppGridPage(vm.repo, slice, onMenu = { menu = it })",
    """                            Column(Modifier.fillMaxSize()) {
                                if (page == 1 && folders.isNotEmpty()) {
                                    FolderShortcuts(folders, onOpen = { openFolderId = it; folderManager = true }, onManage = { openFolderId = null; folderManager = true })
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
o = o.replace("import androidx.compose.ui.Alignment\\n", "import androidx.compose.ui.Alignment\\nimport androidx.compose.ui.draw.clip\\n")
o = o.replace('            .putInt(k("clockFace"), LP.clockFace).putInt(k("wallpaper"), LP.wallpaper)\\n            .putString(k("customWallpaper"), LP.customWallpaper)\\n', '            .putInt(k("wallpaper"), LP.wallpaper)\\n')
o = o.replace('        LP.putInt("clockFace", p.getInt(k("clockFace"), LP.clockFace))\\n', '')
o = o.replace('        LP.putString("customWallpaper", p.getString(k("customWallpaper"), LP.customWallpaper) ?: "")\\n', '')
organizer.write_text(o)

# Repair organizer settings to match the current LP API and add launcher motion feedback.
org = p.parent / "Organizer.kt"
s = org.read_text()
s = s.replace('            .putInt(k("clockFace"), LP.clockFace).putInt(k("wallpaper"), LP.wallpaper)\\n', '            .putInt(k("wallpaper"), LP.wallpaper)\\n')
s = s.replace('            .putString(k("customWallpaper"), LP.customWallpaper)\\n', '')
s = s.replace('        LP.putInt("clockFace", p.getInt(k("clockFace"), LP.clockFace))\\n', '')
s = s.replace('        LP.putString("customWallpaper", p.getString(k("customWallpaper"), LP.customWallpaper) ?: "")\\n', '')
if "import androidx.compose.ui.draw.clip" not in s:
    s = s.replace("import androidx.compose.ui.Alignment\\n", "import androidx.compose.ui.Alignment\\nimport androidx.compose.ui.draw.clip\\n")
org.write_text(s)

home = p.parent / "HomeScreen.kt"
h = home.read_text()
if "import androidx.compose.animation.core.animateFloatAsState" not in h:
    h = h.replace("import androidx.compose.animation.AnimatedVisibility\\n", "import androidx.compose.animation.AnimatedVisibility\\nimport androidx.compose.animation.core.animateFloatAsState\\nimport androidx.compose.animation.core.spring\\nimport androidx.compose.animation.core.animateContentSize\\n")
# Haptic feedback on opening the drawer/settings and branch changes; existing LP.haptics toggle is respected.
h = h.replace('onDrawer = { focusSearch = false; drawer = true }', 'onDrawer = { buzz(); focusSearch = false; drawer = true }')
h = h.replace('onLongPress = { buzz(); settings = true }', 'onLongPress = { buzz(); settings = true }')
# Animated icon press response with spring scale, keeping touch target independent from visual size.
needle = '    val count = NotifCounts.counts.collectAsState().value[app.pkg] ?: 0\\n'
if needle in h and "var pressed by remember(app.pkg)" not in h:
    h = h.replace(needle, needle + '    var pressed by remember(app.pkg) { mutableStateOf(false) }\\n    val pressScale by animateFloatAsState(if (pressed) 0.92f else 1f, spring(stiffness = 650f), label = "app-icon-press")\\n')
    h = h.replace('.combinedClickable(onClick = { if (!repo.launch(app.pkg)) toast(ctx, "Cannot open ${app.label}") }, onLongClick = { buzz(); onMenu(app) })', '.combinedClickable(onClick = { buzz(); pressed = true; if (!repo.launch(app.pkg)) toast(ctx, "Cannot open ${app.label}"); pressed = false }, onLongClick = { buzz(); onMenu(app) }).animateContentSize()')
    h = h.replace('            AppIcon(repo, app.pkg, (54 * LP.iconScale / 100f).dp)', '            Box(Modifier.graphicsLayer { scaleX = pressScale; scaleY = pressScale }) { AppIcon(repo, app.pkg, (54 * LP.iconScale / 100f).dp) }')
home.write_text(h)

# Dedicated drawer destinations, protected hidden-app view, and real Android app intents.
home = p.parent / "HomeScreen.kt"
h = home.read_text()
h = h.replace("import android.appwidget.AppWidgetProviderInfo\\n", "import android.appwidget.AppWidgetProviderInfo\\nimport android.provider.CalendarContract\\nimport android.provider.AlarmClock\\n")
h = h.replace("import androidx.compose.ui.platform.LocalContext\\n", "import androidx.compose.ui.platform.LocalContext\\nimport androidx.compose.material3.AlertDialog\\nimport androidx.compose.material3.Text\\nimport androidx.compose.material3.TextButton\\n")
# Add dedicated destination state and back handling.
h = h.replace('    var settings by remember { mutableStateOf(false) }', '    var settings by remember { mutableStateOf(false) }\\n    var hiddenScreen by remember { mutableStateOf(false) }\\n    var hiddenUnlocked by remember { mutableStateOf(false) }')
h = h.replace('BackHandler(enabled = drawer || qs || settings || picker || menu != null)', 'BackHandler(enabled = drawer || qs || settings || picker || menu != null || hiddenScreen)')
h = h.replace('            settings -> settings = false', '            hiddenScreen -> { hiddenScreen = false; hiddenUnlocked = false }\\n            settings -> settings = false')
h = h.replace('            if (settings) SettingsScreen(vm.repo, apps, onClose = { settings = false })', '            if (settings) SettingsScreen(vm.repo, apps, onClose = { settings = false })\\n            if (hiddenScreen) HiddenAppsScreen(apps, unlocked = hiddenUnlocked, onUnlock = { hiddenUnlocked = true }, onClose = { hiddenScreen = false; hiddenUnlocked = false })')
# Drawer adds explicit settings/privacy destination and native app shortcuts.
h = h.replace('Drawer(vm.repo, apps, focusSearch, onClose = { drawer = false }, onMenu = { menu = it })', 'Drawer(vm.repo, apps, focusSearch, onClose = { drawer = false }, onMenu = { menu = it }, onSettings = { drawer = false; settings = true }, onHidden = { drawer = false; hiddenScreen = true; hiddenUnlocked = false })')
h = h.replace('private fun Drawer(repo: AppRepo, apps: List<AppInfo>, focusSearch: Boolean, onClose: () -> Unit, onMenu: (AppInfo) -> Unit)', 'private fun Drawer(repo: AppRepo, apps: List<AppInfo>, focusSearch: Boolean, onClose: () -> Unit, onMenu: (AppInfo) -> Unit, onSettings: () -> Unit, onHidden: () -> Unit)')
needle = '        LazyVerticalGrid(GridCells.Fixed(LP.cols), Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {'
insert = '''        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            com.shiva.vyomplus.ui.VxButton("VYOM+ SETTINGS", Modifier.weight(1f), accent = true) { onSettings() }
            com.shiva.vyomplus.ui.VxButton("HIDDEN APPS", Modifier.weight(1f)) { onHidden() }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            com.shiva.vyomplus.ui.VxButton("BROWSER", Modifier.weight(1f)) { open(ctx, Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com"))); onClose() }
            com.shiva.vyomplus.ui.VxButton("CALENDAR", Modifier.weight(1f)) { open(ctx, Intent(Intent.ACTION_VIEW).setData(CalendarContract.CONTENT_URI)); onClose() }
            com.shiva.vyomplus.ui.VxButton("CLOCK", Modifier.weight(1f)) { open(ctx, Intent(AlarmClock.ACTION_SHOW_ALARMS)); onClose() }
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
appgradle = p.parents[8] / "build.gradle.kts"
g = appgradle.read_text()
if 'androidx.biometric:biometric' not in g:
    g = g.replace('implementation("androidx.activity:activity-compose:1.9.1")', 'implementation("androidx.activity:activity-compose:1.9.1")\\n    implementation("androidx.biometric:biometric:1.2.0-alpha05")')
appgradle.write_text(g)

# Host AndroidX BiometricPrompt from a FragmentActivity-compatible launcher activity.
activity = p.parent / "HomeActivity.kt"
a = activity.read_text().replace("import androidx.activity.ComponentActivity", "import androidx.fragment.app.FragmentActivity").replace("class HomeActivity : ComponentActivity()", "class HomeActivity : FragmentActivity()")
activity.write_text(a)
appgradle = p.parent.parent / "build.gradle.kts"
g = appgradle.read_text()
if 'androidx.fragment:fragment-ktx' not in g:
    g = g.replace('implementation("androidx.biometric:biometric:1.2.0-alpha05")', 'implementation("androidx.biometric:biometric:1.2.0-alpha05")\\n    implementation("androidx.fragment:fragment-ktx:1.8.2")')
appgradle.write_text(g)

# Alphabetical drawer index: tap a letter to jump to the first matching app.
home = p.parent / "HomeScreen.kt"
h = home.read_text()
h = h.replace("import androidx.compose.foundation.lazy.grid.items\\n", "import androidx.compose.foundation.lazy.grid.items\\nimport androidx.compose.foundation.lazy.grid.rememberLazyGridState\\n")
h = h.replace("import androidx.compose.foundation.lazy.grid.LazyVerticalGrid\\n", "import androidx.compose.foundation.lazy.grid.LazyVerticalGrid\\nimport androidx.compose.foundation.lazy.grid.GridItemSpan\\n")
h = h.replace("import androidx.compose.foundation.text.KeyboardOptions\\n", "import androidx.compose.foundation.text.KeyboardOptions\\nimport kotlinx.coroutines.launch\\n")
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
                Column(Modifier.width(20.dp).fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
                    ('A'..'Z').forEach { letter ->
                        val target = sorted.indexOfFirst { it.label.trim().startsWith(letter, ignoreCase = true) }
                        if (target >= 0) {
                            Box(Modifier.weight(1f).fillMaxWidth().clickable { scope.launch { gridState.animateScrollToItem(target) } }, contentAlignment = Alignment.Center) {
                                Mono(letter.toString(), Vx.Dim, 9)
                            }
                        }
                    }
                }
            }
        }'''
if old in h: h=h.replace(old,new)
home.write_text(h)

# Dedicated Lock Screen Studio: configurable preview and lock-wallpaper action; never claim to replace Android's secure lock UI.
