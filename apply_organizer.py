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
