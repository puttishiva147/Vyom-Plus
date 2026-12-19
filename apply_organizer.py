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
